package com.example.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CornerStyleOption
import com.example.ui.theme.DesignCustomization
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlatformFontOption
import com.example.ui.theme.fontFamilyFor

private data class PaletteSlotMeta(
    val index: Int,
    val label: String,
    val hex: String
)

/**
 * Full-spectrum HSV 5-color palette picker, 5 bundled Google Fonts selector, and geometry studio.
 */
@Composable
fun DesignStudioPanel(
    design: DesignCustomization,
    onUpdateDesign: (DesignCustomization) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeSlot by remember { mutableIntStateOf(0) }
    val slots = listOf(
        PaletteSlotMeta(0, "Primary", design.primaryHex),
        PaletteSlotMeta(1, "Secondary", design.secondaryHex),
        PaletteSlotMeta(2, "Canvas", design.canvasHex),
        PaletteSlotMeta(3, "Surface", design.surfaceHex),
        PaletteSlotMeta(4, "Highlight", design.accentHex)
    )

    val currentHex = slots[activeSlot].hex
    val currentColor = DesignCustomization.parseHexColor(currentHex, MaterialTheme.colorScheme.primary)

    fun colorToHsv(c: Color): FloatArray {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(c.toArgb(), hsv)
        return hsv
    }

    val initialHsv = remember(activeSlot, currentHex) { colorToHsv(currentColor) }
    var hue by remember(activeSlot) { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember(activeSlot) { mutableFloatStateOf(initialHsv[1]) }
    var value by remember(activeSlot) { mutableFloatStateOf(initialHsv[2]) }
    var hexInput by remember(activeSlot, currentHex) { mutableStateOf(currentHex) }

    LaunchedEffect(currentHex) {
        val parsed = colorToHsv(DesignCustomization.parseHexColor(currentHex, currentColor))
        hue = parsed[0]
        sat = parsed[1]
        value = parsed[2]
        hexInput = currentHex
    }

    fun applyHexToSlot(newHex: String) {
        val updated = when (activeSlot) {
            0 -> design.copy(primaryHex = newHex)
            1 -> design.copy(secondaryHex = newHex)
            2 -> design.copy(canvasHex = newHex)
            3 -> design.copy(surfaceHex = newHex)
            else -> design.copy(accentHex = newHex)
        }
        onUpdateDesign(updated)
    }

    fun emitHsv(h: Float, s: Float, v: Float) {
        hue = h.coerceIn(0f, 360f)
        sat = s.coerceIn(0f, 1f)
        value = v.coerceIn(0f, 1f)
        val argb = AndroidColor.HSVToColor(floatArrayOf(hue, sat, value))
        val hex = String.format("#%06X", argb and 0xFFFFFF)
        hexInput = hex
        applyHexToSlot(hex)
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 5-Color Full-Spectrum Studio Card
        SovereignCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("5-Color Full-Spectrum Platform Palette", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Tap any of the 5 palette slots below, then drag across the full-spectrum canvas or enter any #RRGGBB hex. Themes apply live to Android and your embedded Web App.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(12.dp))
            // Presets
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DesignCustomization.presets.forEach { (presetName, presetDesign) ->
                    FilterChip(
                        selected = design.primaryHex.equals(presetDesign.primaryHex, true) &&
                            design.canvasHex.equals(presetDesign.canvasHex, true),
                        onClick = { onUpdateDesign(presetDesign) },
                        label = { Text(presetName, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            // 5 Swatch Slot Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                slots.forEach { slot ->
                    val swatch = DesignCustomization.parseHexColor(slot.hex, Color.Gray)
                    val selected = slot.index == activeSlot
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(MaterialTheme.shapes.small)
                            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.background)
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                shape = MaterialTheme.shapes.small
                            )
                            .clickable { activeSlot = slot.index }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                            .testTag("palette_slot_${slot.index}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                        )
                        Text(
                            text = slot.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            // 2D Saturation / Value Full-Spectrum Canvas
            val pureHueColor = Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(155.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
                    .pointerInput(activeSlot, hue) {
                        detectTapGestures { offset ->
                            val s = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            val v = 1f - (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                            emitHsv(hue, s, v)
                        }
                    }
                    .pointerInput(activeSlot, hue) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            val s = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            val v = 1f - (change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
                            emitHsv(hue, s, v)
                        }
                    }
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    drawRect(brush = Brush.horizontalGradient(listOf(Color.White, pureHueColor)))
                    drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                    val cx = sat * size.width
                    val cy = (1f - value) * size.height
                    drawCircle(color = Color.White, radius = 10.dp.toPx(), center = Offset(cx, cy), style = Stroke(width = 2.5.dp.toPx()))
                    drawCircle(color = Color.Black, radius = 12.dp.toPx(), center = Offset(cx, cy), style = Stroke(width = 1.dp.toPx()))
                }
            }

            Spacer(Modifier.height(10.dp))
            // 360-degree Rainbow Hue Bar
            val rainbowColors = remember {
                listOf(
                    Color(0xFFFF0000), Color(0xFFFFFF00), Color(0xFF00FF00),
                    Color(0xFF00FFFF), Color(0xFF0000FF), Color(0xFFFF00FF), Color(0xFFFF0000)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(999.dp))
                    .pointerInput(activeSlot, sat, value) {
                        detectTapGestures { offset ->
                            val h = (offset.x / size.width.toFloat()).coerceIn(0f, 1f) * 360f
                            emitHsv(h, sat, value)
                        }
                    }
                    .pointerInput(activeSlot, sat, value) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            val h = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f) * 360f
                            emitHsv(h, sat, value)
                        }
                    }
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    drawRect(brush = Brush.horizontalGradient(rainbowColors))
                    val x = (hue / 360f) * size.width
                    drawCircle(color = Color.White, radius = 9.dp.toPx(), center = Offset(x, size.height / 2f), style = Stroke(width = 3.dp.toPx()))
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(currentColor)
                        .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small)
                )
                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { raw ->
                        val cleaned = raw.uppercase().take(7)
                        hexInput = cleaned
                        if (Regex("^#[0-9A-F]{6}$").matches(cleaned)) {
                            applyHexToSlot(cleaned)
                        }
                    },
                    label = { Text("${slots[activeSlot].label} Hex (#RRGGBB)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("hex_color_input")
                )
            }
        }

        // 5-Font Platform Typography Studio
        SovereignCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.TextFields, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                Text("Platform Typography (5 Bundled Fonts)", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PlatformFontOption.entries.forEach { fontOpt ->
                    val selected = design.fontOption == fontOpt
                    Surface(
                        onClick = { onUpdateDesign(design.copy(fontOption = fontOpt)) },
                        shape = MaterialTheme.shapes.medium,
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.background,
                        border = BorderStroke(
                            if (selected) 2.dp else 1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("font_option_${fontOpt.name}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = fontOpt.displayName,
                                    fontFamily = fontFamilyFor(fontOpt),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = fontOpt.tagline,
                                    fontFamily = fontFamilyFor(fontOpt),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "Aa 01",
                                fontFamily = fontFamilyFor(fontOpt),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 16.sp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Text("Interface Corner Geometry", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CornerStyleOption.entries.forEach { corner ->
                    FilterChip(
                        selected = design.cornerStyle == corner,
                        onClick = { onUpdateDesign(design.copy(cornerStyle = corner)) },
                        label = { Text(corner.displayName, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp) }
                    )
                }
            }
        }
    }
}
