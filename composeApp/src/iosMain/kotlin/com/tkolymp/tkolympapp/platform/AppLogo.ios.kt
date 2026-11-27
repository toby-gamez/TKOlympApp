package com.tkolymp.tkolympapp.platform

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Drawn in Compose rather than via UIKitView: interop views sit on their own opaque layer and
// ignore Compose clipping/background, which hid the logo behind a white box.
// Path data mirrors appRes/.../drawable-v24/ic_launcher_foreground.xml (the Android AppLogo).
private val TkOlympLogo: ImageVector by lazy {
    ImageVector.Builder(
        name = "TkOlympLogo",
        defaultWidth = 173.04.dp,
        defaultHeight = 174.65.dp,
        viewportWidth = 45.784f,
        viewportHeight = 46.209f,
    ).apply {
        listOf(
            "M19.66,35.989C25.202,25.477 27.517,18.562 36.678,16.043l-0.172,-0.273c-0.028,-0.034 -0.122,-0.17 -0.15,-0.205 -9.71,0.812 -14.55,1.232 -24.632,0.06 -0.088,0.141 -0.173,0.286 -0.257,0.432l0.034,0.007c3.365,0.77 9.204,1.287 10.986,4.338 2.407,3.672 -2.39,11.176 -4.15,14.927 0.399,0.21 0.907,0.482 1.323,0.66",
            "m16.931,34.392c2.18,-3.608 6.454,-10.567 3.993,-13.92 -1.603,3.314 -5.832,4.087 -11.817,4.227 0.922,3.47 4.826,7.57 7.824,9.693M22.082,11.205a1.912,1.912 0,1 1,0.186 3.819,1.912 1.912,0 0,1 -0.186,-3.82m6.372,-0.98a2.393,2.393 0,1 1,0.233 4.78,2.393 2.393,0 0,1 -0.233,-4.78",
        ).forEach { data ->
            addPath(
                pathData = addPathNodes(data),
                pathFillType = PathFillType.EvenOdd,
                fill = SolidColor(Color.White),
            )
        }
    }.build()
}

@Composable
actual fun AppLogo(size: Dp, modifier: Modifier) {
    Image(
        imageVector = TkOlympLogo,
        contentDescription = null,
        modifier = modifier.size(size),
        contentScale = ContentScale.Fit,
    )
}
