package com.example.ui.canvas

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.StudioBezelGray
import com.example.ui.theme.StudioCanvasWhite
import com.example.ui.theme.StudioCobalt
import com.example.ui.theme.StudioCobaltContainer
import com.example.ui.theme.StudioHairlineBorder
import com.example.ui.theme.StudioInkBlack
import com.example.ui.theme.StudioInkMuted
import com.example.ui.theme.StudioPanelLight
import com.example.ui.theme.StudioVermilion

@Composable
internal fun ColorSwatchFloatingPanel(
    activeColorArgb: Long,
    isEraserActive: Boolean,
    savedSwatches: List<Long>,
    onSelectColor: (Long) -> Unit,
    onSaveCustomSwatch: (Long) -> Unit,
    onRemoveCustomSwatch: (Long) -> Unit,
    panelWidth: Dp,
    modifier: Modifier = Modifier
) {
    var editMode by remember { mutableStateOf(false) }
    var showHexDialog by remember { mutableStateOf(false) }

    val initialHsv = remember {
        FloatArray(3).also {
            AndroidColor.colorToHSV((activeColorArgb and 0xFFFFFFFFL).toInt(), it)
        }
    }
    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember { mutableFloatStateOf(initialHsv[1]) }
    var brightness by remember { mutableFloatStateOf(initialHsv[2]) }
    var lastEmittedArgb by remember { mutableLongStateOf(activeColorArgb or 0xFF000000L) }

    LaunchedEffect(activeColorArgb) {
        val normalized = activeColorArgb or 0xFF000000L
        if (normalized != lastEmittedArgb) {
            val hsv = FloatArray(3)
            AndroidColor.colorToHSV((normalized and 0xFFFFFFFFL).toInt(), hsv)
            if (hsv[1] > 0.01f && hsv[2] > 0.01f) {
                hue = hsv[0]
            }
            saturation = hsv[1]
            brightness = hsv[2]
            lastEmittedArgb = normalized
        }
    }

    LaunchedEffect(savedSwatches.size) {
        if (savedSwatches.size <= 1) {
            editMode = false
        }
    }

    val mixedArgb = remember(hue, saturation, brightness) {
        hsvToArgbLong(hue, saturation, brightness)
    }
    val activeHex = remember(activeColorArgb) {
        formatRgbHex(activeColorArgb)
    }
    val mixedHex = remember(mixedArgb) {
        formatRgbHex(mixedArgb)
    }
    val isMixedAlreadySaved = (mixedArgb or 0xFF000000L) in savedSwatches

    Box(
        modifier = modifier
            .width(panelWidth)
            .drawBehind {
                drawRoundRect(
                    color = Color(0x55111318),
                    topLeft = Offset(3.dp.toPx(), 3.dp.toPx()),
                    size = size,
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }
            .testTag("color_swatch_panel")
    ) {
        Surface(
            color = StudioPanelLight,
            border = BorderStroke(1.dp, StudioInkBlack),
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                // Retro Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioBezelGray)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Swatches",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = StudioInkBlack,
                        maxLines = 1
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            color = StudioCanvasWhite,
                            border = BorderStroke(1.dp, StudioHairlineBorder),
                            shape = RoundedCornerShape(2.dp),
                            modifier = Modifier
                                .clickable { showHexDialog = true }
                                .testTag("color_swatch_hex_pill")
                        ) {
                            Text(
                                text = activeHex,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = StudioInkBlack,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                maxLines = 1
                            )
                        }
                        if (savedSwatches.size > 1) {
                            Surface(
                                color = if (editMode) StudioVermilion else StudioCanvasWhite,
                                border = BorderStroke(
                                    1.dp,
                                    if (editMode) StudioVermilion else StudioHairlineBorder
                                ),
                                shape = RoundedCornerShape(2.dp),
                                modifier = Modifier
                                    .size(20.dp)
                                    .clickable { editMode = !editMode }
                                    .testTag("color_swatch_edit_btn")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (editMode) Icons.Filled.Check else Icons.Outlined.DeleteOutline,
                                        contentDescription = if (editMode) "Done editing swatches" else "Remove saved swatches",
                                        tint = if (editMode) StudioCanvasWhite else StudioInkMuted,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(color = StudioInkBlack, thickness = 1.dp)

                Column(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Saved Swatches Grid (4 per row)
                    val rows = savedSwatches.chunked(4)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        var globalIdx = 0
                        rows.forEach { rowColors ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                rowColors.forEach { argb ->
                                    val idx = globalIdx++
                                    val isSelected = !isEraserActive &&
                                        (activeColorArgb or 0xFF000000L) == (argb or 0xFF000000L)
                                    val canDelete = editMode && savedSwatches.size > 1
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(26.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(Color(argb))
                                            .border(
                                                width = if (isSelected) 2.dp else 1.dp,
                                                color = when {
                                                    canDelete -> StudioVermilion
                                                    isSelected -> StudioCobalt
                                                    else -> StudioHairlineBorder
                                                },
                                                shape = RoundedCornerShape(3.dp)
                                            )
                                            .then(
                                                if (isSelected) {
                                                    Modifier
                                                        .padding(2.dp)
                                                        .border(1.dp, StudioCanvasWhite, RoundedCornerShape(2.dp))
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .clickable {
                                                if (canDelete) {
                                                    onRemoveCustomSwatch(argb)
                                                } else {
                                                    lastEmittedArgb = argb or 0xFF000000L
                                                    val hsv = FloatArray(3)
                                                    AndroidColor.colorToHSV((lastEmittedArgb and 0xFFFFFFFFL).toInt(), hsv)
                                                    if (hsv[1] > 0.01f && hsv[2] > 0.01f) {
                                                        hue = hsv[0]
                                                    }
                                                    saturation = hsv[1]
                                                    brightness = hsv[2]
                                                    onSelectColor(argb)
                                                }
                                            }
                                            .testTag("color_swatch_$idx"),
                                        contentAlignment = Alignment.TopEnd
                                    ) {
                                        if (canDelete) {
                                            Box(
                                                modifier = Modifier
                                                    .padding(2.dp)
                                                    .size(11.dp)
                                                    .clip(CircleShape)
                                                    .background(StudioVermilion),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Close,
                                                    contentDescription = "Remove swatch",
                                                    tint = StudioCanvasWhite,
                                                    modifier = Modifier.size(8.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                // Keep grid aligned if last row has < 4 items
                                repeat(4 - rowColors.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = StudioHairlineBorder)

                    // Inline HSB Custom Color Mixer
                    SpectrumBarSlider(
                        label = "Hue",
                        value = hue,
                        valueRange = 0f..360f,
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Red,
                                Color.Yellow,
                                Color.Green,
                                Color.Cyan,
                                Color.Blue,
                                Color.Magenta,
                                Color.Red
                            )
                        ),
                        tag = "color_mixer_hue_slider",
                        onValueChange = { newHue ->
                            hue = newHue
                            val nextArgb = hsvToArgbLong(newHue, saturation, brightness)
                            lastEmittedArgb = nextArgb
                            onSelectColor(nextArgb)
                        }
                    )

                    val pureHueColor = remember(hue, brightness) {
                        Color(hsvToArgbLong(hue, 1f, brightness.coerceAtLeast(0.25f)))
                    }
                    val grayAtValue = remember(brightness) {
                        Color(hsvToArgbLong(hue, 0f, brightness.coerceAtLeast(0.25f)))
                    }
                    SpectrumBarSlider(
                        label = "Sat",
                        value = saturation,
                        valueRange = 0f..1f,
                        brush = Brush.horizontalGradient(listOf(grayAtValue, pureHueColor)),
                        tag = "color_mixer_sat_slider",
                        onValueChange = { newSat ->
                            saturation = newSat
                            val nextArgb = hsvToArgbLong(hue, newSat, brightness)
                            lastEmittedArgb = nextArgb
                            onSelectColor(nextArgb)
                        }
                    )

                    val fullValColor = remember(hue, saturation) {
                        Color(hsvToArgbLong(hue, saturation, 1f))
                    }
                    SpectrumBarSlider(
                        label = "Val",
                        value = brightness,
                        valueRange = 0f..1f,
                        brush = Brush.horizontalGradient(listOf(Color.Black, fullValColor)),
                        tag = "color_mixer_val_slider",
                        onValueChange = { newVal ->
                            brightness = newVal
                            val nextArgb = hsvToArgbLong(hue, saturation, newVal)
                            lastEmittedArgb = nextArgb
                            onSelectColor(nextArgb)
                        }
                    )

                    // Preview + Save Custom Swatch Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color(mixedArgb))
                                .border(1.dp, StudioInkBlack, RoundedCornerShape(3.dp))
                                .clickable {
                                    lastEmittedArgb = mixedArgb
                                    onSelectColor(mixedArgb)
                                }
                                .testTag("color_mixer_preview")
                        )
                        Button(
                            onClick = {
                                lastEmittedArgb = mixedArgb
                                onSaveCustomSwatch(mixedArgb)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isMixedAlreadySaved) StudioCobaltContainer else StudioCobalt,
                                contentColor = if (isMixedAlreadySaved) StudioCobalt else StudioCanvasWhite
                            ),
                            shape = RoundedCornerShape(3.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(30.dp)
                                .testTag("color_swatch_save_btn")
                        ) {
                            Icon(
                                imageVector = if (isMixedAlreadySaved) Icons.Filled.Check else Icons.Filled.Add,
                                contentDescription = "Save custom color swatch",
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isMixedAlreadySaved) "Saved" else "Save",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }

    if (showHexDialog) {
        HexColorEntryDialog(
            initialHex = mixedHex,
            onApply = { parsed ->
                lastEmittedArgb = parsed
                val hsv = FloatArray(3)
                AndroidColor.colorToHSV((parsed and 0xFFFFFFFFL).toInt(), hsv)
                if (hsv[1] > 0.01f && hsv[2] > 0.01f) hue = hsv[0]
                saturation = hsv[1]
                brightness = hsv[2]
                onSelectColor(parsed)
                showHexDialog = false
            },
            onSave = { parsed ->
                lastEmittedArgb = parsed
                val hsv = FloatArray(3)
                AndroidColor.colorToHSV((parsed and 0xFFFFFFFFL).toInt(), hsv)
                if (hsv[1] > 0.01f && hsv[2] > 0.01f) hue = hsv[0]
                saturation = hsv[1]
                brightness = hsv[2]
                onSaveCustomSwatch(parsed)
                showHexDialog = false
            },
            onDismiss = { showHexDialog = false }
        )
    }
}

@Composable
private fun SpectrumBarSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    brush: Brush,
    tag: String,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = StudioInkMuted
            )
            Text(
                text = if (valueRange.endInclusive > 10f) "${value.toInt()}°" else "${(value * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = StudioInkBlack,
                fontWeight = FontWeight.SemiBold
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(brush)
                    .border(1.dp, StudioHairlineBorder, RoundedCornerShape(4.dp))
            )
            Slider(
                value = value.coerceIn(valueRange.start, valueRange.endInclusive),
                onValueChange = onValueChange,
                valueRange = valueRange,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .testTag(tag),
                colors = SliderDefaults.colors(
                    thumbColor = StudioCanvasWhite,
                    activeTrackColor = Color.Transparent,
                    inactiveTrackColor = Color.Transparent
                )
            )
        }
    }
}

@Composable
private fun HexColorEntryDialog(
    initialHex: String,
    onApply: (Long) -> Unit,
    onSave: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var hexInput by remember { mutableStateOf(initialHex.removePrefix("#")) }
    val parsedColor = remember(hexInput) { parseHexColorOrNull(hexInput) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioPanelLight,
        title = {
            Text(
                text = "Custom Hex Color",
                style = MaterialTheme.typography.titleSmall,
                color = StudioInkBlack
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(parsedColor?.let { Color(it) } ?: StudioBezelGray)
                            .border(1.dp, StudioInkBlack, RoundedCornerShape(4.dp))
                    )
                    OutlinedTextField(
                        value = hexInput,
                        onValueChange = { raw ->
                            val clean = raw.uppercase().filter { it in '0'..'9' || it in 'A'..'F' }.take(6)
                            hexInput = clean
                        },
                        label = { Text("RRGGBB") },
                        prefix = { Text("#") },
                        singleLine = true,
                        isError = parsedColor == null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("hex_color_input")
                    )
                }
                if (parsedColor == null) {
                    Text(
                        text = "Enter a 6-digit hex code (e.g. 2563EB)",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioVermilion
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = parsedColor != null,
                onClick = { parsedColor?.let(onSave) },
                colors = ButtonDefaults.buttonColors(containerColor = StudioCobalt)
            ) {
                Text("Save Swatch")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
                OutlinedButton(
                    enabled = parsedColor != null,
                    onClick = { parsedColor?.let(onApply) }
                ) {
                    Text("Use")
                }
            }
        }
    )
}

internal fun hsvToArgbLong(hue: Float, saturation: Float, value: Float): Long {
    val intColor = AndroidColor.HSVToColor(
        floatArrayOf(
            hue.coerceIn(0f, 360f),
            saturation.coerceIn(0f, 1f),
            value.coerceIn(0f, 1f)
        )
    )
    return (intColor.toLong() and 0xFFFFFFFFL) or 0xFF000000L
}

internal fun formatRgbHex(argb: Long): String =
    String.format("#%06X", (argb and 0xFFFFFFL).toInt())

internal fun parseHexColorOrNull(input: String): Long? {
    val clean = input.trim().removePrefix("#")
    if (clean.length != 6) return null
    val rgb = clean.toLongOrNull(16) ?: return null
    return rgb or 0xFF000000L
}
