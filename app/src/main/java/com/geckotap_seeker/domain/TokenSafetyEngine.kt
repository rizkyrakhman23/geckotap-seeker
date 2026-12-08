package com.geckotap_seeker.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.abs

/**
 * Pure Kotlin safety + conversion engine. No Android dependencies,
 * 100% unit-testable on the JVM. All CoinGecko / RPC data is fed in
 * as plain numbers — this class never does networking.
 */
object TokenSafetyEngine {

    // Verified mint registry — exact mint addresses, never tickers alone.
    // SOL has no SPL mint; wrapped SOL is used where a mint is required.
    const val WRAPPED_SOL_MINT = "So11111111111111111111111111111111111111112"
    const val USDC_MINT = "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v"
    const val JUP_MINT = "JUPyiwrYJFskUPiHa7hkeR8VUtAeFoSYbKedZNsDvCN"
    const val BONK_MINT = "DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263"
    const val WIF_MINT = "EKpQGSJtjMFqKZ9KQanSqYXRcF8fBopzLHYxdM65zcjm"
    const val SKR_MINT = "SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3"
    // Seeker Genesis Token is a Token-2022 group NFT. Its group mint is
    // GT22s89nU4iWFkNXj1Bw6uYhJJWDRPpShHt4Bk8f99Te — a plain
    // getTokenAccountsByOwner mint filter cannot detect group members,
    // so SolanaRpcClient flags SGT separately and honestly (see there).
    const val SGT_GROUP_MINT = "GT22s89nU4iWFkNXj1Bw6uYhJJWDRPpShHt4Bk8f99Te"

    val VERIFIED_MINTS: Map<String, String> = mapOf(
        "SOL" to WRAPPED_SOL_MINT,
        "USDC" to USDC_MINT,
        "JUP" to JUP_MINT,
        "BONK" to BONK_MINT,
        "WIF" to WIF_MINT,
        "SKR" to SKR_MINT,
    )

    /** CoinGecko `simple/price` id for each pay token. */
    val COINGECKO_IDS: Map<String, String> = mapOf(
        "SOL" to "solana",
        "USDC" to "usd-coin",
        "JUP" to "jupiter-exchange-solana",
        "BONK" to "bonk",
        "WIF" to "dogwifcoin",
    )

    /** Decimals used when formatting a crypto amount for a Solana Pay URI. */
    val TOKEN_DECIMALS: Map<String, Int> = mapOf(
        "SOL" to 9,
        "USDC" to 6,
        "JUP" to 6,
        "BONK" to 5,
        "WIF" to 6,
        "SKR" to 6,
    )

    private const val BASE58_ALPHABET = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"

    // ------------------------------------------------------------------
    // Base58 validation
    // ------------------------------------------------------------------

    /** True only for a plausible Solana address / mint: 32–44 Base58 chars decoding to 32 bytes. */
    fun isValidBase58Address(input: String?): Boolean {
        if (input.isNullOrBlank()) return false
        val s = input.trim()
        if (s.length < 32 || s.length > 44) return false
        if (s.any { it !in BASE58_ALPHABET }) return false
        return try {
            decodeBase58(s).size == 32
        } catch (_: Exception) {
            false
        }
    }

    fun isVerifiedMint(mint: String?): Boolean {
        if (mint.isNullOrBlank()) return false
        return VERIFIED_MINTS.values.any { it.equals(mint.trim(), ignoreCase = false) }
    }

    fun symbolForMint(mint: String?): String? =
        VERIFIED_MINTS.entries.firstOrNull { it.value == mint?.trim() }?.key

    /** Minimal Base58 decode (no external dependency, JVM + Android safe). */
    fun decodeBase58(input: String): ByteArray {
        var num = BigDecimal.ZERO
        val base = BigDecimal(58)
        for (c in input) {
            val digit = BASE58_ALPHABET.indexOf(c)
            require(digit >= 0) { "Invalid Base58 character: $c" }
            num = num.multiply(base).add(BigDecimal(digit))
        }
        // Count leading '1's -> leading zero bytes.
        var leadingZeros = 0
        for (c in input) {
            if (c == '1') leadingZeros++ else break
        }
        val bytes = if (num == BigDecimal.ZERO) byteArrayOf() else num.toBigInteger().toByteArray()
        // BigInteger may prepend a sign byte; drop it.
        val stripped = if (bytes.isNotEmpty() && bytes[0] == 0.toByte()) bytes.copyOfRange(1, bytes.size) else bytes
        val out = ByteArray(leadingZeros + stripped.size)
        stripped.copyInto(out, leadingZeros)
        return out
    }

    // ------------------------------------------------------------------
    // Solana Pay URI — https://docs.solanapay.com/spec
    // ------------------------------------------------------------------

    data class SolanaPayRequest(
        val recipient: String,
        val amount: Double?,
        val splToken: String?,
        val label: String?,
        val message: String?,
        val memo: String?,
    )

