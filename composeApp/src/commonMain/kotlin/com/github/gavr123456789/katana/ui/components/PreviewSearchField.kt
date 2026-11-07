package com.github.gavr123456789.katana.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp

@Composable
internal fun PreviewSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    onClear: () -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = MaterialTheme.typography.bodyMedium,
    leadingIcon: ImageVector? = Icons.Filled.Search,
    iconSize: Dp? = null,
    trailingContent: (@Composable () -> Unit)? = null
) = OutlinedTextField(
    value = value,
    onValueChange = onValueChange,
    modifier = modifier,
    singleLine = true,
    textStyle = textStyle,
    placeholder = { Text(placeholder) },
    leadingIcon = leadingIcon?.let { icon ->
        {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = iconSize?.let { Modifier.size(it) } ?: Modifier
            )
        }
    },
    trailingIcon = trailingContent ?: if (value.isNotEmpty()) {
        {
            IconButton(onClick = onClear) {
                Icon(
                    imageVector = Icons.Filled.Clear,
                    contentDescription = "Clear filter",
                    modifier = iconSize?.let { Modifier.size(it) } ?: Modifier
                )
            }
        }
    } else {
        null
    }
)
