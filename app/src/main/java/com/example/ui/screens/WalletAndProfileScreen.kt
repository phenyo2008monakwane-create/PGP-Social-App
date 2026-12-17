package com.example.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.AgeBracket
import com.example.model.PayoutProvider
import com.example.model.PayoutRequest
import com.example.model.UiState
import com.example.model.UserPrivateProfile
import com.example.ui.theme.BotswanaSkyBlue
import com.example.ui.theme.BotswanaSkyDeep
import com.example.ui.theme.PgpBadgeInk
import com.example.ui.theme.PgpBadgeYellow
import com.example.ui.theme.VerifiedEmerald
import com.example.util.BitmapUtils
import com.example.viewmodel.WalletSummary

private fun formatPula(thebe: Int): String {
    val pula = thebe / 100
    val rem = (thebe % 100).toString().padStart(2, '0')
    return "P$pula.$rem"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WalletAndProfileScreen(
    profile: UserPrivateProfile,
    walletSummary: WalletSummary,
    payoutsState: UiState<List<PayoutRequest>>,
    onRequestPayout: (PayoutProvider, String, Int) -> Unit,
    onSignOut: () -> Unit,
    onOpenVerification: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val avatarBitmap = remember(profile.avatarBase64) {
        BitmapUtils.fromBase64DataUri(profile.avatarBase64)
    }
    var selectedProvider by remember { mutableStateOf(PayoutProvider.ORANGE_MONEY) }
    var destinationDigits by remember(profile.phoneE164) {
        mutableStateOf(profile.phoneE164.removePrefix("+267"))
    }
    var amountPulaInput by remember { mutableStateOf("20") }
    var localError by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Verified Creator Passport Card
        Card(
            colors = CardDefaults.cardColors(containerColor = BotswanaSkyDeep),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (avatarBitmap != null) {
                    Image(
                        bitmap = avatarBitmap.asImageBitmap(),
                        contentDescription = "Verified selfie",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(62.dp)
                            .clip(CircleShape)
                            .border(2.dp, PgpBadgeYellow, CircleShape)
                    )
                } else {
                    Surface(
                        color = PgpBadgeYellow,
                        shape = CircleShape,
                        modifier = Modifier.size(62.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(profile.displayName.take(1).uppercase(), color = PgpBadgeInk)
                        }
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = profile.displayName,
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        if (profile.yellowBadge) {
                            Spacer(Modifier.width(6.dp))
                            Surface(color = PgpBadgeYellow, shape = CircleShape, modifier = Modifier.size(20.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Verified,
                                        contentDescription = "Yellow PGP Badge",
                                        tint = PgpBadgeInk,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = "@${profile.handle} • ${profile.city}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFCAE3F5)
                    )
                    Text(
                        text = if (profile.yellowBadge) {
                            "Omang ****${profile.omangLast4} • ${profile.phoneE164}"
                        } else {
                            "Browse Mode • Omang verification pending"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = PgpBadgeYellow
                    )
                }
            }
        }

        if (!profile.yellowBadge) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Unlock Your Yellow PGP Badge",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = "Complete your 16+ Omang and liveness selfie check to earn P0.10 per verified like and withdraw to Orange Money, MyZaka, or Smega.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Button(
                        onClick = onOpenVerification,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PgpBadgeYellow,
                            contentColor = PgpBadgeInk
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("wallet_verify_now_button")
                    ) {
                        Text("Verify Omang Now", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Daily Cap & BWP Earnings Card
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
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null, tint = BotswanaSkyBlue)
                        Spacer(Modifier.width(8.dp))
                        Text("Creator Pula Wallet", style = MaterialTheme.typography.titleMedium)
                    }
                    Surface(color = PgpBadgeYellow, shape = RoundedCornerShape(8.dp)) {
                        Text(
                            text = "50% Ad-Pool Funded",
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
                            text = formatPula(walletSummary.availableThebe),
                            style = MaterialTheme.typography.displayLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Today (24h Cap P100.00)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "${formatPula(walletSummary.todayThebe)} / P100.00",
                            style = MaterialTheme.typography.titleMedium,
                            color = VerifiedEmerald
                        )
                        Text(
                            text = "${walletSummary.todayPaidLikesCount} anti-farm verified likes today",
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

                Text(
                    text = "Only Yellow-Badged likes earn P0.10 (max 2 paid likes per supporter/day). Minimum withdrawal: P20.00.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Botswana Mobile Money Withdrawal Card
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
                            thebe > walletSummary.availableThebe -> "Amount exceeds available balance (${formatPula(walletSummary.availableThebe)})."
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
                    payoutsState.data.take(4).forEach { req ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${req.provider.replace("_", " ")} (${req.destinationPhone})",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "${formatPula(req.amountThebe)} • ${req.status}",
                                style = MaterialTheme.typography.labelSmall,
                                color = BotswanaSkyBlue
                            )
                        }
                    }
                }
            }
        }

        OutlinedButton(
            onClick = onSignOut,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("sign_out_button")
        ) {
            Icon(Icons.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Sign Out")
        }
    }
}
