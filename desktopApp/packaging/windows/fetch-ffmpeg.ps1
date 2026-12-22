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

# x86_64 uses Gyan essentials static build (ffmpeg.exe only — Hikaria probes via `ffmpeg -i` fallback,
# avoiding a duplicate 105 MB ffprobe.exe and ~82 MB of unused BtbN full-build codecs/filters).
# arm64 uses tordona essentials-shared build (~22 MB 7z with slim shared DLLs + ffmpeg.exe + ffprobe.exe).
switch ($NormalizedArch) {
    "x86_64" {
        $ComposeArchDir = "windows-x64"
        $DefaultAsset = "ffmpeg-release-essentials.7z"
        $DefaultUrl = "https://www.gyan.dev/ffmpeg/builds/ffmpeg-release-essentials.7z"
        $SkipFfprobe = $true
    }
    "arm64" {
        $ComposeArchDir = "windows-arm64"
        $DefaultAsset = "ffmpeg-master-latest-essentials-shared-win-arm64.7z"
        $DefaultUrl = "https://github.com/tordona/ffmpeg-win-arm64/releases/latest/download/ffmpeg-master-latest-essentials-shared-win-arm64.7z"
        $SkipFfprobe = $false
    }
}

$EffectiveUrl = if (-not [string]::IsNullOrWhiteSpace($DownloadUrl)) {
    $DownloadUrl.Trim()
} elseif (-not [string]::IsNullOrWhiteSpace($env:HIKARIA_FFMPEG_URL)) {
    $env:HIKARIA_FFMPEG_URL.Trim()
} else {
    $DefaultUrl
}

$ArchiveFileName = [System.IO.Path]::GetFileName(($EffectiveUrl -split '\?')[0])
if ([string]::IsNullOrWhiteSpace($ArchiveFileName)) {
    $ArchiveFileName = $DefaultAsset
}

$TargetBinDir = Join-Path $AppResourcesDir "$ComposeArchDir\bin"
$MarkerFile = Join-Path $TargetBinDir ".ffmpeg-source.txt"
$FfmpegExe = Join-Path $TargetBinDir "ffmpeg.exe"

$ExpectedMarker = "arch=$NormalizedArch`nurl=$EffectiveUrl`nskip_ffprobe=$SkipFfprobe"

if (-not $Force -and (Test-Path $FfmpegExe) -and (Test-Path $MarkerFile)) {
    $currentMarker = (Get-Content -Path $MarkerFile -Raw -Encoding UTF8).Trim()
    if ($currentMarker -eq $ExpectedMarker) {
        Write-Host "==> Bundled slim FFmpeg ($NormalizedArch) already staged at $TargetBinDir"
        exit 0
    }
}

$CacheDir = Join-Path $DesktopDir "build\ffmpeg-cache"
New-Item -ItemType Directory -Force -Path $CacheDir | Out-Null
$ArchivePath = Join-Path $CacheDir $ArchiveFileName
$TempArchive = "$ArchivePath.part"

