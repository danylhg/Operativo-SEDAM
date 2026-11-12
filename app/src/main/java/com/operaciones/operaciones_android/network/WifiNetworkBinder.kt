package com.operaciones.operaciones_android.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.util.Log
import com.operaciones.operaciones_android.config.ApiConfig
import java.net.Inet4Address
import java.net.InetAddress

/**
 * Amarra todo el proceso a la red Wi-Fi aunque esta no tenga internet (enlace Ku, router de campo).
 *
 * Sin esto, cuando el Wi-Fi no tiene salida a internet Android lo marca como "no validado" y
 * manda el tráfico de las apps por los datos móviles, por donde no se llega al servidor local
 * (10.x / 192.168.x) y la app muestra "no se puede conectar".
 * Al vincular el proceso, OkHttp, Socket.IO y los WebView (mapa, video) salen siempre por el Wi-Fi.
 * Si se pierde el Wi-Fi se quita el vínculo y la app vuelve a usar la red por defecto.
 *
 * Con una VPN activa solo se vincula al Wi-Fi si la API está en la misma red local del Wi-Fi
 * (la compu en la misma red): esa ruta nunca debe ir por el túnel. Si la API está en otra red,
 * se deja la VPN, que es por donde se llega a la red Ku.
 */
object WifiNetworkBinder {
    private const val TAG = "WifiNetworkBinder"

    private var cm: ConnectivityManager? = null
    private var wifiNetwork: Network? = null
    private var wifiLink: LinkProperties? = null
    private val vpnNetworks = mutableSetOf<Network>()
    private var started = false

    /** Red Wi-Fi actual (aunque no tenga internet), para abrir conexiones directas por ella. */
    val currentWifi: Network?
        @Synchronized get() = wifiNetwork

    /** Direcciones IPv4 del teléfono en el Wi-Fi con su prefijo (p. ej. 10.10.45.3/24). */
    val wifiAddresses: List<Pair<Inet4Address, Int>>
        @Synchronized get() = wifiLink?.linkAddresses.orEmpty()
            .mapNotNull { la -> (la.address as? Inet4Address)?.let { it to la.prefixLength } }

    fun start(context: Context) {
        if (started) return
        started = true

        val manager = context.applicationContext.getSystemService(ConnectivityManager::class.java) ?: return
        cm = manager

        // Solo se pide transporte Wi-Fi; se quita INTERNET para aceptar redes sin salida a internet.
        val wifiRequest = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        // requestNetwork (no solo escuchar) para que Android no desconecte el Wi-Fi por "no tener internet".
        manager.requestNetwork(wifiRequest, object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = update {
                wifiNetwork = network
                wifiLink = manager.getLinkProperties(network)
            }
            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) = update {
                if (wifiNetwork == network) wifiLink = linkProperties
            }
            override fun onLost(network: Network) = update {
                if (wifiNetwork == network) {
                    wifiNetwork = null
                    wifiLink = null
                }
            }
        })

        // Se vigilan las VPN para decidir si el tráfico va por el túnel o directo al Wi-Fi.
        val vpnRequest = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        manager.registerNetworkCallback(vpnRequest, object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = update { vpnNetworks.add(network) }
            override fun onLost(network: Network) = update { vpnNetworks.remove(network) }
        })
    }

    /** Vuelve a decidir la red tras cambiar la dirección de la API. */
    fun refresh() = update {}

    /** true si la IP está dentro de la red local del Wi-Fi. */
    fun isOnWifiSubnet(host: String?): Boolean {
        val ip = host?.let { parseIpv4(it) } ?: return false
        return wifiAddresses.any { (own, prefix) -> sameSubnet(own, ip, prefix) }
    }

    @Synchronized
    private fun update(change: () -> Unit) {
        change()
        val manager = cm ?: return
        val apiOnWifi = isOnWifiSubnet(Uri.parse(ApiConfig.BASE_URL).host)
        val target = if (vpnNetworks.isEmpty() || apiOnWifi) wifiNetwork else null
        if (manager.boundNetworkForProcess == target) return

        if (manager.bindProcessToNetwork(target)) {
            when {
                target != null && vpnNetworks.isNotEmpty() -> Log.i(TAG, "VPN activa, pero la API está en el Wi-Fi: proceso vinculado al Wi-Fi $target")
                target != null -> Log.i(TAG, "Proceso vinculado al Wi-Fi $target")
                vpnNetworks.isNotEmpty() -> Log.i(TAG, "VPN activa: se usa la red por defecto (túnel)")
                else -> Log.i(TAG, "Wi-Fi perdido, se usa la red por defecto")
            }
        } else {
            // Android lo rechaza cuando una VPN obliga a todas las apps a usar el túnel.
            Log.w(TAG, "No se pudo vincular el proceso a $target")
        }
        if (target != null && manager.boundNetworkForProcess != target) wifiRejected = target
    }

    // Wi-Fi que Android se negó a usar (la VPN no permite saltar el túnel).
    private var wifiRejected: Network? = null

    /** true si hay Wi-Fi y VPN, y la VPN impide usar el Wi-Fi directamente. */
    val vpnBlocksWifi: Boolean
        @Synchronized get() = wifiNetwork != null && wifiRejected == wifiNetwork && vpnNetworks.isNotEmpty()

    private fun parseIpv4(host: String): Inet4Address? {
        if (!host.matches(Regex("""\d{1,3}(\.\d{1,3}){3}"""))) return null
        return runCatching { InetAddress.getByName(host) as? Inet4Address }.getOrNull()
    }

    internal fun sameSubnet(a: Inet4Address, b: Inet4Address, prefix: Int): Boolean {
        if (prefix <= 0) return true
        val mask = if (prefix >= 32) -1 else (-1 shl (32 - prefix))
        return (toInt(a) and mask) == (toInt(b) and mask)
    }

    internal fun toInt(ip: Inet4Address): Int =
        ip.address.fold(0) { acc, byte -> (acc shl 8) or (byte.toInt() and 0xFF) }
}
