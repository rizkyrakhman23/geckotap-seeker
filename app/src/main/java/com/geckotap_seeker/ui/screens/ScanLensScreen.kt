@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.camera.core.ExperimentalGetImage::class,
)
package com.geckotap_seeker.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.geckotap_seeker.MainViewModel
import com.geckotap_seeker.data.TokenAuditResult
import com.geckotap_seeker.domain.TokenSafetyEngine
import com.geckotap_seeker.hardware.DeviceHardwareManager
import com.geckotap_seeker.ui.components.CoinGeckoAttributionPill
import com.geckotap_seeker.ui.components.GlassCard
import com.geckotap_seeker.ui.components.KpiPill
import com.geckotap_seeker.ui.components.LiveBadge
import com.geckotap_seeker.ui.components.SafetyScoreGauge
import com.geckotap_seeker.ui.theme.Amber
import com.geckotap_seeker.ui.theme.Crimson
import com.geckotap_seeker.ui.theme.GlassBorder
import com.geckotap_seeker.ui.theme.Obsidian
import com.geckotap_seeker.ui.theme.SolanaEmerald
import com.geckotap_seeker.ui.theme.TextMuted
import com.geckotap_seeker.ui.theme.TextPrimary
import com.geckotap_seeker.ui.theme.TextSecondary
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.Locale
import java.util.concurrent.Executors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanLensScreen(
    viewModel: MainViewModel,
    onSignAudit: (TokenAuditResult, TokenSafetyEngine.SafetyScore) -> Unit,
    onConnectWallet: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val hardware = remember { DeviceHardwareManager(context) }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> hasCameraPermission = granted }

    var manualMint by remember { mutableStateOf("") }
    var lastScanned by remember { mutableStateOf<String?>(null) }
    var sheetOpen by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    LaunchedEffect(state.audit) {
        if (state.audit != null) sheetOpen = true
    }
    LaunchedEffect(state.auditScore?.verdict) {
        when (state.auditScore?.verdict) {
            TokenSafetyEngine.SafetyVerdict.DANGER -> hardware.vibrateDanger()
            TokenSafetyEngine.SafetyVerdict.SAFE -> hardware.vibrateSuccess()
            else -> Unit
        }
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
            Text("Scan Before You Buy", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(
                "Point at any Solana QR or paste a mint — live pool & wash-trade check.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }

        // ---- Adaptive camera preview (fits 5.5" to 6.8" Android screens cleanly) ----
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
                .clip(RoundedCornerShape(18.dp))
                .border(1.dp, GlassBorder, RoundedCornerShape(18.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            if (hasCameraPermission) {
                CameraPreview(
                    modifier = Modifier.fillMaxSize(),
                    onQrFound = { raw ->
                        if (raw != lastScanned) {
                            lastScanned = raw
                            hardware.vibrateTick()
                            val parsed = TokenSafetyEngine.parseSolanaPayUri(raw)
                            when {
                                parsed != null && parsed.splToken != null -> viewModel.auditMint(parsed.splToken)
                                parsed != null -> viewModel.auditMint(parsed.recipient)
                                TokenSafetyEngine.isValidBase58Address(raw.trim()) -> viewModel.auditMint(raw.trim())
                                else -> viewModel.setAlertMessage("QR is not a Solana address or Solana Pay URI.")
                            }
                        }
                    },
                )
                ScanOverlay()
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(16.dp),
                ) {
                    Icon(Icons.Filled.QrCodeScanner, contentDescription = null, tint = SolanaEmerald, modifier = Modifier.size(44.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("Camera access needed to scan QR", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text("Quick-test chips & mint paste below work right away.", color = TextSecondary, fontSize = 12.sp)
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                        colors = ButtonDefaults.buttonColors(containerColor = SolanaEmerald, contentColor = Obsidian),
                    ) { Text("Enable Camera", fontWeight = FontWeight.Bold) }
                }
            }
            if (state.auditLoading) {
                CircularProgressIndicator(color = SolanaEmerald, modifier = Modifier.size(36.dp))
            }
        }

        // ---- Horizontally scrollable quick-test chips (never clipped on narrow/large-font phones) ----
        Text("Quick test", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            QuickChip("JUP Verified") {
                hardware.vibrateTick()
                viewModel.auditMint(TokenSafetyEngine.JUP_MINT)
            }
            QuickChip("BONK Live") {
                hardware.vibrateTick()
                viewModel.auditMint(TokenSafetyEngine.BONK_MINT)
            }
            QuickChip("⚠️ Thin Rug Trap") {
                hardware.vibrateTick()
                viewModel.showRugTrapDemo()
            }
        }

        // ---- Manual mint paste ----
        OutlinedTextField(
            value = manualMint,
            onValueChange = { manualMint = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Paste a Solana mint address") },
            placeholder = { Text("e.g. JUPyiwrYJFskUPiHa7hkeR8VUtAeFoSYbKedZNsDvCN") },
            singleLine = true,
            trailingIcon = {
                IconButton(onClick = {
                    val v = manualMint.trim()
                    if (TokenSafetyEngine.isValidBase58Address(v)) {
                        hardware.vibrateTick()
                        viewModel.auditMint(v)
                    } else {
                        viewModel.setAlertMessage("That does not look like a valid Solana mint address.")
                    }
                }) { Icon(Icons.Filled.Search, contentDescription = "Audit mint", tint = SolanaEmerald) }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = SolanaEmerald,
                unfocusedBorderColor = GlassBorder,
                focusedLabelColor = SolanaEmerald,
                unfocusedLabelColor = TextMuted,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                cursorColor = SolanaEmerald,
            ),
            shape = RoundedCornerShape(14.dp),
        )
        state.alertMessage?.let {
            Text(it, color = Amber, fontSize = 12.sp)
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LiveBadge(state.audit?.isLive ?: (state.prices?.isLive == true))
            Text(
                "Audits pull GeckoTerminal top Solana pools.",
                color = TextMuted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(12.dp))
    }

    // ---- Bottom sheet: audit result + live Seeker Connect safety receipt signing ----
    if (sheetOpen && state.audit != null) {
        val audit = state.audit!!
        val score = state.auditScore
        ModalBottomSheet(
            onDismissRequest = {
                sheetOpen = false
                lastScanned = null
                viewModel.clearAudit()
            },
            sheetState = sheetState,
            containerColor = com.geckotap_seeker.ui.theme.GlassCard,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            audit.name,
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            audit.symbol + "  •  " + TokenSafetyEngine.shortAddress(audit.mint),
                            color = TextSecondary,
                            fontSize = 13.sp,
                        )
                    }
                    LiveBadge(audit.isLive)
                }
                Spacer(Modifier.height(16.dp))
                if (score != null) {
                    SafetyScoreGauge(score.score, score.verdict)
                    Spacer(Modifier.height(12.dp))
                    if (score.verdict == TokenSafetyEngine.SafetyVerdict.DANGER) {
                        GlassCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Warning, contentDescription = null, tint = Crimson)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "DANGER — signing locked. Thin liquidity or wash-trade signals detected.",
                                    color = Crimson,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    KpiPill("Liquidity", TokenSafetyEngine.formatUsd(audit.liquidityUsd), modifier = Modifier.weight(1f))
                    KpiPill("24h Vol", TokenSafetyEngine.formatUsd(audit.volume24h), modifier = Modifier.weight(1f))
                    KpiPill(
                        "24h %",
                        "%+.1f%%".format(Locale.US, audit.priceChange24h),
                        tone = if (audit.priceChange24h >= 0) SolanaEmerald else Crimson,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(12.dp))
                if (score != null) {
                    GlassCard {
                        Text("Why this score", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Spacer(Modifier.height(8.dp))
                        score.reasons.forEach { reason ->
                            Text("•  $reason", color = TextSecondary, fontSize = 13.sp)
                            Spacer(Modifier.height(4.dp))
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                audit.topPools.forEach { pool ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            pool.name,
                            color = TextSecondary,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            pool.dex + "  •  " + TokenSafetyEngine.formatUsd(pool.liquidityUsd),
                            color = TextPrimary,
                            fontSize = 13.sp,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }
                Spacer(Modifier.height(16.dp))

                // Real Seeker Connect Signing CTA — locked Crimson on DANGER, signs audit proof on SAFE/CAUTION!
                val isDanger = score?.verdict == TokenSafetyEngine.SafetyVerdict.DANGER
                Button(
                    onClick = {
                        if (score == null || isDanger) return@Button
                        if (state.address == null) {
                            hardware.vibrateTick()
                            onConnectWallet()
                        } else {
                            hardware.vibrateSuccess()
                            onSignAudit(audit, score)
                        }
                    },
                    enabled = !isDanger && !state.isLoading,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isDanger) Crimson.copy(alpha = 0.35f) else SolanaEmerald,
                        contentColor = if (isDanger) Color.White else Obsidian,
                        disabledContainerColor = Crimson.copy(alpha = 0.35f),
                        disabledContentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Filled.Shield, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when {
                            isDanger -> "Seeker Sign — LOCKED (DANGER)"
                            state.address == null -> "Connect Wallet to Sign Receipt"
                            else -> "Sign Safety Receipt (${score?.verdict ?: "SAFE"})"
                        },
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                state.message?.let { msg ->
                    Spacer(Modifier.height(8.dp))
                    Text(msg, color = SolanaEmerald, fontSize = 12.sp)
                }
                Spacer(Modifier.height(10.dp))
                CoinGeckoAttributionPill()
            }
        }
    }
}

@Composable
private fun QuickChip(label: String, onClick: () -> Unit) {
    FilterChip(
        selected = false,
        onClick = onClick,
        label = { Text(label, fontSize = 12.sp, maxLines = 1) },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Color.White.copy(alpha = 0.05f),
            labelColor = TextPrimary,
        ),
        border = BorderStroke(1.dp, GlassBorder),
    )
}

@Composable
private fun ScanOverlay() {
    val transition = rememberInfiniteTransition(label = "laser")
    val y by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200), RepeatMode.Reverse),
        label = "laser-y",
    )
    Box(modifier = Modifier.fillMaxSize().padding(22.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .offset(y = ((196 * y).dp))
                .background(SolanaEmerald.copy(alpha = 0.85f)),
        )
        val bracket = Modifier.size(26.dp)
        Box(bracket.align(Alignment.TopStart).border(3.dp, SolanaEmerald, RoundedCornerShape(topStart = 12.dp)))
        Box(bracket.align(Alignment.TopEnd).border(3.dp, SolanaEmerald, RoundedCornerShape(topEnd = 12.dp)))
        Box(bracket.align(Alignment.BottomStart).border(3.dp, SolanaEmerald, RoundedCornerShape(bottomStart = 12.dp)))
        Box(bracket.align(Alignment.BottomEnd).border(3.dp, SolanaEmerald, RoundedCornerShape(bottomEnd = 12.dp)))
        Text(
            "Align Solana QR inside the frame",
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 12.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp),
        )
    }
}

@Composable
private fun CameraPreview(modifier: Modifier = Modifier, onQrFound: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val scanner = remember {
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .build(),
        )
    }
    DisposableEffect(Unit) {
        onDispose {
            try {
                ProcessCameraProvider.getInstance(context).get().unbindAll()
            } catch (_: Exception) {
            }
            try { scanner.close() } catch (_: Exception) { }
            executor.shutdown()
        }
    }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
            cameraProviderFuture.addListener({
                try {
                    val provider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                    analysis.setAnalyzer(executor) { imageProxy ->
                        val mediaImage = imageProxy.image
                        if (mediaImage == null) {
                            imageProxy.close()
                            return@setAnalyzer
                        }
                        val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
                        scanner.process(image)
                            .addOnSuccessListener { barcodes ->
                                barcodes.firstOrNull()?.rawValue?.let { onQrFound(it) }
                            }
                            .addOnCompleteListener { imageProxy.close() }
                    }
                    provider.unbindAll()
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis,
                    )
                } catch (_: Exception) {
                }
            }, ContextCompat.getMainExecutor(ctx))
            previewView
        },
    )
}
