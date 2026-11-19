package com.example.ui.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.LayerType
import com.example.model.StudioLayer
import com.example.ui.theme.StudioBezelGray
import com.example.ui.theme.StudioCanvasWhite
import com.example.ui.theme.StudioChromeGray
import com.example.ui.theme.StudioCobalt
import com.example.ui.theme.StudioCobaltContainer
import com.example.ui.theme.StudioHairlineBorder
import com.example.ui.theme.StudioInkBlack
import com.example.ui.theme.StudioInkMuted
import com.example.ui.theme.StudioPanelLight
import com.example.ui.theme.StudioVermilion

/**
 * Docked side panel for Layer Management supporting adding/removing layers, toggling visibility,
 * selecting active drawing layers, and adjusting per-layer opacity sliders in a minimalist retro
 * studio aesthetic.
 */
@Composable
fun LayerManagementSidePanel(
    layers: List<StudioLayer>,
    selectedLayerId: String,
    onSelectLayer: (String) -> Unit,
    onAddLayer: (LayerType) -> Unit,
    onRemoveLayer: (String) -> Unit,
    onToggleVisibility: (String) -> Unit,
    onOpacityChange: (String, Float) -> Unit,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null
) {
    var addMenuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier
            .fillMaxHeight()
            .testTag("layer_management_side_panel"),
        color = StudioPanelLight,
        border = BorderStroke(1.dp, StudioHairlineBorder),
        shadowElevation = 2.dp
    ) {
        Column(modifier = Modifier.fillMaxHeight()) {
            // Classic Retro Window Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioChromeGray)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Layers,
                        contentDescription = "Layer Management",
                        tint = StudioCobalt,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Layers (${layers.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = StudioInkBlack,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (onClose != null) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(36.dp)
                            .testTag("layer_side_panel_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close Layer Management",
                            tint = StudioInkBlack,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            HorizontalDivider(color = StudioHairlineBorder)

            // Action Bar: Add Layer Menu + Quick New Raster Layer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioCanvasWhite)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    OutlinedButton(
                        onClick = { addMenuExpanded = true },
                        shape = MaterialTheme.shapes.extraSmall,
                        border = BorderStroke(1.dp, StudioCobalt),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .testTag("side_panel_add_layer_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Add Layer",
                            tint = StudioCobalt,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Add Layer",
                            style = MaterialTheme.typography.labelMedium,
                            color = StudioCobalt,
                            maxLines = 1
                        )
                    }

                    DropdownMenu(
                        expanded = addMenuExpanded,
                        onDismissRequest = { addMenuExpanded = false },
                        modifier = Modifier.background(StudioCanvasWhite)
                    ) {
                        LayerType.entries.forEach { layerType ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "New ${layerType.label} Layer",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StudioInkBlack
                                    )
                                },
                                onClick = {
                                    addMenuExpanded = false
                                    onAddLayer(layerType)
                                }
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = StudioBezelGray)

            // Layer Stack List
            if (layers.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No layers yet. Tap Add Layer to create one.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioInkMuted
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(layers, key = { it.id }) { layer ->
                        val isSelected = layer.id == selectedLayerId
                        val canDelete = layers.size > 1
                        LayerSidePanelCard(
                            layer = layer,
                            selected = isSelected,
                            canDelete = canDelete,
                            onSelect = { onSelectLayer(layer.id) },
                            onToggleVisibility = { onToggleVisibility(layer.id) },
                            onOpacityChange = { onOpacityChange(layer.id, it) },
                            onRemove = { onRemoveLayer(layer.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LayerSidePanelCard(
    layer: StudioLayer,
    selected: Boolean,
    canDelete: Boolean,
    onSelect: () -> Unit,
    onToggleVisibility: () -> Unit,
    onOpacityChange: (Float) -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        color = if (selected) StudioCobaltContainer else StudioCanvasWhite,
        border = BorderStroke(1.dp, if (selected) StudioCobalt else StudioHairlineBorder),
        shape = MaterialTheme.shapes.small,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect() }
            .testTag("side_panel_layer_card_${layer.id}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(26.dp)
                        .background(Color(layer.colorTagArgb), MaterialTheme.shapes.extraSmall)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = layer.name,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        color = StudioInkBlack,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${layer.type.label} • ${(layer.opacity * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (layer.visible) StudioInkMuted else StudioVermilion,
                        maxLines = 1
                    )
                }

                // Visibility Toggle (48dp touch target)
                IconButton(
                    onClick = onToggleVisibility,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(40.dp)
                        .testTag("side_panel_visibility_${layer.id}")
                ) {
                    Icon(
                        imageVector = if (layer.visible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                        contentDescription = if (layer.visible) "Hide ${layer.name}" else "Show ${layer.name}",
                        tint = if (layer.visible) StudioCobalt else StudioInkMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }

                // Remove Layer Button (48dp touch target)
                IconButton(
                    onClick = onRemove,
                    enabled = canDelete,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(40.dp)
                        .testTag("side_panel_remove_layer_${layer.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Remove ${layer.name}",
                        tint = if (canDelete) StudioVermilion else StudioBezelGray,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Per-layer Opacity Slider
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Opacity",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioInkMuted
                )
                Slider(
                    value = layer.opacity,
                    onValueChange = onOpacityChange,
                    valueRange = 0f..1f,
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp)
                        .testTag("side_panel_opacity_${layer.id}"),
                    colors = SliderDefaults.colors(
                        thumbColor = StudioCobalt,
                        activeTrackColor = StudioCobalt,
                        inactiveTrackColor = StudioBezelGray
                    )
                )
            }
        }
    }
}
