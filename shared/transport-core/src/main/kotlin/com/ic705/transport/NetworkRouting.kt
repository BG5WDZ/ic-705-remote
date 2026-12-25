package com.ic705.transport

import java.net.InetAddress

/** 一条直连前缀（地址 + 前缀长度）。 */
data class SubnetPrefix(val address: InetAddress, val prefixLength: Int)

/** UDP socket 的路由决策。 */
enum class RouteDecision {
    BIND_WIFI,
    BIND_VPN,
    BIND_CELLULAR,
    USE_SYSTEM_VPN_ROUTE,
    USE_SYSTEM_DEFAULT_ROUTE,
    NO_ROUTE
}

enum class NetworkPath { LAN_WIFI, VPN, CELLULAR, DEFAULT, NONE }

data class CandidateNetwork(
    val id: String,
    val isWifi: Boolean = false,
    val isVpn: Boolean = false,
    val isCellular: Boolean = false,
    val isDefault: Boolean = false,
    val subnets: List<SubnetPrefix> = emptyList(),
    val routeMatches: Boolean = false,
    val hasInternet: Boolean = true
)

data class ResolvedRoute(
    val decision: RouteDecision,
    val networkId: String? = null,
    val path: NetworkPath = NetworkPath.NONE,
    val reason: String = ""
)

/** 纯 JVM 子网前缀匹配；地址族不一致、/0 或越界前缀都不匹配。 */
fun isInSubnet(target: InetAddress, prefix: SubnetPrefix): Boolean {
    val targetBytes = target.address
    val prefixBytes = prefix.address.address
    if (targetBytes.size != prefixBytes.size) return false
    val maxBits = targetBytes.size * 8
    if (prefix.prefixLength !in 1..maxBits) return false

    val fullBytes = prefix.prefixLength / 8
    val remBits = prefix.prefixLength % 8
    for (i in 0 until fullBytes) {
        if (targetBytes[i] != prefixBytes[i]) return false
    }
    if (remBits > 0) {
        val mask = (0xFF shl (8 - remBits)) and 0xFF
        val targetMasked = (targetBytes[fullBytes].toInt() and 0xFF) and mask
        val prefixMasked = (prefixBytes[fullBytes].toInt() and 0xFF) and mask
        if (targetMasked != prefixMasked) return false
    }
    return true
}

/** RFC1918、链路本地、回环、CGNAT 与 IPv6 ULA 都按局域网/私有地址处理。 */
fun isPrivateAddress(address: InetAddress): Boolean {
    if (address.isLoopbackAddress || address.isSiteLocalAddress || address.isLinkLocalAddress) return true
    val bytes = address.address
    return when (bytes.size) {
        4 -> (bytes[0].toInt() and 0xFF) == 100 && (bytes[1].toInt() and 0xFF) in 64..127
        16 -> (bytes[0].toInt() and 0xFE) == 0xFC
        else -> false
    }
}

/**
 * 复刻并强化 ARCH-ICOM 的外网选路思路：
 * - 局域网目标优先匹配的 Wi-Fi，其次匹配的 VPN；
 * - 公网目标优先系统默认网络，其次 VPN、蜂窝、Wi-Fi；
 * - allowExternal=true 时允许 4G/5G 直接访问公网地址/域名；
 * - allowExternal=false 时保留 WireGuard/Tailscale 等 VPN 路径，但不让公网流量私走蜂窝。
 */
