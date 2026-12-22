param(
    [Parameter(Mandatory = $true)][string]$Arch,
    [Parameter(Mandatory = $true)][string]$Version,
    [Parameter(Mandatory = $true)][string]$SourceFile,
    [Parameter(Mandatory = $true)][string]$TargetName,
    [string]$WorkflowFile = "build-windows.yml",
    [string]$ReleaseTag = "nightly"
)

$ErrorActionPreference = "Stop"

if (-not (Test-Path $SourceFile)) {
    throw "Missing source asset file: $SourceFile"
}

$repo = if ($env:GITHUB_REPOSITORY) { $env:GITHUB_REPOSITORY } else { "7yunluo/Hikaria" }
$commitSha = if ($env:GITHUB_SHA) { $env:GITHUB_SHA } else { (git rev-parse HEAD).Trim() }
$commitEpoch = [long]((git show -s --format=%ct HEAD 2>$null | Out-String).Trim() -replace '[^0-9]', '')
if (-not $commitEpoch) { $commitEpoch = 0L }
$commitTitle = ((git show -s --format=%s HEAD 2>$null) -join " ").Trim()
$commitAuthor = ((git show -s --format=%an HEAD 2>$null) -join " ").Trim()
$runId = if ($env:GITHUB_RUN_ID) { [long]$env:GITHUB_RUN_ID } else { 0L }
$runNumber = if ($env:GITHUB_RUN_NUMBER) { [int]$env:GITHUB_RUN_NUMBER } else { 0 }
$workflowName = if ($env:GITHUB_WORKFLOW) { $env:GITHUB_WORKFLOW } else { $WorkflowFile }
$updatedEpoch = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()

$tempRoot = if ($env:RUNNER_TEMP) { $env:RUNNER_TEMP } else { [System.IO.Path]::GetTempPath() }
$stageDir = Join-Path $tempRoot "hikaria-nightly-windows-$Arch"
if (Test-Path $stageDir) { Remove-Item -Recurse -Force $stageDir }
New-Item -ItemType Directory -Force -Path $stageDir | Out-Null

$stagedAsset = Join-Path $stageDir $TargetName
Copy-Item -Path $SourceFile -Destination $stagedAsset -Force

$assetSize = (Get-Item $stagedAsset).Length
$assetSha256 = (Get-FileHash -Path $stagedAsset -Algorithm SHA256).Hash.ToLowerInvariant()

$htmlUrl = if ($runId -gt 0) {
    "https://github.com/$repo/actions/runs/$runId"
} else {
    "https://github.com/$repo/actions/workflows/$WorkflowFile"
}

$manifestName = "build-meta-windows-$Arch.json"
$manifestPath = Join-Path $stageDir $manifestName

$manifest = [ordered]@{
    schemaVersion       = 1
    platform            = "windows"
    arch                = $Arch
    versionName         = $Version
    commitSha           = $commitSha
    commitEpochSeconds  = $commitEpoch
    commitTitle         = $commitTitle
    commitAuthor        = $commitAuthor
    runId               = $runId
    runNumber           = $runNumber
    workflowFile        = $WorkflowFile
    workflowName        = $workflowName
    branch              = "main"
    updatedEpochSeconds = $updatedEpoch
    htmlUrl             = $htmlUrl
    releaseTag          = $ReleaseTag
    assets              = @(
        [ordered]@{
            name        = $TargetName
            sizeBytes   = $assetSize
            sha256      = $assetSha256
            downloadUrl = "https://github.com/$repo/releases/download/$ReleaseTag/$TargetName"
        }
    )
}

$jsonText = ($manifest | ConvertTo-Json -Depth 5) + "`n"
$utf8NoBom = New-Object System.Text.UTF8Encoding($false)
[System.IO.File]::WriteAllText($manifestPath, $jsonText, $utf8NoBom)
Write-Host $jsonText

function Ensure-NightlyRelease {
    & gh release view $ReleaseTag *> $null
    if ($LASTEXITCODE -eq 0) { return }

    & gh release create $ReleaseTag `
        --prerelease `
        --title "Hikaria Nightly (CI Builds)" `
        --notes "由 GitHub Actions 自动构建并同步的 main 分支滚动预览包，供客户端在「关于」页面直接检查并下载更新。" `
        --target $commitSha *> $null

    for ($attempt = 1; $attempt -le 5; $attempt++) {
        & gh release view $ReleaseTag *> $null
        if ($LASTEXITCODE -eq 0) { return }
        Start-Sleep -Seconds 2
    }
    throw "Failed to ensure GitHub release '$ReleaseTag'"
}

function Upload-WithRetry([string[]]$Files) {
    for ($attempt = 1; $attempt -le 4; $attempt++) {
        & gh release upload $ReleaseTag @Files --clobber
        if ($LASTEXITCODE -eq 0) { return }
        Write-Warning "gh release upload failed (attempt $attempt/4), retrying..."
        Start-Sleep -Seconds ($attempt * 3)
    }
    throw "gh release upload failed after 4 attempts for: $($Files -join ', ')"
}

Ensure-NightlyRelease
Upload-WithRetry @($stagedAsset)
Upload-WithRetry @($manifestPath)
