package com.ic705.transport

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import java.io.IOException
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress

/**
 * Android 网络选择器：移植并强化 ARCH-ICOM 的“局域网直连 + 外网/VPN 自动选路”。
 *
 * - 私有地址优先匹配的物理 Wi-Fi，其次 VPN；
 * - 域名可在活动网络 / VPN / Wi-Fi / 蜂窝网络上下文中分别解析；
 * - 公网地址默认走系统默认网络，开启 allowExternal 后允许 4G/5G 直连；
 * - 关闭 allowExternal 时不走蜂窝，但仍允许 Wi-Fi 与 VPN（WireGuard/Tailscale）。
 */
class AndroidWifiSocketBinder(
    context: Context,
    private val allowExternal: Boolean = true
) : SocketBinder {

    private val appContext = context.applicationContext

    override fun bind(socket: DatagramSocket) = bind(socket, null)

    override fun resolve(host: String): InetAddress {
        val cleaned = host.trim().removePrefix("[").removeSuffix("]")
        if (isIpLiteral(cleaned)) return InetAddress.getByName(cleaned)

        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        for (network in orderedNetworks(cm)) {
            val address = resolveOn(network, cleaned)
            if (address != null) {
                Log.i(TAG, "DNS $cleaned -> ${address.hostAddress} (${networkLabel(cm, network)})")
                return address
            }
        }
        return InetAddress.getByName(cleaned)
    }

    @Suppress("DEPRECATION")
    override fun bind(socket: DatagramSocket, targetAddress: InetAddress?) {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNetwork = cm.activeNetwork
        val networksById = LinkedHashMap<String, Network>()

        fun snapshot(network: Network): CandidateNetwork {
            val id = network.toString()
            networksById[id] = network
            val caps = cm.getNetworkCapabilities(network)
            val props = runCatching { cm.getLinkProperties(network) }.getOrNull()
            val isVpn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
            val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true && !isVpn
            val isCellular = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true && !isVpn
            val hasInternet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true || isVpn
            val subnets = if (isWifi) {
                props?.linkAddresses.orEmpty().mapNotNull { link ->
                    link.address?.let { SubnetPrefix(it, link.prefixLength) }
                }
            } else {
                emptyList()
            }
            val matches = targetAddress != null && runCatching {
                props?.routes.orEmpty().any { it.matches(targetAddress) }
            }.getOrDefault(false)
            return CandidateNetwork(
                id = id,
                isWifi = isWifi,
                isVpn = isVpn,
                isCellular = isCellular,
                isDefault = network == activeNetwork,
                subnets = subnets,
                routeMatches = matches,
                hasInternet = hasInternet
            )
        }

        val active = activeNetwork?.let(::snapshot)
        val all: List<CandidateNetwork> = try {
            allNetworksCompat(cm).map(::snapshot)
        } catch (_: Throwable) {
            emptyList()
        }
        val resolved = resolveNetworkRoute(
            active = active,
            allNetworks = all,
            targetAddress = targetAddress,
            allowExternal = allowExternal
        )

        if (resolved.decision == RouteDecision.NO_ROUTE) {
            throw IOException(resolved.reason.ifBlank { "当前没有可用网络，无法连接电台" })
        }

        val chosen = resolved.networkId?.let(networksById::get)
        val needsBind = resolved.decision == RouteDecision.BIND_WIFI ||
            resolved.decision == RouteDecision.BIND_VPN ||
            resolved.decision == RouteDecision.BIND_CELLULAR

        if (needsBind && chosen != null && chosen != activeNetwork) {
            try {
                chosen.bindSocket(socket)
            } catch (e: IOException) {
                throw IOException("绑定${networkPathLabel(resolved.path)}失败：${e.message}", e)
            } catch (e: SecurityException) {
                throw IOException("绑定${networkPathLabel(resolved.path)}被拒绝：${e.message}", e)
            }
        }

        val label = if (needsBind) networkPathLabel(resolved.path) else networkLabel(cm, chosen ?: activeNetwork)
        Log.i(
            TAG,
            "外网路由：${resolved.reason}；path=$label target=${targetAddress?.hostAddress ?: "<解析中>"} " +
                "allowExternal=$allowExternal bind=${needsBind && chosen != activeNetwork}"
        )
    }

    @Suppress("DEPRECATION")
    private fun orderedNetworks(cm: ConnectivityManager): List<Network> {
        val active = cm.activeNetwork
        val all: List<Network> = try {
            allNetworksCompat(cm)
        } catch (_: Throwable) {
            emptyList()
        }
        return (listOfNotNull(active) + all).distinct().sortedBy { network ->
            val caps = cm.getNetworkCapabilities(network)
            when {
                network == active -> 0
                caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true -> 1
                caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> 2
                caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> 3
                else -> 4
            }
        }
    }

    private fun resolveOn(network: Network, host: String): InetAddress? = runCatching {
        val addresses = network.getAllByName(host).toList()
        addresses.firstOrNull { it is Inet4Address } ?: addresses.firstOrNull()
    }.getOrNull()

    /** compileSdk 34 exposes Set<Network>; newer SDK stubs expose Network[]; runtime may return either. */
    @Suppress("DEPRECATION")
    private fun allNetworksCompat(cm: ConnectivityManager): List<Network> {
        val raw: Any? = cm.allNetworks
        return when (raw) {
            is Array<*> -> raw.filterIsInstance<Network>()
            is Iterable<*> -> raw.filterIsInstance<Network>()
            else -> emptyList()
        }
    }

    private fun networkLabel(cm: ConnectivityManager, network: Network?): String {
        if (network == null) return "无网络"
        val caps = cm.getNetworkCapabilities(network) ?: return "默认网络"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "4G/5G"
            network == cm.activeNetwork -> "系统默认"
            else -> "其他网络"
        }
    }

    private fun networkPathLabel(path: NetworkPath): String = when (path) {
        NetworkPath.LAN_WIFI -> "Wi-Fi"
        NetworkPath.VPN -> "VPN"
        NetworkPath.CELLULAR -> "4G/5G"
        NetworkPath.DEFAULT -> "系统默认网络"
        NetworkPath.NONE -> "未选择"
    }

    private fun isIpLiteral(value: String): Boolean {
        if (value.contains(':')) return true
        val parts = value.split('.')
        return parts.size == 4 && parts.all { part ->
            part.isNotEmpty() && part.all(Char::isDigit) && part.toIntOrNull() in 0..255
        }
    }

    private companion object {
        const val TAG = "Ic705SocketBinder"
    }
}
