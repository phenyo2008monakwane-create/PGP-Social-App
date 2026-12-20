package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.SentimentVerySatisfied
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.CreatorSpecialty
import com.example.ui.theme.BotswanaSkyBlue
import com.example.ui.theme.BotswanaSkyDeep
import com.example.ui.theme.PgpBadgeInk
import com.example.ui.theme.PgpBadgeYellow

@Composable
fun ProfileIdentityBadges(
    yellowBadge: Boolean,
    ceoBadge: Boolean,
    modifier: Modifier = Modifier,
    specialtyBadge: String? = null,
    badgeSize: Dp = 20.dp
) {
    val specialty = CreatorSpecialty.fromFirestoreValue(specialtyBadge)
    if (!yellowBadge && !ceoBadge && specialty == null) return
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (yellowBadge) {
            Surface(
                color = PgpBadgeYellow,
                shape = CircleShape,
                modifier = Modifier
                    .size(badgeSize)
                    .testTag("yellow_pgp_badge")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Verified,
                        contentDescription = stringResource(R.string.cd_yellow_pgp_badge),
                        tint = PgpBadgeInk,
                        modifier = Modifier.size(badgeSize * 0.7f)
                    )
                }
            }
        }
        if (ceoBadge) {
            Surface(
                color = BotswanaSkyDeep,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, PgpBadgeYellow),
                modifier = Modifier.testTag("ceo_role_badge")
            ) {
                Text(
                    text = stringResource(R.string.ceo_badge_label),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.5.sp
                    ),
                    maxLines = 1,
                    softWrap = false,
                    color = PgpBadgeYellow,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        if (specialty != null) {
            CreatorSpecialtyBadgePill(specialty = specialty)
        }
    }
}

@Composable
fun CreatorSpecialtyBadgePill(
    specialty: CreatorSpecialty,
    modifier: Modifier = Modifier
) {
    val icon = when (specialty) {
        CreatorSpecialty.COMEDIAN -> Icons.Filled.SentimentVerySatisfied
        CreatorSpecialty.VLOGGER -> Icons.Filled.Videocam
        CreatorSpecialty.DANCER -> Icons.Filled.Brush
        CreatorSpecialty.SINGER -> Icons.Filled.MusicNote
        CreatorSpecialty.STORYTELLER -> Icons.Filled.RecordVoiceOver
    }
    val containerColor = when (specialty) {
        CreatorSpecialty.COMEDIAN -> Color(0xFF7C3AED)
        CreatorSpecialty.VLOGGER -> BotswanaSkyBlue
        CreatorSpecialty.DANCER -> Color(0xFFDB2777)
        CreatorSpecialty.SINGER -> Color(0xFF059669)
        CreatorSpecialty.STORYTELLER -> Color(0xFFD97706)
    }
    Surface(
        color = containerColor.copy(alpha = 0.16f),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, containerColor.copy(alpha = 0.7f)),
        modifier = modifier.testTag("specialty_badge_${specialty.firestoreValue.lowercase()}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = "${specialty.label} creator badge",
                tint = containerColor,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = specialty.label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.3.sp
                ),
                color = containerColor
            )
        }
    }
}
