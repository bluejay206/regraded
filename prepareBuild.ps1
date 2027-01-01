# ReGraded - Prepare for build and runtime
# Usage:
#   .\prepareBuild.ps1                  # build + launch mc1211
#   .\prepareBuild.ps1 -1211            # same
#   .\prepareBuild.ps1 -2612            # build mc2612
#   .\prepareBuild.ps1 -nf1211          # build nf1211
#   .\prepareBuild.ps1 -nf2612          # build nf2612
#   .\prepareBuild.ps1 -264            # build mc264
#   .\prepareBuild.ps1 -nf264          # build nf264
#   .\prepareBuild.ps1 -all             # build all six, no launch
#   .\prepareBuild.ps1 -nf1211 -norun   # build only
#   .\prepareBuild.ps1 -clear           # wipe build dirs first

param(
    [switch]$norun,
    [switch]$clear,
    [switch]$all,
    [switch]$1211,
    [switch]$2612,
    [switch]$nf1211,
    [switch]$nf2612,
    [switch]$264,
    [switch]$nf264
)

$ErrorActionPreference = "Continue"

Write-Host "========================================"
Write-Host "   ReGraded - Prepare for build and runtime"
Write-Host "========================================"

$Target = "mc1211"
if ($1211)    { $Target = "mc1211" }
if ($2612)    { $Target = "mc2612" }
if ($nf1211)  { $Target = "nf1211" }
if ($nf2612)  { $Target = "nf2612" }
if ($264)     { $Target = "mc264" }
if ($nf264)   { $Target = "nf264" }
$BuildAll = $all.IsPresent
if ($BuildAll) { $norun = $true }

# Cleanup / archive
Write-Host "[Cleanup] Archiving old build logs and source zips..."
New-Item -ItemType Directory -Force -Path "old_logs","old_builds" | Out-Null

Get-ChildItem -Path . -Filter "build_*.log" -ErrorAction SilentlyContinue | Move-Item -Destination "old_logs\" -Force
Get-ChildItem -Path . -Filter "run_output.log" -ErrorAction SilentlyContinue | Move-Item -Destination "old_logs\" -Force
Get-ChildItem -Path . -Filter "src*.zip" -ErrorAction SilentlyContinue | Move-Item -Destination "old_builds\" -Force
Get-ChildItem -Path . -Filter "RG_src*.zip" -ErrorAction SilentlyContinue | Move-Item -Destination "old_builds\" -Force

# Build number
$BuildNumFile = "build_number.txt"
if (-not (Test-Path $BuildNumFile)) { "000" | Set-Content $BuildNumFile }
$BuildNum = [int](Get-Content $BuildNumFile)
$BuildNum++
$BuildNumStr = "{0:D3}" -f $BuildNum

$Now = Get-Date
$Timestamp = $Now.ToString("yyyy-MM-dd HH:mm:ss")
$StampShort = $Now.ToString("yyMMdd_HHmm")

$GitHash = "unknown"
if (Test-Path ".git") {
    try { $GitHash = (git rev-parse --short HEAD 2>$null).Trim() } catch {}
}

$ZipFile = "RG_src_${StampShort}_b${BuildNumStr}.zip"

Write-Host "Timestamp: $Timestamp"
Write-Host "Build number: $BuildNumStr"
Write-Host "Target: $Target"
if ($BuildAll) { Write-Host "Mode: -all (mc1211 + mc2612 + nf1211 + nf2612 + mc264 + nf264, no launch)" }
Write-Host "Target ZIP: $ZipFile"

if ($clear) {
    Write-Host "Clearing .gradle and build folders..."
    Get-Process -Name java -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue
    @(".gradle","build","mc1211\build","mc2612\build","nf1211\build","nf2612\build","mc264\build","nf264\build","core\build") | ForEach-Object {
        if (Test-Path $_) { Remove-Item -Recurse -Force $_ -ErrorAction SilentlyContinue }
    }
}

Write-Host "Running clean..."
& .\gradlew.bat clean --quiet

$Overall = "pass"
$Results = @{
    mc1211 = "skip"
    mc2612 = "skip"
    nf1211 = "skip"
    nf2612 = "skip"
    mc264 = "skip"
    nf264 = "skip"
}

function Build-Target {
    param([string]$Tgt)
    Write-Host ""
    Write-Host "========== Building :$Tgt =========="
    $Log = "build_${Tgt}_${StampShort}_b${BuildNumStr}.log"
    & .\gradlew.bat ":${Tgt}:build" > $Log 2>&1
    if ($LASTEXITCODE -eq 0) {
        $script:Results[$Tgt] = "pass"
        Write-Host "[$Tgt SUCCESS]" -ForegroundColor Green
        return $true
    } else {
        $script:Results[$Tgt] = "fail"
        $script:Overall = "fail"
        Write-Host "[$Tgt FAILED] log: $Log" -ForegroundColor Red
        return $false
    }
}

