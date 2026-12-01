# Emulator smoke test for Openbrowser. Drives the UI only with D-pad key events.
# Usage: powershell -File tools/smoke_test.ps1 -Apk app/build/outputs/apk/debug/app-debug.apk
param(
    [string]$Apk = "app/build/outputs/apk/debug/app-debug.apk"
)

$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
if (-not (Test-Path $adb)) { $adb = "C:\Users\Asus\AppData\Local\Android\Sdk\platform-tools\adb.exe" }
$cap = "captures"
New-Item -ItemType Directory -Force -Path $cap | Out-Null

function Adb([string[]]$args) {
    & $adb @args 2>&1 | Out-String
}

Write-Output "Waiting for device..."
Adb @("wait-for-device") | Out-Null
$booted = $false
for ($i = 0; $i -lt 90; $i++) {
    $state = (Adb @("shell", "getprop", "sys.boot_completed")).Trim()
    if ($state -eq "1") { $booted = $true; break }
    Start-Sleep -Seconds 2
}
if (-not $booted) { Write-Output "Emulator did not boot in time."; exit 1 }
Write-Output "Boot completed."

Write-Output "Installing $Apk ..."
Adb @("install", "-r", $Apk)

$pkg = "tv.openbrowser.debug"
Adb @("shell", "am", "force-stop", $pkg) | Out-Null

Write-Output "Cold start: home screen"
$start = Adb @("shell", "am", "start", "-W", "-n", "$pkg/tv.openbrowser.home.HomeActivity")
Write-Output $start
Start-Sleep -Seconds 3
Adb @("shell", "screencap", "-p", "/sdcard/ob_home.png") | Out-Null
Adb @("pull", "/sdcard/ob_home.png", "$cap/home.png") | Out-Null

Write-Output "D-pad walk on home: down, right, ok (open search keyboard), type via keyboard"
foreach ($k in @("KEYCODE_DPAD_DOWN", "KEYCODE_DPAD_RIGHT", "KEYCODE_DPAD_CENTER")) {
    Adb @("shell", "input", "keyevent", $k) | Out-Null
    Start-Sleep -Milliseconds 700
}
Adb @("shell", "screencap", "-p", "/sdcard/ob_keyboard.png") | Out-Null
Adb @("pull", "/sdcard/ob_keyboard.png", "$cap/keyboard.png") | Out-Null

Write-Output "Type 'example.com' on the keyboard and press Go"
# keyboard focus starts on first key (1). Navigate to letters is tedious; use broadcast-free approach:
# press keys by D-pad path is complex, so instead type via adb keyboard events (hardware keyboard path).
foreach ($c in [char[]]"example.com") {
    $code = switch -Regex ([string]$c) {
        'e' { "KEYCODE_E" } 'x' { "KEYCODE_X" } 'a' { "KEYCODE_A" } 'm' { "KEYCODE_M" }
        'p' { "KEYCODE_P" } 'l' { "KEYCODE_L" } '.' { "KEYCODE_PERIOD" } 'c' { "KEYCODE_C" }
        'o' { "KEYCODE_O" } default { "KEYCODE_$?" }
    }
    if ($code -like "KEYCODE_`?") { continue }
    Adb @("shell", "input", "keyevent", $code) | Out-Null
    Start-Sleep -Milliseconds 120
}
Adb @("shell", "input", "keyevent", "KEYCODE_ENTER") | Out-Null
Start-Sleep -Seconds 6
Adb @("shell", "screencap", "-p", "/sdcard/ob_page.png") | Out-Null
Adb @("pull", "/sdcard/ob_page.png", "$cap/page.png") | Out-Null

Write-Output "Current activity / url"
Adb @("shell", "dumpsys", "activity", "activities") | Select-String -Pattern "$pkg" | Select-Object -First 5

Write-Output "Move in page with D-pad, then back to toolbar, open menu"
foreach ($k in @("KEYCODE_DPAD_DOWN", "KEYCODE_DPAD_DOWN", "KEYCODE_DPAD_RIGHT", "KEYCODE_DPAD_UP")) {
    Adb @("shell", "input", "keyevent", $k) | Out-Null
    Start-Sleep -Milliseconds 500
}
Adb @("shell", "input", "keyevent", "KEYCODE_MENU") | Out-Null
Start-Sleep -Seconds 1
Adb @("shell", "screencap", "-p", "/sdcard/ob_menu.png") | Out-Null
Adb @("pull", "/sdcard/ob_menu.png", "$cap/menu.png") | Out-Null
Adb @("shell", "input", "keyevent", "KEYCODE_BACK") | Out-Null
Start-Sleep -Milliseconds 600

Write-Output "Open tabs panel"
Adb @("shell", "input", "keyevent", "KEYCODE_DPAD_DOWN") | Out-Null
Start-Sleep -Milliseconds 400
# focus toolbar: press up from page
Adb @("shell", "input", "keyevent", "KEYCODE_DPAD_UP") | Out-Null
Start-Sleep -Milliseconds 400
Adb @("shell", "input", "keyevent", "KEYCODE_DPAD_RIGHT") | Out-Null
Start-Sleep -Milliseconds 300
Adb @("shell", "input", "keyevent", "KEYCODE_DPAD_RIGHT") | Out-Null
Start-Sleep -Milliseconds 300
Adb @("shell", "input", "keyevent", "KEYCODE_DPAD_RIGHT") | Out-Null
Start-Sleep -Milliseconds 300
Adb @("shell", "input", "keyevent", "KEYCODE_DPAD_CENTER") | Out-Null
Start-Sleep -Seconds 1
Adb @("shell", "screencap", "-p", "/sdcard/ob_tabs.png") | Out-Null
Adb @("pull", "/sdcard/ob_tabs.png", "$cap/tabs.png") | Out-Null
Adb @("shell", "input", "keyevent", "KEYCODE_BACK") | Out-Null

Write-Output "Memory + startup"
Adb @("shell", "dumpsys", "meminfo", $pkg) | Select-String -Pattern "TOTAL|App Summary" | Select-Object -First 6
Adb @("shell", "am", "start", "-W", "-n", "$pkg/tv.openbrowser.home.HomeActivity") | Out-Null

Write-Output "Logcat errors (E/):"
Adb @("logcat", "-d", "*:E") | Select-String -Pattern "$pkg|AndroidRuntime|FATAL" | Select-Object -First 30

Write-Output "Screenshots saved to $cap/"