    fun parseSolanaPayUri(uri: String): SolanaPayRequest? {
        val raw = uri.trim()
        if (raw.isEmpty()) return null
        // Accept a bare address, a solana: URI, or a full https link wrapping one.
        val withoutScheme = when {
            raw.startsWith("solana:", ignoreCase = true) -> raw.substringAfter("solana:")
            raw.startsWith("https://", ignoreCase = true) -> return null
            else -> raw
        }
        val address = withoutScheme.substringBefore("?").trim()
        if (!isValidBase58Address(address)) return null
        val query = withoutScheme.substringAfter("?", "")
        val params = parseQuery(query)
        val amount = params["amount"]?.toDoubleOrNull()?.takeIf { it > 0 }
        val splToken = params["spl-token"]?.takeIf { isValidBase58Address(it) }
        return SolanaPayRequest(
            recipient = address,
            amount = amount,
            splToken = splToken,
            label = params["label"]?.let { decode(it) },
            message = params["message"]?.let { decode(it) },
            memo = params["memo"]?.let { decode(it) },
        )
    }

    fun buildSolanaPayUri(
        recipient: String,
        amount: Double?,
        splToken: String? = null,
        label: String? = null,
        message: String? = null,
    ): String {
        require(isValidBase58Address(recipient)) { "Invalid Solana recipient address" }
        val sb = StringBuilder("solana:").append(recipient)
        val params = mutableListOf<String>()
        if (amount != null && amount > 0) {
            params += "amount=" + trimAmount(amount)
        }
        if (!splToken.isNullOrBlank() && isValidBase58Address(splToken)) {
            params += "spl-token=$splToken"
        }
        if (!label.isNullOrBlank()) params += "label=" + encode(label)
        if (!message.isNullOrBlank()) params += "message=" + encode(message)
        if (params.isNotEmpty()) sb.append("?").append(params.joinToString("&"))
        return sb.toString()
    }

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        return query.split("&").mapNotNull { part ->
            val eq = part.indexOf('=')
            if (eq <= 0) null else part.substring(0, eq) to part.substring(eq + 1)
        }.toMap()
    }

    private fun encode(v: String): String = URLEncoder.encode(v, "UTF-8").replace("+", "%20")
    private fun decode(v: String): String = try {
        URLDecoder.decode(v, "UTF-8")
    } catch (_: Exception) {
        v
    }

    private fun trimAmount(amount: Double): String =
        BigDecimal.valueOf(amount).setScale(9, RoundingMode.DOWN).stripTrailingZeros().toPlainString()

    // ------------------------------------------------------------------
    // Safety & wash-trade forensics — 0..100, higher is safer
    // ------------------------------------------------------------------

    enum class SafetyVerdict { SAFE, CAUTION, DANGER }

    data class SafetyScore(
        val score: Int,
        val verdict: SafetyVerdict,
        val reasons: List<String>,
    )

    /**
     * Scoring inputs (all from GeckoTerminal / CoinGecko Onchain):
     * - [liquidityUsd]: top-pool USD liquidity. Thin liquidity is the #1 rug signal.
     * - [volume24h]: 24h volume. Turnover = volume / liquidity; absurd turnover
     *   (> 10x) is classic wash trading, near-zero turnover is a dead pool.
     * - [priceChange24h]: percent, e.g. -62.0 or +180.0. Extreme moves are dangerous.
     * - [mint]: exact mint; verified registry mints earn trust, unknown mints do not.
     */
    fun scoreToken(
        liquidityUsd: Double?,
        volume24h: Double?,
        priceChange24h: Double?,
        mint: String?,
    ): SafetyScore {
        val reasons = mutableListOf<String>()
        var score = 100
        val verified = isVerifiedMint(mint)
        if (verified) {
            reasons += "Verified mint in GeckoTap registry"
        } else {
            score -= 25
            reasons += "Unverified mint — not in the SOL / USDC / JUP / BONK / WIF registry"
        }

        val liq = liquidityUsd ?: 0.0
        when {
            liq <= 0.0 -> { score -= 35; reasons += "No measurable pool liquidity" }
            liq < 10_000 -> { score -= 30; reasons += "Very thin liquidity (\$${formatUsd(liq)}) — easy to rug" }
            liq < 50_000 -> { score -= 15; reasons += "Thin liquidity (\$${formatUsd(liq)})" }
            liq < 250_000 -> { score -= 5; reasons += "Modest liquidity (\$${formatUsd(liq)})" }
            else -> reasons += "Healthy liquidity (\$${formatUsd(liq)})"
        }

        val vol = volume24h ?: 0.0
        val turnover = if (liq > 0) vol / liq else 0.0
        when {
            liq > 0 && turnover > 10.0 -> { score -= 30; reasons += "Wash-trade signal: 24h turnover ${"%.1f".format(Locale.US, turnover)}x liquidity" }
            liq > 0 && turnover > 5.0 -> { score -= 15; reasons += "High turnover ${"%.1f".format(Locale.US, turnover)}x — possible wash trading" }
            liq > 0 && turnover < 0.01 && vol > 0 -> { score -= 5; reasons += "Almost no trading activity" }
            liq > 0 -> reasons += "Turnover ${"%.2f".format(Locale.US, turnover)}x — normal range"
        }

        val change = priceChange24h ?: 0.0
        when {
            change <= -50.0 -> { score -= 25; reasons += "Crashed ${"%.1f".format(Locale.US, change)}% in 24h" }
            change <= -25.0 -> { score -= 12; reasons += "Down ${"%.1f".format(Locale.US, change)}% in 24h" }
            change >= 200.0 -> { score -= 20; reasons += "Up ${"%.1f".format(Locale.US, change)}% in 24h — parabolic, likely pumped" }
            change >= 100.0 -> { score -= 10; reasons += "Up ${"%.1f".format(Locale.US, change)}% in 24h — very hot" }
            else -> reasons += "24h move ${"%+.1f".format(Locale.US, change)}% — within normal range"
        }

        val clamped = score.coerceIn(0, 100)
        val verdict = when {
            clamped >= 70 -> SafetyVerdict.SAFE
            clamped >= 40 -> SafetyVerdict.CAUTION
            else -> SafetyVerdict.DANGER
        }
        return SafetyScore(score = clamped, verdict = verdict, reasons = reasons)
    }

    // ------------------------------------------------------------------
    // Fiat -> crypto conversion (live CoinGecko prices fed in as USD)
    // ------------------------------------------------------------------

    /**
     * Convert a fiat amount to a crypto amount.
     * [usdPricesBySymbol] maps e.g. "SOL" -> 172.45 (USD per 1 token).
     * IDR is converted at a fixed reference rate of 16,250 IDR/USD only
     * when the caller passes an IDR amount — the live USD price still
     * comes from CoinGecko. Returns null for unknown tokens / bad input.
     */
    fun fiatToCrypto(
        fiatAmount: Double,
        fiatCurrency: String,
        tokenSymbol: String,
        usdPricesBySymbol: Map<String, Double>,
    ): Double? {
        if (fiatAmount <= 0) return null
        val usdPrice = usdPricesBySymbol[tokenSymbol.uppercase(Locale.US)] ?: return null
        if (usdPrice <= 0) return null
        val usdAmount = when (fiatCurrency.uppercase(Locale.US)) {
            "USD" -> fiatAmount
            "IDR" -> fiatAmount / IDR_PER_USD
            else -> return null
        }
        val raw = usdAmount / usdPrice
        val decimals = TOKEN_DECIMALS[tokenSymbol.uppercase(Locale.US)] ?: 6
        return BigDecimal.valueOf(raw).setScale(decimals, RoundingMode.DOWN).toDouble()
    }

    /**
     * Convert a fiat amount directly using the live CoinGecko price denominated
     * in that exact fiat currency (e.g., live CoinGecko SOL/IDR or SOL/USD price),
     * avoiding any hardcoded FX rate when CoinGecko live multi-fiat quotes are available.
     */
    fun fiatToCryptoDirect(
        fiatAmount: Double,
        tokenPriceInFiat: Double?,
        tokenSymbol: String,
    ): Double? {
        if (fiatAmount <= 0 || tokenPriceInFiat == null || tokenPriceInFiat <= 0) return null
        val raw = fiatAmount / tokenPriceInFiat
        val decimals = TOKEN_DECIMALS[tokenSymbol.uppercase(Locale.US)] ?: 6
        return BigDecimal.valueOf(raw).setScale(decimals, RoundingMode.DOWN).toDouble()
    }

    fun cryptoToFiat(
        cryptoAmount: Double,
        tokenSymbol: String,
        usdPricesBySymbol: Map<String, Double>,
    ): Pair<Double, Double>? {
        if (cryptoAmount <= 0) return null
        val usdPrice = usdPricesBySymbol[tokenSymbol.uppercase(Locale.US)] ?: return null
        if (usdPrice <= 0) return null
        val usd = cryptoAmount * usdPrice
        return usd to usd * IDR_PER_USD
    }

    const val IDR_PER_USD: Double = 16_250.0

    // ------------------------------------------------------------------
    // Formatting helpers (tabular numerals are applied in the UI layer)
    // ------------------------------------------------------------------

    fun formatUsd(value: Double): String = when {
        value >= 1_000_000 -> "$" + "%.2f".format(Locale.US, value / 1_000_000) + "M"
        value >= 1_000 -> "$" + "%.1f".format(Locale.US, value / 1_000) + "K"
        value >= 1 -> "$" + "%.2f".format(Locale.US, value)
        value > 0 -> "$" + "%.6f".format(Locale.US, value)
        else -> "$0.00"
    }

    fun formatIdr(value: Double): String =
        "Rp " + "%,.0f".format(Locale.US, value).replace(',', '.')

    fun formatPrice(value: Double): String = when {
        value >= 1 -> "%.2f".format(Locale.US, value)
        value >= 0.01 -> "%.4f".format(Locale.US, value)
        else -> "%.6f".format(Locale.US, value)
    }

    fun shortAddress(address: String?): String {
        if (address.isNullOrBlank()) return "—"
        if (address.length <= 8) return address
        return address.take(4) + "…" + address.takeLast(4)
    }

    fun absChange(change: Double?): Double = abs(change ?: 0.0)
}
