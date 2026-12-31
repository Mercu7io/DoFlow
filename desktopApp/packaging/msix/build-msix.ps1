<#
.SYNOPSIS
    Packages DoFlow Windows Desktop into a Microsoft Store ready .msix bundle using icon.jpeg/logo.jpeg assets.
#>
param(
    [string]$Version = "1.0.0",
    [string]$PfxPath = "",
    [string]$PfxPassword = "",
    [switch]$SkipDistributableBuild
)

$ErrorActionPreference = "Stop"
$RepoRoot = Resolve-Path "$PSScriptRoot\..\..\.."
$MsixRoot = $PSScriptRoot
$StagingDir = Join-Path $MsixRoot "staging"
$OutDir = Join-Path $MsixRoot "out"

Write-Host "1. Generating Windows .ico and MSIX Store PNG assets from logo.jpeg / icon.jpeg..."
$HasPillow = $false
try {
    python -c "import PIL" 2>$null
    if ($LASTEXITCODE -eq 0) { $HasPillow = $true }
} catch {
    $HasPillow = $false
}
if ($HasPillow) {
    python "$RepoRoot\scripts\generate_assets.py"
} else {
    Write-Host "Python Pillow not found; using pre-generated assets already in repository."
}

if (-not $SkipDistributableBuild) {
    Write-Host "2. Building Compose Desktop Windows distributable..."
    if (-not $env:JAVA_HOME) {
        $detectedJdk = Get-ChildItem "$env:USERPROFILE\.gradle\jdks" -Directory -ErrorAction SilentlyContinue |
            Where-Object { $_.Name -like "*-21-*" } |
            Select-Object -First 1 -ExpandProperty FullName
        if ($detectedJdk) { $env:JAVA_HOME = $detectedJdk }
    }
    Push-Location $RepoRoot
    try {
        & "$RepoRoot\gradlew.bat" :desktopApp:createDistributable -PskipVersionBump --no-daemon "-Dkotlin.compiler.execution.strategy=in-process"
        if ($LASTEXITCODE -ne 0) { throw "Gradle createDistributable failed" }
    } finally {
        Pop-Location
    }
} else {
    Write-Host "2. Reusing Compose Desktop Windows distributable already built in this run..."
}

$AppDistDir = Join-Path $RepoRoot "desktopApp\build\compose\binaries\main\app\DoFlow"
if (-not (Test-Path $AppDistDir)) {
    throw "Expected distributable folder not found at $AppDistDir"
}

Write-Host "3. Staging MSIX layout..."
if (Test-Path $StagingDir) { Remove-Item $StagingDir -Recurse -Force }
New-Item -ItemType Directory -Path $StagingDir | Out-Null
New-Item -ItemType Directory -Path $OutDir -Force | Out-Null

Copy-Item "$AppDistDir\*" $StagingDir -Recurse -Force
$StagedManifestPath = Join-Path $StagingDir "AppxManifest.xml"
$ManifestContent = Get-Content "$MsixRoot\AppxManifest.xml" -Raw
$MsixVersion = if ($Version -match '^\d+\.\d+\.\d+$') { "$Version.0" } else { $Version }
$ManifestContent = $ManifestContent -replace 'Version="[^"]+"(\s+ProcessorArchitecture=)', "Version=""$MsixVersion""`$1"
Set-Content -Path $StagedManifestPath -Value $ManifestContent -Encoding UTF8
Copy-Item "$MsixRoot\Assets" (Join-Path $StagingDir "Assets") -Recurse -Force

$MakeAppx = Get-ChildItem "C:\Program Files (x86)\Windows Kits\10\bin" -Recurse -Filter "makeappx.exe" -ErrorAction SilentlyContinue |
    Where-Object { $_.FullName -like "*\x64\*" } |
    Sort-Object FullName -Descending |
    Select-Object -First 1 -ExpandProperty FullName

if (-not $MakeAppx) {
    Write-Warning "Windows SDK makeappx.exe was not found. Staged MSIX files are ready at: $StagingDir"
    exit 0
}

$MsixOutput = Join-Path $OutDir "DoFlow-$Version-x64.msix"
& $MakeAppx pack /o /d $StagingDir /p $MsixOutput
if ($LASTEXITCODE -ne 0) { throw "makeappx pack failed" }

if ($PfxPath -and (Test-Path $PfxPath)) {
    $SignTool = Get-ChildItem "C:\Program Files (x86)\Windows Kits\10\bin" -Recurse -Filter "signtool.exe" -ErrorAction SilentlyContinue |
        Where-Object { $_.FullName -like "*\x64\*" } |
        Sort-Object FullName -Descending |
        Select-Object -First 1 -ExpandProperty FullName
    if ($SignTool) {
        & $SignTool sign /fd SHA256 /f $PfxPath /p $PfxPassword $MsixOutput
    }
}

Write-Host "MSIX package created: $MsixOutput"
