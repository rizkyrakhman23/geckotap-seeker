@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.geckotap_seeker.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.geckotap_seeker.MainViewModel
import com.geckotap_seeker.domain.TokenSafetyEngine
import com.geckotap_seeker.hardware.DeviceHardwareManager
import com.geckotap_seeker.ui.components.CoinGeckoAttributionPill
import com.geckotap_seeker.ui.components.GlassCard
import com.geckotap_seeker.ui.components.LiveBadge
import com.geckotap_seeker.ui.components.PulsingNfcRadarRing
import com.geckotap_seeker.ui.components.RowLabelValue
import com.geckotap_seeker.ui.theme.Amber
import com.geckotap_seeker.ui.theme.GlassBorder
import com.geckotap_seeker.ui.theme.Obsidian
import com.geckotap_seeker.ui.theme.SolanaEmerald
import com.geckotap_seeker.ui.theme.SolanaPurple
import com.geckotap_seeker.ui.theme.TextMuted
import com.geckotap_seeker.ui.theme.TextPrimary
import com.geckotap_seeker.ui.theme.TextSecondary
import java.util.Locale

/**
 * Tab 2 — QRIS-style crypto POS. Merchant enters local fiat (IDR or USD),
 * GeckoTap converts live via CoinGecko multi-fiat prices, and writes/reads
 * Solana Pay over real Android NFC NDEF + QR code + Seeker Connect signing.
 */
