package com.hfuu.schedule.ui.theme

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

internal fun matchesWords(query: String, vararg fields: String): Boolean =
    query.trim().split(' ').all { word -> fields.any { it.contains(word, ignoreCase = true) } }

@Composable
internal fun QuickSearch(query: String, hint: String, onChange: (String) -> Unit) {
    val colors = AppTheme.colors
    OutlinedTextField(value = query, onValueChange = onChange, singleLine = true,
        modifier = Modifier.fillMaxWidth(), shape = AppTheme.metrics.smallCardShape,
        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = colors.textSecondary) },
        placeholder = { Text(hint, color = colors.textSecondary) },
        trailingIcon = if (query.isEmpty()) null else ({
            IconButton(onClick = { onChange("") }) {
                Icon(Icons.Rounded.Close, "清空搜索", tint = colors.textSecondary)
            }
        }),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedBorderColor = Color.Transparent, focusedBorderColor = colors.primary,
            unfocusedContainerColor = colors.surfaceSubtle, focusedContainerColor = colors.surface
        ))
}