fun resolveNetworkRoute(
    active: CandidateNetwork?,
    allNetworks: List<CandidateNetwork>,
    targetAddress: InetAddress?,
    allowExternal: Boolean = true
): ResolvedRoute {
    val candidates = (listOfNotNull(active) + allNetworks).distinctBy { it.id }
    val default = active ?: candidates.firstOrNull { it.isDefault }
    val localTarget = targetAddress != null && isPrivateAddress(targetAddress)
    val wifiMatch = targetAddress?.let { ip ->
        candidates.firstOrNull { !it.isVpn && it.isWifi && it.subnets.any { isInSubnet(ip, it) } }
    }
    val vpnMatch = candidates.firstOrNull { it.isVpn && it.routeMatches }
    val vpn = vpnMatch ?: candidates.firstOrNull { it.isVpn }

    if (wifiMatch != null) {
        return ResolvedRoute(RouteDecision.BIND_WIFI, wifiMatch.id, NetworkPath.LAN_WIFI, "目标在 Wi-Fi 直连子网内")
    }

    if (localTarget) {
        if (vpn != null) {
            val activeVpn = default?.id == vpn.id || vpn.isDefault
            return ResolvedRoute(
                if (activeVpn) RouteDecision.USE_SYSTEM_VPN_ROUTE else RouteDecision.BIND_VPN,
                vpn.id,
                NetworkPath.VPN,
                "目标为私有地址，交由 VPN 路由"
            )
        }
        val directWifi = candidates.firstOrNull { !it.isVpn && it.isWifi && it.routeMatches }
        if (directWifi != null) {
            return ResolvedRoute(RouteDecision.BIND_WIFI, directWifi.id, NetworkPath.LAN_WIFI, "Wi-Fi 路由匹配私有目标")
        }
        return ResolvedRoute(
            RouteDecision.NO_ROUTE,
            reason = "目标是局域网地址，但当前 Wi-Fi/VPN 均无可达路由"
        )
    }

    // 公网地址或域名：系统默认网络优先，不强行绑定局域网 Wi-Fi。
    if (vpnMatch != null) {
        val activeVpn = default?.id == vpnMatch.id || vpnMatch.isDefault
        return ResolvedRoute(
            if (activeVpn) RouteDecision.USE_SYSTEM_VPN_ROUTE else RouteDecision.BIND_VPN,
            vpnMatch.id,
            NetworkPath.VPN,
            "VPN 路由匹配公网目标"
        )
    }
    if (default != null) {
        if (default.isVpn) {
            return ResolvedRoute(RouteDecision.USE_SYSTEM_VPN_ROUTE, default.id, NetworkPath.VPN, "经系统默认 VPN 路由")
        }
        if (default.hasInternet && (!default.isCellular || allowExternal)) {
            return ResolvedRoute(
                RouteDecision.USE_SYSTEM_DEFAULT_ROUTE,
                default.id,
                if (default.isCellular) NetworkPath.CELLULAR else NetworkPath.DEFAULT,
                if (default.isCellular) "允许经 4G/5G 访问公网目标" else "经系统默认网络访问公网目标"
            )
        }
    }

    if (vpn != null) {
        val activeVpn = default?.id == vpn.id || vpn.isDefault
        return ResolvedRoute(
            if (activeVpn) RouteDecision.USE_SYSTEM_VPN_ROUTE else RouteDecision.BIND_VPN,
            vpn.id,
            NetworkPath.VPN,
            "经 VPN 访问公网目标"
        )
    }

    if (allowExternal) {
        candidates.firstOrNull { it.isCellular && it.routeMatches }?.let { cell ->
            if (!cell.hasInternet) return@let
            return ResolvedRoute(RouteDecision.BIND_CELLULAR, cell.id, NetworkPath.CELLULAR, "绑定 4G/5G 访问公网目标")
        }
        candidates.firstOrNull { it.isCellular && it.hasInternet }?.let { cell ->
            return ResolvedRoute(RouteDecision.BIND_CELLULAR, cell.id, NetworkPath.CELLULAR, "使用 4G/5G 访问公网目标")
        }
    }

    candidates.firstOrNull { it.isWifi && it.hasInternet }?.let { wifi ->
        return ResolvedRoute(RouteDecision.BIND_WIFI, wifi.id, NetworkPath.LAN_WIFI, "经可用 Wi-Fi 访问公网目标")
    }

    return ResolvedRoute(
        RouteDecision.NO_ROUTE,
        reason = if (allowExternal) {
            "当前没有可用网络，无法访问公网目标"
        } else {
            "已关闭外网/蜂窝连接，且当前没有可用的 Wi-Fi 或 VPN"
        }
    )
}
