[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [ValidateNotNullOrEmpty()]
    [string]$Dispositivo,

    [ValidateNotNullOrEmpty()]
    [string]$Adb = 'adb.exe',

    [switch]$Verificar
)

$ErrorActionPreference = 'Stop'

function Invoke-TclAdb {
    $output = & $Adb -s $Dispositivo @args
    if ($LASTEXITCODE -ne 0) {
        throw "ADB falló en el dispositivo $Dispositivo. Comprueba la conexión de la TCL y vuelve a intentarlo."
    }
    $output
}

if ((Invoke-TclAdb get-state) -ne 'device' -or
    (Invoke-TclAdb shell getprop ro.product.name) -ne 'G10_4K_GB' -or
    (Invoke-TclAdb shell getprop ro.build.display.id) -ne 'G10-user 14 UTT2.250416.001 AU02 release-keys') {
    throw 'El dispositivo no coincide con la TCL de esta prueba. Comprueba el ID y la versión de la TV.'
}

$demos = [ordered]@{
    'com.tcl.exhibit' = 'T-Exhibition'
    'com.tcl.esticker' = 'Modo de Mostrar'
}

foreach ($paquete in $demos.Keys) {
    $etiqueta = $demos[$paquete]
    # Ambos paquetes tenían enabled=0 (estado de fábrica) antes de la prueba.
    $estado = Invoke-TclAdb shell dumpsys package $paquete |
        Select-String '^\s+User 0:.*\binstalled=true\b.*\benabled=(\d+)\b' |
        Select-Object -First 1
    if (!$estado) {
        throw "No se pudo verificar $etiqueta en el usuario principal de la TV."
    }
    if ($Verificar) {
        "Estado de $etiqueta = $($estado.Matches[0].Groups[1].Value)"
        continue
    }
    Invoke-TclAdb shell pm default-state --user 0 $paquete | Out-Null
    $restaurado = Invoke-TclAdb shell dumpsys package $paquete |
        Select-String '^\s+User 0:.*\binstalled=true\b.*\benabled=0\b' |
        Select-Object -First 1
    if (!$restaurado) {
        throw "La TV no confirmó el estado de fábrica de $etiqueta."
    }
    "Restaurado el estado de fábrica de $etiqueta."
}
