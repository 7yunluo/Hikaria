param(
    [string]$Arch = "",
    [string]$DownloadUrl = "",
    [switch]$Force
)

$ErrorActionPreference = "Stop"
$ProgressPreference = "SilentlyContinue"
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

function Resolve-HostArch {
    $osArch = [System.Runtime.InteropServices.RuntimeInformation]::OSArchitecture.ToString().ToLowerInvariant()
    switch ($osArch) {
        "x64" { return "x86_64" }
        "arm64" { return "arm64" }
        default { return $osArch }
    }
}

function Normalize-Arch([string]$Raw) {
    if ([string]::IsNullOrWhiteSpace($Raw)) {
        return Resolve-HostArch
    }
    switch ($Raw.Trim().ToLowerInvariant()) {
        "x64" { return "x86_64" }
        "amd64" { return "x86_64" }
        "x86_64" { return "x86_64" }
        "arm64" { return "arm64" }
        "aarch64" { return "arm64" }
        default { throw "Unsupported Windows architecture for FFmpeg bundling: '$Raw'" }
    }
}

$NormalizedArch = Normalize-Arch $Arch
$HostArch = Resolve-HostArch

$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$DesktopDir = (Resolve-Path (Join-Path $ScriptDir "..\..")).Path
$AppResourcesDir = Join-Path $DesktopDir "packaging\app-resources"

switch ($NormalizedArch) {
    "x86_64" {
        $ComposeArchDir = "windows-x64"
        $DefaultAsset = "ffmpeg-master-latest-win64-gpl-shared.zip"
    }
    "arm64" {
        $ComposeArchDir = "windows-arm64"
        $DefaultAsset = "ffmpeg-master-latest-winarm64-gpl-shared.zip"
    }
}

$EffectiveUrl = if (-not [string]::IsNullOrWhiteSpace($DownloadUrl)) {
    $DownloadUrl.Trim()
} elseif (-not [string]::IsNullOrWhiteSpace($env:HIKARIA_FFMPEG_URL)) {
    $env:HIKARIA_FFMPEG_URL.Trim()
} else {
    "https://github.com/BtbN/FFmpeg-Builds/releases/download/latest/$DefaultAsset"
}

$TargetBinDir = Join-Path $AppResourcesDir "$ComposeArchDir\bin"
$MarkerFile = Join-Path $TargetBinDir ".ffmpeg-source.txt"
$FfmpegExe = Join-Path $TargetBinDir "ffmpeg.exe"
$FfprobeExe = Join-Path $TargetBinDir "ffprobe.exe"

$ExpectedMarker = "arch=$NormalizedArch`nurl=$EffectiveUrl"

if (-not $Force -and (Test-Path $FfmpegExe) -and (Test-Path $FfprobeExe) -and (Test-Path $MarkerFile)) {
    $hasAvCodec = @(Get-ChildItem -Path $TargetBinDir -Filter "avcodec-*.dll" -ErrorAction SilentlyContinue).Count -gt 0
    $currentMarker = (Get-Content -Path $MarkerFile -Raw -Encoding UTF8).Trim()
    if ($hasAvCodec -and $currentMarker -eq $ExpectedMarker) {
        Write-Host "==> Bundled FFmpeg ($NormalizedArch) already staged at $TargetBinDir"
        exit 0
    }
}

$CacheDir = Join-Path $DesktopDir "build\ffmpeg-cache"
New-Item -ItemType Directory -Force -Path $CacheDir | Out-Null
$ZipFile = Join-Path $CacheDir $DefaultAsset
$TempZip = "$ZipFile.part"

