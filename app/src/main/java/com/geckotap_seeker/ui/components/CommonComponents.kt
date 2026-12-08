package com.geckotap_seeker.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geckotap_seeker.domain.TokenSafetyEngine
import com.geckotap_seeker.ui.theme.Amber
import com.geckotap_seeker.ui.theme.CoinGeckoLime
import com.geckotap_seeker.ui.theme.Crimson
import com.geckotap_seeker.ui.theme.GlassBorder
import com.geckotap_seeker.ui.theme.GlassCard
import com.geckotap_seeker.ui.theme.SolanaEmerald
import com.geckotap_seeker.ui.theme.TextMuted
import com.geckotap_seeker.ui.theme.TextPrimary
import com.geckotap_seeker.ui.theme.TextSecondary

/** Mandatory attribution — visible on every screen. */
@Composable
fun CoinGeckoAttributionPill(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = CoinGeckoLime.copy(alpha = 0.14f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(CoinGeckoLime),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                "Data by CoinGecko API",
                color = CoinGeckoLime,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
fun LiveBadge(isLive: Boolean, modifier: Modifier = Modifier) {
    val color = if (isLive) SolanaEmerald else Amber
    val label = if (isLive) "● LIVE CoinGecko API" else "CACHED REF"
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.14f),
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, GlassBorder, RoundedCornerShape(18.dp)),
        shape = RoundedCornerShape(18.dp),
        color = GlassCard,
    ) {
        Column(modifier = Modifier.padding(16.dp)) { content() }
    }
}

@Composable
fun KpiPill(label: String, value: String, tone: Color = TextPrimary, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = Color.White.copy(alpha = 0.04f),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, color = TextMuted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text(
                value,
                color = tone,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                style = TextStyle(fontFeatureSettings = "tnum"),
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Canvas arc gauge for a 0–100 safety score. */
@Composable
fun SafetyScoreGauge(
    score: Int,
    verdict: TokenSafetyEngine.SafetyVerdict,
    modifier: Modifier = Modifier,
    size: Dp = 148.dp,
) {
    val color = when (verdict) {
        TokenSafetyEngine.SafetyVerdict.SAFE -> SolanaEmerald
        TokenSafetyEngine.SafetyVerdict.CAUTION -> Amber
        TokenSafetyEngine.SafetyVerdict.DANGER -> Crimson
    }
    val label = when (verdict) {
        TokenSafetyEngine.SafetyVerdict.SAFE -> "SAFE"
        TokenSafetyEngine.SafetyVerdict.CAUTION -> "CAUTION"
        TokenSafetyEngine.SafetyVerdict.DANGER -> "DANGER"
    }
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(size)) {
            val stroke = Stroke(width = 14f, cap = StrokeCap.Round)
            drawArc(
                color = Color.White.copy(alpha = 0.08f),
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                style = stroke,
            )
            drawArc(
                color = color,
                startAngle = 135f,
                sweepAngle = 270f * (score.coerceIn(0, 100) / 100f),
                useCenter = false,
                style = stroke,
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "$score",
                style = MaterialTheme.typography.displaySmall,
                color = color,
            )
            Text(label, color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text("/ 100", color = TextSecondary, fontSize = 11.sp)
        }
    }
}

/** Pulsing concentric rings for the NFC radar. */
@Composable
fun PulsingNfcRadarRing(modifier: Modifier = Modifier, size: Dp = 180.dp) {
    val transition = rememberInfiniteTransition(label = "nfc-radar")
    val scale by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Restart),
        label = "radar-scale",
    )
    val alpha by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Restart),
        label = "radar-alpha",
    )
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(size)) {
            val c = center
            val r = (size.toPx() / 2f) * scale
            drawCircle(color = SolanaEmerald.copy(alpha = alpha), radius = r, style = Stroke(width = 3f))
            drawCircle(color = SolanaEmerald.copy(alpha = 0.25f), radius = size.toPx() * 0.32f, style = Stroke(width = 2f))
            drawCircle(color = SolanaEmerald.copy(alpha = 0.12f), radius = size.toPx() * 0.45f, style = Stroke(width = 2f))
            drawCircle(color = SolanaEmerald, radius = 10f, center = c)
            drawCircle(color = Color.White, radius = 4f, center = c)
        }
        // Centre label is drawn by the caller screen if needed.
        Box(modifier = Modifier.alpha(0f)) { Text("") }
    }
}

@Composable
fun SectionTitle(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
    }
}

@Composable
fun RowLabelValue(label: String, value: String, valueColor: Color = TextPrimary) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = TextSecondary, fontSize = 13.sp)
        Text(value, color = valueColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, style = TextStyle(fontFeatureSettings = "tnum"))
    }
}

fun verdictColor(verdict: TokenSafetyEngine.SafetyVerdict): Color = when (verdict) {
    TokenSafetyEngine.SafetyVerdict.SAFE -> SolanaEmerald
    TokenSafetyEngine.SafetyVerdict.CAUTION -> Amber
    TokenSafetyEngine.SafetyVerdict.DANGER -> Crimson
}
