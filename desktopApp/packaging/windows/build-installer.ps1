param(
    [switch]$SkipGradle,
    [switch]$SkipFfmpeg,
    [string]$Version = "",
    [string]$Arch = ""
)

$ErrorActionPreference = "Stop"

if ([string]::IsNullOrWhiteSpace($Arch)) {
    $osArch = [System.Runtime.InteropServices.RuntimeInformation]::OSArchitecture.ToString().ToLowerInvariant()
    $Arch = switch ($osArch) {
        "x64" { "x86_64" }
        "arm64" { "arm64" }
        default { $osArch }
    }
}

$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$DesktopDir = (Resolve-Path (Join-Path $ScriptDir "..\..")).Path
$RepoRoot = (Resolve-Path (Join-Path $DesktopDir "..")).Path
Set-Location $RepoRoot

if ([string]::IsNullOrWhiteSpace($Version)) {
    $GradleText = Get-Content (Join-Path $DesktopDir "build.gradle.kts") -Raw -Encoding UTF8
    if ($GradleText -match 'version\s*=\s*"([^"]+)"') {
        $Version = $Matches[1]
    } else {
        $Version = "0.3.0"
    }
}

if (-not $SkipGradle) {
    if (-not $SkipFfmpeg) {
        Write-Host "==> Staging bundled slim Windows FFmpeg ($Arch)..."
        & (Join-Path $ScriptDir "fetch-ffmpeg.ps1") -Arch $Arch
        if ($LASTEXITCODE -ne 0) {
            throw "fetch-ffmpeg.ps1 failed with exit code $LASTEXITCODE"
        }
    }
    Write-Host "==> Building Hikaria distributable app-image..."
    & (Join-Path $RepoRoot "gradlew.bat") :desktopApp:createDistributable "-Phikaria.desktopOnly=true" --no-daemon --console=plain
    if ($LASTEXITCODE -ne 0) {
        throw "gradlew.bat :desktopApp:createDistributable failed with exit code $LASTEXITCODE"
    }
}

$AppImageDir = Join-Path $DesktopDir "build\compose\binaries\main\app\Hikaria"
$MainExe = Join-Path $AppImageDir "Hikaria.exe"
if (-not (Test-Path $MainExe)) {
    throw "Expected Windows app-image executable at $MainExe"
}
if (-not $SkipFfmpeg) {
    $BundledBinDir = Join-Path $AppImageDir "app\resources\bin"
    $BundledFfmpeg = Join-Path $BundledBinDir "ffmpeg.exe"
    if (-not (Test-Path $BundledFfmpeg)) {
        throw "Expected bundled FFmpeg executable (ffmpeg.exe) in $BundledBinDir"
    }
    Write-Host "==> Verified bundled FFmpeg inside app-image: $BundledFfmpeg"
}

