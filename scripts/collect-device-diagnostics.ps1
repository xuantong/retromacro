param(
    [string]$Adb = 'adb',
    [string]$Serial,
    [ValidatePattern("^/dev/input/event[0-9]+$")][string]$ControllerNode,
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
if ($CaptureSeconds -gt 0) {
    if (!$ControllerNode) {
        $devices = & $Adb -s $Serial shell 'dumpsys input'
        $nodes = @([regex]::Matches(($devices -join "`n"), '(?im)^\s*\d+: GameSir-X5 Lite[ \t]*\r?\n(?:[^\n]*\n){0,3}?\s*Path: (/dev/input/event[0-9]+)') |
            ForEach-Object { $_.Groups[1].Value } | Sort-Object -Unique)
        if ($nodes.Count -eq 1) { $ControllerNode = $nodes[0] }
    }
    if ($ControllerNode) {
        Write-Host "正在采集 $ControllerNode 的手柄输入，持续 $CaptureSeconds 秒。"
        Save-AdbOutput 'physical-events.txt' @('shell', "timeout $CaptureSeconds getevent -lt $ControllerNode")
    } else {
        Write-Warning '未找到唯一的 X5 Lite。跳过按键采集，其他手柄请指定 -ControllerNode。'
    }
}
Save-AdbOutput 'backend.txt' @('shell', 'pidof shizuku_server || echo Shizuku-offline')
Save-AdbOutput 'runtime.txt' @('shell', 'run-as retromacro.app cat files/probe-events.log')
Save-AdbOutput 'last-execution.json' @('shell', 'run-as retromacro.app cat files/last-execution.json')
Save-AdbOutput 'execution-history.jsonl' @('shell', 'run-as retromacro.app cat files/execution-history.jsonl')
Save-AdbOutput 'service-logcat.txt' @('logcat', '-d', '-s', 'RetroMacroUserService:I', 'AndroidRuntime:E')
Write-Host "诊断已保存：$outputDir"
