[CmdletBinding()]
param(
    [Parameter(Mandatory=$true)][string]$CreateApi,
    [ValidateSet('plain','shader','compat','hybrid','verifyOff','verifyOn')][string[]]$Mode=@('verifyOff','verifyOn')
)
$ErrorActionPreference='Stop'
$CreateApi=(Resolve-Path -LiteralPath $CreateApi).Path
$root=Split-Path -Parent $PSScriptRoot
Push-Location -LiteralPath $root
try {
    if (-not (Test-Path -LiteralPath (Join-Path $CreateApi 'create-1.21.1-6.0.11-346.jar'))) { throw 'Missing pinned Create build' }
    if ($Mode -ne 'plain') { & "$PSScriptRoot/packs.ps1" -Check }
    New-Item -ItemType Directory -Force -Path build/checks,build/p1-runs | Out-Null
    $scenes=@()
    foreach ($kind in $Mode) {
        $name=$kind+(Get-Date -Format yyyyMMddHHmmssfff)
        $d="build/p1-runs/$name"
        New-Item -ItemType Directory -Path $d | Out-Null
        @'
onboardAccessibility:false
pauseOnLostFocus:false
enableVsync:false
maxFps:260
tutorialStep:none
renderDistance:8
simulationDistance:6
guiScale:2
soundCategory_master:0.0
'@ | Set-Content -LiteralPath "$d/options.txt" -Encoding Ascii
        if ($kind -ne 'plain') {
            Copy-Item -LiteralPath build/p1-packs/mods,build/p1-packs/config,build/p1-packs/shaderpacks -Destination $d -Recurse
        }
        if ($kind -like 'verify*') {
            'earlyWindowControl = false' | Set-Content -LiteralPath "$d/config/fml.toml" -Encoding Ascii
        }
        # The dev client now contains the Pyrion backend. Keep the legacy off controls explicit.
        if ($kind -in @('verifyOff','shader')) {
            'backend = "flywheel:off"' | Set-Content -LiteralPath "$d/config/flywheel-client.toml" -Encoding Ascii
        }
        if ($kind -in @('compat','hybrid','verifyOn')) {
            Copy-Item -Path build/p1-packs/optional/*.jar -Destination "$d/mods"
        }
        $log="build/checks/$name.log"
        Write-Host "Running $name in $d"
        & .\gradlew.bat --offline --console=plain "-PcreateApi=$CreateApi" "-Pscene=$name" :bridge:runClient *> $log
        if ($LASTEXITCODE -ne 0 -or -not (Test-Path "$d/p1-results/DONE.txt") -or (Test-Path "$d/p1-results/FAILED.txt")) {
            throw "Incomplete run $name. See $log"
        }
        if (Select-String -LiteralPath $log -Pattern 'Skipping Iris/Flywheel shader|Fail to compile shader pipeline|P1 drawing failed|GL_INVALID_|P1 shader unavailable') {
            throw "Rendering error in $log"
        }
        Get-Content -LiteralPath "$d/p1-results/summary.csv"
        $scenes+=$name
    }
    if ($scenes.Count -eq 2 -and $Mode[0] -eq 'verifyOff' -and $Mode[1] -eq 'verifyOn') {
        & node bench/compare.cjs @scenes
    } elseif ($Mode -like 'verify*') {
        Write-Host "Reference captures saved under build/p1-runs"
        return
    } else {
        & node bench/report.cjs @scenes
    }
    if ($LASTEXITCODE -ne 0) { throw 'Report verification failed' }
} finally {
    Pop-Location
}
