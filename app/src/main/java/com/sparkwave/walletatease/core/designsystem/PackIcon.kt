package com.sparkwave.walletatease.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.PathParser
import com.sparkwave.walletatease.core.model.iconPacks
import java.util.concurrent.ConcurrentHashMap

private val iconCache = ConcurrentHashMap<String, ImageVector?>()

/**
 * Builds an ImageVector from icon pack path data, cached by key.
 * Returns null if the icon is not found or if path parsing fails.
 */
private fun buildIconVector(key: String): ImageVector? {
    val iconDef = iconPacks.icon(key) ?: return null

    return runCatching {
        ImageVector.Builder(
            name = key,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            for (pathData in iconDef.paths) {
                val nodes = runCatching {
                    PathParser().parsePathString(pathData).toNodes()
                }.getOrNull() ?: continue
                addPath(
                    pathData = nodes,
                    fill = null,
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 2f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round
                )
            }
        }.build()
    }.getOrNull()
}

/**
 * Renders an icon from the icon packs. The icon is built from path data and cached.
 *
 * @param key The icon key from the pack.
 * @param modifier Modifier for the icon.
 * @param tint The tint color to apply.
 */
@Composable
internal fun PackIcon(
    key: String,
    modifier: Modifier = Modifier,
    tint: Color
) {
    val vector = remember(key) {
        iconCache.getOrPut(key) {
            buildIconVector(key)
        }
    }

    if (vector != null) {
        Icon(
            imageVector = vector,
            contentDescription = null,
            modifier = modifier,
            tint = tint
        )
    }
}
