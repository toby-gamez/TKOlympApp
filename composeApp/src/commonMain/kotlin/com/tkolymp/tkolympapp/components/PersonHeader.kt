package com.tkolymp.tkolympapp.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.width
import kotlin.math.ceil
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tkolymp.tkolympapp.platform.RemoteImage
import com.tkolymp.tkolympapp.ui.theme.AppTheme
import com.tkolymp.tkolympapp.ui.theme.Spacing

private val PersonHeaderAvatarSize = 80.dp

/**
 * Header for a person: avatar on the left, name with optional [subtitle] (e.g. login)
 * and a single plain-text line of [details] (trainer, dance class, …) next to it.
 * [onImageClick] makes the picture tappable; it is ignored when there is no [imageUrl].
 */
@Composable
fun PersonHeader(
    rawName: String,
    imageUrl: String?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    details: List<String> = emptyList(),
    onImageClick: (() -> Unit)? = null,
) {
    // Composed names can carry a leading/trailing space (empty title parts), which shifts the name off the text edge.
    val name = rawName.trim()
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = Spacing.small),
        horizontalArrangement = Arrangement.spacedBy(Spacing.default, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RemoteImage(
            url = imageUrl,
            modifier = Modifier.size(PersonHeaderAvatarSize)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .then(
                    if (onImageClick != null && !imageUrl.isNullOrBlank())
                        Modifier.clickable(role = Role.Button, onClick = onImageClick).semantics { contentDescription = name }
                    else Modifier
                ),
            fallback = { InitialsAvatar(name = name, size = PersonHeaderAvatarSize, fontSize = 28.sp) }
        )
        Column(modifier = Modifier.weight(1f, fill = false), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            ShrinkWrapText(
                name,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                maxLines = 2,
                textAlign = TextAlign.Center,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                ShrinkWrapText(subtitle, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (details.isNotEmpty()) {
                ShrinkWrapText(
                    details.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Centered [Text] that shrinks to its widest line. A wrapped Text is measured at the full available width,
 * which would stretch the header row and push the avatar + text group to the left instead of the center.
 */
@Composable
private fun ShrinkWrapText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    textAlign: TextAlign = TextAlign.Center,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    var widthPx by remember(text, style) { mutableStateOf<Int?>(null) }
    val density = LocalDensity.current
    Text(
        text,
        modifier = modifier.then(widthPx?.let { Modifier.width(with(density) { it.toDp() }) } ?: Modifier),
        style = style,
        color = color,
        maxLines = maxLines,
        textAlign = textAlign,
        overflow = overflow,
        onTextLayout = { r ->
            if (widthPx == null && r.lineCount > 1) {
                var w = 0f
                for (i in 0 until r.lineCount) w = maxOf(w, r.getLineRight(i) - r.getLineLeft(i))
                widthPx = ceil(w).toInt() + 1
            }
        }
    )
}

/** Header for a couple: the overlapping pair avatar next to the pair name and a single plain-text line of [details] (age group, period, …); same layout as [PersonHeader]. */
@Composable
fun CoupleHeader(
    name: String,
    manName: String?,
    womanName: String?,
    modifier: Modifier = Modifier,
    manImageUrl: String? = null,
    womanImageUrl: String? = null,
    details: List<String> = emptyList(),
    meta: List<String> = emptyList(),
    onManClick: (() -> Unit)? = null,
    onWomanClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = Spacing.small),
        horizontalArrangement = Arrangement.spacedBy(Spacing.default, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CoupleAvatar(womanName = womanName, manName = manName, size = 56.dp, fontSize = 20.sp, womanImageUrl = womanImageUrl, manImageUrl = manImageUrl, onWomanClick = onWomanClick, onManClick = onManClick)
        Column(modifier = Modifier.weight(1f, fill = false), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            ShrinkWrapText(name.trim(), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
            if (details.isNotEmpty()) {
                ShrinkWrapText(details.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (meta.isNotEmpty()) {
                ShrinkWrapText(meta.joinToString(" · "), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun CoupleHeaderPreviewContent() {
    Column(Modifier.background(MaterialTheme.colorScheme.background).padding(Spacing.default)) {
        CoupleHeader(name = "Adam Baďura - Veronika Bokůvková", manName = "Adam Baďura", womanName = "Veronika Bokůvková", details = listOf("Dospělí", "17. 12. 2024 –"), meta = listOf("Aktivní", "🇨🇿 ČSTS 69899"))
    }
}

@Preview(name = "CoupleHeader — Light")
@Composable
private fun CoupleHeaderPreviewLight() {
    AppTheme(darkTheme = false) { CoupleHeaderPreviewContent() }
}

@Preview(name = "CoupleHeader — Dark")
@Composable
private fun CoupleHeaderPreviewDark() {
    AppTheme(darkTheme = true) { CoupleHeaderPreviewContent() }
}

@Composable
private fun PersonHeaderPreviewContent() {
    Column(Modifier.background(MaterialTheme.colorScheme.background).padding(Spacing.default)) {
        PersonHeader(rawName = "Ing. Jana Nováková, Ph.D.", imageUrl = null, subtitle = "jnovakova", details = listOf("Trenér", "STT/LAT A/B"))
    }
}

@Preview(name = "PersonHeader — Light")
@Composable
private fun PersonHeaderPreviewLight() {
    AppTheme(darkTheme = false) { PersonHeaderPreviewContent() }
}

@Preview(name = "PersonHeader — Dark")
@Composable
private fun PersonHeaderPreviewDark() {
    AppTheme(darkTheme = true) { PersonHeaderPreviewContent() }
}
