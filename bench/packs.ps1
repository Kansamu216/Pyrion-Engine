#Requires -Version 5.1
# MC 1.21.1 / NeoForge 21.1.268 / Create 6.0.11-346 / Flywheel 1.0.7
# Only stages the test overlay in build/p1-packs. Source roots are read-only.
# -Check verifies the existing overlay without writing or using the network.
# -Offline -LocalRoot D:\cache accepts a game directory, overlay or flat cache.
[CmdletBinding()]
param(
    [string[]] $LocalRoot = @(),
    [switch] $Offline,
    [switch] $Check
)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$dest = Join-Path $projectRoot 'build/p1-packs'
$roots = @($LocalRoot) + @((Join-Path $projectRoot 'run'), (Join-Path $HOME 'Downloads'))
# Modrinth project ID, version ID and SHA-512 pin each unmodified release.
$releases = @(
    @{
        Path = 'mods/iris-neoforge-1.8.12+mc1.21.1.jar'
        Project = 'YL57xq9U'
        Version = 't3ruzodq'
        SHA512 = '57b8026a3c3c433cf6123d63dc6ce7e11f6d480a72926370db1fc7f2b06059bc16a753ecd7e7af659c19e90b592103196b0e89585ce4f0744a4ca433f59bcf1a'
    }
    @{
        Path = 'mods/sodium-neoforge-0.6.13+mc1.21.1.jar'
        Project = 'AANobbMI'
        Version = 'Pb3OXVqC'
        SHA512 = 'ce58f34d05d96c0a109a5cea23c741f6bdb2e6be31fc087c5989274cefca5f10ba0c08c62083cf554a51f2c7667bf46e4164383f675c844e77633aef2659996b'
    }
    @{
        Path = 'shaderpacks/ComplementaryReimagined_r5.10.1.zip'
        Project = 'HVnmMxH1'
        Version = 'fokAwHpM'
        SHA512 = '0dd864b05e7682b7321111ffce667b7599bf61f8e99a53790a5fd6911cd16809e4b8f381b5d6b316e930e14eafafe1eb8b6e69a99c51459f931078edb224321e'
    }
    @{
        Path = 'optional/iris-flywheel-compat-NeoForge-2.4.0.jar'
        Project = 'ndHYMY2K'
        Version = '6ZQz5Ow2'
        SHA512 = '192e5f00f2c146d2920867d7cd691ecec7ddd2acfb95880cc59084e8949225db92ecfb9221ba7223fc924ec43f2ca861115f83f9dc3f79e14a2f2a8db5287070'
    }
)

$shader = Split-Path -Leaf ($releases.Path -like 'shaderpacks/*')
# Complementary defaults to regular entities only. Full includes block entities.
$config = [ordered]@{
    'config/iris.properties' = @('enableShaders=true', "shaderPack=$shader", 'maxShadowRenderDistance=32')
    "shaderpacks/$shader.txt" = @('SHADOW_QUALITY=2', 'shadowDistance=192.0', 'ENTITY_SHADOW=2')
}

function Test-PinnedFile($Path, $Release) {
    (Test-Path -LiteralPath $Path -PathType Leaf) -and
        (Get-FileHash -LiteralPath $Path -Algorithm SHA512).Hash -eq $Release.SHA512
}

function Copy-PinnedRelease($Release, $To) {
    $name = Split-Path -Leaf $Release.Path
    foreach ($root in $roots) {
        foreach ($relative in @($Release.Path, "mods/$name", $name) | Select-Object -Unique) {
            $source = Join-Path $root $relative
            if (Test-PinnedFile $source $Release) {
                Copy-Item -LiteralPath $source -Destination $To
                return
            }
        }
    }
    if ($Offline) { throw "No matching local file for $name" }

    $id = $Release.Version
    $request = @{ UserAgent = 'Pyrion-Engine-P1/1.0'; MaximumRedirection = 0; TimeoutSec = 60; UseBasicParsing = $true }
    $metadata = Invoke-RestMethod @request -Uri "https://api.modrinth.com/v2/version/$id"
    $loader = if ($name.EndsWith('.zip')) { 'iris' } else { 'neoforge' }
    $url = "https://cdn.modrinth.com/data/$($Release.Project)/versions/$id/$([uri]::EscapeDataString($name))"
    $matchesPin = @($metadata.files | Where-Object {
        $_.filename -ceq $name -and $_.hashes.sha512 -eq $Release.SHA512 -and $_.url -ceq $url
    })
    if ($metadata.project_id -cne $Release.Project -or $metadata.id -cne $id -or
        $metadata.game_versions -notcontains '1.21.1' -or $metadata.loaders -notcontains $loader -or
        $matchesPin.Count -ne 1) {
        throw "Unexpected Modrinth metadata for $name"
    }
    Invoke-WebRequest @request -Uri $url -OutFile $To
}

function Write-PackText($Relative, [string[]] $Lines) {
    $path = Join-Path $dest $Relative
    $content = ($Lines -join [char]10) + [char]10
    if (Test-Path -LiteralPath $path) {
        $actual = [Text.Encoding]::ASCII.GetString([IO.File]::ReadAllBytes($path))
        if ($actual -cne $content) {
            throw "Content differs in $path"
        }
    } elseif ($Check) {
        throw "Missing $path"
    } else {
        [IO.File]::WriteAllText($path, $content, [Text.Encoding]::ASCII)
    }
}

$paths = @($releases.Path) + @($config.Keys)
foreach ($folder in 'mods', 'shaderpacks', 'optional', 'config') {
    $dir = Join-Path $dest $folder
    if (!$Check) { [IO.Directory]::CreateDirectory($dir) | Out-Null }
    foreach ($entry in Get-ChildItem -LiteralPath $dir -Force) {
        if ($entry.PSIsContainer -or $paths -cnotcontains "$folder/$($entry.Name)") {
            throw "Unexpected entry in overlay: $($entry.FullName)"
        }
    }
}

foreach ($release in $releases) {
    $path = Join-Path $dest $release.Path
    if (!$Check -and !(Test-Path -LiteralPath $path)) {
        $tmp = Join-Path $dest ([IO.Path]::GetRandomFileName())
        try {
            Copy-PinnedRelease $release $tmp
            if (!(Test-PinnedFile $tmp $release)) { throw "SHA-512 mismatch for $path" }
            [IO.File]::Move($tmp, $path)
        } finally {
            if (Test-Path -LiteralPath $tmp) { Remove-Item -LiteralPath $tmp }
        }
    }
    if (!(Test-PinnedFile $path $release)) { throw "Missing or changed release: $path" }
}

foreach ($relative in $config.Keys) { Write-PackText $relative $config[$relative] }
$sums = foreach ($relative in $paths) {
    $digest = Get-FileHash -LiteralPath (Join-Path $dest $relative) -Algorithm SHA256
    "$($digest.Hash.ToLowerInvariant())  $relative"
}
Write-PackText 'SHA256SUMS' $sums
Write-Output "Verified $($releases.Count) releases and $($config.Count) configuration files in $dest"
