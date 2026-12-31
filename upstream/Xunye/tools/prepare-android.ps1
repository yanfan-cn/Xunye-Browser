# Run in a clean checkout before invoking the Android build.
[CmdletBinding()]
param([string] $FromDirectory)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$libs = Join-Path $projectRoot 'app/libs'
$wrapper = Join-Path $projectRoot 'gradle/wrapper/gradle-wrapper.jar'
function Assert-XunyeFileHash([string] $FilePath, [string] $Expected) {
    if ((Get-FileHash -LiteralPath $FilePath -Algorithm SHA256).Hash -ne $Expected) {
        throw "SHA-256 mismatch for $FilePath"
    }
}

Assert-XunyeFileHash $wrapper '238e777fcddd7e34f9708186085def2abd6e08e658505b38718d79d74c21abd5'
$dependencies = @(
    @{
        Name = 'aloha-bromium-localbuild.aar'
        Url = 'https://github.com/AlohaBrowser/aloha-core/releases/download/aloha-core-150.0.7871.46/aloha-bromium-localbuild.aar'
        Sha256 = '08926ba3d2ca6798d59a0ad4338800bd3fee74899b6f003708a9288ee3127c9a'
    }
    @{
        Name = 'foxlet-v0.5.0.aar'
        Url = 'https://github.com/yinvoke/foxlet-translate/releases/download/v0.5.0/foxlet-v0.5.0.aar'
        Sha256 = '5dbb384907d69c2aba129fd15dba30dda94ede0fa556dc6a167d041ee479ec0e'
    }
)
New-Item -Path $libs -ItemType Directory -Force | Out-Null
foreach ($item in $dependencies) {
    $target = Join-Path $libs $item.Name
    if (-not (Test-Path -LiteralPath $target)) {
        $temporary = Join-Path $libs ([System.IO.Path]::GetRandomFileName())
        try {
            if ($FromDirectory) {
                Copy-Item -LiteralPath (Join-Path $FromDirectory $item.Name) -Destination $temporary
            } else {
                Invoke-WebRequest -Uri $item.Url -OutFile $temporary -UseBasicParsing
            }
            Assert-XunyeFileHash $temporary $item.Sha256
            [System.IO.File]::Move($temporary, $target)
        } finally {
            if (Test-Path -LiteralPath $temporary) {
                Remove-Item -LiteralPath $temporary
            }
        }
    }
    Assert-XunyeFileHash $target $item.Sha256
    Write-Output "Verified $target"
}
