package com.example.ui.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.LayerType
import com.example.ui.theme.KeyframeDiamond
import com.example.ui.theme.PlayheadRed
import com.example.ui.theme.StudioBezelGray
import com.example.ui.theme.StudioCanvasWhite
import com.example.ui.theme.StudioChromeGray
import com.example.ui.theme.StudioCobalt
import com.example.ui.theme.StudioCobaltContainer
import com.example.ui.theme.StudioHairlineBorder
import com.example.ui.theme.StudioInkBlack
import com.example.ui.theme.StudioInkMuted
import com.example.ui.theme.StudioPanelLight
import com.example.viewmodel.WorkspaceUiState

@Composable
fun TimelineDock(
    state: WorkspaceUiState,
    onSeekFrame: (Int) -> Unit,
    onTogglePlay: () -> Unit,
    onInsertFrame: () -> Unit,
    onDuplicateFrame: () -> Unit,
    onDeleteFrame: () -> Unit,
    onCycleFps: () -> Unit,
    onToggleOnion: () -> Unit,
    onToggleKeyframe: (String, String) -> Unit,
    onPlay: () -> Unit = { if (!state.isPlaying) onTogglePlay() },
    onPause: () -> Unit = { if (state.isPlaying) onTogglePlay() },
    onPreviousFrame: () -> Unit = { onSeekFrame(state.currentFrame - 1) },
    onNextFrame: () -> Unit = { onSeekFrame(state.currentFrame + 1) },
    modifier: Modifier = Modifier
) {
    val frameScroll = rememberScrollState()

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = StudioPanelLight,
        border = BorderStroke(1.dp, StudioHairlineBorder)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Timeline Frame & Onion-Skin Editing Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioChromeGray)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "TIMELINE",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioInkMuted,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "F %03d / %03d".format(state.currentFrame + 1, state.frameCount),
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioInkBlack
                )

                Surface(
                    color = StudioCanvasWhite,
                    border = BorderStroke(1.dp, StudioHairlineBorder),
                    shape = MaterialTheme.shapes.extraSmall,
                    modifier = Modifier
                        .clickable { onCycleFps() }
                        .testTag("fps_cycle_btn")
                ) {
                    Text(
                        text = "${state.fps} FPS",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioCobalt,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }

                Surface(
                    color = if (state.onionSkin.enabled) StudioCobaltContainer else StudioCanvasWhite,
                    border = BorderStroke(1.dp, if (state.onionSkin.enabled) StudioCobalt else StudioHairlineBorder),
                    shape = MaterialTheme.shapes.extraSmall,
                    modifier = Modifier
                        .clickable { onToggleOnion() }
                        .testTag("onion_skin_toggle")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Filled.Layers, contentDescription = null, modifier = Modifier.size(14.dp), tint = StudioCobalt)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Onion", style = MaterialTheme.typography.labelSmall, color = StudioInkBlack)
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))
                TransportBtn(Icons.Filled.Add, "Insert Frame", "insert_frame_btn") { onInsertFrame() }
                TransportBtn(Icons.Filled.ContentCopy, "Duplicate Frame", "duplicate_frame_btn") { onDuplicateFrame() }
                TransportBtn(Icons.Filled.Delete, "Delete Frame", "delete_frame_btn") { onDeleteFrame() }
            }

            HorizontalDivider(color = StudioHairlineBorder)

            // Multi-Track Timeline Grid (Layer Tracks + Keyframe Sub-Timelines + NLE Video/Audio bars)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(114.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // Frame Number Ruler Row
                Row(modifier = Modifier.fillMaxWidth().background(StudioChromeGray)) {
                    Box(
                        modifier = Modifier
                            .width(126.dp)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("LAYERS / MARKERS", style = MaterialTheme.typography.labelSmall, color = StudioInkMuted)
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(frameScroll)
                    ) {
                        for (f in 0 until state.frameCount) {
                            val isCurrent = f == state.currentFrame
                            Box(
                                modifier = Modifier
                                    .width(26.dp)
                                    .height(24.dp)
                                    .background(if (isCurrent) PlayheadRed else Color.Transparent)
                                    .border(0.5.dp, StudioBezelGray)
                                    .clickable { onSeekFrame(f) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${f + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isCurrent) StudioCanvasWhite else StudioInkBlack,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }

                // Per-layer Cel + Keyframe Sub-Timeline Rows
                state.layers.forEach { layer ->
                    val isSelected = layer.id == state.selectedLayerId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isSelected) StudioCobaltContainer.copy(alpha = 0.45f) else StudioCanvasWhite)
                            .border(0.5.dp, StudioBezelGray),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .width(126.dp)
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(Color(layer.colorTagArgb), MaterialTheme.shapes.extraSmall)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = layer.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioInkBlack,
                                maxLines = 1,
                                modifier = Modifier.weight(1f)
                            )
                            // Keyframe toggle diamond for active frame
                            val hasKey = state.currentFrame in layer.keyframeTracks.transformFrames
                            Text(
                                text = if (hasKey) "◆" else "◇",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (hasKey) KeyframeDiamond else StudioInkMuted,
                                modifier = Modifier
                                    .clickable { onToggleKeyframe(layer.id, "transform") }
                                    .padding(horizontal = 4.dp)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(frameScroll)
                        ) {
                            for (f in 0 until state.frameCount) {
                                val isCurrent = f == state.currentFrame
                                val hasStrokes = state.strokes.any { it.layerId == layer.id && it.frameIndex == f }
                                val hasVideo = layer.type == LayerType.VIDEO && state.videoFrames.containsKey(f)
                                val hasKey = f in layer.keyframeTracks.transformFrames || f in layer.keyframeTracks.opacityFrames

                                Box(
                                    modifier = Modifier
                                        .width(26.dp)
                                        .height(26.dp)
                                        .background(
                                            when {
                                                isCurrent -> PlayheadRed.copy(alpha = 0.16f)
                                                hasVideo -> Color(0xFFFDE68A)
                                                layer.type == LayerType.AUDIO -> Color(0xFFEDE9FE)
                                                hasStrokes -> StudioCobaltContainer
                                                else -> Color.Transparent
                                            }
                                        )
                                        .border(0.5.dp, if (isCurrent) PlayheadRed else StudioBezelGray)
                                        .clickable { onSeekFrame(f) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    when {
                                        hasKey && (hasStrokes || layer.type != LayerType.RASTER) -> {
                                            Text("◆", style = MaterialTheme.typography.labelSmall, color = KeyframeDiamond)
                                        }
                                        hasStrokes -> {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .background(StudioInkBlack, MaterialTheme.shapes.extraSmall)
                                            )
                                        }
                                        layer.type == LayerType.AUDIO -> {
                                            Box(
                                                modifier = Modifier
                                                    .width(3.dp)
                                                    .height(((f % 4) * 4 + 6).dp)
                                                    .background(Color(0xFF7C3AED))
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = StudioHairlineBorder)

            // Dedicated Playback Control Bar below the timeline
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioChromeGray)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag("playback_control_bar"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PlaybackActionButton(
                    icon = Icons.Filled.SkipPrevious,
                    label = "Prev",
                    contentDescription = "Previous Frame",
                    selected = false,
                    enabled = state.currentFrame > 0,
                    activeColor = StudioCobalt,
                    tag = "prev_frame_btn",
                    onClick = onPreviousFrame
                )
                PlaybackActionButton(
                    icon = Icons.Filled.PlayArrow,
                    label = "Play",
                    contentDescription = "Play",
                    selected = state.isPlaying,
                    enabled = !state.isPlaying,
                    activeColor = StudioCobalt,
                    tag = "play_btn",
                    onClick = onPlay
                )
                PlaybackActionButton(
                    icon = Icons.Filled.Pause,
                    label = "Pause",
                    contentDescription = "Pause",
                    selected = !state.isPlaying,
                    enabled = state.isPlaying,
                    activeColor = PlayheadRed,
                    tag = "pause_btn",
                    onClick = onPause
                )
                PlaybackActionButton(
                    icon = Icons.Filled.SkipNext,
                    label = "Next",
                    contentDescription = "Next Frame",
                    selected = false,
                    enabled = state.currentFrame < state.frameCount - 1,
                    activeColor = StudioCobalt,
                    tag = "next_frame_btn",
                    onClick = onNextFrame
                )

                Spacer(modifier = Modifier.width(6.dp))

                Surface(
                    color = StudioCanvasWhite,
                    border = BorderStroke(1.dp, StudioHairlineBorder),
                    shape = RoundedCornerShape(3.dp),
                    modifier = Modifier.testTag("playback_frame_readout")
                ) {
                    Text(
                        text = "Frame ${state.currentFrame + 1} / ${state.frameCount} • ${state.fps} fps",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioInkBlack,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaybackActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    contentDescription: String,
    selected: Boolean,
    enabled: Boolean,
    activeColor: Color,
    tag: String,
    onClick: () -> Unit
) {
    val bgColor = when {
        selected -> activeColor
        enabled -> StudioCanvasWhite
        else -> StudioPanelLight
    }
    val borderColor = when {
        selected -> activeColor
        enabled -> StudioHairlineBorder
        else -> StudioBezelGray
    }
    val contentTint = when {
        selected -> StudioCanvasWhite
        enabled -> StudioInkBlack
        else -> StudioInkMuted
    }
    Surface(
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        shape = RoundedCornerShape(3.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(40.dp)
            .clickable(enabled = enabled) { onClick() }
            .testTag(tag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = contentTint,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentTint,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun TransportBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        color = StudioCanvasWhite,
        border = BorderStroke(1.dp, StudioHairlineBorder),
        shape = MaterialTheme.shapes.extraSmall,
        modifier = Modifier
            .size(32.dp)
            .clickable { onClick() }
            .testTag(tag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = desc, tint = StudioInkBlack, modifier = Modifier.size(16.dp))
        }
    }
}
