[CmdletBinding()]
param([switch]$Check,[switch]$BuildOnly)
$ErrorActionPreference='Stop'
$packageId='com.xunye.app.debug'

function Invoke-PhoneCommand([string[]]$Arguments) {
    $ErrorActionPreference='Continue'
    $lines = & adb.exe @Arguments 2>&1
    $status = $LASTEXITCODE
    [pscustomobject]@{Code=$status; Text=($lines -join [Environment]::NewLine)}
}

function Install-XunyeDebug([string]$Apk) {
    $list = Invoke-PhoneCommand @('devices')
    $devices = @($list.Text -split '\r?\n' | Where-Object {$_ -match '^\S+\s+(device|offline|unauthorized)\s*$'})
    if ($list.Code -ne 0 -or $devices.Count -ne 1 -or $devices[0] -notmatch '^(\S+)\s+device\s*$') {
        throw "请仅连接一台已授权的手机。也可使用 -BuildOnly 仅打包。 $($list.Text)"
    }
    $target = @('-s', $Matches[1])
    $old = Invoke-PhoneCommand ($target + @('shell','pm','path',$packageId))
    if ($old.Text -match '(?m)^package:') {
        Write-Host '已有调试版，尝试差异传输。ADB 可能自动改用完整传输。'
        $result = Invoke-PhoneCommand ($target + @('install','-r','--fastdeploy',$Apk))
        Write-Host $result.Text
        if ($result.Code -ne 0 -or $result.Text -notmatch '(?m)^Success\s*$') {
            if ($result.Text -notmatch '(?i)fast.?deploy|deployagent|patch failed|unknown option|not supported' -or
                $result.Text -match 'INSTALL_(FAILED|PARSE)|unauthorized|offline|denied|cancelled|rejected') {
                throw '安装未完成，请检查签名、版本和设备提示。未尝试卸载。'
            }
            Write-Host '快速部署不可用，改用普通覆盖安装。'
            $result = $null
        }
    } elseif ($old.Text.Trim()) {
        throw "无法检查调试版。$($old.Text)"
    } else {
        Write-Host '首次安装需要完整 APK。'
        $result = $null
    }
    if (!$result) {
        $result = Invoke-PhoneCommand ($target + @('install','-r',$Apk))
        Write-Host $result.Text
        if ($result.Code -ne 0 -or $result.Text -notmatch '(?m)^Success\s*$') {throw '普通安装失败，未卸载应用。'}
    }
    $launch = Invoke-PhoneCommand ($target + @('shell','am','start','-W','-a','android.intent.action.MAIN','-c','android.intent.category.LAUNCHER','-p',$packageId))
    if ($launch.Code -ne 0 -or $launch.Text -notmatch '(?m)^Status: ok\s*$') {throw "启动未确认。$($launch.Text)"}
    Write-Host '巡页调试版已启动。'
}

if ($MyInvocation.InvocationName -eq '.') {return}
Push-Location (Join-Path $PSScriptRoot '..\upstream\Xunye')
try {
    $task = if ($Check) {':app:compileAlohaDebugKotlin'} else {':app:packageAlohaDebug'}
    $timer=[Diagnostics.Stopwatch]::StartNew()
    & .\gradlew.bat $task --max-workers=4 --build-cache --console=plain
    if ($LASTEXITCODE -ne 0) {throw '构建失败，未安装。'}
    Write-Host ("构建耗时 {0:N1} 秒" -f $timer.Elapsed.TotalSeconds)
    if (!$Check) {
        $dir = Join-Path (Get-Location) 'app\build\outputs\apk\aloha\debug'
        $meta = Get-Content (Join-Path $dir 'output-metadata.json') -Raw -Encoding UTF8 | ConvertFrom-Json
        if ($meta.applicationId -cne $packageId -or $meta.variantName -cne 'alohaDebug' -or
            $meta.elements.Count -ne 1 -or $meta.elements[0].outputFile -cne 'app-aloha-debug.apk') {throw '调试包信息不符，停止安装。'}
        $apk = (Get-Item (Join-Path $dir $meta.elements[0].outputFile)).FullName
        Write-Host $apk
        if (!$BuildOnly) {Install-XunyeDebug $apk}
    }
} finally {Pop-Location}