@Composable
fun NfcPayScreen(
    viewModel: MainViewModel,
    onSignPayment: (String) -> Unit,
    onConnectWallet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val hardware = remember { DeviceHardwareManager(context) }

    var fiatCurrency by remember { mutableStateOf("IDR") }
    var amountText by remember { mutableStateOf("50000") }
    var token by remember { mutableStateOf("SOL") }

    val fiatAmount = amountText.replace(",", "").toDoubleOrNull()?.takeIf { it > 0 } ?: 0.0
    val liveFiatPrices = state.prices?.priceBySymbol(fiatCurrency) ?: emptyMap()
    val cryptoAmount = TokenSafetyEngine.fiatToCryptoDirect(
        fiatAmount = fiatAmount,
        tokenPriceInFiat = liveFiatPrices[token],
        tokenSymbol = token,
    ) ?: TokenSafetyEngine.fiatToCrypto(
        fiatAmount = fiatAmount,
        fiatCurrency = fiatCurrency,
        tokenSymbol = token,
        usdPricesBySymbol = state.prices?.usdPriceBySymbol() ?: emptyMap(),
    )

    val recipient = state.address ?: TokenSafetyEngine.WRAPPED_SOL_MINT
    val splToken = if (token == "SOL") null else TokenSafetyEngine.VERIFIED_MINTS[token]
    val solanaPayUri = remember(recipient, cryptoAmount, splToken) {
        if (cryptoAmount != null && cryptoAmount > 0) {
            TokenSafetyEngine.buildSolanaPayUri(
                recipient = recipient,
                amount = cryptoAmount,
                splToken = splToken,
                label = "GeckoTap",
                message = "GeckoTap POS payment",
            )
        } else {
            "solana:$recipient"
        }
    }
    val qrBitmap: Bitmap? = remember(solanaPayUri) { hardware.createQrBitmap(solanaPayUri, 512) }
    val hasNfc = remember { hardware.hasNfc() }
    val isNfcArmed = state.pendingNfcWriteUri != null
    val fiatLabel = if (fiatCurrency == "IDR") {
        TokenSafetyEngine.formatIdr(fiatAmount)
    } else {
        "$" + "%.2f".format(Locale.US, fiatAmount)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Obsidian)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column {
            Text("NFC Tap-to-Pay", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text("QRIS-style POS — live CoinGecko IDR/USD conversion to any Solana token.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }

        // ---- Fiat POS Card (custom input + quick pills + IDR/USD toggle) ----
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Amount due", color = TextSecondary, fontSize = 13.sp)
                OutlinedButton(
                    onClick = {
                        hardware.vibrateTick()
                        fiatCurrency = if (fiatCurrency == "IDR") "USD" else "IDR"
                        amountText = if (fiatCurrency == "IDR") "50000" else "15"
                    },
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Icon(Icons.Filled.SwapHoriz, contentDescription = null, tint = SolanaEmerald, modifier = Modifier.size(16.dp))
                    Text(" $fiatCurrency ↔ ${if (fiatCurrency == "IDR") "USD" else "IDR"}", color = SolanaEmerald, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                fiatLabel,
                style = MaterialTheme.typography.displaySmall,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = amountText,
                onValueChange = { raw ->
                    if (raw.all { it.isDigit() || it == '.' } && raw.length <= 12) amountText = raw
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Enter custom $fiatCurrency amount") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SolanaEmerald,
                    unfocusedBorderColor = GlassBorder,
                    focusedLabelColor = SolanaEmerald,
                    unfocusedLabelColor = TextMuted,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    cursorColor = SolanaEmerald,
                ),
                shape = RoundedCornerShape(12.dp),
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    Triple("USD", "5", "\$5"),
                    Triple("USD", "15", "\$15"),
                    Triple("IDR", "50000", "Rp 50K"),
                    Triple("IDR", "100000", "Rp 100K"),
                ).forEach { (cur, rawAmt, label) ->
                    FilterChip(
                        selected = fiatCurrency == cur && amountText == rawAmt,
                        onClick = {
                            hardware.vibrateTick()
                            fiatCurrency = cur
                            amountText = rawAmt
                        },
                        label = { Text(label, fontSize = 12.sp, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SolanaEmerald,
                            selectedLabelColor = Obsidian,
                            containerColor = Color.White.copy(alpha = 0.05f),
                            labelColor = TextPrimary,
                        ),
                    )
                }
            }
        }

        // ---- Token chips (horizontally scrollable for narrow screens) ----
        Text("Customer pays with", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("SOL", "USDC", "JUP", "BONK").forEach { sym ->
                FilterChip(
                    selected = token == sym,
                    onClick = {
                        hardware.vibrateTick()
                        token = sym
                    },
                    label = { Text(sym, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = SolanaPurple,
                        selectedLabelColor = Color.White,
                        containerColor = Color.White.copy(alpha = 0.05f),
                        labelColor = TextPrimary,
                    ),
                )
            }
        }
        GlassCard {
            RowLabelValue(
                "Live CoinGecko ($token)",
                state.prices?.quote(token)?.let {
                    if (fiatCurrency == "IDR") TokenSafetyEngine.formatIdr(it.idr) else "$" + TokenSafetyEngine.formatPrice(it.usd)
                } ?: "—",
            )
            Spacer(Modifier.height(6.dp))
            RowLabelValue(
                "Customer pays",
                if (cryptoAmount != null) "${"%.6f".format(Locale.US, cryptoAmount)} $token" else "—",
                valueColor = SolanaEmerald,
            )
            Spacer(Modifier.height(6.dp))
            RowLabelValue("Recipient", TokenSafetyEngine.shortAddress(recipient))
            Spacer(Modifier.height(8.dp))
            LiveBadge(state.prices?.isLive == true)
        }

        // ---- NFC radar + QR card (with real NFC NDEF write arming) ----
        GlassCard {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Box(contentAlignment = Alignment.Center) {
                    PulsingNfcRadarRing(size = 156.dp)
                    Icon(Icons.Filled.Nfc, contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
                }
                Text(
                    when {
                        isNfcArmed -> "NFC WRITE ARMED — tap an NDEF tag to the back of your phone"
                        hasNfc -> "Hold a phone or NFC tag near to tap-pay"
                        else -> "QR-only mode — this device has no NFC hardware"
                    },
                    color = if (isNfcArmed) SolanaEmerald else TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (isNfcArmed) FontWeight.Bold else FontWeight.Normal,
                )
                Spacer(Modifier.height(12.dp))
                if (qrBitmap != null) {
                    Image(
                        bitmap = qrBitmap.asImageBitmap(),
                        contentDescription = "Solana Pay QR code",
                        modifier = Modifier
                            .size(196.dp)
                            .background(Color.White, RoundedCornerShape(12.dp))
                            .border(1.dp, GlassBorder, RoundedCornerShape(12.dp))
                            .padding(8.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(solanaPayUri, color = TextMuted, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            hardware.vibrateTick()
                            if (!hasNfc) {
                                viewModel.setNfcStatus("No NFC adapter on this device — QR code above works on every phone.")
                            } else if (isNfcArmed) {
                                viewModel.clearNfcWrite("NFC write disarmed.")
                            } else {
                                viewModel.armNfcWrite(solanaPayUri)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isNfcArmed) Amber else SolanaPurple,
                            contentColor = if (isNfcArmed) Obsidian else Color.White,
                        ),
                    ) {
                        Text(
                            if (isNfcArmed) "Cancel NFC Write" else "NFC Tap Write",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Button(
                        onClick = {
                            hardware.vibrateTick()
                            val msg = state.nfcUri?.let { "Last NFC read: $it" }
                                ?: "Ready — tap any Solana Pay NFC tag to read it."
                            viewModel.setNfcStatus(msg)
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White.copy(alpha = 0.08f),
                            contentColor = TextPrimary,
                        ),
                    ) { Text("NFC Read", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                state.nfcStatus?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = Amber, fontSize = 12.sp)
                }
            }
        }

        // ---- Bottom CTA: real Seeker Connect signing (thumb zone) ----
        Button(
            onClick = {
                if (state.address == null) {
                    hardware.vibrateTick()
                    onConnectWallet()
                } else {
                    hardware.vibrateSuccess()
                    onSignPayment(solanaPayUri)
                }
            },
            enabled = !state.isLoading,
            modifier = Modifier.fillMaxWidth().height(54.dp),
            colors = ButtonDefaults.buttonColors(containerColor = SolanaEmerald, contentColor = Obsidian),
            shape = RoundedCornerShape(14.dp),
        ) {
            Text(
                if (state.address == null) "Connect Wallet to Sign Payment" else "Sign Payment Intent via Seeker Connect",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        state.message?.let {
            Text(it, color = SolanaEmerald, fontSize = 12.sp)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoinGeckoAttributionPill()
            Text("Solana Pay • NFC • QR", color = TextMuted, fontSize = 11.sp)
        }
        Spacer(Modifier.height(12.dp))
    }
}
