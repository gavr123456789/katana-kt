package com.github.gavr123456789.katana.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.serialization.Serializable

// editable themes are stored in settings json
@Serializable
data class ThemeDefinition(
    val id: String,
    val label: String,
    val isDark: Boolean,
    val colors: Map<String, String>
) {
    fun color(role: String): Color = parseHexColor(colors[role]) ?: Color.White

    fun toColorScheme(): ColorScheme {
        val base = if (isDark) androidx.compose.material3.darkColorScheme() else androidx.compose.material3.lightColorScheme()
        return base.copy(
            primary = color("primary"),
            onPrimary = color("onPrimary"),
            primaryContainer = color("primaryContainer"),
            onPrimaryContainer = color("onPrimaryContainer"),
            secondary = color("secondary"),
            onSecondary = color("onSecondary"),
            background = color("background"),
            onBackground = color("onBackground"),
            surface = color("surface"),
            onSurface = color("onSurface"),
            surfaceVariant = color("surfaceVariant"),
            onSurfaceVariant = color("onSurfaceVariant"),
            error = color("error"),
            onError = color("onError"),
            inverseSurface = color("inverseSurface"),
            inverseOnSurface = color("inverseOnSurface"),
            inversePrimary = color("inversePrimary")
        )
    }

    companion object {
        val colorRoles = listOf(
            "primary",
            "onPrimary",
            "primaryContainer",
            "onPrimaryContainer",
            "secondary",
            "onSecondary",
            "background",
            "onBackground",
            "surface",
            "onSurface",
            "surfaceVariant",
            "onSurfaceVariant",
            "error",
            "onError",
            "inverseSurface",
            "inverseOnSurface",
            "inversePrimary"
        )

        fun defaults(): List<ThemeDefinition> = defaultThemeSpecs.map { spec ->
            ThemeDefinition(spec.id, spec.label, spec.isDark, colorRoles.zip(spec.hex).toMap())
        }

        private data class ThemeSpec(val id: String, val label: String, val isDark: Boolean, val hex: List<String>)

        // one hex value per role in colorRoles order
        private val defaultThemeSpecs = listOf(
            ThemeSpec("katana_orange", "Katana orange", true, listOf(
                "F2A65A", "141414", "2B2B2B", "FFE3C4", "B0B0B0", "141414",
                "1E1E1E", "EAEAEA", "2A2A2A", "EAEAEA", "303030", "D0D0D0",
                "E57373", "2A0000", "3A3A3A", "EAEAEA", "F2A65A"
            )),
            ThemeSpec("light_macos", "Light", false, listOf(
                "007AFF", "FFFFFF", "D8E7FA", "0B3D70", "8E8E93", "FFFFFF",
                "ECECEC", "1D1D1F", "FAFAFA", "1D1D1F", "E4E4E6", "55555A",
                "D32F2F", "FFFFFF", "3A3A3C", "F2F2F2", "6FB1FF"
            )),
            ThemeSpec("dark_macos", "Dark", true, listOf(
                "0A84FF", "FFFFFF", "2C3B4E", "A9D2FF", "98989D", "1E1E20",
                "1E1E20", "E8E8EA", "262628", "E8E8EA", "2E2E30", "A8A8AC",
                "FF6B6B", "2A0000", "E8E8EA", "1E1E20", "0A84FF"
            )),
            ThemeSpec("solarized_light", "Solarized light", false, listOf(
                "268BD2", "FDF6E3", "D8EAF3", "073642", "6C71C4", "FDF6E3",
                "FDF6E3", "657B83", "EEE8D5", "657B83", "E4DDC8", "586E75",
                "DC322F", "FDF6E3", "073642", "EEE8D5", "268BD2"
            )),
            ThemeSpec("solarized_dark", "Solarized dark", true, listOf(
                "268BD2", "002B36", "0A3A4D", "C4E3F5", "859900", "002B36",
                "002B36", "93A1A1", "073642", "93A1A1", "0B4452", "839496",
                "DC322F", "FDF6E3", "EEE8D5", "073642", "268BD2"
            )),
            ThemeSpec("gruvbox_dark", "Gruvbox dark", true, listOf(
                "FE8019", "282828", "504945", "FABD2F", "8EC07C", "282828",
                "282828", "EBDBB2", "3C3836", "EBDBB2", "45403D", "BDAE93",
                "FB4934", "282828", "EBDBB2", "282828", "FE8019"
            )),
            ThemeSpec("nord", "Nord", true, listOf(
                "88C0D0", "2E3440", "4C566A", "ECEFF4", "A3BE8C", "2E3440",
                "2E3440", "E5E9F0", "3B4252", "E5E9F0", "434C5E", "D8DEE9",
                "BF616A", "ECEFF4", "ECEFF4", "2E3440", "88C0D0"
            ))
        )

    }
}

