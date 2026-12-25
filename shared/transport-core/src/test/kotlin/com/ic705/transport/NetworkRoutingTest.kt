package com.ic705.transport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicReference

/** 覆盖局域网 / 4G-5G / VPN 外网选路、子网匹配和 FD 泄漏保护（纯 JVM，多端共享）。 */
class NetworkRoutingTest {

    private fun ip(literal: String): InetAddress = InetAddress.getByName(literal)

    @Test
    fun subnetMatch_ipv4AndIpv6Boundaries() {
        assertTrue(isInSubnet(ip("192.0.2.1"), SubnetPrefix(ip("192.0.2.15"), 24)))
        assertFalse(isInSubnet(ip("192.0.3.15"), SubnetPrefix(ip("192.0.2.15"), 24)))
        assertTrue(isInSubnet(ip("2001:db8:1::abcd"), SubnetPrefix(ip("2001:db8:1::1"), 64)))
        assertFalse(isInSubnet(ip("2001:db8:2::abcd"), SubnetPrefix(ip("2001:db8:1::1"), 64)))
        assertFalse(isInSubnet(ip("2001:db8:1::1"), SubnetPrefix(ip("192.0.2.1"), 24)))
        assertFalse(isInSubnet(ip("192.0.2.1"), SubnetPrefix(ip("192.0.2.1"), 0)))
        assertFalse(isInSubnet(ip("192.0.2.1"), SubnetPrefix(ip("192.0.2.1"), 33)))
    }

    @Test
    fun privateAddressClassifier_includesRfc1918CgnatAndUla() {
        assertTrue(isPrivateAddress(ip("192.168.59.1")))
        assertTrue(isPrivateAddress(ip("10.0.0.2")))
        assertTrue(isPrivateAddress(ip("172.16.0.2")))
        assertTrue(isPrivateAddress(ip("100.64.1.2")))
        assertTrue(isPrivateAddress(ip("fd00::1")))
        assertFalse(isPrivateAddress(ip("198.51.100.20")))
    }

    @Test
    fun localWifiAndGlobalVpn_targetInsideWifiSubnet_bindsPhysicalWifi() {
        val wifi = CandidateNetwork(
            id = "wifi_local",
            isWifi = true,
            subnets = listOf(SubnetPrefix(ip("192.0.2.50"), 24))
        )
        val vpn = CandidateNetwork(id = "vpn_global", isVpn = true, isDefault = true)
        val result = resolveNetworkRoute(vpn, listOf(wifi, vpn), ip("192.0.2.99"), allowExternal = true)
        assertEquals(RouteDecision.BIND_WIFI, result.decision)
        assertEquals("wifi_local", result.networkId)
        assertEquals(NetworkPath.LAN_WIFI, result.path)
    }

    @Test
    fun privateTarget_usesMatchingVpnWhenNoLocalWifiMatches() {
        val wifi = CandidateNetwork(
            id = "wifi_cafe",
            isWifi = true,
            subnets = listOf(SubnetPrefix(ip("203.0.113.5"), 24))
        )
        val vpn = CandidateNetwork(id = "vpn_home", isVpn = true, isDefault = true, routeMatches = true)
        val result = resolveNetworkRoute(vpn, listOf(wifi, vpn), ip("192.168.59.1"))
        assertEquals(RouteDecision.USE_SYSTEM_VPN_ROUTE, result.decision)
        assertEquals("vpn_home", result.networkId)
        assertEquals(NetworkPath.VPN, result.path)
    }

    @Test
    fun splitTunnelVpn_notDefault_bindsVpnForExternalTarget() {
        val cell = CandidateNetwork(id = "cell0", isCellular = true, isDefault = true, routeMatches = true)
        val vpn = CandidateNetwork(id = "vpn_split", isVpn = true, routeMatches = true)
        val result = resolveNetworkRoute(cell, listOf(cell, vpn), ip("198.51.100.20"))
        assertEquals(RouteDecision.BIND_VPN, result.decision)
        assertEquals("vpn_split", result.networkId)
    }

    @Test
    fun publicTargetOnCellular_allowsExternalByDefault() {
        val cell = CandidateNetwork(id = "cell0", isCellular = true, isDefault = true, routeMatches = true)
        val result = resolveNetworkRoute(cell, listOf(cell), ip("198.51.100.20"), allowExternal = true)
        assertEquals(RouteDecision.USE_SYSTEM_DEFAULT_ROUTE, result.decision)
        assertEquals(NetworkPath.CELLULAR, result.path)
    }

    @Test
    fun publicTargetOnCellular_blocksWhenExternalDisabled() {
        val cell = CandidateNetwork(id = "cell0", isCellular = true, isDefault = true, routeMatches = true)
        val result = resolveNetworkRoute(cell, listOf(cell), ip("198.51.100.20"), allowExternal = false)
        assertEquals(RouteDecision.NO_ROUTE, result.decision)
        assertTrue(result.reason.contains("外网"))
    }

    @Test
    fun publicTarget_vpnStillWorksWhenExternalCheckboxDisabled() {
        val wifi = CandidateNetwork(id = "wifi_cafe", isWifi = true)
        val vpn = CandidateNetwork(id = "vpn0", isVpn = true, isDefault = true)
        val result = resolveNetworkRoute(vpn, listOf(wifi, vpn), ip("203.0.113.20"), allowExternal = false)
        assertEquals(RouteDecision.USE_SYSTEM_VPN_ROUTE, result.decision)
        assertEquals(NetworkPath.VPN, result.path)
    }

    @Test
    fun publicTarget_onlyNonDefaultCellularAvailable_bindsCellular() {
        val wifi = CandidateNetwork(id = "wifi_no_internet", isWifi = true, isDefault = true, hasInternet = false)
        val cell = CandidateNetwork(id = "cell0", isCellular = true)
        val result = resolveNetworkRoute(wifi, listOf(wifi, cell), ip("203.0.113.20"), allowExternal = true)
        assertEquals(RouteDecision.BIND_CELLULAR, result.decision)
        assertEquals("cell0", result.networkId)
    }

    @Test
    fun localTargetWithoutWifiOrVpn_returnsNoRoute() {
        val cell = CandidateNetwork(id = "cell0", isCellular = true, isDefault = true)
        val result = resolveNetworkRoute(cell, listOf(cell), ip("192.168.59.1"), allowExternal = true)
        assertEquals(RouteDecision.NO_ROUTE, result.decision)
        assertTrue(result.reason.contains("局域网"))
    }

    @Test
    fun bindFailure_closesSocketToPreventFdLeak() {
        val capturedSocket = AtomicReference<DatagramSocket>()
        val capturedTarget = AtomicReference<InetAddress?>()
        val failingBinder = object : SocketBinder {
            override fun bind(socket: DatagramSocket) = bind(socket, null)
            override fun bind(socket: DatagramSocket, targetAddress: InetAddress?) {
                capturedSocket.set(socket)
                capturedTarget.set(targetAddress)
                throw IOException("没有可用路由")
            }
        }
        val transport = WifiUdpTransport(failingBinder)
        val target = ip("192.0.2.10")
        try {
            transport.newSocket(target)
            fail("expected IOException")
        } catch (e: IOException) {
            assertTrue(e.message.orEmpty().contains("路由"))
        }
        assertEquals(target, capturedTarget.get())
        assertTrue(capturedSocket.get().isClosed)
    }
}
