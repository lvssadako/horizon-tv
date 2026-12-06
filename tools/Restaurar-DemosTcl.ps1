[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [ValidateNotNullOrEmpty()]
    [Alias("Dispositivo")]
    [string]$DeviceId,

    [ValidateNotNullOrEmpty()]
    [string]$Adb = 'adb.exe',

    [Alias("Verificar")]
    [switch]$Verify
)

$ErrorActionPreference = 'Stop'

function Invoke-TclAdb {
    $output = & $Adb -s $DeviceId @args
    if ($LASTEXITCODE -ne 0) {
        throw "ADB failed on device $DeviceId. Check the TCL connection and retry."
    }
    $output
}

if ((Invoke-TclAdb get-state) -ne 'device' -or
    (Invoke-TclAdb shell getprop ro.product.name) -ne 'G10_4K_GB' -or
    (Invoke-TclAdb shell getprop ro.build.display.id) -ne 'G10-user 14 UTT2.250416.001 AU02 release-keys') {
    throw 'The device does not match the tested TCL model and build. Check the device ID and TV version.'
}

$demos = [ordered]@{
    'com.tcl.exhibit' = 'T-Exhibition'
    'com.tcl.esticker' = 'Modo de Mostrar'
}

foreach ($package in $demos.Keys) {
    $label = $demos[$package]
    # Both packages had enabled=0 (factory default) before testing.
    $state = Invoke-TclAdb shell dumpsys package $package |
        Select-String '^\s+User 0:.*\binstalled=true\b.*\benabled=(\d+)\b' |
        Select-Object -First 1
    if (!$state) {
        throw "Could not verify $label for the main TV user."
    }
    if ($Verify) {
        "State of $label = $($state.Matches[0].Groups[1].Value)"
        continue
    }
    Invoke-TclAdb shell pm default-state --user 0 $package | Out-Null
    $restored = Invoke-TclAdb shell dumpsys package $package |
        Select-String '^\s+User 0:.*\binstalled=true\b.*\benabled=0\b' |
        Select-Object -First 1
    if (!$restored) {
        throw "The TV did not confirm the factory default state for $label."
    }
    "Restored the factory default state for $label."
}
