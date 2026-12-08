package com.geckotap_seeker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.geckotap_seeker.MainViewModel
import com.geckotap_seeker.domain.TokenSafetyEngine
import com.geckotap_seeker.hardware.DeviceHardwareManager
import com.geckotap_seeker.ui.components.CoinGeckoAttributionPill
import com.geckotap_seeker.ui.components.GlassCard
import com.geckotap_seeker.ui.components.LiveBadge
import com.geckotap_seeker.ui.components.RowLabelValue
import com.geckotap_seeker.ui.theme.Amber
import com.geckotap_seeker.ui.theme.CoinGeckoLime
import com.geckotap_seeker.ui.theme.Obsidian
import com.geckotap_seeker.ui.theme.SolanaEmerald
import com.geckotap_seeker.ui.theme.SolanaPurple
import com.geckotap_seeker.ui.theme.TextMuted
import com.geckotap_seeker.ui.theme.TextPrimary
import com.geckotap_seeker.ui.theme.TextSecondary
import com.solanamobile.seekerconnect.compose.SeekerConnectButton

@Composable
fun WalletSeekerScreen(
    viewModel: MainViewModel,
    onConnect: () -> Unit,
    onSignMessage: (String) -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    val hardware = remember { DeviceHardwareManager(context) }
    var copied by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Obsidian)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column {
            Text("Seeker Wallet", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text("Official Seeker Connect • Solana Devnet", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }

        // ---- Gradient Seeker identity card ----
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    brush = Brush.linearGradient(listOf(SolanaPurple, SolanaEmerald)),
                    shape = RoundedCornerShape(18.dp),
                )
                .padding(20.dp),
        ) {
            Text("GECKOTAP  •  SEEKER", color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            if (state.address == null) {
                Text("Not connected", color = Color.White, style = MaterialTheme.typography.headlineMedium)
                Text("Connect with Seeker Connect, Phantom Android, or Solana Fake Wallet.", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
            } else {
                Text(
                    TokenSafetyEngine.shortAddress(state.address),
                    color = Color.White,
                    style = MaterialTheme.typography.headlineMedium,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(state.address ?: "", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp, modifier = Modifier.weight(1f))
                    IconButton(onClick = {
                        clipboard.setText(AnnotatedString(state.address ?: ""))
                        copied = true
                        hardware.vibrateTick()
                    }) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy address", tint = Color.White)
                    }
                }
                if (copied) Text("Address copied.", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (state.balanceLoading) "Balance: loading…"
                        else "Devnet balance: " + (state.solBalance?.let { "%.4f SOL".format(it) } ?: "unavailable offline"),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                    Spacer(Modifier.width(8.dp))
                    IconButton(onClick = { viewModel.refreshBalance() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh balance", tint = Color.White)
                    }
                }
            }
        }

        // ---- Seeker Genesis / SKR Perks badge ----
        val perks = state.perks
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Verified, contentDescription = null, tint = CoinGeckoLime)
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Seeker Genesis / SKR Perks", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    when {
                        state.address == null -> Text("Connect a wallet to check SGT / SKR status on Mainnet.", color = TextSecondary, fontSize = 12.sp)
                        state.perksLoading -> Text("Checking token accounts…", color = TextSecondary, fontSize = 12.sp)
                        perks?.hasSkr == true -> Text(
                            "SKR holder — ${"%.2f".format(perks.skrBalance)} SKR. Live 10s auto-refresh unlocked.",
                            color = SolanaEmerald, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        )
                        perks?.hasSgt == true -> Text("Seeker Genesis Token holder — live 10s auto-refresh unlocked.", color = SolanaEmerald, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        perks != null -> Text(
                            "No SKR / SGT detected in this wallet (${perks.splTokenCount} SPL accounts). ${perks.sgtNote}",
                            color = TextSecondary, fontSize = 12.sp,
                        )
                        else -> Text("Perk check unavailable.", color = TextSecondary, fontSize = 12.sp)
                    }
                }
            }
            if (state.address != null) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { viewModel.refreshPerks() }) { Text("Recheck perks") }
            }
        }

        // ---- Official SeekerConnectButton + sign / disconnect ----
        if (state.address == null) {
            SeekerConnectButton(onClick = onConnect, enabled = !state.isLoading)
        } else {
            Button(
                onClick = { onSignMessage("Hello from GeckoTap — Seeker verification proof") },
                enabled = !state.isLoading,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SolanaEmerald, contentColor = Obsidian),
                shape = RoundedCornerShape(14.dp),
            ) { Text("Sign Verification Proof", fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = onDisconnect,
                enabled = !state.isLoading,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp),
            ) { Text("Disconnect") }
        }

        // ---- Verified signature receipt ----
        state.lastSignature?.let { sig ->
            GlassCard {
                Text("Verified signature receipt", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Spacer(Modifier.height(6.dp))
                Text("Base58 signature (signed via seekerConnect.signMessages):", color = TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                Text(sig, color = SolanaEmerald, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                Text("Anyone can verify this signature against your address — that is the proof.", color = TextMuted, fontSize = 11.sp)
            }
        }

        state.message?.let {
            Text(it, color = Amber, fontSize = 13.sp)
        }

        // ---- Live prices strip ----
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Live prices", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                LiveBadge(state.prices?.isLive == true)
            }
            Spacer(Modifier.height(8.dp))
            state.prices?.quotes?.forEach { q ->
                RowLabelValue(
                    "${q.symbol} / USD",
                    "$" + TokenSafetyEngine.formatPrice(q.usd) + "  (" + "%+.1f%%".format(q.change24hUsd ?: 0.0) + ")",
                    valueColor = if ((q.change24hUsd ?: 0.0) >= 0) SolanaEmerald else com.geckotap_seeker.ui.theme.Crimson,
                )
                Spacer(Modifier.height(4.dp))
            } ?: Text("Loading prices…", color = TextSecondary, fontSize = 13.sp)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoinGeckoAttributionPill()
            Text("Chain: solana:devnet", color = TextMuted, fontSize = 11.sp)
        }
        Spacer(Modifier.height(24.dp))
    }
}
