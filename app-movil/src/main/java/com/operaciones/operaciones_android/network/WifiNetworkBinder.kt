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
 * Amarra todo el proceso a la red local (cable Ethernet o Wi-Fi) aunque no tenga internet
 * (enlace Ku, router de campo).
 *
 * Sin esto, cuando la red local no tiene salida a internet Android la marca como "no validada" y
 * manda el tráfico de las apps por los datos móviles, por donde no se llega al servidor local
 * y la app muestra "no se puede conectar".
 * Al vincular el proceso, OkHttp, Socket.IO y los WebView (mapa, video) salen siempre por la red local.
 *
 * Con cable (adaptador USB-Ethernet al Ku) y Wi-Fi a la vez: se usa la red donde está la API;
 * si la API no está en ninguna de las dos, se prefiere el cable.
 * Si se pierden ambas se quita el vínculo y la app vuelve a usar la red por defecto.
 *
 * Con una VPN activa solo se vincula a la red local si la API está en esa misma red
 * (la compu en la misma red): esa ruta nunca debe ir por el túnel. Si la API está en otra red,
 * se deja la VPN, que es por donde se llega a la red Ku.
 */
object WifiNetworkBinder {
    private const val TAG = "WifiNetworkBinder"

    private class LocalNet(val network: Network, var link: LinkProperties?)

    private var cm: ConnectivityManager? = null
    private var wifi: LocalNet? = null
    private var ethernet: LocalNet? = null
    private val vpnNetworks = mutableSetOf<Network>()
    private var started = false

    /** Red local preferida (cable primero, luego Wi-Fi), aunque no tenga internet. */
    val currentLocal: Network?
        @Synchronized get() = (ethernet ?: wifi)?.network

    /** Direcciones IPv4 del teléfono en el cable y en el Wi-Fi con su prefijo (p. ej. 3.30.11.118/24). */
    val localAddresses: List<Pair<Inet4Address, Int>>
        @Synchronized get() = listOfNotNull(ethernet, wifi).flatMap { addresses(it) }

    fun start(context: Context) {
        if (started) return
        started = true

        val manager = context.applicationContext.getSystemService(ConnectivityManager::class.java) ?: return
        cm = manager

        // requestNetwork (no solo escuchar) para que Android no suelte la red por "no tener internet".
        // Se quita INTERNET para aceptar redes sin salida a internet.
        requestLocal(manager, NetworkCapabilities.TRANSPORT_WIFI, { wifi }, { wifi = it })
        requestLocal(manager, NetworkCapabilities.TRANSPORT_ETHERNET, { ethernet }, { ethernet = it })

        // Se vigilan las VPN para decidir si el tráfico va por el túnel o directo a la red local.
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

    private fun requestLocal(
        manager: ConnectivityManager,
        transport: Int,
        get: () -> LocalNet?,
        set: (LocalNet?) -> Unit
    ) {
        val request = NetworkRequest.Builder()
            .addTransportType(transport)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        runCatching {
            manager.requestNetwork(request, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = update {
                    set(LocalNet(network, manager.getLinkProperties(network)))
                }
                override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) = update {
                    get()?.takeIf { it.network == network }?.link = linkProperties
                }
                override fun onLost(network: Network) = update {
                    if (get()?.network == network) set(null)
                }
            })
        }.onFailure { Log.w(TAG, "No se pudo pedir la red local (transporte $transport)", it) }
    }

    /** Vuelve a decidir la red tras cambiar la dirección de la API. */
    fun refresh() = update {}

    /** Red local (cable o Wi-Fi) cuya subred contiene la IP; null si no está en ninguna. */
    @Synchronized
    fun networkFor(host: String?): Network? {
        val ip = host?.let { parseIpv4(it) } ?: return null
        return listOfNotNull(ethernet, wifi).firstOrNull { net ->
            addresses(net).any { (own, prefix) -> sameSubnet(own, ip, prefix) }
        }?.network
    }

    /** true si la IP está dentro de la red local (cable o Wi-Fi). */
    fun isOnLocalSubnet(host: String?): Boolean = networkFor(host) != null

    @Synchronized
    private fun update(change: () -> Unit) {
        change()
        val manager = cm ?: return
        val apiNetwork = networkFor(Uri.parse(ApiConfig.BASE_URL).host)
        val target = when {
            apiNetwork != null -> apiNetwork
            vpnNetworks.isEmpty() -> currentLocal
            else -> null
        }
        if (manager.boundNetworkForProcess == target) return

        if (manager.bindProcessToNetwork(target)) {
            val kind = if (target != null && target == ethernet?.network) "cable" else "Wi-Fi"
            when {
                target != null && vpnNetworks.isNotEmpty() -> Log.i(TAG, "VPN activa, pero la API está en la red local: proceso vinculado al $kind $target")
                target != null -> Log.i(TAG, "Proceso vinculado al $kind $target")
                vpnNetworks.isNotEmpty() -> Log.i(TAG, "VPN activa: se usa la red por defecto (túnel)")
                else -> Log.i(TAG, "Sin red local, se usa la red por defecto")
            }
        } else {
            // Android lo rechaza cuando una VPN obliga a todas las apps a usar el túnel.
            Log.w(TAG, "No se pudo vincular el proceso a $target")
        }
        if (target != null && manager.boundNetworkForProcess != target) localRejected = target
    }

    // Red local que Android se negó a usar (la VPN no permite saltar el túnel).
    private var localRejected: Network? = null

    /** true si hay red local y VPN, y la VPN impide usar la red local directamente. */
    val vpnBlocksWifi: Boolean
        @Synchronized get() = localRejected != null &&
            (localRejected == wifi?.network || localRejected == ethernet?.network) &&
            vpnNetworks.isNotEmpty()

    private fun addresses(net: LocalNet): List<Pair<Inet4Address, Int>> =
        net.link?.linkAddresses.orEmpty()
            .mapNotNull { la -> (la.address as? Inet4Address)?.let { it to la.prefixLength } }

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
