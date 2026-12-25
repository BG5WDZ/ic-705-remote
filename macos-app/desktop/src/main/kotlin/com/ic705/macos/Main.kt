package com.ic705.macos

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import java.awt.Dimension

fun main() = application {
    val controller = remember { Ic705Controller() }
    val store = remember { AppSettingsStore() }
    val windowState = rememberWindowState(size = DpSize(1380.dp, 880.dp))
    Window(
        onCloseRequest = {
            controller.close()
            exitApplication()
        },
        title = "IC705 Remote · macOS",
        state = windowState
    ) {
        LaunchedEffect(Unit) {
            window.minimumSize = Dimension(1120, 760)
            window.toFront()
            window.requestFocus()
        }
        App(controller, store)
    }
}
