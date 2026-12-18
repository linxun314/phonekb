param(
    [Parameter(Mandatory=$true)][string]$Serial,
    [string]$Receiver = "unknown",
    [ValidateSet("untested","pass","fail")][string]$Drag = "untested",
    [ValidateSet("untested","pass","fail")][string]$Game = "untested"
)
$ErrorActionPreference = "Stop"
$sdk = if ($env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT } elseif ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { Join-Path $env:LOCALAPPDATA "Android\Sdk" }
$adb = Join-Path $sdk "platform-tools\adb.exe"
function Read-PhoneKbDevice([string[]]$Command) {
    $output = & $adb -s $Serial shell @Command
    if ($LASTEXITCODE) { throw "ADB shell failed" }
    return $output
}
$package = Read-PhoneKbDevice @("dumpsys","package","com.phonekb")
$version = [regex]::Match(($package -join " "), "versionName=(\S+)").Groups[1].Value
if (!$version) { throw "PhoneKB is not installed" }
$pidText = (Read-PhoneKbDevice @("pidof","com.phonekb") | Select-Object -First 1)
if ($pidText -notmatch '^\d+$') { throw "Open PhoneKB first" }
$logs = Read-PhoneKbDevice @("logcat","-d","--pid=$pidText","-s","PhoneKB-Latency:I","PhoneKB-HID:I")
$sample = $logs | Select-String "n=\d+ age p50=" | Select-Object -Last 1
$perf = Read-PhoneKbDevice @("dumpsys","gfxinfo","com.phonekb")
$report = [ordered]@{
    collectedUtc = [DateTime]::UtcNow.ToString("o")
    version = $version
    model = (Read-PhoneKbDevice @("getprop","ro.product.model"))
    android = (Read-PhoneKbDevice @("getprop","ro.build.version.release"))
    receiver = $Receiver
    lastPointerSample = if ($sample) { $sample.Line } else { $null }
    frames = @($perf | Select-String "^\s*(Total frames rendered|Janky frames:|95th percentile:)" | ForEach-Object { $_.Line.Trim() })
    drag = $Drag
    game = $Game
}
$dir = Join-Path (Split-Path $PSScriptRoot -Parent) "build\compatibility"
New-Item -ItemType Directory -Path $dir -Force | Out-Null
$path = Join-Path $dir ("run-" + [DateTime]::UtcNow.ToString("yyyyMMdd-HHmmss-fff") + ".json")
$report | ConvertTo-Json | Set-Content -Encoding utf8 -LiteralPath $path
Get-Content -LiteralPath $path
