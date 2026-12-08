package com.geckotap_seeker

import android.app.PendingIntent
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color as AndroidColor
import android.nfc.NfcAdapter
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.geckotap_seeker.hardware.DeviceHardwareManager
import com.geckotap_seeker.ui.components.CoinGeckoAttributionPill
import com.geckotap_seeker.ui.screens.NfcPayScreen
import com.geckotap_seeker.ui.screens.PocketRadarScreen
import com.geckotap_seeker.ui.screens.ScanLensScreen
import com.geckotap_seeker.ui.screens.WalletSeekerScreen
import com.geckotap_seeker.ui.theme.GeckotapSeekerTheme
import com.geckotap_seeker.ui.theme.GlassBorder
import com.geckotap_seeker.ui.theme.GlassCard
import com.geckotap_seeker.ui.theme.Obsidian
import com.geckotap_seeker.ui.theme.SolanaEmerald
import com.geckotap_seeker.ui.theme.TextMuted
import com.geckotap_seeker.ui.theme.TextPrimary
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogs

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: MainViewModel
    private lateinit var hardware: DeviceHardwareManager
    private var nfcAdapter: NfcAdapter? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        viewModel = ViewModelProvider(this)[MainViewModel::class.java]
        hardware = DeviceHardwareManager(this)
        DeviceHardwareManager.createNotificationChannel(this)
        nfcAdapter = try { NfcAdapter.getDefaultAdapter(this) } catch (_: Exception) { null }
        handleIntent(intent)

        setContent {
            GeckotapSeekerTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                var settingsOpen by remember { mutableStateOf(false) }
                var proxyUrl by remember { mutableStateOf(viewModel.customBaseUrl() ?: "") }
                var apiKey by remember { mutableStateOf("") }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Obsidian),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .imePadding(),
                    ) {
                        // Universal top bar — respects notch / punch-hole on every Android OEM.
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    "🦎 GeckoTap",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (state.address != null) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(SolanaEmerald),
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CoinGeckoAttributionPill()
                                IconButton(
                                    onClick = {
                                        hardware.vibrateTick()
                                        settingsOpen = true
                                    },
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = TextMuted)
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            when (state.activeTab) {
                                0 -> ScanLensScreen(
                                    viewModel = viewModel,
                                    onSignAudit = { audit, score ->
                                        viewModel.signAuditReceipt(this@MainActivity, audit, score)
                                    },
                                    onConnectWallet = { viewModel.connect(this@MainActivity) },
                                )
                                1 -> NfcPayScreen(
                                    viewModel = viewModel,
                                    onSignPayment = { uri -> viewModel.signPaymentIntent(this@MainActivity, uri) },
                                    onConnectWallet = { viewModel.connect(this@MainActivity) },
                                )
                                2 -> PocketRadarScreen(viewModel = viewModel)
                                else -> WalletSeekerScreen(
                                    viewModel = viewModel,
                                    onConnect = { viewModel.connect(this@MainActivity) },
                                    onSignMessage = { msg -> viewModel.signMessage(this@MainActivity, msg) },
                                    onDisconnect = { viewModel.disconnect() },
                                )
                            }
                        }
                        Spacer(Modifier.height(82.dp))
                    }

                    // Floating pill bottom navigation — sits safely above 3-button & gesture nav bars.
                    FloatingBottomNav(
                        selected = state.activeTab,
                        onSelect = { idx ->
                            if (idx != state.activeTab) {
                                hardware.vibrateTick()
                                viewModel.selectTab(idx)
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    )
                }
                SeekerConnectDialogs(viewModel.dialogs)

                if (settingsOpen) {
                    AlertDialog(
                        onDismissRequest = { settingsOpen = false },
                        title = { Text("Settings — optional", color = TextPrimary) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    "Leave both blank for the public CoinGecko endpoints (no key, works out of the box). " +
                                        "A custom proxy base URL or Analyst key is saved ONLY in SharedPreferences on this device.",
                                    color = TextMuted,
                                    fontSize = 12.sp,
                                )
                                OutlinedTextField(
                                    value = proxyUrl,
                                    onValueChange = { proxyUrl = it },
                                    label = { Text("Custom proxy base URL (optional)") },
                                    placeholder = { Text("https://your-worker.workers.dev") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                OutlinedTextField(
                                    value = apiKey,
                                    onValueChange = { apiKey = it },
                                    label = { Text("CoinGecko Analyst key (optional)") },
                                    placeholder = { Text("x-cg-pro-api-key — never committed") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Text(
                                    if (viewModel.apiKeySet()) "A key is already saved on this device." else "No key saved.",
                                    color = TextMuted,
                                    fontSize = 12.sp,
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                viewModel.saveSettings(proxyUrl, apiKey)
                                settingsOpen = false
                            }) { Text("Save", color = SolanaEmerald) }
                        },
                        dismissButton = {
                            TextButton(onClick = { settingsOpen = false }) { Text("Cancel", color = TextMuted) }
                        },
                        containerColor = GlassCard,
                    )
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // NFC foreground dispatch — null-safe, supports BOTH Read & Write
    // ------------------------------------------------------------------
    override fun onResume() {
        super.onResume()
        try {
            val adapter = nfcAdapter ?: return
            if (!adapter.isEnabled) return
            val intent = Intent(this, javaClass).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pending = PendingIntent.getActivity(this, 0, intent, flags)
            val ndefFilter = IntentFilter(NfcAdapter.ACTION_NDEF_DISCOVERED).apply {
                try { addDataScheme("solana") } catch (_: Exception) { }
            }
            val filters = arrayOf(
                ndefFilter,
                IntentFilter(NfcAdapter.ACTION_TECH_DISCOVERED),
                IntentFilter(NfcAdapter.ACTION_TAG_DISCOVERED),
            )
            adapter.enableForegroundDispatch(this, pending, filters, null)
        } catch (_: Exception) {
            // NFC is best-effort; QR mode covers devices without it.
        }
    }

    override fun onPause() {
        try { nfcAdapter?.disableForegroundDispatch(this) } catch (_: Exception) { }
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.hasExtra("geckotap_tab")) {
            viewModel.selectTab(intent.getIntExtra("geckotap_tab", 0))
        }
        // If user armed NFC Write on the NFC Pay tab, write the Solana Pay URI directly to the tapped tag.
        val writeUri = viewModel.uiState.value.pendingNfcWriteUri
        val tag = hardware.extractTag(intent)
        if (writeUri != null && tag != null) {
            val result = hardware.writeNfcUri(tag, writeUri)
            if (result.startsWith("NFC write OK")) hardware.vibrateSuccess() else hardware.vibrateDanger()
            viewModel.clearNfcWrite(result)
            return
        }
        // Otherwise read any Solana Pay NDEF URI from the tapped tag.
        val uri = hardware.readNdefUri(intent)
        if (uri != null) {
            hardware.vibrateSuccess()
            viewModel.setNfcReceived(uri)
        } else if (tag != null) {
            hardware.vibrateTick()
            viewModel.setNfcStatus("NFC tag detected! Tap 'NFC Tap Write' first to write a Solana Pay URI onto this tag.")
        }
    }
}

private data class NavItem(val label: String, val icon: ImageVector)

@Composable
private fun FloatingBottomNav(
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val items = listOf(
        NavItem("Scan", Icons.Filled.QrCodeScanner),
        NavItem("Pay", Icons.Filled.Nfc),
        NavItem("Radar", Icons.Filled.ShowChart),
        NavItem("Wallet", Icons.Filled.AccountBalanceWallet),
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(GlassCard.copy(alpha = 0.96f))
            .border(1.dp, GlassBorder, RoundedCornerShape(28.dp))
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { index, item ->
            val isSelected = index == selected
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (isSelected) SolanaEmerald.copy(alpha = 0.16f) else Color.Transparent)
                    .clickable { onSelect(index) }
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    item.icon,
                    contentDescription = item.label,
                    tint = if (isSelected) SolanaEmerald else TextMuted,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    item.label,
                    color = if (isSelected) SolanaEmerald else TextMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}
