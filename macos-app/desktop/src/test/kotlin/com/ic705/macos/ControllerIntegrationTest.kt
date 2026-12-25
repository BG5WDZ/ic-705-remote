package com.ic705.macos

import com.ic705.protocol.transport.LinkState
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** 对着 tools/mock_ic705 验证 macOS 控制器的握手、读频、频谱与 PTT。 */
class ControllerIntegrationTest {
    @Test
    fun connectsReadsFrequencyAndKeysPttAgainstMockRadio() = runBlocking {
        val port = System.getProperty("mock.port")?.toIntOrNull()
        assumeTrue("Set -Dmock.port=<UDP control port> to run the mock integration test", port != null)
        val host = System.getProperty("mock.host") ?: "127.0.0.1"
        val controller = Ic705Controller(sessionRecovery = null)
        try {
            controller.connect(
                ConnectionSettings(
                    host = host,
                    port = port!!,
                    user = "ic705",
                    password = "ic705",
                    allowExternal = true,
                    rxAudio = false,
                    totSeconds = 5
                )
            )
            withTimeout(12_000) {
                while (controller.state.linkState != LinkState.READY) delay(100)
            }
            withTimeout(6_000) {
                while (controller.state.frequencyHz != 14_074_000L) delay(100)
            }
            assertEquals(LinkState.READY, controller.state.linkState)
            assertEquals(14_074_000L, controller.state.frequencyHz)

            withTimeout(6_000) {
                while (controller.state.scope == null) delay(150)
            }
            assertTrue("mock 应返回 475 点 Scope 扫频", controller.state.scope!!.pointCount == 475)
            withTimeout(6_000) {
                while (!controller.state.settingsLoaded) delay(100)
            }
            assertTrue("READY 后应完成电台现有模式、电平与功能状态同步", controller.state.settingsLoaded)

            controller.refreshRadioState()
            withTimeout(6_000) {
                while (!controller.state.settingsLoaded) delay(100)
            }
            assertEquals(14_074_000L, controller.state.frequencyHz)

            controller.setPtt(true)
            withTimeout(3_000) {
                while (!controller.state.txActive) delay(50)
            }
            assertTrue(controller.state.txActive)
            controller.setPtt(false)
            assertFalse(controller.state.txActive)

            controller.powerOff()
            withTimeout(5_000) {
                while (controller.state.poweringOff || controller.state.linkState != LinkState.DISCONNECTED) delay(100)
            }
            assertEquals(LinkState.DISCONNECTED, controller.state.linkState)
            assertTrue("软关机完成后应明确提示并释放会话", controller.state.status.contains("软关机"))
        } finally {
            controller.close()
        }
    }
}
