package com.tkolymp.tkolympapp.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import com.tkolymp.tkolympapp.components.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tkolymp.shared.people.CoupleMember
import com.tkolymp.shared.people.CouplePeriod
import com.tkolymp.shared.utils.withImageWidth
import com.tkolymp.tkolympapp.components.CoupleAvatar
import com.tkolymp.tkolympapp.components.InitialsAvatar

private fun CoupleMember?.fullName(): String? =
    listOfNotNull(this?.firstName, this?.lastName).joinToString(" ").trim().takeIf { it.isNotBlank() }

/** The couple of [couples] whose two names are the ones in a "A - B" progress competitor name, if any. */
internal fun findCoupleByName(competitorName: String, couples: List<CouplePeriod>): CouplePeriod? {
    val names = competitorName.split(" - ", limit = 2).map { it.trim().lowercase() }.takeIf { it.size == 2 } ?: return null
    return couples.firstOrNull { c ->
        val pair = listOf(c.man.fullName(), c.woman.fullName()).map { it?.lowercase() ?: return@firstOrNull false }
        pair.toSet() == names.toSet() || names.all { n -> pair.any { it.contains(n) || n.contains(it) } }
    }
}

/** Competitor line of a progress card: avatar (with photos when the couple is known) and name; opens the couple when known. */
@Composable
internal fun CompetitorHeader(competitorName: String, couples: List<CouplePeriod>, onOpenCouple: ((String) -> Unit)?, onOpenPerson: ((String) -> Unit)? = null) {
    val couple = findCoupleByName(competitorName, couples)
    val coupleId = couple?.id
    val coupleNames = competitorName.split(" - ", limit = 2).map { it.trim() }.takeIf { it.size == 2 }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .then(if (coupleId != null && onOpenCouple != null) Modifier.clickable { onOpenCouple(coupleId) } else Modifier)
            .heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (coupleNames != null) {
            // progress names are "woman - man" when no couple matched
            CoupleAvatar(
                womanName = couple?.woman.fullName() ?: coupleNames[0],
                manName = couple?.man.fullName() ?: coupleNames[1],
                size = 32.dp,
                womanImageUrl = withImageWidth(couple?.woman?.imageUrl, 96),
                manImageUrl = withImageWidth(couple?.man?.imageUrl, 96),
                onWomanClick = couple?.womanId?.let { id -> onOpenPerson?.let { open -> { open(id) } } },
                onManClick = couple?.manId?.let { id -> onOpenPerson?.let { open -> { open(id) } } }
            )
        } else {
            InitialsAvatar(name = competitorName, size = 32.dp)
        }
        Text(competitorName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (coupleId != null && onOpenCouple != null) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
