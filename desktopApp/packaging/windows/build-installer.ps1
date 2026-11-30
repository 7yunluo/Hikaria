param(
    [switch]$SkipGradle,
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
        $Version = "0.2.0"
    }
}

if (-not $SkipGradle) {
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

Write-Host "==> Packing SFX installer into $OutputSetup..."
& $PackExe $StubExe $AppImageDir $OutputSetup
if ($LASTEXITCODE -ne 0) {
    throw "pack-installer.exe failed with exit code $LASTEXITCODE"
}

Write-Host "Generated installer:"
Get-Item $OutputSetup | Format-Table Name, Length, LastWriteTime
