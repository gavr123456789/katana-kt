package com.github.gavr123456789.katana.ui.components

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TooltipState
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.foundation.MutatePriority
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WithTooltip(
    text: String,
    content: @Composable () -> Unit
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(text) } },
        state = rememberDelayedTooltipState(),
        content = content
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun rememberDelayedTooltipState(): TooltipState {
    val tooltipState = rememberTooltipState(isPersistent = true)
    return remember(tooltipState) {
        object : TooltipState by tooltipState {
            private var dismissGeneration = 0

            override suspend fun show(mutatePriority: MutatePriority) {
                val requestGeneration = dismissGeneration
                if (mutatePriority == MutatePriority.UserInput) delay(1_000L)
                if (requestGeneration == dismissGeneration) {
                    tooltipState.show(mutatePriority)
                }
            }

            override fun dismiss() {
                dismissGeneration += 1
                tooltipState.dismiss()
            }

            override fun onDispose() {
                dismissGeneration += 1
                tooltipState.onDispose()
            }
        }
    }
}
