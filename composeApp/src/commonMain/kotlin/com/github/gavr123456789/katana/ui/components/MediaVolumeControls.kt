package com.github.gavr123456789.katana.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.gavr123456789.katana.ui.UiDimensions

@Composable
internal fun MediaVolumeControls(
    muted: Boolean,
    volume: Float,
    dimensions: UiDimensions,
    onToggleMute: () -> Unit,
    onVolumeChange: (Float) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val volumeSliderWidth by animateDpAsState(
        targetValue = if (expanded) 84.dp else 0.dp,
        label = "volume slider width"
    )
    Row(
        verticalAlignment = Alignment.CenterVertically
    ) {
        PreviewHeaderIconButton(
            tooltip = "Volume",
            icon = if (muted || volume <= 0f) Icons.AutoMirrored.Filled.VolumeOff
            else Icons.AutoMirrored.Filled.VolumeUp,
            contentDescription = "Volume",
            dimensions = dimensions,
            onSecondaryClick = onToggleMute,
            onClick = { expanded = !expanded }
        )
        if (volumeSliderWidth > 0.dp) {
            MediaSliderCanvas(
                value = if (muted) 0f else volume,
                modifier = Modifier.width(volumeSliderWidth).height(24.dp),
                trackInset = 6.dp,
                showThumb = true,
                onValueChange = onVolumeChange
            )
            Spacer(Modifier.width(6.dp))
        }
    }
}
