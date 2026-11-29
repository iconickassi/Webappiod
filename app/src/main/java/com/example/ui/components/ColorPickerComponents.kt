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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.CornerStyleOption
import com.example.ui.theme.CustomColorPresetSlot
import com.example.ui.theme.DesignCustomization
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlatformFontOption
import com.example.ui.theme.SovereignEmerald
import com.example.ui.theme.fontFamilyFor

private data class PaletteSlotMeta(
    val index: Int,
    val label: String,
    val hex: String
)

/**
 * Full-spectrum HSV 5-color palette picker, 4 empty user-fillable Custom Color Preset Slots,
 * Times New Roman & Roman Serif typography studio (default 11sp), and explicit Save persistence.
 */
@Composable
fun DesignStudioPanel(
    savedDesign: DesignCustomization,
    liveDesign: DesignCustomization,
    customPresets: List<CustomColorPresetSlot>,
    autoSaveOnChange: Boolean,
    autoSaveDebounceMs: Long,
    isAutoSaving: Boolean,
    onUpdateAutoSaveOnChange: (enabled: Boolean, debounceMs: Long) -> Unit,
    onPreviewDesign: (DesignCustomization) -> Unit,
    onSaveDesign: (DesignCustomization) -> Unit,
    onDiscardDesign: () -> Unit,
    onSaveCustomPreset: (slotIndex: Int, name: String, design: DesignCustomization) -> Unit,
    onApplyCustomPreset: (CustomColorPresetSlot) -> Unit,
    onClearCustomPreset: (slotIndex: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val hasUnsavedChanges = liveDesign != savedDesign
    var activeSlot by remember { mutableIntStateOf(0) }

    val slots = listOf(
        PaletteSlotMeta(0, "Primary", liveDesign.primaryHex),
        PaletteSlotMeta(1, "Secondary", liveDesign.secondaryHex),
        PaletteSlotMeta(2, "Canvas", liveDesign.canvasHex),
        PaletteSlotMeta(3, "Surface", liveDesign.surfaceHex),
        PaletteSlotMeta(4, "Highlight", liveDesign.accentHex)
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

    // Always capture the latest state inside pointerInput gesture lambdas to avoid stale closures
    val latestLiveDesign by rememberUpdatedState(liveDesign)
    val latestActiveSlot by rememberUpdatedState(activeSlot)
    val latestHue by rememberUpdatedState(hue)
    val latestSat by rememberUpdatedState(sat)
    val latestValue by rememberUpdatedState(value)
    val latestOnPreview by rememberUpdatedState(onPreviewDesign)

    LaunchedEffect(activeSlot, currentHex) {
        val parsed = colorToHsv(DesignCustomization.parseHexColor(currentHex, currentColor))
        hue = parsed[0]
        sat = parsed[1]
        value = parsed[2]
        hexInput = currentHex
    }

    fun applyHexToSlot(newHex: String) {
        val normalized = DesignCustomization.normalizeHexOrDefault(newHex, currentHex)
        val base = latestLiveDesign
        val updated = when (latestActiveSlot) {
            0 -> base.copy(primaryHex = normalized)
            1 -> base.copy(secondaryHex = normalized)
            2 -> base.copy(canvasHex = normalized)
            3 -> base.copy(surfaceHex = normalized)
            else -> base.copy(accentHex = normalized)
        }
        latestOnPreview(updated)
    }

    fun emitHsv(h: Float, s: Float, v: Float) {
        val clampedH = h.coerceIn(0f, 360f)
        val clampedS = s.coerceIn(0f, 1f)
        val clampedV = v.coerceIn(0f, 1f)
        hue = clampedH
        sat = clampedS
        value = clampedV
        val argb = AndroidColor.HSVToColor(floatArrayOf(clampedH, clampedS, clampedV))
        val hex = String.format("#%06X", argb and 0xFFFFFF)
        hexInput = hex
        applyHexToSlot(hex)
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Explicit Save Status, Auto-Save Debounce Preference & Commit Bar
        SovereignCard(modifier = Modifier.fillMaxWidth()) {
            val delayLabel = if (autoSaveDebounceMs >= 1000L) {
                "${autoSaveDebounceMs / 1000.0}s"
            } else {
                "${autoSaveDebounceMs}ms"
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Design & Theme Persistence", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        val (pillLabel, pillColor) = when {
                            isAutoSaving -> "AUTO-SAVING…" to ElectricCyan
                            hasUnsavedChanges -> "UNSAVED" to AmberSignal
                            else -> "SAVED" to SovereignEmerald
                        }
                        StatusBeaconPill(label = pillLabel, accentColor = pillColor)
                    }
                    Text(
                        when {
                            isAutoSaving -> "Batching changes — writing to local DataStore after $delayLabel pause to optimize battery & disk I/O."
                            hasUnsavedChanges && !autoSaveOnChange -> "Auto-save is off. Tap Save Colors & Fonts to persist across restarts."
                            hasUnsavedChanges -> "Live preview active ($delayLabel debounce) or tap Save now."
                            else -> "All colors, ${liveDesign.fontOption.displayName} (${liveDesign.fontSizeSp}sp), and corners are saved locally."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(Modifier.height(8.dp))

            // Auto-save on change toggle + battery/disk I/O debounce selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "Auto-save on change",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Debounces DataStore writes during drags & edits to reduce battery usage and disk I/O.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = autoSaveOnChange,
                    onCheckedChange = { enabled -> onUpdateAutoSaveOnChange(enabled, autoSaveDebounceMs) },
                    modifier = Modifier.testTag("auto_save_on_change_switch")
                )
            }

            if (autoSaveOnChange) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "DataStore Write Debounce Delay",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        400L to "400ms (Snappy)",
                        800L to "800ms (Balanced)",
                        1500L to "1.5s (Eco)",
                        2500L to "2.5s (Battery)"
                    ).forEach { (ms, label) ->
                        FilterChip(
                            selected = autoSaveDebounceMs == ms,
                            onClick = { onUpdateAutoSaveOnChange(true, ms) },
                            label = { Text(label, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp) },
                            modifier = Modifier.testTag("auto_save_debounce_$ms")
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onSaveDesign(liveDesign) },
                    modifier = Modifier.weight(1f).testTag("save_design_customization_button")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (hasUnsavedChanges) "Save Now*" else "Save Colors & Fonts")
                }
                if (hasUnsavedChanges) {
                    OutlinedButton(
                        onClick = onDiscardDesign,
                        modifier = Modifier.testTag("discard_design_customization_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Revert")
                    }
                }
            }
        }

        // 4 User-Fillable Empty Custom Color Preset Slots
        SovereignCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.BookmarkAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Your Custom Color Templates (4 Slots)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "All 4 slots start empty so you can craft and save your own personal color & font templates. Tap any saved slot to apply it immediately.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            CustomColorPresetsGrid(
                presets = customPresets,
                activeDesign = liveDesign,
                onSaveToSlot = { index, name -> onSaveCustomPreset(index, name, liveDesign) },
                onApplySlot = onApplyCustomPreset,
                onClearSlot = onClearCustomPreset
            )
        }

        // 5-Color Full-Spectrum Studio Card
        SovereignCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("5-Color Full-Spectrum Palette", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Select any of the 5 palette roles below, drag across the full-spectrum canvas or type any 6-digit hex, then tap Save Colors & Fonts.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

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
                    .height(160.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            val s = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            val v = 1f - (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                            emitHsv(latestHue, s, v)
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            val s = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            val v = 1f - (change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
                            emitHsv(latestHue, s, v)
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
                    .height(30.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(999.dp))
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            val h = (offset.x / size.width.toFloat()).coerceIn(0f, 1f) * 360f
                            emitHsv(h, latestSat, latestValue)
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            val h = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f) * 360f
                            emitHsv(h, latestSat, latestValue)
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
                        val stripped = raw.trim().uppercase().replace(Regex("[^#0-9A-F]"), "")
                        val formatted = if (stripped.startsWith("#")) stripped.take(7) else "#${stripped.take(6)}"
                        hexInput = formatted
                        if (Regex("^#[0-9A-F]{6}$").matches(formatted)) {
                            applyHexToSlot(formatted)
                        }
                    },
                    label = { Text("${slots[activeSlot].label} Hex (#RRGGBB)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("hex_color_input")
                )
            }
        }

        // Classic Times New Roman & Editorial Roman Serif Typography Studio (Default 11sp)
        SovereignCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.TextFields, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                Text("Roman & Editorial Serif Fonts (6 Bundled)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "All interface typography is uniformly scaled to ${liveDesign.fontSizeSp}sp (default 11sp). Tap a font to preview live, then save.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PlatformFontOption.entries.forEach { fontOpt ->
                    val selected = liveDesign.fontOption == fontOpt
                    Surface(
                        onClick = { onPreviewDesign(liveDesign.copy(fontOption = fontOpt)) },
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = fontOpt.displayName,
                                    fontFamily = fontFamilyFor(fontOpt),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = liveDesign.fontSizeSp.sp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = fontOpt.tagline,
                                    fontFamily = fontFamilyFor(fontOpt),
                                    fontSize = liveDesign.fontSizeSp.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Aa 11pt",
                                    fontFamily = fontFamilyFor(fontOpt),
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = liveDesign.fontSizeSp.sp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (selected) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = "Selected font",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Text("Uniform Platform Font Size", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(9, 10, 11, 12, 13, 14).forEach { spVal ->
                    FilterChip(
                        selected = liveDesign.fontSizeSp == spVal,
                        onClick = { onPreviewDesign(liveDesign.copy(fontSizeSp = spVal)) },
                        label = {
                            Text(
                                text = if (spVal == 11) "11sp (Default)" else "${spVal}sp",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp
                            )
                        },
                        modifier = Modifier.testTag("font_size_$spVal")
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Text("Interface Corner Geometry", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CornerStyleOption.entries.forEach { corner ->
                    FilterChip(
                        selected = liveDesign.cornerStyle == corner,
                        onClick = { onPreviewDesign(liveDesign.copy(cornerStyle = corner)) },
                        label = { Text(corner.displayName, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp) },
                        modifier = Modifier.testTag("corner_style_${corner.name}")
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Button(
                onClick = { onSaveDesign(liveDesign) },
                modifier = Modifier.fillMaxWidth().testTag("save_design_bottom_button")
            ) {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (hasUnsavedChanges) "Save All Colors & Fonts*" else "Save All Colors & Fonts")
            }
        }
    }
}

/**
 * Reusable 2x2 grid displaying the 4 empty / user-filled custom color preset slots.
 * Shared between Enterprise Design Studio and OMa Dashboard Controls.
 */
@Composable
fun CustomColorPresetsGrid(
    presets: List<CustomColorPresetSlot>,
    activeDesign: DesignCustomization,
    onSaveToSlot: (slotIndex: Int, name: String) -> Unit,
    onApplySlot: (CustomColorPresetSlot) -> Unit,
    onClearSlot: (slotIndex: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val normalizedSlots = remember(presets) {
        (0 until DesignCustomization.CUSTOM_PRESET_SLOT_COUNT).map { idx ->
            presets.find { it.slotIndex == idx } ?: CustomColorPresetSlot(slotIndex = idx)
        }
    }
    var namingSlotIndex by remember { mutableStateOf<Int?>(null) }
    var draftPresetName by remember { mutableStateOf("") }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        normalizedSlots.chunked(2).forEach { rowSlots ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowSlots.forEach { slot ->
                    val slotDesign = slot.design
                    val isCurrentlyActive = slotDesign != null &&
                        activeDesign.primaryHex.equals(slotDesign.primaryHex, ignoreCase = true) &&
                        activeDesign.canvasHex.equals(slotDesign.canvasHex, ignoreCase = true) &&
                        activeDesign.surfaceHex.equals(slotDesign.surfaceHex, ignoreCase = true) &&
                        activeDesign.fontOption == slotDesign.fontOption

                    Surface(
                        onClick = {
                            if (slotDesign != null) {
                                onApplySlot(slot)
                            } else {
                                draftPresetName = "Preset ${slot.slotIndex + 1}"
                                namingSlotIndex = slot.slotIndex
                            }
                        },
                        shape = MaterialTheme.shapes.medium,
                        color = slotDesign?.canvasColor ?: MaterialTheme.colorScheme.background,
                        border = BorderStroke(
                            width = if (isCurrentlyActive) 2.dp else 1.dp,
                            color = if (isCurrentlyActive) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_preset_slot_${slot.slotIndex}")
                    ) {
                        if (slotDesign == null) {
                            // Empty user-fillable slot
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Preset ${slot.slotIndex + 1}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "EMPTY",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "Tap to save your current colors & font here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                OutlinedButton(
                                    onClick = {
                                        draftPresetName = "Preset ${slot.slotIndex + 1}"
                                        namingSlotIndex = slot.slotIndex
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.fillMaxWidth().testTag("save_to_preset_slot_${slot.slotIndex}")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Save Current", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        } else {
                            // User-saved custom color preset slot
                            val ink = DesignCustomization.contrastingInkFor(slotDesign.canvasColor)
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = slot.displayTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { onClearSlot(slot.slotIndex) },
                                        modifier = Modifier.size(28.dp).testTag("clear_preset_slot_${slot.slotIndex}")
                                    ) {
                                        Icon(
                                            Icons.Default.DeleteOutline,
                                            contentDescription = "Clear preset slot ${slot.slotIndex + 1}",
                                            tint = ink.copy(alpha = 0.7f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    listOf(
                                        slotDesign.primaryColor,
                                        slotDesign.secondaryColor,
                                        slotDesign.canvasColor,
                                        slotDesign.surfaceColor,
                                        slotDesign.accentColor
                                    ).forEach { col ->
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .background(col)
                                                .border(0.75.dp, ink.copy(alpha = 0.45f), CircleShape)
                                        )
                                    }
                                }
                                Text(
                                    text = "${slotDesign.fontOption.displayName} · ${slotDesign.fontSizeSp}sp",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ink.copy(alpha = 0.8f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isCurrentlyActive) "ACTIVE" else "Tap to Apply",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isCurrentlyActive) slotDesign.primaryColor else ink.copy(alpha = 0.75f)
                                    )
                                    TextButton(
                                        onClick = {
                                            draftPresetName = slot.displayTitle
                                            namingSlotIndex = slot.slotIndex
                                        },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                    ) {
                                        Text("Update", style = MaterialTheme.typography.labelSmall, color = ink)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    namingSlotIndex?.let { targetIdx ->
        AlertDialog(
            onDismissRequest = { namingSlotIndex = null },
            title = { Text("Save to Preset Slot ${targetIdx + 1}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Store your current 5-color palette, ${activeDesign.fontOption.displayName} (${activeDesign.fontSizeSp}sp), and corner style into Slot ${targetIdx + 1}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = draftPresetName,
                        onValueChange = { draftPresetName = it },
                        label = { Text("Template Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("preset_name_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveToSlot(targetIdx, draftPresetName.trim().ifBlank { "Preset ${targetIdx + 1}" })
                        namingSlotIndex = null
                    },
                    modifier = Modifier.testTag("confirm_save_preset_button")
                ) {
                    Text("Save Template")
                }
            },
            dismissButton = {
                TextButton(onClick = { namingSlotIndex = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}
