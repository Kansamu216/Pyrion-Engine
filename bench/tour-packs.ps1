# Optional local RenderLab dependencies. Never package these files.
$ErrorActionPreference='Stop'
$dest=Join-Path $PSScriptRoot '../build/p1-packs/extra'
New-Item -ItemType Directory -Path $dest -Force | Out-Null
$pins=@{
    '7va59jcf'='006d309d1283ba95da1f8b6f85f882c8558e33c44f32b625b4e68a0002179b76d99181716d20081239e221f78e66787c395828abc81b0f28080e89895db8b277'
    'lmC9ppNR'='a44b5d1fc74d62aae61b91c76ee84d2213547586b79119ab84926b78e30cafd01ed7ded3451f478fd1634f2e7026e839b828a4eb197ccf4408f599d23dc2dce4'
    'BnGklH5y'='2dec87084dccf91a72a06235ecbfb3627f066699b5f70583f06077cba61433aedbfa6af28eb68bf1cdc726149cc3d9a587517cfab59e6a24e9d6a40b6874d655'
}
foreach($id in $pins.Keys) {
    $v=Invoke-RestMethod "https://api.modrinth.com/v2/version/$id" -TimeoutSec 25 -UserAgent 'PyrionRenderLab/1.0 (MC1.21.1 compatibility)'
    $f=$v.files | Where-Object primary | Select-Object -First 1
    if($f.url -notlike 'https://cdn.modrinth.com/*' -or $f.filename -notmatch '^[\w. +()-]+\.zip$' -or $pins[$id] -ne $f.hashes.sha512) { throw "Unexpected release $id" }
    $out=Join-Path $dest $f.filename
    if(!(Test-Path -LiteralPath $out)){
        $temp=Join-Path $dest ([Guid]::NewGuid().ToString()+'.part')
        try {
            Invoke-WebRequest $f.url -OutFile $temp -TimeoutSec 60
            if((Get-FileHash -LiteralPath $temp -Algorithm SHA512).Hash -ne $pins[$id]){throw "Hash mismatch $id"}
            Move-Item -LiteralPath $temp -Destination $out
        } finally {
            if(Test-Path -LiteralPath $temp) {Remove-Item -LiteralPath $temp}
        }
    }
    if((Get-FileHash -LiteralPath $out -Algorithm SHA512).Hash -ne $pins[$id]){ throw "Existing file mismatch $out" }
    Write-Output "OK $id $($f.filename)"
}
