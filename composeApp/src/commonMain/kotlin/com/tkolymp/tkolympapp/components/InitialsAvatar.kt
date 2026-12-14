package com.tkolymp.tkolympapp.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tkolymp.tkolympapp.platform.RemoteImage
import kotlin.math.absoluteValue

private val avatarPalette = listOf(
    Color(0xFF5C6BC0), // indigo
    Color(0xFF26A69A), // teal
    Color(0xFFEF5350), // red
    Color(0xFF66BB6A), // green
    Color(0xFFFFA726), // orange
    Color(0xFFAB47BC), // purple
    Color(0xFF29B6F6), // light blue
    Color(0xFFEC407A), // pink
    Color(0xFF8D6E63), // brown
    Color(0xFF78909C), // blue-grey
)

private fun colorForName(name: String): Color =
    avatarPalette[name.trim().hashCode().absoluteValue % avatarPalette.size]

private fun initialsOf(name: String): String =
    name.trim().split(" ", "-").filter { it.isNotBlank() }
        .take(2).joinToString("") { it.first().uppercaseChar().toString() }

/**
 * @param imageUrl profile photo; the initials stay as the placeholder while it loads or when it is null.
 * @param borderColor optional cohort/group colour shown as a ring around the circle.
 * @param borderWidth ring thickness; ignored when [borderColor] is null.
 */
@Composable
fun InitialsAvatar(
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    fontSize: TextUnit = 9.sp,
    borderColor: Color? = null,
    borderWidth: Dp = 2.5.dp,
    imageUrl: String? = null,
) {
    val avatarBgColor = colorForName(name)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(borderColor ?: avatarBgColor)
            .then(if (borderColor != null) Modifier.padding(borderWidth) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        val innerMod = if (borderColor != null)
            Modifier.fillMaxSize().clip(CircleShape).background(avatarBgColor)
        else
            Modifier
        Box(modifier = innerMod, contentAlignment = Alignment.Center) {
            val initials = @Composable {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = initialsOf(name),
                        color = Color.White,
                        fontSize = fontSize.ignoringTextScale(),
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        // Trim the font's built-in top/bottom space so the letters sit in the optical centre of the circle.
                        style = MaterialTheme.typography.labelSmall.copy(
                            lineHeight = fontSize.ignoringTextScale(),
                            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both)
                        ),
                    )
                }
            }
            if (imageUrl != null) RemoteImage(imageUrl, Modifier.fillMaxSize(), fallback = initials) else initials()
        }
    }
}

/** Two overlapping circles for a couple: woman front-left, man back-right. */
@Composable
fun CoupleAvatar(
    womanName: String?,
    manName: String?,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    fontSize: TextUnit = 9.sp,
    womanImageUrl: String? = null,
    manImageUrl: String? = null,
    onWomanClick: (() -> Unit)? = null,
    onManClick: (() -> Unit)? = null,
) {
    val overlap = size * 0.45f
    // Circles are offset diagonally; the vertical offset is halved so the box doesn't reserve empty corner space.
    Box(modifier = modifier.size(width = size + overlap, height = size + overlap / 2)) {
        if (manName != null) {
            InitialsAvatar(
                name = manName,
                size = size,
                fontSize = fontSize.ignoringTextScale(),
                imageUrl = manImageUrl,
                modifier = Modifier.align(Alignment.BottomEnd).clip(CircleShape).then(if (onManClick != null) Modifier.clickable(role = Role.Button, onClick = onManClick) else Modifier),
            )
        }
        if (womanName != null) {
            InitialsAvatar(
                name = womanName,
                size = size,
                fontSize = fontSize.ignoringTextScale(),
                imageUrl = womanImageUrl,
                modifier = Modifier.align(Alignment.TopStart).clip(CircleShape).then(if (onWomanClick != null) Modifier.clickable(role = Role.Button, onClick = onWomanClick) else Modifier),
            )
        }
    }
}

/**
 * Initials are drawn inside a circle of fixed dp size, so they must not grow with the system text
 * size (Dynamic Type / Android font scale) or they spill out of the avatar.
 */
@Composable
internal fun TextUnit.ignoringTextScale(): TextUnit =
    (value / androidx.compose.ui.platform.LocalDensity.current.fontScale).sp
