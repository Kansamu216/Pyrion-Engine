#Requires -Version 5.1
[CmdletBinding()]
param([switch]$WithCompat)
$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
Push-Location -LiteralPath $root
try {
    & "$PSScriptRoot/packs.ps1" -Check
    $link='bridge/build/libs/pyrion-kinetics-0.3.0-alpha.4.jar'
    if (-not (Test-Path -LiteralPath $link)) { throw 'Build :bridge:jar first' }
    $dest='build/p1-client'
    if (Test-Path -LiteralPath $dest) { $dest+='-'+(Get-Date -Format yyyyMMddHHmmssfff) }
    New-Item -ItemType Directory -Path $dest | Out-Null
    Copy-Item -LiteralPath build/p1-packs/mods,build/p1-packs/config,build/p1-packs/shaderpacks -Destination $dest -Recurse
    if ($WithCompat) { Copy-Item -Path build/p1-packs/optional/*.jar -Destination "$dest/mods" }
    Copy-Item -LiteralPath $link -Destination "$dest/mods"
    Copy-Item -LiteralPath 'bridge/README.md' -Destination "$dest/README.md"
    Get-ChildItem $dest -Recurse -File | ForEach-Object {
        $rel=$_.FullName.Substring((Resolve-Path $dest).Path.Length+1)
        '{0}  {1}' -f (Get-FileHash -LiteralPath $_.FullName -Algorithm SHA256).Hash,$rel
    } | Set-Content -LiteralPath "$dest/SHA256SUMS" -Encoding Ascii
    Write-Host "Local overlay for an existing MC 1.21.1 NeoForge Create client: $dest"
} finally {
    Pop-Location
}
