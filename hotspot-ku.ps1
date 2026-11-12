# Comparte la conexión Ku de la compu (puerto Ethernet) como hotspot Wi-Fi para el teléfono.
# El teléfono se conecta a este Wi-Fi con la VPN APAGADA:
#   - llega directo a la API de la compu (192.168.137.1:3001; la app la encuentra sola),
#   - y al servidor SEDAM (10.255.255.66) a través de la Ku de la compu.
#
# Uso (PowerShell como administrador):
#   .\hotspot-ku.ps1                    -> enciende el hotspot compartiendo "Ethernet"
#   .\hotspot-ku.ps1 -Detener           -> lo apaga
#   .\hotspot-ku.ps1 -Ssid X -Clave Y   -> cambia nombre y contraseña (mínimo 8 caracteres)
#   .\hotspot-ku.ps1 -Adaptador "Wi-Fi" -> comparte otra conexión

param(
    [string]$Adaptador = 'Ethernet',
    [string]$Ssid,
    [string]$Clave,
    [switch]$Detener
)

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Runtime.WindowsRuntime
[Windows.Networking.Connectivity.NetworkInformation, Windows.Networking.Connectivity, ContentType = WindowsRuntime] | Out-Null
[Windows.Networking.NetworkOperators.NetworkOperatorTetheringManager, Windows.Networking.NetworkOperators, ContentType = WindowsRuntime] | Out-Null

$asTaskOp = [System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
    $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1'
} | Select-Object -First 1
$asTaskAction = [System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
    $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncAction'
} | Select-Object -First 1

function Esperar($op, [Type]$tipo) {
    $task = $asTaskOp.MakeGenericMethod($tipo).Invoke($null, @($op))
    $task.Wait(-1) | Out-Null
    $task.Result
}
function EsperarAccion($accion) {
    $task = $asTaskAction.Invoke($null, @($accion))
    $task.Wait(-1) | Out-Null
}

$nic = Get-NetAdapter -Name $Adaptador -ErrorAction SilentlyContinue
if (-not $nic) { throw "No existe el adaptador '$Adaptador'. Usa -Adaptador con uno de: $((Get-NetAdapter).Name -join ', ')" }
if ($nic.Status -ne 'Up') { throw "El adaptador '$Adaptador' no está conectado (estado: $($nic.Status)). Conecta el cable de Ku primero." }

$guid = [Guid]$nic.InterfaceGuid
$perfil = [Windows.Networking.Connectivity.NetworkInformation]::GetConnectionProfiles() |
    Where-Object { $_.NetworkAdapter -and $_.NetworkAdapter.NetworkAdapterId -eq $guid } |
    Select-Object -First 1
if (-not $perfil) { throw "Windows aún no tiene un perfil de red para '$Adaptador'. Espera unos segundos y vuelve a intentarlo." }

$tm = [Windows.Networking.NetworkOperators.NetworkOperatorTetheringManager]::CreateFromConnectionProfile($perfil)
$tipoResultado = [Windows.Networking.NetworkOperators.NetworkOperatorTetheringOperationResult]

if ($Detener) {
    $r = Esperar ($tm.StopTetheringAsync()) $tipoResultado
    "Hotspot apagado: $($r.Status) $($r.AdditionalErrorMessage)"
    return
}

if ($Ssid -or $Clave) {
    $cfg = $tm.GetCurrentAccessPointConfiguration()
    if ($Ssid) { $cfg.Ssid = $Ssid }
    if ($Clave) {
        if ($Clave.Length -lt 8) { throw 'La contraseña debe tener al menos 8 caracteres.' }
        $cfg.Passphrase = $Clave
    }
    EsperarAccion ($tm.ConfigureAccessPointAsync($cfg))
}

# Que Windows no apague el hotspot solo cuando no hay equipos conectados.
$icsKey = 'HKLM:\SYSTEM\CurrentControlSet\Services\icssvc\Settings'
try {
    if (-not (Test-Path $icsKey)) { New-Item -Path $icsKey -Force | Out-Null }
    Set-ItemProperty -Path $icsKey -Name PeerlessTimeoutEnabled -Value 0 -Type DWord
} catch {
    Write-Warning 'Sin permisos de administrador: Windows puede apagar el hotspot si nadie se conecta en 5 minutos.'
}

if ($tm.TetheringOperationalState -ne 'On') {
    $r = Esperar ($tm.StartTetheringAsync()) $tipoResultado
    if ($r.Status -ne 'Success') { throw "No se pudo encender el hotspot: $($r.Status) $($r.AdditionalErrorMessage)" }
}

$cfg = $tm.GetCurrentAccessPointConfiguration()
Start-Sleep -Seconds 2
$ipHotspot = (Get-NetIPAddress -AddressFamily IPv4 | Where-Object IPAddress -like '192.168.137.*' | Select-Object -First 1).IPAddress
""
"Hotspot encendido compartiendo '$Adaptador'"
"  Red Wi-Fi : $($cfg.Ssid)"
"  Contraseña: $($cfg.Passphrase)"
"  API       : http://$($ipHotspot):3001"
""
"En el teléfono: apaga la VPN, conéctate a '$($cfg.Ssid)' e inicia sesión (la app encuentra la compu sola)."
