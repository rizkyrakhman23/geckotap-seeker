package com.geckotap_seeker.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.geckotap_seeker.MainViewModel
import com.geckotap_seeker.data.TrendingPool
import com.geckotap_seeker.domain.TokenSafetyEngine
import com.geckotap_seeker.hardware.DeviceHardwareManager
import com.geckotap_seeker.ui.components.CoinGeckoAttributionPill
import com.geckotap_seeker.ui.components.GlassCard
import com.geckotap_seeker.ui.components.LiveBadge
import com.geckotap_seeker.ui.theme.Amber
import com.geckotap_seeker.ui.theme.CoinGeckoLime
import com.geckotap_seeker.ui.theme.Crimson
import com.geckotap_seeker.ui.theme.GlassBorder
import com.geckotap_seeker.ui.theme.Obsidian
import com.geckotap_seeker.ui.theme.SolanaEmerald
import com.geckotap_seeker.ui.theme.TextMuted
import com.geckotap_seeker.ui.theme.TextPrimary
import com.geckotap_seeker.ui.theme.TextSecondary

@Composable
fun PocketRadarScreen(viewModel: MainViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val hardware = remember { DeviceHardwareManager(context) }
    var lastAlert by remember { mutableStateOf<String?>(null) }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* granted or not, the button below still tries — channel exists either way */ }

    fun fireAlert(pool: TrendingPool) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val title = "Pocket Alert: ${pool.symbol} ${"%+.1f".format(pool.priceChange24h)}% in 24h"
        val body = "${pool.name} on ${pool.dex} — liquidity ${TokenSafetyEngine.formatUsd(pool.liquidityUsd)}, " +
            "24h volume ${TokenSafetyEngine.formatUsd(pool.volume24h)}. Data by CoinGecko API."
        hardware.showAlertNotification(title, body)
        hardware.vibrateSuccess()
        lastAlert = "Live push alert fired for ${pool.symbol} — check the status bar."
        viewModel.setAlertMessage(lastAlert!!)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Obsidian)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column {
            Text("Pocket Radar", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text("Trending long-tail Solana pools with live push alerts.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }

        // ---- Pocket Alert Guard card ----
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Notifications, contentDescription = null, tint = CoinGeckoLime, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Pocket Alert Guard", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                        "Get a real status-bar push alert when a trending pool moves. Tap a bell on any row, or fire one now.",
                        color = TextSecondary,
                        fontSize = 12.sp,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    val top = state.trending.firstOrNull()
                    if (top != null) fireAlert(top) else viewModel.refreshTrending()
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CoinGeckoLime, contentColor = Obsidian),
                shape = RoundedCornerShape(12.dp),
            ) { Text("Fire Live Push Alert", fontWeight = FontWeight.Bold) }
            (lastAlert ?: state.alertMessage)?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = SolanaEmerald, fontSize = 12.sp)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                if (state.perks?.liveRefreshUnlocked == true) "Seeker perk active — live 10s auto-refresh is ON."
                else "Seeker Genesis / SKR holders unlock live 10s auto-refresh (see Wallet tab).",
                color = TextMuted,
                fontSize = 11.sp,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LiveBadge(state.trendingLive)
            IconButton(onClick = { viewModel.refreshTrending() }) {
                Icon(Icons.Filled.Refresh, contentDescription = "Refresh trending pools", tint = SolanaEmerald)
            }
        }

        if (state.trending.isEmpty()) {
            GlassCard {
                Text("No trending pools right now.", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                Text("Pull to refresh, or check your connection — cached data appears automatically.", color = TextSecondary, fontSize = 12.sp)
            }
        }
        state.trending.forEach { pool ->
            TrendingRow(pool = pool, onAlert = { fireAlert(pool) })
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoinGeckoAttributionPill()
            Text("GeckoTerminal Onchain", color = TextMuted, fontSize = 11.sp)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun TrendingRow(pool: TrendingPool, onAlert: () -> Unit) {
    val up = pool.priceChange24h >= 0
    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        pool.name,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        pool.dex.uppercase(),
                        color = CoinGeckoLime,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .border(1.dp, CoinGeckoLime.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Liq ${TokenSafetyEngine.formatUsd(pool.liquidityUsd)}  •  Vol ${TokenSafetyEngine.formatUsd(pool.volume24h)}",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (up) Icons.Filled.TrendingUp else Icons.Filled.TrendingDown,
                        contentDescription = null,
                        tint = if (up) SolanaEmerald else Crimson,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        "%+.1f%%".format(pool.priceChange24h),
                        color = if (up) SolanaEmerald else Crimson,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
                Text("24h", color = TextMuted, fontSize = 11.sp)
            }
            IconButton(onClick = onAlert) {
                Icon(Icons.Filled.Notifications, contentDescription = "Alert me about ${pool.symbol}", tint = Amber)
            }
        }
    }
}
