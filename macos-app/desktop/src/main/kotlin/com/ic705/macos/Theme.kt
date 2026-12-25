package com.ic705.macos

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object MacPalette {
    val Background = Color(0xFF071018)
    val Background2 = Color(0xFF0A1620)
    val Sidebar = Color(0xFF09141D)
    val Panel = Color(0xFF0E202C)
    val PanelRaised = Color(0xFF122A38)
    val Line = Color(0xFF244250)
    val LineSoft = Color(0x1429C6D0)
    val Accent = Color(0xFF2ED3D2)
    val AccentBlue = Color(0xFF4E8FFF)
    val Green = Color(0xFF4BE2A2)
    val Amber = Color(0xFFFFB454)
    val Red = Color(0xFFFF5F70)
    val Text = Color(0xFFE9F5F8)
    val Text2 = Color(0xFFB9CED6)
    val Muted = Color(0xFF7F9BA7)
    val Dim = Color(0xFF4E6874)
}

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    padding: Dp = 18.dp,
    raised: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (raised) MacPalette.PanelRaised else MacPalette.Panel)
            .border(1.dp, MacPalette.Line.copy(alpha = 0.72f), RoundedCornerShape(18.dp))
            .padding(padding),
        content = content
    )
}

@Composable
fun SectionTitle(title: String, subtitle: String? = null, trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = MacPalette.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(subtitle, color = MacPalette.Muted, fontSize = 11.sp, lineHeight = 15.sp)
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun Pill(
    text: String,
    color: Color = MacPalette.Accent,
    filled: Boolean = false,
    modifier: Modifier = Modifier
) {
    Box(
        modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (filled) color.copy(alpha = 0.18f) else Color.Transparent)
            .border(1.dp, color.copy(alpha = 0.42f), RoundedCornerShape(999.dp))
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(text, color = color, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun StatusDot(color: Color, pulsing: Boolean = false) {
    Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(if (pulsing) 18.dp else 12.dp)
                .clip(CircleShape)
                .background(color.copy(alpha = if (pulsing) 0.18f else 0.28f))
        )
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
    }
}

@Composable
fun fieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = MacPalette.Text,
    unfocusedTextColor = MacPalette.Text,
    disabledTextColor = MacPalette.Muted,
    cursorColor = MacPalette.Accent,
    focusedBorderColor = MacPalette.Accent,
    unfocusedBorderColor = MacPalette.Line,
    focusedLabelColor = MacPalette.Accent,
    unfocusedLabelColor = MacPalette.Muted,
    focusedContainerColor = Color(0xFF0A1822),
    unfocusedContainerColor = Color(0xFF0A1822),
    focusedPlaceholderColor = MacPalette.Dim,
    unfocusedPlaceholderColor = MacPalette.Dim
)

@Composable
fun MacTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    enabled: Boolean = true,
    password: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        singleLine = true,
        label = { Text(label, fontSize = 11.sp) },
        placeholder = placeholder?.let { { Text(it, fontSize = 12.sp) } },
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = keyboardOptions,
        colors = fieldColors(),
        shape = RoundedCornerShape(12.dp)
    )
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = MacPalette.Accent,
    icon: ImageVector? = null
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        enabled = enabled,
        shape = RoundedCornerShape(13.dp),
        contentPadding = PaddingValues(horizontal = 18.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = color,
            contentColor = Color(0xFF041216),
            disabledContainerColor = MacPalette.Line.copy(alpha = 0.7f),
            disabledContentColor = MacPalette.Muted
        )
    ) {
        if (icon != null) {
            androidx.compose.material3.Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun GhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    color: Color = MacPalette.Accent,
    icon: ImageVector? = null
) {
    Row(
        modifier
            .height(40.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(if (active) color.copy(alpha = 0.17f) else Color.Transparent)
            .border(1.dp, if (active) color.copy(alpha = 0.72f) else MacPalette.Line, RoundedCornerShape(11.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            androidx.compose.material3.Icon(icon, contentDescription = null, tint = if (enabled) color else MacPalette.Dim, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(7.dp))
        }
        Text(text, color = if (enabled) (if (active) color else MacPalette.Text2) else MacPalette.Dim, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun SwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    accent: Color = MacPalette.Accent
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = MacPalette.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(3.dp))
            Text(description, color = MacPalette.Muted, fontSize = 10.sp, lineHeight = 14.sp)
        }
        Spacer(Modifier.width(14.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF06141A),
                checkedTrackColor = accent,
                uncheckedThumbColor = MacPalette.Muted,
                uncheckedTrackColor = MacPalette.Line
            )
        )
    }
}

@Composable
fun MeterBar(label: String, value: Float, color: Color = MacPalette.Accent, suffix: String = "") {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = MacPalette.Muted, fontSize = 10.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Text("${(value.coerceIn(0f, 1f) * 100).toInt()}$suffix", color = color, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
        }
        Spacer(Modifier.height(6.dp))
        Canvas(Modifier.fillMaxWidth().height(8.dp)) {
            val radius = CornerRadius(size.height / 2f, size.height / 2f)
            drawRoundRect(MacPalette.Line.copy(alpha = 0.55f), cornerRadius = radius)
            val width = (size.width * value.coerceIn(0f, 1f)).coerceAtLeast(if (value > 0f) size.height else 0f)
            drawRoundRect(
                brush = Brush.horizontalGradient(listOf(color.copy(alpha = 0.55f), color)),
                size = Size(width, size.height),
                cornerRadius = radius
            )
        }
    }
}

@Composable
fun SignalTrace(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.height(26.dp)) {
        val points = 64
        var prev = Offset(0f, size.height * 0.55f)
        for (i in 1..points) {
            val x = size.width * i / points
            val wave = kotlin.math.sin(i * 0.58).toFloat() * 0.16f + kotlin.math.sin(i * 1.31).toFloat() * 0.07f
            val y = size.height * (0.5f + wave)
            val now = Offset(x, y)
            drawLine(color.copy(alpha = 0.72f), prev, now, strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
            prev = now
        }
    }
}
