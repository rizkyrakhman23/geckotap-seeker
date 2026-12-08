package com.geckotap_seeker.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class SeekerPerks(
    val hasSkr: Boolean,
    val skrBalance: Double,
    val hasSgt: Boolean,
    val sgtNote: String,
    val splTokenCount: Int,
) {
    val hasAnyPerk: Boolean get() = hasSkr || hasSgt
    /** Live 10s auto-refresh unlocks when any Seeker perk is held. */
    val liveRefreshUnlocked: Boolean get() = hasAnyPerk
}

/**
 * Lightweight Solana JSON-RPC client (OkHttp + org.json only).
 * Devnet by default for the balance shown in the Wallet tab; Mainnet
 * for SPL / Seeker-perk checks, because SGT / SKR live on Mainnet.
 */
class SolanaRpcClient {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(18, TimeUnit.SECONDS)
        .build()

    /** Native SOL balance in SOL (lamports / 1e9), or null on any failure. */
    suspend fun getBalance(address: String, rpcUrl: String = DEVNET_URL): Double? =
        withContext(Dispatchers.IO) {
            try {
                val body = rpc(rpcUrl, "getBalance", JSONArray().put(address))
                    ?: return@withContext null
                val lamports = JSONObject(body)
                    .optJSONObject("result")?.optLong("value", -1L) ?: -1L
                if (lamports < 0) null else lamports / 1_000_000_000.0
            } catch (_: Exception) {
                null
            }
        }

    /**
     * Seeker Genesis Token / SKR status via getTokenAccountsByOwner.
     *
     * SKR is a plain SPL token — mint filter works:
     * SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3
     *
     * SGT is a Token-2022 *group NFT* (group mint
     * GT22s89nU4iWFkNXj1Bw6uYhJJWDRPpShHt4Bk8f99Te). A plain mint filter
     * cannot detect group members, so this method checks both the SPL
     * program and the Token-2022 program for the group mint and reports
     * the honest limitation in [SeekerPerks.sgtNote] instead of faking
     * a definitive "no SGT" verdict. A full DAS (getAssetsByOwner)
     * check needs a Helius key and is intentionally not bundled.
     */
    suspend fun getSeekerPerks(address: String, rpcUrl: String = MAINNET_URL): SeekerPerks =
        withContext(Dispatchers.IO) {
            try {
                var skrBalance = 0.0
                var hasSgt = false
                var count = 0
                for (program in listOf(TOKEN_PROGRAM_ID, TOKEN_2022_PROGRAM_ID)) {
                    val params = JSONArray()
                        .put(address)
                        .put(JSONObject().put("programId", program))
                        .put(JSONObject().put("encoding", "jsonParsed"))
                    val body = rpc(rpcUrl, "getTokenAccountsByOwner", params) ?: continue
                    val values = JSONObject(body)
                        .optJSONObject("result")?.optJSONArray("value") ?: JSONArray()
                    count += values.length()
                    for (i in 0 until values.length()) {
                        val info = values.optJSONObject(i)
                            ?.optJSONObject("account")
                            ?.optJSONObject("data")
                            ?.optJSONObject("parsed")
                            ?.optJSONObject("info") ?: continue
                        val mint = info.optString("mint", "")
                        val amount = info.optJSONObject("tokenAmount")?.optDouble("uiAmount", 0.0) ?: 0.0
                        if (mint == SKR_MINT && amount > 0) skrBalance += amount
                        if (mint == SGT_GROUP_MINT && amount > 0) hasSgt = true
                    }
                }
                SeekerPerks(
                    hasSkr = skrBalance > 0,
                    skrBalance = skrBalance,
                    hasSgt = hasSgt,
                    sgtNote = if (hasSgt) "SGT group member detected on-chain"
                    else "SGT is a Token-2022 group NFT — full DAS check needs a Helius key (not bundled)",
                    splTokenCount = count,
                )
            } catch (_: Exception) {
                SeekerPerks(false, 0.0, false, "Perk check unavailable offline", 0)
            }
        }

    private fun rpc(url: String, method: String, params: JSONArray): String? {
        val payload = JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", 1)
            .put("method", method)
            .put("params", params)
            .toString()
        val request = Request.Builder().url(url)
            .post(payload.toRequestBody("application/json".toMediaType()))
            .header("Accept", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            return response.body?.string()
        }
    }

    companion object {
        const val DEVNET_URL = "https://api.devnet.solana.com"
        const val MAINNET_URL = "https://api.mainnet-beta.solana.com"
        const val SKR_MINT = "SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3"
        const val SGT_GROUP_MINT = "GT22s89nU4iWFkNXj1Bw6uYhJJWDRPpShHt4Bk8f99Te"
        const val TOKEN_PROGRAM_ID = "TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA"
        const val TOKEN_2022_PROGRAM_ID = "TokenzQdBNbLqP5VEhdkAS6EPFLC1PHnBqCXEpPxuEb"
    }
}
