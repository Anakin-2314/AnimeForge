package com.example.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.AspectGuide
import com.example.data.CelPreset
import com.example.data.EXTRA_CAMERA_MOVES
import com.example.data.PerformanceTier
import com.example.ui.StudioUiState

@Composable
fun StudioUpgradesSheetContent(
    state: StudioUiState,
    onSelectPerformanceTier: (PerformanceTier) -> Unit,
    onSelectCelPreset: (CelPreset) -> Unit,
    onSelectAspectGuide: (AspectGuide) -> Unit,
    onToggleAxis180: () -> Unit,
    onToggleActingLayer: (String) -> Unit,
    onRunCameraMove: (String, String) -> Unit,
    onShareLatestExport: () -> Unit,
    onLockStudio: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 580.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                Column {
                    Text("Studio Controls & Upgrades", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "RAM ${String.format("%.1f", state.detectedRamGb)} GB • Offline 3D-to-2D Engine",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = "Close studio controls")
            }
        }

        // Round A: Aspect Guides & 180° Axis
        SectionTitle("Camera Guides & 180° Axis (Round A)")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AspectGuide.entries.forEach { guide ->
                FilterChip(
                    selected = state.aspectGuide == guide,
                    onClick = { onSelectAspectGuide(guide) },
                    label = { Text(guide.label) }
                )
            }
        }
        ToggleRow(
            title = "180° Rule Axis & Safe Area",
            subtitle = "Shows horizontal eyeline axis across the live frame",
            checked = state.showAxis180,
            onCheckedChange = { onToggleAxis180() }
        )

        // Round A: Extra Camera Moves (27 built-in + 6 new moves)
        SectionTitle("Movie Camera Moves (27+ Built-in + 6 New)")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EXTRA_CAMERA_MOVES.forEach { mv ->
                OutlinedButton(
                    onClick = { onRunCameraMove(mv.key, mv.label) },
                    modifier = Modifier.testTag("cam_move_${mv.key}")
                ) {
                    Text("${mv.label} · ${mv.tag}")
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        // Round D: Cel Look-Dev Presets
        SectionTitle("Cel Look-Dev Presets (Round D)")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CelPreset.entries.forEach { preset ->
                FilterChip(
                    selected = state.celPreset == preset,
                    onClick = { onSelectCelPreset(preset) },
                    label = { Text(preset.label) }
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        // Round B: Acting Layers
        SectionTitle("Acting Layers (Round B)")
        ToggleRow(
            title = "Breathing Layer",
            subtitle = "Subtle idle chest rise on top of held poses",
            checked = state.breathingLayer,
            onCheckedChange = { onToggleActingLayer("breathing") }
        )
        ToggleRow(
            title = "Auto Blink Layer",
            subtitle = "Natural anime blink cadence while posing",
            checked = state.blinkLayer,
            onCheckedChange = { onToggleActingLayer("blinks") }
        )
        ToggleRow(
            title = "Weight Shift",
            subtitle = "Gentle hip/shoulder drift for dialogue holds",
            checked = state.weightShiftLayer,
            onCheckedChange = { onToggleActingLayer("weightShift") }
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        // Part 1: Performance Tier
        SectionTitle("Device Performance Tier")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PerformanceTier.entries.forEach { tier ->
                FilterChip(
                    selected = state.performanceTier == tier,
                    onClick = { onSelectPerformanceTier(tier) },
                    label = { Text(tier.label) }
                )
            }
        }
        Text(
            state.performanceTier.summary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (state.latestExport != null) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f), MaterialTheme.shapes.medium)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Last Export Ready", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${state.latestExport.fileName}\n${state.latestExport.location}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(onClick = onShareLatestExport) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share")
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        OutlinedButton(
            onClick = onLockStudio,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("lock_studio_button")
        ) {
            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Lock Studio")
        }

        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.secondary
    )
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
