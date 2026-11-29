param(
    [switch]$SkipGradle,
    [string]$Version = ""
)

$ErrorActionPreference = "Stop"

$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$RootDir = (Resolve-Path (Join-Path $ScriptDir "..\..")).Path
Set-Location $RootDir

if ([string]::IsNullOrWhiteSpace($Version)) {
    $GradleText = Get-Content (Join-Path $RootDir "build.gradle.kts") -Raw -Encoding UTF8
    if ($GradleText -match 'version\s*=\s*"([^"]+)"') {
        $Version = $Matches[1]
    } else {
        $Version = "0.1.0"
    }
}

if (-not $SkipGradle) {
    Write-Host "==> Building Hikaria distributable app-image..."
    & (Join-Path $RootDir "gradlew.bat") createDistributable --no-daemon --console=plain
    if ($LASTEXITCODE -ne 0) {
        throw "gradlew.bat createDistributable failed with exit code $LASTEXITCODE"
    }
}

$AppImageDir = Join-Path $RootDir "build\compose\binaries\main\app\Hikaria"
$MainExe = Join-Path $AppImageDir "Hikaria.exe"
if (-not (Test-Path $MainExe)) {
    throw "Expected Windows app-image executable at $MainExe"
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

$OutDir = Join-Path $RootDir "build\distributions"
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null
$OutputSetup = Join-Path $OutDir "Hikaria-$Version-Setup.exe"

Write-Host "==> Packing SFX installer into $OutputSetup..."
& $PackExe $StubExe $AppImageDir $OutputSetup
if ($LASTEXITCODE -ne 0) {
    throw "pack-installer.exe failed with exit code $LASTEXITCODE"
}

Write-Host "Generated installer:"
Get-Item $OutputSetup | Format-Table Name, Length, LastWriteTime
