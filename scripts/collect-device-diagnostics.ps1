param(
    [string]$Adb = 'adb',
    [string]$Serial,
    [ValidateRange(0, 300)][int]$CaptureSeconds = 0
)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
if ($Adb -eq 'adb' -and !(Get-Command adb -ErrorAction SilentlyContinue)) {
    $bundledAdb = Join-Path $projectRoot '.tools/platform-tools/adb.exe'
    if (Test-Path -LiteralPath $bundledAdb) { $Adb = $bundledAdb }
}
if (!$Serial) {
    $connected = @(& $Adb devices | Select-String '^\S+\s+device$' |
        ForEach-Object { ($_.Line -split '\s+')[0] })
    if ($connected.Count -ne 1) { throw '请用 -Serial 指定唯一已连接设备；无线端口可通过 adb mdns services 查看。' }
    $Serial = $connected[0]
}
$outputDir = Join-Path $projectRoot ('device-assets/diagnostics-' + (Get-Date -Format 'yyyyMMdd-HHmmss-fff'))
New-Item -ItemType Directory -Path $outputDir -Force | Out-Null

function Save-AdbOutput([string]$Name, [string[]]$Arguments) {
    $output = & $Adb -s $Serial @Arguments 2>&1
    $code = $LASTEXITCODE
    $output | Set-Content -LiteralPath (Join-Path $outputDir $Name) -Encoding utf8
    if ($code -ne 0 -and !($Name -eq 'physical-events.txt' -and $code -eq 124)) {
        Write-Warning "$Name 采集失败（$code），其余采集继续。"
    }
}

Save-AdbOutput 'system.txt' @('shell', 'getprop ro.product.model; getprop ro.build.version.release; id')
Save-AdbOutput 'input.txt' @('shell', 'dumpsys input')
Save-AdbOutput 'input-capabilities.txt' @('shell', 'getevent -pl')
Save-AdbOutput 'app-version.txt' @('shell', 'dumpsys package retromacro.app')
Save-AdbOutput 'runtime.txt' @('shell', 'run-as retromacro.app cat files/probe-events.log')
Save-AdbOutput 'last-execution.json' @('shell', 'run-as retromacro.app cat files/last-execution.json')
Save-AdbOutput 'execution-history.jsonl' @('shell', 'run-as retromacro.app cat files/execution-history.jsonl')
Save-AdbOutput 'service-logcat.txt' @('logcat', '-d', '-s', 'RetroMacroUserService:I', 'AndroidRuntime:E')
if ($CaptureSeconds -gt 0) {
    Write-Host "已开始采集 $CaptureSeconds 秒输入事件，请操作手柄（此步骤不要求手柄一直连接）。"
    Save-AdbOutput 'physical-events.txt' @('shell', "timeout $CaptureSeconds getevent -lt")
}
Write-Host "诊断已保存：$outputDir"
