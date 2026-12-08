package com.geckotap_seeker

import com.geckotap_seeker.domain.TokenSafetyEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Deterministic JUnit 4 tests for the pure-Kotlin TokenSafetyEngine.
 * No Android, no network, no randomness — safe to run in CI.
 */
class TokenSafetyEngineTest {

    private val prices = mapOf(
        "SOL" to 172.45,
        "USDC" to 1.0,
        "JUP" to 0.42,
        "BONK" to 0.00001234,
        "WIF" to 0.85,
    )

    @Test
    fun base58_validSolanaAddress_isAccepted() {
        assertTrue(TokenSafetyEngine.isValidBase58Address("JUPyiwrYJFskUPiHa7hkeR8VUtAeFoSYbKedZNsDvCN"))
        assertTrue(TokenSafetyEngine.isValidBase58Address("So11111111111111111111111111111111111111112"))
        assertTrue(TokenSafetyEngine.isValidBase58Address("DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263"))
    }

    @Test
    fun base58_invalidInputs_areRejected() {
        assertFalse(TokenSafetyEngine.isValidBase58Address(null))
        assertFalse(TokenSafetyEngine.isValidBase58Address(""))
        assertFalse(TokenSafetyEngine.isValidBase58Address("not-a-solana-address"))
        // '0', 'O', 'I', 'l' are not in the Base58 alphabet.
        assertFalse(TokenSafetyEngine.isValidBase58Address("JUPyiwrYJFskUPiHa7hkeR8VUtAeFoSYbKedZNsDvCN0"))
        assertFalse(TokenSafetyEngine.isValidBase58Address("short"))
        assertFalse(TokenSafetyEngine.isValidBase58Address("11111111111111111111111111111111111111111111111111"))
    }

    @Test
    fun verifiedRegistry_recognisesKnownMintsOnly() {
        assertTrue(TokenSafetyEngine.isVerifiedMint(TokenSafetyEngine.JUP_MINT))
        assertTrue(TokenSafetyEngine.isVerifiedMint(TokenSafetyEngine.BONK_MINT))
        assertTrue(TokenSafetyEngine.isVerifiedMint(TokenSafetyEngine.USDC_MINT))
        assertFalse(TokenSafetyEngine.isVerifiedMint("RugTrap11111111111111111111111111111111"))
        assertEquals("JUP", TokenSafetyEngine.symbolForMint(TokenSafetyEngine.JUP_MINT))
        assertNull(TokenSafetyEngine.symbolForMint("RugTrap11111111111111111111111111111111"))
    }

    @Test
    fun solanaPayUri_buildAndParse_roundTrip() {
        val recipient = "JUPyiwrYJFskUPiHa7hkeR8VUtAeFoSYbKedZNsDvCN"
        val uri = TokenSafetyEngine.buildSolanaPayUri(
            recipient = recipient,
            amount = 0.5,
            splToken = TokenSafetyEngine.JUP_MINT,
            label = "GeckoTap",
            message = "GeckoTap POS payment",
        )
        assertTrue(uri.startsWith("solana:$recipient"))
        assertTrue(uri.contains("amount=0.5"))
        assertTrue(uri.contains("spl-token=" + TokenSafetyEngine.JUP_MINT))

        val parsed = TokenSafetyEngine.parseSolanaPayUri(uri)
        assertNotNull(parsed)
        assertEquals(recipient, parsed!!.recipient)
        assertEquals(0.5, parsed.amount!!, 0.000001)
        assertEquals(TokenSafetyEngine.JUP_MINT, parsed.splToken)
        assertEquals("GeckoTap", parsed.label)
    }

    @Test
    fun solanaPayUri_invalidAddress_returnsNull() {
        assertNull(TokenSafetyEngine.parseSolanaPayUri("solana:not-an-address?amount=1"))
        assertNull(TokenSafetyEngine.parseSolanaPayUri(""))
        assertNull(TokenSafetyEngine.parseSolanaPayUri("https://example.com/pay"))
    }

    @Test
    fun fiatToCrypto_idrToSol_isExact() {
        // Rp 50,000 / 16,250 IDR-per-USD = $3.0769… / $172.45 per SOL ≈ 0.017843 SOL
        val sol = TokenSafetyEngine.fiatToCrypto(50_000.0, "IDR", "SOL", prices)
        assertNotNull(sol)
        assertEquals(0.017842, sol!!, 0.00001)
    }

    @Test
    fun fiatToCryptoDirect_usesLiveCoinGeckoIdrPrice() {
        // Live CoinGecko IDR price: 1 SOL = Rp 2,850,000 -> Rp 50,000 = 0.017543859 SOL
        val sol = TokenSafetyEngine.fiatToCryptoDirect(50_000.0, 2_850_000.0, "SOL")
        assertNotNull(sol)
        assertEquals(0.017543859, sol!!, 0.000001)
        assertNull(TokenSafetyEngine.fiatToCryptoDirect(50_000.0, 0.0, "SOL"))
    }

    @Test
    fun fiatToCrypto_usdToUsdc_andUnknownToken() {
        assertEquals(15.0, TokenSafetyEngine.fiatToCrypto(15.0, "USD", "USDC", prices)!!, 0.000001)
        assertNull(TokenSafetyEngine.fiatToCrypto(15.0, "USD", "NOPE", prices))
        assertNull(TokenSafetyEngine.fiatToCrypto(0.0, "USD", "SOL", prices))
        assertNull(TokenSafetyEngine.fiatToCrypto(15.0, "EUR", "SOL", prices))
    }

    @Test
    fun safetyScore_verifiedHealthyPool_isSafe() {
        val score = TokenSafetyEngine.scoreToken(
            liquidityUsd = 1_240_000.0,
            volume24h = 860_000.0,
            priceChange24h = 3.1,
            mint = TokenSafetyEngine.JUP_MINT,
        )
        assertEquals(TokenSafetyEngine.SafetyVerdict.SAFE, score.verdict)
        assertTrue(score.score >= 70)
    }

    @Test
    fun safetyScore_thinLiquidityWashTradeCrash_isDanger() {
        val score = TokenSafetyEngine.scoreToken(
            liquidityUsd = 3_200.0,
            volume24h = 98_000.0, // ~30x turnover = wash-trade signal
            priceChange24h = -62.0,
            mint = "RugTrap11111111111111111111111111111111",
        )
        assertEquals(TokenSafetyEngine.SafetyVerdict.DANGER, score.verdict)
        assertTrue(score.score < 40)
        assertTrue(score.reasons.any { it.contains("Wash-trade", ignoreCase = true) })
    }

    @Test
    fun safetyScore_moderatePool_isCaution() {
        val score = TokenSafetyEngine.scoreToken(
            liquidityUsd = 30_000.0,
            volume24h = 20_000.0, // ~0.66x turnover — normal
            priceChange24h = -30.0,
            mint = "Unknown1111111111111111111111111111111",
        )
        assertEquals(TokenSafetyEngine.SafetyVerdict.CAUTION, score.verdict)
    }

    @Test
    fun formatting_shortAddressAndUsd() {
        assertEquals("JUPy…DvCN", TokenSafetyEngine.shortAddress(TokenSafetyEngine.JUP_MINT))
        assertEquals("$1.24M", TokenSafetyEngine.formatUsd(1_240_000.0))
        assertEquals("$860.0K", TokenSafetyEngine.formatUsd(860_000.0))
    }
}
