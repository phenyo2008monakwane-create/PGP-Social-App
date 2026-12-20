package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AgeBracket
import com.example.model.PayoutProvider
import com.example.model.PayoutRequest
import com.example.model.UiState
import com.example.model.UserPrivateProfile
import com.example.ui.theme.BotswanaSkyBlue
import com.example.ui.theme.PgpBadgeInk
import com.example.ui.theme.PgpBadgeYellow
import com.example.ui.theme.VerifiedEmerald
import com.example.viewmodel.WalletSummary

private fun formatPulaCurrency(thebe: Int): String {
    val pula = thebe / 100
    val rem = (thebe % 100).toString().padStart(2, '0')
    return "P$pula.$rem"
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WalletPayoutsScreen(
    profile: UserPrivateProfile,
    walletSummary: WalletSummary,
    payoutsState: UiState<List<PayoutRequest>>,
    onRequestPayout: (PayoutProvider, String, Int) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onNavigateBack() }

    var selectedProvider by remember { mutableStateOf(PayoutProvider.ORANGE_MONEY) }
    var destinationDigits by remember(profile.phoneE164) {
        mutableStateOf(profile.phoneE164.removePrefix("+267"))
    }
    var amountPulaInput by remember { mutableStateOf("20") }
    var localError by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("wallet_payouts_landing_screen")
    ) {
        TopAppBar(
            title = { Text(stringResource(R.string.wallet_landing_title)) },
            navigationIcon = {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier.testTag("wallet_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to profile"
                    )
                }
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null, tint = BotswanaSkyBlue)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Pula Earnings Ledger",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 2
                            )
                        }
                        Surface(color = PgpBadgeYellow, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = "50% Ad-Pool",
                                style = MaterialTheme.typography.labelSmall,
                                color = PgpBadgeInk,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Available Balance", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = formatPulaCurrency(walletSummary.availableThebe),
                                style = MaterialTheme.typography.displayLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "All-time: ${walletSummary.totalPaidLikesCount} paid (${formatPulaCurrency(walletSummary.totalEarnedThebe)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Today (24h Cap P100.00)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "${formatPulaCurrency(walletSummary.todayThebe)} / P100.00",
                                style = MaterialTheme.typography.titleMedium,
                                color = VerifiedEmerald
                            )
                            Text(
                                text = "${walletSummary.todayPaidLikesCount} paid likes today",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    val dailyProgress = (walletSummary.todayThebe.toFloat() / walletSummary.dailyCapThebe).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { dailyProgress },
                        color = PgpBadgeYellow,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )

                    if (walletSummary.loadError != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wallet_load_error_banner")
                        ) {
                            Text(
                                text = "Could not load earnings ledger: ${walletSummary.loadError}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    } else if (walletSummary.postVerifiedLikesCount > walletSummary.totalPaidLikesCount) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wallet_verified_likes_breakdown")
                        ) {
                            Text(
                                text = "Your posts have ${walletSummary.postVerifiedLikesCount} verified likes (${walletSummary.totalPaidLikesCount} paid in ledger). Only likes from other Yellow-Badged users earn P0.50 — self-likes and repeats beyond 2 per supporter/day do not pay.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Text(
                        text = "Only Yellow-Badged likes from other users earn P0.50 (max 2 paid likes per supporter/day). Minimum withdrawal: P20.00.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Withdraw via Botswana Mobile Money", style = MaterialTheme.typography.titleMedium)

                    if (profile.ageBracket == AgeBracket.AGE_16_17.name) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "16–17 Guardian Payout Rule: Settlements route to your guardian-verified mobile wallet (${profile.guardianPhone ?: "linked"}).",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PayoutProvider.entries.forEach { provider ->
                            FilterChip(
                                selected = selectedProvider == provider,
                                onClick = { selectedProvider = provider },
                                label = { Text(provider.displayName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PgpBadgeYellow,
                                    selectedLabelColor = PgpBadgeInk
                                ),
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = destinationDigits,
                        onValueChange = { destinationDigits = it.filter(Char::isDigit).take(8) },
                        label = { Text("${selectedProvider.displayName} Number (+267)") },
                        prefix = { Text("+267 ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("payout_phone_input")
                    )

                    OutlinedTextField(
                        value = amountPulaInput,
                        onValueChange = { amountPulaInput = it.filter(Char::isDigit).take(4) },
                        label = { Text("Amount in Pula (Min P20)") },
                        prefix = { Text("P ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("payout_amount_input")
                    )

                    if (localError != null) {
                        Text(localError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }

                    Button(
                        onClick = {
                            val pula = amountPulaInput.toIntOrNull() ?: 0
                            val thebe = pula * 100
                            localError = when {
                                !profile.yellowBadge -> "Verify your Omang first to withdraw Pula."
                                destinationDigits.length !in 7..8 -> "Enter a valid 7–8 digit +267 wallet number."
                                thebe < 2000 -> "Minimum withdrawal is P20.00."
                                thebe > walletSummary.availableThebe -> "Amount exceeds available balance (${formatPulaCurrency(walletSummary.availableThebe)})."
                                else -> null
                            }
                            if (localError == null) {
                                onRequestPayout(selectedProvider, "+267$destinationDigits", thebe)
                            }
                        },
                        enabled = profile.yellowBadge,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BotswanaSkyBlue,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("submit_payout_button")
                    ) {
                        Text("Request ${selectedProvider.displayName} Payout", fontWeight = FontWeight.SemiBold)
                    }

                    if (payoutsState is UiState.Success && payoutsState.data.isNotEmpty()) {
                        Text("Recent Payout Requests", style = MaterialTheme.typography.labelLarge)
                        payoutsState.data.take(6).forEach { req ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${req.provider.replace("_", " ")} (${req.destinationPhone})",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    text = "${formatPulaCurrency(req.amountThebe)} • ${req.status}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BotswanaSkyBlue
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
