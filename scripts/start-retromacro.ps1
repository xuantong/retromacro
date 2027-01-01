param([string]$Serial, [string]$Adb = 'adb')
$ErrorActionPreference = 'Stop'
if ($Adb -eq 'adb' -and !(Get-Command adb -ErrorAction SilentlyContinue)) {
    $Adb = Join-Path (Split-Path -Parent $PSScriptRoot) '.tools/platform-tools/adb.exe'
}
if (!$Serial) {
    $devices = @(& $Adb devices | Select-String '^\S+\s+device$' |
        ForEach-Object { ($_.Line -split '\s+')[0] })
    if ($devices.Count -ne 1) { throw 'Connect one authorized device or specify -Serial.' }
    $Serial = $devices[0]
}

function Invoke-RetroShell([string]$Command) {
    $result = & $Adb -s $Serial shell $Command
    if ($LASTEXITCODE -ne 0) { throw "ADB failed: $Command" }
    $result
}

foreach ($pkg in 'retromacro.app','moe.shizuku.privileged.api','com.retroarch.aarch64') {
    if (!(Invoke-RetroShell "pm path $pkg")) { throw "Missing package: $pkg" }
}
if (!(Invoke-RetroShell 'pidof shizuku_server || true')) {
    Invoke-RetroShell 'p=$(pm path moe.shizuku.privileged.api | head -1); dir=$(dirname "${p#package:}"); "$dir"/lib/*/libshizuku.so'
    Start-Sleep -Seconds 2
    if (!(Invoke-RetroShell 'pidof shizuku_server || true')) { throw 'Start Shizuku on the phone.' }
}
# Open the manager before UserService binding on ColorOS. Never change permissions.
Invoke-RetroShell 'am start -W -n moe.shizuku.privileged.api/moe.shizuku.manager.MainActivity'
Start-Sleep -Seconds 1
Invoke-RetroShell 'am start -W -n retromacro.app/.MainActivity'
Start-Sleep -Seconds 2
$status = Invoke-RetroShell 'dumpsys accessibility'
if ($status -match 'Crashed services:.*retromacro.app') {
    Write-Warning 'Toggle RetroMacro off and back on in Accessibility settings.'
}
Write-Host 'Check the on-device status. Press RB on the home screen to test your controller.'