// accepts rgb and argb hex forms
fun parseHexColor(value: String?): Color? {
    val text = value?.trim() ?: return null
    if (text.isEmpty()) return null
    val body = if (text.startsWith("#")) text.substring(1) else text
    if (body.length != 6 && body.length != 8) return null
    if (body.any { it !in "0123456789abcdefABCDEF" }) return null
    val argb = if (body.length == 6) 0xFF000000L or (body.toLong(16)) else body.toLong(16)
    return Color(argb.toInt())
}

@Composable
fun ThemeListDialog(
    themes: List<ThemeDefinition>,
    selectedThemeId: String,
    onSelect: (ThemeDefinition) -> Unit,
    onEdit: (ThemeDefinition) -> Unit,
    onCreate: () -> Unit,
    onClose: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Theme") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                themes.forEach { theme ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = { onSelect(theme) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = if (theme.id == selectedThemeId) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    Color.Transparent
                                }
                            )
                            Spacer(Modifier.size(10.dp))
                            Text(theme.label)
                        }
                        IconButton(onClick = { onEdit(theme) }) {
                            Icon(
                                Icons.Filled.Edit,
                                contentDescription = "Edit theme ${theme.label}",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                TextButton(
                    onClick = onCreate,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(10.dp))
                    Text("New theme")
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onClose) {
                Text("Close")
            }
        }
    )
}

@Composable
fun ThemeEditorDialog(
    theme: ThemeDefinition,
    canDelete: Boolean,
    onSave: (ThemeDefinition) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit
) {
    var label by remember(theme.id) { mutableStateOf(theme.label) }
    var isDark by remember(theme.id) { mutableStateOf(theme.isDark) }
    var colors by remember(theme.id) { mutableStateOf(theme.colors) }

    val labelValid = label.isNotBlank()
    val colorsValid = colors.values.all { parseHexColor(it) != null }
    val canSave = labelValid && colorsValid

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Edit theme") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Name") },
                    singleLine = true,
                    isError = !labelValid,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Dark scheme", modifier = Modifier.weight(1f))
                    Switch(checked = isDark, onCheckedChange = { isDark = it })
                }
                ThemeDefinition.colorRoles.forEach { role ->
                    OutlinedTextField(
                        value = colors[role].orEmpty(),
                        onValueChange = { next -> colors = colors + (role to next) },
                        label = { Text(role) },
                        singleLine = true,
                        isError = parseHexColor(colors[role]) == null,
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .padding(start = 12.dp)
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(parseHexColor(colors[role]) ?: Color.Transparent)
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (!colorsValid) {
                    Text(
                        "colors must use hex like aabbcc",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    onSave(
                        theme.copy(
                            label = label.trim(),
                            isDark = isDark,
                            colors = colors
                        )
                    )
                    onClose()
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            Row {
                if (canDelete) {
                    TextButton(onClick = onDelete) {
                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Delete")
                    }
                }
                TextButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Close")
                }
            }
        }
    )
}
