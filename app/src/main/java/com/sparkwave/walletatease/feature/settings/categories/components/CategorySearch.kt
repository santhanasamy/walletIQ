package com.sparkwave.walletatease.feature.settings.categories.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sparkwave.walletatease.R

@Composable
internal fun CategorySearch(
    query: String,
    onQueryChange: (String) -> Unit
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.category_manage_search)) },
        leadingIcon = {
            Icon(
                imageVector = searchIcon,
                contentDescription = null
            )
        },
        singleLine = true
    )
}

private val searchIcon: ImageVector
    get() = ImageVector.Builder(
        name = "search",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = null, stroke = androidx.compose.ui.graphics.SolidColor(androidx.compose.ui.graphics.Color.Black), strokeLineWidth = 2f) {
            moveTo(11f, 19f)
            arcToRelative(8f, 8f, 0f, true, false, 0f, -16f)
            arcToRelative(8f, 8f, 0f, false, false, 0f, 16f)
            close()
            moveTo(21f, 21f)
            lineToRelative(-4.35f, -4.35f)
        }
    }.build()