if ($Force -or -not (Test-Path $ZipFile) -or ((Get-Item $ZipFile).Length -lt 10MB)) {
    Write-Host "==> Downloading FFmpeg ($NormalizedArch) from $EffectiveUrl ..."
    if (Test-Path $TempZip) {
        Remove-Item -Force $TempZip
    }
    $curl = Get-Command "curl.exe" -ErrorAction SilentlyContinue
    $downloaded = $false
    if ($curl) {
        & $curl.Source -fSL --retry 3 --retry-delay 2 --connect-timeout 20 -o $TempZip $EffectiveUrl
        if ($LASTEXITCODE -eq 0 -and (Test-Path $TempZip) -and ((Get-Item $TempZip).Length -gt 10MB)) {
            $downloaded = $true
        }
    }
    if (-not $downloaded) {
        if (Test-Path $TempZip) {
            Remove-Item -Force $TempZip
        }
        $attempt = 0
        while (-not $downloaded -and $attempt -lt 3) {
            $attempt++
            try {
                Invoke-WebRequest -Uri $EffectiveUrl -OutFile $TempZip -UseBasicParsing -Headers @{ "User-Agent" = "Hikaria-Build" }
                if ((Test-Path $TempZip) -and ((Get-Item $TempZip).Length -gt 10MB)) {
                    $downloaded = $true
                }
            } catch {
                if ($attempt -ge 3) {
                    throw "Failed to download FFmpeg archive from ${EffectiveUrl}: $_"
                }
                Start-Sleep -Seconds 2
            }
        }
    }
    if (-not $downloaded) {
        throw "Downloaded FFmpeg archive is missing or truncated: $TempZip"
    }
    Move-Item -Force $TempZip $ZipFile
} else {
    Write-Host "==> Reusing cached FFmpeg archive: $ZipFile"
}

New-Item -ItemType Directory -Force -Path $TargetBinDir | Out-Null
Get-ChildItem -Path $TargetBinDir -Force | Remove-Item -Force -Recurse

Write-Host "==> Extracting ffmpeg.exe, ffprobe.exe, and shared DLLs into $TargetBinDir ..."
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::OpenRead($ZipFile)
try {
    $extractedCount = 0
    foreach ($entry in $zip.Entries) {
        if ([string]::IsNullOrEmpty($entry.Name)) {
            continue
        }
        $normPath = $entry.FullName.Replace('\', '/')
        $destPath = $null
        if ($normPath -match '(^|/)bin/(ffmpeg\.exe|ffprobe\.exe|[^/]+\.dll)$') {
            $destPath = Join-Path $TargetBinDir $entry.Name
        } elseif ($normPath -match '^[^/]+/LICENSE\.txt$') {
            $destPath = Join-Path $TargetBinDir "FFMPEG-LICENSE.txt"
        }
        if ($null -ne $destPath) {
            [System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $destPath, $true)
            $extractedCount++
        }
    }
} finally {
    $zip.Dispose()
}

if (-not (Test-Path $FfmpegExe) -or -not (Test-Path $FfprobeExe)) {
    throw "Extracted FFmpeg directory is missing ffmpeg.exe or ffprobe.exe in $TargetBinDir"
}
$dlls = @(Get-ChildItem -Path $TargetBinDir -Filter "*.dll")
if ($dlls.Count -eq 0) {
    throw "Expected shared FFmpeg DLLs in $TargetBinDir, found none"
}

if ($NormalizedArch -eq $HostArch) {
    Write-Host "==> Verifying staged ffmpeg.exe & ffprobe.exe on native $HostArch host..."
    $ffOut = & $FfmpegExe -version 2>&1
    if ($LASTEXITCODE -ne 0) {
        throw "Staged ffmpeg.exe failed verification (exit=$LASTEXITCODE): $ffOut"
    }
    $fpOut = & $FfprobeExe -version 2>&1
    if ($LASTEXITCODE -ne 0) {
        throw "Staged ffprobe.exe failed verification (exit=$LASTEXITCODE): $fpOut"
    }
    Write-Host ($ffOut | Select-Object -First 1)
}

Set-Content -Path $MarkerFile -Value $ExpectedMarker -Encoding UTF8 -NoNewline
$totalMb = [math]::Round(((Get-ChildItem -Path $TargetBinDir -File | Measure-Object -Property Length -Sum).Sum / 1MB), 1)
Write-Host "==> Staged $extractedCount files ($totalMb MiB) into $TargetBinDir"
