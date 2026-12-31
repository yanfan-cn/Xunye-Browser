. "$PSScriptRoot\xunye-debug.ps1"
function Invoke-PhoneCommand([string[]]$Arguments) {
    $line = $Arguments -join ' '
    $calls.Add($line)
    $text = switch -Regex ($line) {
        '^devices$' {$devices; break}
        '^-s TEST shell pm path com\.xunye\.app\.debug$' {$installed; break}
        '^-s TEST install -r --fastdeploy test.apk$' {$fast; break}
        '^-s TEST install -r test.apk$' {$normal; break}
        '^-s TEST shell am start .* -p com\.xunye\.app\.debug$' {'Status: ok'; break}
        default {throw "Unexpected call $line"}
    }
    [pscustomobject]@{Text=[string]$text;Code=[int]($text -match 'Failure|unsupported')}
}
function Test-Deploy($devices,$installed,$fast,$normal,$count,$success) {
    $calls = New-Object 'System.Collections.Generic.List[string]'
    $ok=$false
    try {Install-XunyeDebug 'test.apk'; $ok=$true} catch {Write-Host $_}
    if ($ok -ne $success -or $calls.Count -ne $count -or
        (!$success -and ($calls -match 'am start')) -or ($calls -match 'uninstall|clear')) {
        throw "Unexpected result $ok $calls"
    }
}
$one='TEST device'
$old='package:base.apk'
Test-Deploy '' '' '' '' 1 $false
Test-Deploy "TEST device`nOTHER device" '' '' '' 1 $false
Test-Deploy 'TEST unauthorized' '' '' '' 1 $false
Test-Deploy $one '' '' 'Success' 4 $true
Test-Deploy $one $old 'Success' '' 4 $true
Test-Deploy $one $old 'unsupported fastdeploy' 'Success' 5 $true
Test-Deploy $one $old 'Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE]' '' 3 $false
Test-Deploy $one $old 'Failure [INSTALL_FAILED_VERSION_DOWNGRADE]' '' 3 $false
Test-Deploy $one $old 'unsupported fastdeploy' 'Failure' 4 $false
Write-Host '9 deployment tests passed'