package com.ic705.macos

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ic705.protocol.transport.LinkState

@Composable
fun SpectrumScreen(controller: Ic705Controller) {
    val sweep = controller.state.scope
    val history = remember { mutableStateListOf<ByteArray>() }
    LaunchedEffect(sweep) {
        if (sweep != null && sweep.amplitudes.isNotEmpty()) {
            history.add(sweep.amplitudes.copyOf())
            while (history.size > 76) history.removeAt(0)
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 24.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("频谱与瀑布", color = MacPalette.Text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(5.dp))
                Text("CI-V 0x27 0x00 扫频重组，实时绘制 475 点频谱与历史瀑布。", color = MacPalette.Muted, fontSize = 12.sp)
            }
            if (controller.state.linkState == LinkState.READY) {
                GhostButton("刷新电台", controller::refreshRadioState)
                Spacer(Modifier.width(8.dp))
            }
            Pill("SCOPE ${if (sweep != null) "LIVE" else "IDLE"}", if (sweep != null) MacPalette.Green else MacPalette.Muted, filled = true)
            Spacer(Modifier.padding(horizontal = 4.dp))
            Pill("${sweep?.pointCount ?: 0} PTS", MacPalette.Accent)
        }

        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            ScopeMetric("中心频率", if (sweep != null) formatFrequency(sweep.centerHz) else "—", MacPalette.Text, Modifier.weight(1f))
            ScopeMetric("扫宽", if (sweep != null) formatSpan(sweep.highHz - sweep.lowHz) else "—", MacPalette.Accent, Modifier.weight(0.65f))
            ScopeMetric("扫描模式", sweep?.mode?.shortLabel ?: "—", MacPalette.AccentBlue, Modifier.weight(0.65f))
            ScopeMetric("完成帧", sweep?.let { "${it.pointCount} pts" } ?: "等待数据", MacPalette.Amber, Modifier.weight(0.65f))
        }

        Spacer(Modifier.height(16.dp))
        Panel(Modifier.fillMaxWidth(), padding = 18.dp, raised = true) {
            SectionTitle("实时频谱", if (sweep != null) "${formatMHz(sweep.lowHz)} — ${formatMHz(sweep.highHz)}" else "连接后自动开启 Scope 数据输出")
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier.fillMaxWidth().height(286.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFF07151F))
            ) {
                if (sweep == null || sweep.amplitudes.isEmpty()) {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                        SignalTrace(MacPalette.Accent.copy(alpha = 0.55f), Modifier.fillMaxWidth(0.42f))
                        Spacer(Modifier.height(12.dp))
                        Text("等待电台扫频数据", color = MacPalette.Text2, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(5.dp))
                        Text("连接 IC-705 后，控制台会自动发送 Scope ON 与 DATA OUTPUT ON。", color = MacPalette.Muted, fontSize = 10.sp)
                    }
                } else {
                    SpectrumCanvas(sweep, Modifier.fillMaxSize())
                }
            }
            Spacer(Modifier.height(9.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { ratio ->
                    val hz = if (sweep != null) (sweep.lowHz + ((sweep.highHz - sweep.lowHz) * ratio).toLong()) else 0L
                    Text(if (sweep != null) formatMHz(hz) else "—", color = MacPalette.Dim, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Panel(Modifier.fillMaxWidth(), padding = 18.dp) {
            SectionTitle("瀑布历史", "时间自上而下滚动；颜色由深蓝过渡到青色与琥珀色。", trailing = { Pill("${history.size} FRAMES", MacPalette.Muted) })
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFF06121A))) {
                if (history.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("收到完整扫频后开始记录瀑布", color = MacPalette.Dim, fontSize = 11.sp)
                    }
                } else {
                    WaterfallCanvas(history, Modifier.fillMaxSize())
                }
            }
        }
    }
}

@Composable
private fun ScopeMetric(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(13.dp)).background(MacPalette.Panel).padding(horizontal = 15.dp, vertical = 12.dp)
    ) {
        Text(label, color = MacPalette.Muted, fontSize = 9.sp)
        Spacer(Modifier.height(4.dp))
        Text(value, color = color, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, maxLines = 1)
    }
}

@Composable
private fun SpectrumCanvas(sweep: com.ic705.protocol.scope.ScopeSweep, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val grid = MacPalette.Line.copy(alpha = 0.38f)
        repeat(9) { i ->
            val x = size.width * i / 8f
            drawLine(grid, Offset(x, 0f), Offset(x, size.height), 1f)
        }
        repeat(6) { i ->
            val y = size.height * i / 5f
            drawLine(grid, Offset(0f, y), Offset(size.width, y), 1f)
        }

        val points = sweep.pointCount
        if (points <= 1) return@Canvas
        val path = Path().apply {
            for (i in 0 until points) {
                val x = size.width * i / (points - 1)
                val amplitude = sweep.normalized(i).coerceIn(0f, 1f)
                val y = size.height * (1f - amplitude * 0.91f - 0.04f)
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
        val fill = Path().apply {
            addPath(path)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(
            fill,
            brush = Brush.verticalGradient(
                listOf(MacPalette.Accent.copy(alpha = 0.34f), MacPalette.AccentBlue.copy(alpha = 0.08f), Color.Transparent),
                startY = 0f,
                endY = size.height
            )
        )
        drawPath(
            path,
            brush = Brush.horizontalGradient(listOf(MacPalette.AccentBlue, MacPalette.Accent, MacPalette.Amber)),
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun WaterfallCanvas(history: List<ByteArray>, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val rowHeight = size.height / history.size.coerceAtLeast(1)
        val columns = 190
        history.forEachIndexed { rowIndex, amplitudes ->
            if (amplitudes.isEmpty()) return@forEachIndexed
            val y = rowIndex * rowHeight
            for (x in 0 until columns) {
                val sampleIndex = (x * (amplitudes.size - 1) / (columns - 1).coerceAtLeast(1)).coerceIn(amplitudes.indices)
                val level = ((amplitudes[sampleIndex].toInt() and 0xFF).coerceIn(0, 160)) / 160f
                val color = when {
                    level < 0.64f -> lerp(Color(0xFF07151F), MacPalette.AccentBlue, level / 0.64f)
                    else -> lerp(MacPalette.Accent, MacPalette.Amber, (level - 0.64f) / 0.36f)
                }
                val x0 = size.width * x / columns
                val x1 = size.width * (x + 1) / columns + 0.4f
                drawRect(color.copy(alpha = 0.24f + level * 0.76f), Offset(x0, y), Size(x1 - x0, rowHeight + 0.5f))
            }
        }
    }
}

private fun formatMHz(hz: Long): String = "%.3f".format(java.util.Locale.US, hz / 1_000_000.0)

private fun formatSpan(hz: Long): String = when {
    hz >= 1_000_000L -> "%.2f MHz".format(java.util.Locale.US, hz / 1_000_000.0)
    hz >= 1_000L -> "%.1f kHz".format(java.util.Locale.US, hz / 1_000.0)
    else -> "$hz Hz"
}