function Trim-JarNativeLibraries {
    param(
        [string]$JarPath,
        [string]$NativeRootPrefix,
        [string]$KeepPrefix
    )
    Add-Type -AssemblyName System.IO.Compression
    Add-Type -AssemblyName System.IO.Compression.FileSystem

    $beforeBytes = (Get-Item $JarPath).Length
    $tmpJar = "$JarPath.trim.tmp"
    if (Test-Path $tmpJar) { Remove-Item -Force $tmpJar }

    $srcArchive = [System.IO.Compression.ZipFile]::OpenRead($JarPath)
    try {
        # Never modify signed JARs (would invalidate JCE / JAR signatures)
        foreach ($e in $srcArchive.Entries) {
            if ($e.FullName -match '^META-INF/.*\.(SF|RSA|DSA|EC)$') {
                Write-Host "    Skipping signed JAR: $([System.IO.Path]::GetFileName($JarPath))"
                return
            }
        }

        $removed = 0
        $keptNative = 0
        $dstStream = [System.IO.File]::Create($tmpJar)
        try {
            $dstArchive = New-Object System.IO.Compression.ZipArchive($dstStream, [System.IO.Compression.ZipArchiveMode]::Create, $false)
            try {
                foreach ($entry in $srcArchive.Entries) {
                    $name = $entry.FullName
                    $isDir = $name.EndsWith("/")
                    if (-not $isDir `
                        -and $name.StartsWith($NativeRootPrefix, [System.StringComparison]::OrdinalIgnoreCase) `
                        -and ($name -match '\.(so|dylib|jnilib|dll|a)$')) {
                        if ($name.StartsWith($KeepPrefix, [System.StringComparison]::OrdinalIgnoreCase)) {
                            $keptNative++
                        } else {
                            $removed++
                            continue
                        }
                    }

                    $newEntry = $dstArchive.CreateEntry($name, [System.IO.Compression.CompressionLevel]::Optimal)
                    $newEntry.LastWriteTime = $entry.LastWriteTime
                    if (-not $name.EndsWith("/")) {
                        $inS = $entry.Open()
                        $outS = $newEntry.Open()
                        try {
                            $inS.CopyTo($outS)
                        } finally {
                            $outS.Dispose()
                            $inS.Dispose()
                        }
                    }
                }
            } finally {
                $dstArchive.Dispose()
            }
        } finally {
            $dstStream.Dispose()
        }
    } finally {
        $srcArchive.Dispose()
    }

    if ($keptNative -eq 0) {
        Remove-Item -Force $tmpJar
        Write-Warning "    Expected native prefix '$KeepPrefix' not found in $([System.IO.Path]::GetFileName($JarPath)); keeping original JAR."
        return
    }

    if ($removed -gt 0) {
        Move-Item -Force $tmpJar $JarPath
        $afterBytes = (Get-Item $JarPath).Length
        $savedMb = [math]::Round(($beforeBytes - $afterBytes) / 1MB, 2)
        Write-Host ("    Trimmed {0}: removed {1} foreign native libs (saved {2} MiB -> {3} MiB)" -f `
            [System.IO.Path]::GetFileName($JarPath), $removed, $savedMb, [math]::Round($afterBytes / 1MB, 2))
    } else {
        Remove-Item -Force $tmpJar
    }
}

Write-Host "==> Trimming non-Windows native libraries from bundled JARs ($Arch)..."
$AppJarsDir = Join-Path $AppImageDir "app"
$SqliteKeep = if ($Arch -eq "arm64") { "org/sqlite/native/Windows/aarch64/" } else { "org/sqlite/native/Windows/x86_64/" }
$JnaKeep = if ($Arch -eq "arm64") { "com/sun/jna/win32-aarch64/" } else { "com/sun/jna/win32-x86-64/" }

Get-ChildItem -Path $AppJarsDir -Filter "sqlite-jdbc-*.jar" -ErrorAction SilentlyContinue | ForEach-Object {
    Trim-JarNativeLibraries -JarPath $_.FullName -NativeRootPrefix "org/sqlite/native/" -KeepPrefix $SqliteKeep
}
Get-ChildItem -Path $AppJarsDir -Filter "jna-*.jar" -ErrorAction SilentlyContinue | Where-Object { $_.Name -notlike "jna-platform-*" } | ForEach-Object {
    Trim-JarNativeLibraries -JarPath $_.FullName -NativeRootPrefix "com/sun/jna/" -KeepPrefix $JnaKeep
}

$InstallerManifest = Join-Path $ScriptDir "installer\Cargo.toml"
Write-Host "==> Building native Liuli Windows installer stub..."
cargo build --release --manifest-path $InstallerManifest
if ($LASTEXITCODE -ne 0) {
    throw "cargo build --release failed with exit code $LASTEXITCODE"
}

$TargetRelease = Join-Path $ScriptDir "installer\target\release"
$StubExe = Join-Path $TargetRelease "hikaria-installer.exe"
$PackExe = Join-Path $TargetRelease "pack-installer.exe"

$OutDir = Join-Path $DesktopDir "build\distributions"
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null
$OutputSetup = Join-Path $OutDir "Hikaria-$Version-windows-$Arch-Setup.exe"

Write-Host "==> Packing solid LZMA2 SFX installer into $OutputSetup..."
& $PackExe $StubExe $AppImageDir $OutputSetup
if ($LASTEXITCODE -ne 0) {
    throw "pack-installer.exe failed with exit code $LASTEXITCODE"
}

Write-Host "Generated installer:"
Get-Item $OutputSetup | Format-Table Name, Length, LastWriteTime
