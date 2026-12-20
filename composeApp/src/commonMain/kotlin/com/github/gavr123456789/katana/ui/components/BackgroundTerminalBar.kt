package com.github.gavr123456789.katana.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.github.gavr123456789.katana.TerminalSessionHandle
import com.github.gavr123456789.katana.ui.UiDimensions

@Composable
internal fun BackgroundTerminalBar(
    sessions: List<TerminalSessionHandle>,
    dimensions: UiDimensions,
    onOpen: (TerminalSessionHandle) -> Unit,
    onStop: (TerminalSessionHandle) -> Unit
) {
    AnimatedVisibility(
        visible = sessions.isNotEmpty(),
        enter = expandVertically(tween(250)),
        exit = shrinkVertically(tween(250))
    ) {
        Column(Modifier.fillMaxWidth()) {
            sessions.forEach { session ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(dimensions.headerButtonSize + dimensions.rowVerticalPadding * 2)
                        .clickable { onOpen(session) }
                        .padding(
                            start = dimensions.rowHorizontalPadding,
                            end = dimensions.rowHorizontalPadding / 2
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Terminal,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(end = dimensions.rowHorizontalPadding)
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = session.path,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = dimensions.headerTextSize
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = session.output.lastOrNull() ?: "waiting for output",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    PreviewHeaderIconButton(
                        tooltip = "Open terminal in a new tree",
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "Open terminal in a new tree",
                        dimensions = dimensions,
                        onClick = { onOpen(session) }
                    )
                    PreviewHeaderIconButton(
                        tooltip = "Stop background terminal",
                        icon = Icons.Filled.Close,
                        contentDescription = "Stop background terminal",
                        dimensions = dimensions,
                        onClick = { onStop(session) }
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}
