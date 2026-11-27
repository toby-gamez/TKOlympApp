package com.tkolymp.tkolympapp.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.tkolymp.tkolympapp.platform.SfSymbolRaster
import com.tkolymp.tkolympapp.platform.sfSymbolName

/** Material's default icon box; SF Symbols are drawn at Apple's optical size inside it. */
private val DefaultIconSize = 24.dp

@Composable
actual fun Icon(imageVector: ImageVector, contentDescription: String?, modifier: Modifier, tint: Color) {
    val symbol = remember(imageVector) { sfSymbolName(imageVector, allowFill = true) }
    if (symbol == null) {
        androidx.compose.material3.Icon(imageVector, contentDescription, modifier, tint)
        return
    }
    val semantics = if (contentDescription != null) {
        Modifier.semantics {
            this.contentDescription = contentDescription
            role = Role.Image
        }
    } else Modifier
    val filter = if (tint == Color.Unspecified) null else ColorFilter.tint(tint)
    Box(
        modifier
            .then(semantics)
            .size(DefaultIconSize)
            .drawWithCache {
                val bitmap = SfSymbolRaster.get(symbol, size.width.toInt(), size.height.toInt(), density)
                onDrawBehind {
                    if (bitmap != null) {
                        drawImage(bitmap, dstSize = IntSize(size.width.toInt(), size.height.toInt()), colorFilter = filter)
                    }
                }
            }
    )
}
