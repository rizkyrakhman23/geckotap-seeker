package com.geckotap_seeker

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import com.funkatronics.encoders.Base58
import com.geckotap_seeker.data.CoinGeckoRepository
import com.geckotap_seeker.data.PricesResult
import com.geckotap_seeker.data.SeekerPerks
import com.geckotap_seeker.data.SolanaRpcClient
import com.geckotap_seeker.data.TokenAuditResult
import com.geckotap_seeker.data.TrendingPool
import com.geckotap_seeker.domain.TokenSafetyEngine
import com.solanamobile.seekerconnect.DappIdentity
import com.solanamobile.seekerconnect.SeekerConnect
import com.solanamobile.seekerconnect.SeekerConnectConfig
import com.solanamobile.seekerconnect.SeekerConnectException
import com.solanamobile.seekerconnect.android.MwaSeekerLink
import com.solanamobile.seekerconnect.android.SharedPreferencesAuthorizationCache
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class WalletUiState(
    val address: String? = null,
    val isLoading: Boolean = false,
    val message: String? = null,
    // GeckoTap live state
    val solBalance: Double? = null,
    val balanceLoading: Boolean = false,
    val prices: PricesResult? = null,
    val trending: List<TrendingPool> = emptyList(),
    val trendingLive: Boolean = false,
    val audit: TokenAuditResult? = null,
    val auditScore: TokenSafetyEngine.SafetyScore? = null,
    val auditLoading: Boolean = false,
    val lastSignature: String? = null,
    val perks: SeekerPerks? = null,
    val perksLoading: Boolean = false,
    val nfcStatus: String? = null,
    val nfcUri: String? = null,
    val pendingNfcWriteUri: String? = null,
    val activeTab: Int = 0,
    val alertMessage: String? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val dialogs = SeekerConnectDialogState()

    private val repository = CoinGeckoRepository(application)
    private val rpcClient = SolanaRpcClient()

    // Host your own Digital Asset Links file at this domain so wallets
    // can verify the app identity:
    // https://docs.solanamobile.com/android-native/using_mobile_wallet_adapter
    private val seekerConnect = SeekerConnect(
        SeekerConnectConfig(
            identity = DappIdentity("GeckoTap", "https://rizkyrakhman23.github.io", "favicon.ico"),
            chain = "solana:devnet",
        ),
        MwaSeekerLink(application),
        SharedPreferencesAuthorizationCache(application),
        dialogs,
    )

    private val _uiState = MutableStateFlow(WalletUiState())
    val uiState: StateFlow<WalletUiState> = _uiState.asStateFlow()

    private var liveRefreshJob: Job? = null

    init {
        seekerConnect.authorization
            .onEach { authorization ->
                val address = authorization?.accounts?.first()?.address
                _uiState.update { it.copy(address = address) }
                if (address != null) {
                    refreshBalance()
                    refreshPerks()
                } else {
                    _uiState.update { it.copy(solBalance = null, perks = null) }
                    stopLiveRefresh()
                }
            }
            .launchIn(viewModelScope)
        viewModelScope.launch { seekerConnect.restore() }
        refreshPrices()
        refreshTrending()
    }

    // ------------------------------------------------------------------
    // Seeker Connect — preserved exactly from the official template
    // ------------------------------------------------------------------
    fun connect(host: ComponentActivity) = host.lifecycleScope.launch {
        perform { seekerConnect.connect(host); null }
    }

    fun signMessage(host: ComponentActivity, message: String) = host.lifecycleScope.launch {
        perform {
            val address = checkNotNull(_uiState.value.address)
            val signature = seekerConnect.signMessages(host, listOf(address), listOf(message.encodeToByteArray())).single()
            val encoded = Base58.encodeToString(signature)
            _uiState.update { it.copy(lastSignature = encoded) }
            "Signature: $encoded"
        }
    }

    /** Sign a Solana Pay payment intent (the raw `solana:...` URI) so the receipt is verifiable. */
    fun signPaymentIntent(host: ComponentActivity, solanaPayUri: String) =
        signMessage(host, "GeckoTap payment intent\n$solanaPayUri")

    /** Sign an audited token safety receipt via Seeker Connect (blocked on DANGER in the UI). */
    fun signAuditReceipt(host: ComponentActivity, audit: TokenAuditResult, score: TokenSafetyEngine.SafetyScore) =
        signMessage(
            host,
            "GeckoTap Safety Receipt\nToken: ${audit.symbol} (${audit.mint})\nVerdict: ${score.verdict} (${score.score}/100)\nLiquidity: ${TokenSafetyEngine.formatUsd(audit.liquidityUsd)}\nData by CoinGecko API",
        )

    fun selectTab(index: Int) {
        _uiState.update { it.copy(activeTab = index.coerceIn(0, 3)) }
    }

    fun armNfcWrite(uri: String) {
        _uiState.update {
            it.copy(
                pendingNfcWriteUri = uri,
                nfcStatus = "NFC Write ARMED — hold an NDEF NFC tag to the back of your phone now.",
            )
        }
    }

    fun clearNfcWrite(statusMessage: String) {
        _uiState.update { it.copy(pendingNfcWriteUri = null, nfcStatus = statusMessage) }
    }

    fun disconnect() = viewModelScope.launch {
        perform { seekerConnect.disconnect(); null }
    }

    private suspend fun perform(action: suspend () -> String?) {
        _uiState.update { it.copy(isLoading = true, message = null) }
        try {
            val message = action()
            _uiState.update { it.copy(message = message) }
        } catch (e: SeekerConnectException) {
            _uiState.update { it.copy(message = "Failed: ${e.code}") }
        } catch (e: Exception) {
            _uiState.update { it.copy(message = "Failed: ${e.message ?: "unknown error"}") }
        } finally {
            _uiState.update { it.copy(isLoading = false) }
        }
    }

    // ------------------------------------------------------------------
    // CoinGecko live data
    // ------------------------------------------------------------------
    fun refreshPrices() = viewModelScope.launch {
        try {
            val result = repository.getPrices()
            _uiState.update { it.copy(prices = result) }
        } catch (_: Exception) {
            _uiState.update { it.copy(prices = CoinGeckoRepository.cachedPrices()) }
        }
    }

    fun refreshTrending() = viewModelScope.launch {
        try {
            val result = repository.getTrendingPools()
            _uiState.update { it.copy(trending = result.pools, trendingLive = result.isLive) }
        } catch (_: Exception) {
            _uiState.update {
                it.copy(trending = CoinGeckoRepository.cachedTrending(), trendingLive = false)
            }
        }
    }

    fun auditMint(mint: String) = viewModelScope.launch {
        val clean = mint.trim()
        if (clean.isEmpty()) return@launch
        _uiState.update { it.copy(auditLoading = true) }
        try {
            val audit = repository.getTokenAudit(clean)
            val score = TokenSafetyEngine.scoreToken(
                liquidityUsd = audit.liquidityUsd,
                volume24h = audit.volume24h,
                priceChange24h = audit.priceChange24h,
                mint = clean,
            )
            _uiState.update { it.copy(audit = audit, auditScore = score, auditLoading = false) }
        } catch (_: Exception) {
            val audit = CoinGeckoRepository.cachedAudit(clean)
            val score = TokenSafetyEngine.scoreToken(
                liquidityUsd = audit.liquidityUsd,
                volume24h = audit.volume24h,
                priceChange24h = audit.priceChange24h,
                mint = clean,
            )
            _uiState.update { it.copy(audit = audit, auditScore = score, auditLoading = false) }
        }
    }

    fun clearAudit() {
        _uiState.update { it.copy(audit = null, auditScore = null) }
    }

    /** Deterministic demo of a thin-liquidity rug trap (no network needed). */
    fun showRugTrapDemo() {
        val mint = "RugTrap11111111111111111111111111111111"
        val audit = TokenAuditResult(
            mint = mint,
            name = "Thin Rug Trap (demo)",
            symbol = "RUG",
            liquidityUsd = 3_200.0,
            volume24h = 98_000.0,
            priceChange24h = -62.0,
            topPools = listOf(
                com.geckotap_seeker.data.TopPool("RUG / SOL", "Raydium", 3_200.0, 98_000.0, -62.0, ""),
            ),
            isLive = false,
            label = "DEMO",
        )
        val score = TokenSafetyEngine.scoreToken(
            liquidityUsd = audit.liquidityUsd,
            volume24h = audit.volume24h,
            priceChange24h = audit.priceChange24h,
            mint = mint,
        )
        _uiState.update { it.copy(audit = audit, auditScore = score, auditLoading = false) }
    }

    // ------------------------------------------------------------------
    // Solana RPC — Devnet balance + Mainnet SGT / SKR perks
    // ------------------------------------------------------------------
    fun refreshBalance() = viewModelScope.launch {
        val address = _uiState.value.address ?: return@launch
        _uiState.update { it.copy(balanceLoading = true) }
        val balance = rpcClient.getBalance(address, SolanaRpcClient.DEVNET_URL)
        _uiState.update { it.copy(solBalance = balance, balanceLoading = false) }
    }

    fun refreshPerks() = viewModelScope.launch {
        val address = _uiState.value.address ?: return@launch
        _uiState.update { it.copy(perksLoading = true) }
        val perks = rpcClient.getSeekerPerks(address, SolanaRpcClient.MAINNET_URL)
        _uiState.update { it.copy(perks = perks, perksLoading = false) }
        if (perks.liveRefreshUnlocked) startLiveRefresh() else stopLiveRefresh()
    }

    /** 10s auto-refresh, unlocked only for Seeker Genesis / SKR holders. */
    private fun startLiveRefresh() {
        if (liveRefreshJob?.isActive == true) return
        liveRefreshJob = viewModelScope.launch {
            while (isActive) {
                delay(10_000)
                refreshPrices()
                refreshTrending()
            }
        }
    }

    private fun stopLiveRefresh() {
        liveRefreshJob?.cancel()
        liveRefreshJob = null
    }

    // ------------------------------------------------------------------
    // NFC + alerts + settings
    // ------------------------------------------------------------------
    fun setNfcReceived(uri: String) {
        _uiState.update { it.copy(nfcUri = uri, nfcStatus = "NFC tag read: $uri") }
        // If the tag carries a mint / Solana Pay URI, audit it immediately.
        TokenSafetyEngine.parseSolanaPayUri(uri)?.splToken?.let { auditMint(it) }
    }

    fun setNfcStatus(status: String) {
        _uiState.update { it.copy(nfcStatus = status) }
    }

    fun setAlertMessage(message: String) {
        _uiState.update { it.copy(alertMessage = message) }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null, alertMessage = null) }
    }

    fun saveSettings(baseUrl: String, apiKey: String) {
        repository.saveSettings(baseUrl, apiKey)
        _uiState.update { it.copy(message = "Settings saved on this device only — no key leaves the phone.") }
        refreshPrices()
        refreshTrending()
    }

    fun customBaseUrl(): String? = repository.customBaseUrl()
    fun apiKeySet(): Boolean = repository.apiKey() != null

    override fun onCleared() {
        stopLiveRefresh()
        super.onCleared()
    }
}