if ($BuildAll) {
    Build-Target "mc1211" | Out-Null
    Build-Target "mc2612" | Out-Null
    Build-Target "nf1211" | Out-Null
    Build-Target "nf2612" | Out-Null
    Build-Target "mc264" | Out-Null
    Build-Target "nf264" | Out-Null
} else {
    $ok = Build-Target $Target
    if (-not $norun -and $ok) {
        Write-Host ""
        Write-Host "Launching :${Target}:runClient..."
        & .\gradlew.bat ":${Target}:runClient" > run_output.log 2>&1
    }
}

# CSV status
$CsvFile = "Build_Status.csv"
if (-not (Test-Path $CsvFile)) {
    "timestamp,build_number,overall,mc1211,mc2612,nf1211,nf2612,mc264,nf264,zip_filename,git_short_hash" | Set-Content $CsvFile
}
"$Timestamp,$BuildNumStr,$Overall,$($Results.mc1211),$($Results.mc2612),$($Results.nf1211),$($Results.nf2612),$($Results.mc264),$($Results.nf264),$ZipFile,$GitHash" | Add-Content $CsvFile

# Stage and zip
Write-Host ""
Write-Host "Creating zip: $ZipFile"
$Stage = Join-Path $env:TEMP "rg_stage_$BuildNumStr"
if (Test-Path $Stage) { Remove-Item -Recurse -Force $Stage }
New-Item -ItemType Directory -Force -Path $Stage | Out-Null

@("build.gradle","gradle.properties","settings.gradle","prepareBuild.bat","prepareBuild.ps1","README.md","LICENSE") | ForEach-Object {
    if (Test-Path $_) { Copy-Item $_ -Destination $Stage }
}

@("core","mc1211","mc2612","nf1211","nf2612") | ForEach-Object {
    if (Test-Path $_) {
        $dest = Join-Path $Stage $_
        New-Item -ItemType Directory -Force -Path $dest | Out-Null
        # Copy source, skip build/run dirs
        Get-ChildItem $_ -Recurse -File | Where-Object {
            $_.FullName -notmatch '\\build\\' -and $_.FullName -notmatch '\\.gradle\\' -and $_.FullName -notmatch '\\run\\'
        } | ForEach-Object {
            $rel = $_.FullName.Substring((Resolve-Path $_).Path.Length + 1)
            # simpler: copy preserving relative path under the subproject
        }
        # Use robocopy for reliable exclude
        robocopy $_ $dest /E /XD build .gradle run /NFL /NDL /NJH /NJS /NC /NS | Out-Null
    }
}

@("mc1211","mc2612","nf1211","nf2612") | ForEach-Object {
    $libs = "$_\build\libs"
    if (Test-Path $libs) {
        $destLibs = Join-Path $Stage "$_\libs"
        New-Item -ItemType Directory -Force -Path $destLibs | Out-Null
        Copy-Item "$libs\regraded-*.jar" -Destination $destLibs -ErrorAction SilentlyContinue
    }
    $logs = Get-ChildItem -Filter "build_${_}_*.log" -ErrorAction SilentlyContinue
    if ($logs) {
        $destLogs = Join-Path $Stage "$_\logs"
        New-Item -ItemType Directory -Force -Path $destLogs | Out-Null
        $logs | Copy-Item -Destination $destLogs
    }
}

if (Test-Path "run_output.log") {
    $destLogs = Join-Path $Stage "logs"
    New-Item -ItemType Directory -Force -Path $destLogs | Out-Null
    Copy-Item "run_output.log" -Destination $destLogs
}

if (Test-Path $ZipFile) { Remove-Item -Force $ZipFile }
Compress-Archive -Path "$Stage\*" -DestinationPath $ZipFile -Force
Remove-Item -Recurse -Force $Stage

$BuildNumStr | Set-Content $BuildNumFile

if (Test-Path $ZipFile) {
    Write-Host "Success: $ZipFile"
} else {
    Write-Host "ERROR: zip was not created."
}

if (Test-Path "run_output.log") { Remove-Item "run_output.log" }
Get-Process -Name java -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue

Write-Host ""
Write-Host "Build #$BuildNumStr overall=$Overall  mc1211=$($Results.mc1211)  mc2612=$($Results.mc2612)  nf1211=$($Results.nf1211)  nf2612=$($Results.nf2612)"
Write-Host "Previous logs archived to old_logs\"
Write-Host "Previous source zips archived to old_builds\"
