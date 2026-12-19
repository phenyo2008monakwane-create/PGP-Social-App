package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CreatorSpecialty
import com.example.model.MediaType
import com.example.model.PostStatus
import com.example.model.SocialPost
import com.example.model.UiState
import com.example.model.UserPrivateProfile
import com.example.ui.components.CreatorSpecialtyBadgePill
import com.example.ui.components.ProfileIdentityBadges
import com.example.ui.theme.BotswanaSkyBlue
import com.example.ui.theme.BotswanaSkyBright
import com.example.ui.theme.BotswanaSkyDeep
import com.example.ui.theme.PgpBadgeInk
import com.example.ui.theme.PgpBadgeYellow
import com.example.ui.theme.SafetyCrimson
import com.example.ui.theme.VerifiedEmerald
import com.example.util.BitmapUtils
import com.example.viewmodel.AnalyticsSummary
import com.example.viewmodel.DailyEarningPoint
import com.example.viewmodel.WalletSummary

private fun formatAnalyticsPula(thebe: Int): String {
    val safe = thebe.coerceAtLeast(0)
    val pula = safe / 100
    val rem = (safe % 100).toString().padStart(2, '0')
    return "P$pula.$rem"
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AnalyticsLandingScreen(
    profile: UserPrivateProfile,
    isCeo: Boolean,
    summary: AnalyticsSummary,
    walletSummary: WalletSummary,
    myPostsState: UiState<List<SocialPost>>,
    onOpenStudio: () -> Unit,
    onOpenWallet: () -> Unit,
    onOpenVerification: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onNavigateBack() }

    val myPosts = (myPostsState as? UiState.Success)?.data.orEmpty()

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("analytics_landing_screen")
    ) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = stringResource(R.string.analytics_landing_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.analytics_landing_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            navigationIcon = {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier.testTag("analytics_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back_to_profile)
                    )
                }
            }
        )

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                AnalyticsHeroCard(
                    profile = profile,
                    isCeo = isCeo,
                    summary = summary
                )

                SevenDayEarningsCard(
                    points = summary.sevenDayEarnings,
                    totalEarnedThebe = walletSummary.totalEarnedThebe,
                    totalPaidLikesCount = summary.totalPaidLikesCount
                )

                MonetizationAndBadgeMilestonesCard(
                    profile = profile,
                    walletSummary = walletSummary,
                    payoutsCount = summary.payoutsCount,
                    onOpenWallet = onOpenWallet,
                    onOpenVerification = onOpenVerification
                )

                DiscoveryAndPostsSection(
                    summary = summary,
                    myPostsState = myPostsState,
                    myPosts = myPosts,
                    onOpenStudio = onOpenStudio
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnalyticsHeroCard(
    profile: UserPrivateProfile,
    isCeo: Boolean,
    summary: AnalyticsSummary
) {
    val heroBrush = remember {
        Brush.linearGradient(listOf(BotswanaSkyDeep, Color(0xFF154E78)))
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(heroBrush, RoundedCornerShape(24.dp))
            .testTag("analytics_hero_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = profile.displayName.ifBlank { "PGP Creator" },
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        ProfileIdentityBadges(
                            yellowBadge = profile.yellowBadge,
                            ceoBadge = profile.ceoBadge || isCeo,
                            specialtyBadge = profile.specialtyBadge,
                            badgeSize = 18.dp
                        )
                    }
                    Text(
                        text = "@${profile.handle.ifBlank { "creator" }} • ${profile.city}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFCAE3F5)
                    )
                }
                Surface(
                    color = PgpBadgeYellow.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                            contentDescription = null,
                            tint = PgpBadgeYellow,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${summary.likeRatePercent}% Like Rate",
                            style = MaterialTheme.typography.labelMedium,
                            color = PgpBadgeYellow,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HeroStatTile(
                    label = "Total Reach",
                    value = summary.totalViews.toString(),
                    sublabel = "views",
                    modifier = Modifier.weight(1f)
                )
                HeroStatTile(
                    label = "Verified Likes",
                    value = summary.totalVerifiedLikes.toString(),
                    sublabel = "earned likes",
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HeroStatTile(
                    label = "Followers",
                    value = summary.followersCount.toString(),
                    sublabel = "supporters",
                    modifier = Modifier.weight(1f)
                )
                HeroStatTile(
                    label = "Following",
                    value = summary.followingCount.toString(),
                    sublabel = "connections",
                    modifier = Modifier.weight(1f)
                )
                HeroStatTile(
                    label = "Face Score",
                    value = if (summary.totalPosts > 0) "${summary.averageFaceMatchScore}%" else "--",
                    sublabel = "avg AI match",
                    modifier = Modifier.weight(1f)
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AnalyticsMiniPill(
                    text = "${summary.publishedPosts} Published",
                    containerColor = Color(0xFF1F6391)
                )
                AnalyticsMiniPill(
                    text = "${summary.photoCount} Photos • ${summary.videoCount} Videos",
                    containerColor = Color(0xFF1F6391)
                )
                if (summary.hiddenPosts > 0) {
                    AnalyticsMiniPill(
                        text = "${summary.hiddenPosts} Hidden",
                        containerColor = SafetyCrimson.copy(alpha = 0.85f)
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroStatTile(
    label: String,
    value: String,
    sublabel: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.White.copy(alpha = 0.11f),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFCAE3F5),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = sublabel,
                style = MaterialTheme.typography.labelSmall,
                color = PgpBadgeYellow,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AnalyticsMiniPill(text: String, containerColor: Color) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(10.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun SevenDayEarningsCard(
    points: List<DailyEarningPoint>,
    totalEarnedThebe: Int,
    totalPaidLikesCount: Int
) {
    val weekTotalThebe = remember(points) { points.sumOf { it.amountThebe } }
    val weekPaidLikes = remember(points) { points.sumOf { it.paidLikesCount } }
    val maxDayThebe = remember(points) { (points.maxOfOrNull { it.amountThebe } ?: 0).coerceAtLeast(100) }
    val barDefaultColor = BotswanaSkyBlue
    val barTodayColor = PgpBadgeYellow
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
            .testTag("analytics_earnings_chart_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Analytics,
                        contentDescription = null,
                        tint = BotswanaSkyBlue
                    )
                    Column {
                        Text(
                            text = "7-Day Pula Earnings",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "P0.50 per verified Yellow-Badge like",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatAnalyticsPula(weekTotalThebe),
                        style = MaterialTheme.typography.titleMedium,
                        color = VerifiedEmerald,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$weekPaidLikes paid likes (7d)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (points.isNotEmpty()) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(112.dp)
                        .testTag("analytics_earnings_bar_canvas")
                ) {
                    val count = points.size
                    val slotWidth = size.width / count.toFloat()
                    val barWidth = (slotWidth * 0.52f).coerceAtMost(38.dp.toPx())
                    val topPadding = 8.dp.toPx()
                    val usableHeight = (size.height - topPadding).coerceAtLeast(16f)

                    points.forEachIndexed { index, point ->
                        val left = index * slotWidth + (slotWidth - barWidth) / 2f
                        drawRoundRect(
                            color = trackColor,
                            topLeft = Offset(left, topPadding),
                            size = Size(barWidth, usableHeight),
                            cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                        )
                        if (point.amountThebe > 0) {
                            val ratio = (point.amountThebe.toFloat() / maxDayThebe.toFloat()).coerceIn(0.08f, 1f)
                            val filledHeight = usableHeight * ratio
                            drawRoundRect(
                                color = if (index == points.lastIndex) barTodayColor else barDefaultColor,
                                topLeft = Offset(left, topPadding + (usableHeight - filledHeight)),
                                size = Size(barWidth, filledHeight),
                                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    points.forEachIndexed { index, point ->
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = if (index == points.lastIndex) "Today" else point.dayLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (index == points.lastIndex) FontWeight.Bold else FontWeight.Normal,
                                color = if (index == points.lastIndex) BotswanaSkyBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            Text(
                                text = if (point.amountThebe > 0) formatAnalyticsPula(point.amountThebe) else "-",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (point.amountThebe > 0) VerifiedEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Lifetime earned: ${formatAnalyticsPula(totalEarnedThebe)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "$totalPaidLikesCount total paid likes",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MonetizationAndBadgeMilestonesCard(
    profile: UserPrivateProfile,
    walletSummary: WalletSummary,
    payoutsCount: Int,
    onOpenWallet: () -> Unit,
    onOpenVerification: () -> Unit
) {
    val dailyCapProgress = (walletSummary.todayThebe.toFloat() / walletSummary.dailyCapThebe.toFloat())
        .coerceIn(0f, 1f)
    val withdrawalTarget = 2000
    val withdrawalProgress = (walletSummary.availableThebe.toFloat() / withdrawalTarget.toFloat())
        .coerceIn(0f, 1f)
    val remainingToWithdraw = (withdrawalTarget - walletSummary.availableThebe).coerceAtLeast(0)

    val activeSpecialty = CreatorSpecialty.fromFirestoreValue(profile.specialtyBadge)
    val bestProgressEntry = CreatorSpecialty.entries
        .map { it to (profile.specialtyCounts[it.firestoreValue] ?: 0) }
        .maxByOrNull { it.second }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
            .testTag("analytics_milestones_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Payout & Identity Progress",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (activeSpecialty != null) {
                    CreatorSpecialtyBadgePill(specialty = activeSpecialty)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("24h Daily Earnings Cap", style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = "${formatAnalyticsPula(walletSummary.todayThebe)} / P100.00",
                        style = MaterialTheme.typography.labelMedium,
                        color = BotswanaSkyBlue,
                        fontWeight = FontWeight.Bold
                    )
                }
                LinearProgressIndicator(
                    progress = { dailyCapProgress },
                    color = BotswanaSkyBlue,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("P20.00 Mobile Money Threshold", style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = if (remainingToWithdraw == 0) {
                            "Unlocked (${formatAnalyticsPula(walletSummary.availableThebe)})"
                        } else {
                            "${formatAnalyticsPula(remainingToWithdraw)} left"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (remainingToWithdraw == 0) VerifiedEmerald else PgpBadgeInk,
                        fontWeight = FontWeight.Bold
                    )
                }
                LinearProgressIndicator(
                    progress = { withdrawalProgress },
                    color = if (remainingToWithdraw == 0) VerifiedEmerald else PgpBadgeYellow,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            }

            if (bestProgressEntry != null) {
                val (specialty, count) = bestProgressEntry
                val specialtyProgress = (count.toFloat() / CreatorSpecialty.REQUIRED_MATCHING_CLIPS.toFloat())
                    .coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Top Talent Track: ${specialty.label}",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Text(
                            text = "$count/${CreatorSpecialty.REQUIRED_MATCHING_CLIPS} clips",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (count >= CreatorSpecialty.REQUIRED_MATCHING_CLIPS) VerifiedEmerald else BotswanaSkyBlue,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    LinearProgressIndicator(
                        progress = { specialtyProgress },
                        color = if (count >= CreatorSpecialty.REQUIRED_MATCHING_CLIPS) VerifiedEmerald else BotswanaSkyBright,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenWallet,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("analytics_open_wallet_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AccountBalanceWallet,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (payoutsCount > 0) "Wallet ($payoutsCount)" else "Open Wallet",
                        maxLines = 1
                    )
                }
                if (!profile.yellowBadge) {
                    Button(
                        onClick = onOpenVerification,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PgpBadgeYellow,
                            contentColor = PgpBadgeInk
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("analytics_verify_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Verified,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Verify Omang", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiscoveryAndPostsSection(
    summary: AnalyticsSummary,
    myPostsState: UiState<List<SocialPost>>,
    myPosts: List<SocialPost>,
    onOpenStudio: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("analytics_posts_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = PgpBadgeYellow
                    )
                    Text(
                        text = "100-View Equal-Opportunity Discovery",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "Every live post receives priority fair rotation until reaching its 100-view baseline.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = BotswanaSkyBlue.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "${summary.priorityDiscoveryCount} In Priority Boost (<100 views)",
                            style = MaterialTheme.typography.labelMedium,
                            color = BotswanaSkyBlue,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    Surface(
                        color = VerifiedEmerald.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "${summary.graduatedBaselineCount} Reached 100-View Baseline",
                            style = MaterialTheme.typography.labelMedium,
                            color = VerifiedEmerald,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        when (myPostsState) {
            is UiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                Surface(
                    color = SafetyCrimson.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = myPostsState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = SafetyCrimson,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
            is UiState.Success -> {
                if (myPosts.isEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("analytics_empty_posts_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CameraAlt,
                                contentDescription = null,
                                tint = BotswanaSkyBlue,
                                modifier = Modifier.size(34.dp)
                            )
                            Text(
                                text = "No Live Posts Yet",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Capture a live photo or video clip in the Studio to start your 100-view boost and track engagement here.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = onOpenStudio,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BotswanaSkyBlue,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("analytics_record_first_clip_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CameraAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Record Your First Clip", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Your Content Performance (${myPosts.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    myPosts.forEach { post ->
                        PostAnalyticsRowCard(
                            post = post,
                            isTopPost = summary.bestPost?.id == post.id && post.verifiedLikeCount > 0
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PostAnalyticsRowCard(
    post: SocialPost,
    isTopPost: Boolean
) {
    val thumb = remember(post.mediaFrameBase64) {
        BitmapUtils.fromBase64DataUri(post.mediaFrameBase64)
    }
    val baselineTarget = post.baselineTarget.coerceAtLeast(1)
    val baselineProgress = (post.viewCount.toFloat() / baselineTarget.toFloat()).coerceIn(0f, 1f)
    val isVideo = post.mediaType == MediaType.VIDEO_CLIP.name
    val isHidden = post.status != PostStatus.PUBLISHED.name

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (isTopPost) PgpBadgeYellow else MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(18.dp)
            )
            .testTag("analytics_post_card_${post.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (thumb != null) {
                        Image(
                            bitmap = thumb.asImageBitmap(),
                            contentDescription = "Post thumbnail",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = if (isVideo) Icons.Filled.Videocam else Icons.Filled.Photo,
                            contentDescription = null,
                            tint = BotswanaSkyBlue
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = if (isHidden) {
                                SafetyCrimson.copy(alpha = 0.14f)
                            } else if (post.viewCount >= baselineTarget) {
                                VerifiedEmerald.copy(alpha = 0.14f)
                            } else {
                                BotswanaSkyBlue.copy(alpha = 0.14f)
                            },
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = when {
                                    isHidden -> "HIDDEN"
                                    post.viewCount >= baselineTarget -> "100+ BASELINE"
                                    else -> "PRIORITY BOOST"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    isHidden -> SafetyCrimson
                                    post.viewCount >= baselineTarget -> VerifiedEmerald
                                    else -> BotswanaSkyBlue
                                },
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (isTopPost) {
                            Surface(
                                color = PgpBadgeYellow,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "TOP POST",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PgpBadgeInk,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = post.caption.ifBlank { "Live camera post" },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (!post.musicTrackTitle.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MusicNote,
                                contentDescription = null,
                                tint = BotswanaSkyBlue,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = post.musicTrackTitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Discovery Baseline Progress",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${post.viewCount} / $baselineTarget views",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (post.viewCount >= baselineTarget) VerifiedEmerald else BotswanaSkyBlue
                    )
                }
                LinearProgressIndicator(
                    progress = { baselineProgress },
                    color = if (post.viewCount >= baselineTarget) VerifiedEmerald else BotswanaSkyBlue,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Visibility,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "${post.viewCount} views",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Favorite,
                        contentDescription = null,
                        tint = VerifiedEmerald,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "${post.verifiedLikeCount} likes (${formatAnalyticsPula(post.verifiedLikeCount * 50)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = VerifiedEmerald,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = "Face ${post.faceMatchScore}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
