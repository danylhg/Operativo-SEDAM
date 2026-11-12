# Diagnóstico de conexión teléfono -> VPN -> Ku -> compu (API en el puerto 3001).
# Correr en PowerShell COMO ADMINISTRADOR con la compu conectada a Ku,
# el teléfono con la VPN encendida y conectado por USB (depuración activada).
# Resultado: diagnostico-ku.txt en esta misma carpeta.

$ErrorActionPreference = 'Continue'
$out = Join-Path $PSScriptRoot 'diagnostico-ku.txt'
$adb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
$app = 'com.operaciones.operaciones_android'

function Sec($t) { "`n===== $t =====" | Tee-Object -FilePath $out -Append }
function Run($t, [scriptblock]$b) { Sec $t; try { & $b 2>&1 | Out-String -Width 250 | Tee-Object -FilePath $out -Append } catch { "ERROR: $_" | Tee-Object -FilePath $out -Append } }

"Diagnóstico Ku - $(Get-Date)" | Set-Content -Path $out -Encoding utf8

Run 'IP de la compu' { Get-NetIPConfiguration | Where-Object IPv4Address | ForEach-Object { '{0}  IP={1}  GW={2}' -f $_.InterfaceAlias, ($_.IPv4Address.IPAddress -join ','), ($_.IPv4DefaultGateway.NextHop -join ',') } }
Run 'Perfiles de red' { Get-NetConnectionProfile | Format-Table InterfaceAlias, Name, NetworkCategory, IPv4Connectivity -AutoSize }
Run 'Rutas' { Get-NetRoute -AddressFamily IPv4 | Where-Object { $_.DestinationPrefix -notmatch '^(224|255|127)' } | Format-Table DestinationPrefix, NextHop, InterfaceAlias, RouteMetric -AutoSize }
Run 'Docker' { docker ps --format '{{.Names}}  {{.Ports}}  {{.Status}}' }
Run 'Puerto 3001 escuchando' { Get-NetTCPConnection -LocalPort 3001 -State Listen | Format-Table LocalAddress, OwningProcess -AutoSize }

$ips = Get-NetIPAddress -AddressFamily IPv4 | Where-Object { $_.IPAddress -notmatch '^(127|169\.254|172\.(1[6-9]|2\d|3[01]))\.' } | Select-Object -ExpandProperty IPAddress
foreach ($ip in $ips) { Run "API desde la compu en $ip" { (Invoke-WebRequest -UseBasicParsing -TimeoutSec 4 "http://${ip}:3001/health").Content } }

if (Test-Path $adb) {
  Run 'Teléfono conectado' { & $adb devices }
  Run 'IP y rutas del teléfono' { & $adb shell 'ip -4 addr | grep inet; ip route show table all | grep -E "tun0|wlan0" | grep -v fe80' }
  Run 'Dirección guardada en la app' { & $adb shell "run-as $app cat shared_prefs/sedam_api_config.xml" }
  Run 'Teléfono -> SEDAM 10.255.255.66:3000 (prueba de que la VPN llega a Ku)' { & $adb shell 'nc -z -w 4 10.255.255.66 3000 && echo CONECTA || echo NO CONECTA' }

  # Captura de paquetes en la compu mientras el teléfono intenta llegar a cada IP de la compu.
  pktmon stop 2>$null | Out-Null
  pktmon filter remove | Out-Null
  pktmon filter add API -t TCP -p 3001 | Out-Null
  pktmon start --capture --pkt-size 128 -f (Join-Path $env:TEMP 'ku.etl') | Out-Null
  foreach ($ip in $ips) {
    Run "Teléfono (usuario de la app) -> $ip`:3001" { & $adb shell "run-as $app nc -z -w 5 $ip 3001 && echo CONECTA || echo NO CONECTA" }
  }
  pktmon stop | Out-Null
  Run 'Paquetes al puerto 3001 que llegaron a la compu' { pktmon format (Join-Path $env:TEMP 'ku.etl') -o (Join-Path $env:TEMP 'ku.txt') | Out-Null; Get-Content (Join-Path $env:TEMP 'ku.txt') | Select-String '3001' | Select-Object -First 40 }
  pktmon filter remove | Out-Null
  Run 'Log de la app' { & $adb logcat -d -t 300 | Select-String 'WifiNetworkBinder|ServerDiscovery|LoginActivity' }
} else {
  Sec 'No se encontró adb; se omiten las pruebas del teléfono.'
}

$telIp = $null
if (Test-Path $adb) { $telIp = ((& $adb shell 'ip -4 addr show tun0' 2>$null) | Select-String 'inet (\d+\.\d+\.\d+\.\d+)').Matches.Groups[1].Value }
if (-not $telIp) { $telIp = '4.7.29.29' }
Run "Ruta de regreso de la compu al teléfono ($telIp)" { Find-NetRoute -RemoteIPAddress $telIp | Select-Object -Last 1 | Format-List DestinationPrefix, NextHop, InterfaceAlias; tracert -d -h 6 -w 1000 $telIp }
Sec "Listo. Archivo: $out"