if ($Force -or -not (Test-Path $ArchivePath) -or ((Get-Item $ArchivePath).Length -lt 5MB)) {
    Write-Host "==> Downloading slim FFmpeg ($NormalizedArch) from $EffectiveUrl ..."
    if (Test-Path $TempArchive) {
        Remove-Item -Force $TempArchive
    }
    $curl = Get-Command "curl.exe" -ErrorAction SilentlyContinue
    $downloaded = $false
    if ($curl) {
        & $curl.Source -fSL --retry 3 --retry-delay 2 --connect-timeout 20 -o $TempArchive $EffectiveUrl
        if ($LASTEXITCODE -eq 0 -and (Test-Path $TempArchive) -and ((Get-Item $TempArchive).Length -gt 5MB)) {
            $downloaded = $true
        }
    }
    if (-not $downloaded) {
        if (Test-Path $TempArchive) {
            Remove-Item -Force $TempArchive
        }
        $attempt = 0
        while (-not $downloaded -and $attempt -lt 3) {
            $attempt++
            try {
                Invoke-WebRequest -Uri $EffectiveUrl -OutFile $TempArchive -UseBasicParsing -Headers @{ "User-Agent" = "Hikaria-Build" }
                if ((Test-Path $TempArchive) -and ((Get-Item $TempArchive).Length -gt 5MB)) {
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
        throw "Downloaded FFmpeg archive is missing or truncated: $TempArchive"
    }
    Move-Item -Force $TempArchive $ArchivePath
} else {
    Write-Host "==> Reusing cached FFmpeg archive: $ArchivePath"
}

New-Item -ItemType Directory -Force -Path $TargetBinDir | Out-Null
Get-ChildItem -Path $TargetBinDir -Force | Remove-Item -Force -Recurse

$extractedCount = 0
if ($ArchivePath.EndsWith(".zip", [System.StringComparison]::OrdinalIgnoreCase)) {
    Write-Host "==> Extracting FFmpeg binaries from ZIP into $TargetBinDir ..."
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $zip = [System.IO.Compression.ZipFile]::OpenRead($ArchivePath)
    try {
        foreach ($entry in $zip.Entries) {
            if ([string]::IsNullOrEmpty($entry.Name)) { continue }
            $normPath = $entry.FullName.Replace('\', '/')
            $destPath = $null
            if ($normPath -match '(^|/)bin/(ffmpeg\.exe|ffprobe\.exe|[^/]+\.dll)$') {
                if ($SkipFfprobe -and $entry.Name -ieq 'ffprobe.exe') { continue }
                $destPath = Join-Path $TargetBinDir $entry.Name
            } elseif ($normPath -match '(^|/)LICENSE(\.txt)?$') {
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
} else {
    Write-Host "==> Extracting slim FFmpeg from 7z archive into $TargetBinDir ..."
    $stageTmp = Join-Path $CacheDir ("extract_" + [System.Guid]::NewGuid().ToString("N"))
    New-Item -ItemType Directory -Force -Path $stageTmp | Out-Null
    try {
        $extractedOk = $false
        $tarCmd = Get-Command "tar.exe" -ErrorAction SilentlyContinue
        if ($tarCmd) {
            & $tarCmd.Source -xf $ArchivePath -C $stageTmp
            if ($LASTEXITCODE -eq 0) {
                $extractedOk = $true
            }
        }
        if (-not $extractedOk) {
            $sevenZip = Get-Command "7z.exe" -ErrorAction SilentlyContinue
            if (-not $sevenZip -and (Test-Path "C:\Program Files\7-Zip\7z.exe")) {
                $sevenZip = Get-Item "C:\Program Files\7-Zip\7z.exe"
            }
            if ($sevenZip) {
                $exe7z = if ($sevenZip -is [System.IO.FileInfo]) { $sevenZip.FullName } else { $sevenZip.Source }
                & $exe7z x $ArchivePath "-o$stageTmp" -y | Out-Null
                if ($LASTEXITCODE -eq 0) {
                    $extractedOk = $true
                }
            }
        }
        if (-not $extractedOk) {
            throw "Failed to extract $ArchivePath (neither tar.exe nor 7z.exe succeeded)."
        }

        $allFiles = Get-ChildItem -Path $stageTmp -Recurse -File
        foreach ($f in $allFiles) {
            $rel = $f.FullName.Substring($stageTmp.Length).Replace('\', '/')
            if ($rel -match '(^|/)bin/(ffmpeg\.exe|ffprobe\.exe|[^/]+\.dll)$') {
                if ($SkipFfprobe -and $f.Name -ieq 'ffprobe.exe') { continue }
                Copy-Item -Force $f.FullName (Join-Path $TargetBinDir $f.Name)
                $extractedCount++
            } elseif ($rel -match '(^|/)LICENSE(\.txt)?$') {
                Copy-Item -Force $f.FullName (Join-Path $TargetBinDir "FFMPEG-LICENSE.txt")
                $extractedCount++
            }
        }
    } finally {
        Remove-Item -Recurse -Force -ErrorAction SilentlyContinue $stageTmp
    }
}

if (-not (Test-Path $FfmpegExe)) {
    throw "Extracted FFmpeg directory is missing ffmpeg.exe in $TargetBinDir"
}

if ($NormalizedArch -eq $HostArch) {
    Write-Host "==> Verifying staged ffmpeg.exe (version & libx264 encoder) on native $HostArch host..."
    $ffOut = & $FfmpegExe -version 2>&1
    if ($LASTEXITCODE -ne 0) {
        throw "Staged ffmpeg.exe failed verification (exit=$LASTEXITCODE): $ffOut"
    }
    Write-Host ($ffOut | Select-Object -First 1)
    $encOut = & $FfmpegExe -hide_banner -encoders 2>&1 | Out-String
    if ($encOut -notmatch 'libx264') {
        throw "Staged ffmpeg.exe does not include required libx264 encoder"
    }
    Write-Host "==> Verified libx264 encoder support in bundled ffmpeg.exe"
}

Set-Content -Path $MarkerFile -Value $ExpectedMarker -Encoding UTF8 -NoNewline
$totalMb = [math]::Round(((Get-ChildItem -Path $TargetBinDir -File | Measure-Object -Property Length -Sum).Sum / 1MB), 1)
Write-Host "==> Staged $extractedCount files ($totalMb MiB) into $TargetBinDir"
