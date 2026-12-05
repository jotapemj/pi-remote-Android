package com.jotapeveloper.piremote.ui.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jotapeveloper.piremote.AppContainer
import com.jotapeveloper.piremote.data.Credentials
import com.jotapeveloper.piremote.protocol.link.BridgeAddress
import com.jotapeveloper.piremote.protocol.link.LinkStatus
import com.jotapeveloper.piremote.protocol.link.PairException
import com.jotapeveloper.piremote.protocol.link.PairOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class LoginScreen { FORM, SCANNER, PAIRING }

enum class LoginError {
    BAD_ADDRESS, NO_TOKEN, UNREACHABLE, TOKEN_REFUSED,
    CODE_EXPIRED, NO_HOST, DENIED, PAIR_EXPIRED, NOT_A_CODE, CAMERA_DENIED,
}

data class LoginUi(
    val screen: LoginScreen = LoginScreen.FORM,
    val address: String = "",
    val token: String = "",
    val busy: Boolean = false,
    val error: LoginError? = null,
    val pairDigits: String = "",
    /** When the PC stops waiting (epoch ms); 0 = not known yet. */
    val pairDeadline: Long = 0,
)

/**
 * First run: QR (Connect device on the PC) or address + token by hand.
 * Credentials are saved only after the bridge answered with a snapshot.
 */
class LoginViewModel(private val app: AppContainer) : ViewModel() {

    private val _ui = MutableStateFlow(LoginUi())
    val ui: StateFlow<LoginUi> = _ui.asStateFlow()

    private var pairJob: Job? = null

    fun onAddress(text: String) {
        // the startup link carries the token: split it into both fields
        val parsed = BridgeAddress.parse(text)
        if (parsed?.token != null) {
            _ui.update { it.copy(address = parsed.display, token = parsed.token!!, error = null) }
        } else {
            _ui.update { it.copy(address = text, error = null) }
        }
    }

    fun onToken(text: String) = _ui.update { it.copy(token = text.trim(), error = null) }

    fun connectManual() {
        val s = _ui.value
        val addr = BridgeAddress.parse(s.address) ?: return fail(LoginError.BAD_ADDRESS)
        val token = s.token.ifBlank { addr.token.orEmpty() }
        if (token.isBlank()) return fail(LoginError.NO_TOKEN)
        viewModelScope.launch { connect(addr, token) }
    }

    fun openScanner() = _ui.update { it.copy(screen = LoginScreen.SCANNER, error = null) }

    fun closeScanner() = _ui.update { it.copy(screen = LoginScreen.FORM) }

    fun cameraDenied() = _ui.update { it.copy(screen = LoginScreen.FORM, error = LoginError.CAMERA_DENIED) }

    fun onScanned(text: String) {
        if (_ui.value.screen != LoginScreen.SCANNER) return     // analyzer fires repeatedly
        val addr = BridgeAddress.parse(text)
        when {
            addr?.pairCode != null -> pair(addr, addr.pairCode!!)
            addr?.token != null -> {
                _ui.update { it.copy(screen = LoginScreen.FORM, address = addr.display, token = addr.token!!) }
                viewModelScope.launch { connect(addr, addr.token!!) }
            }
            else -> _ui.update { it.copy(screen = LoginScreen.FORM, error = LoginError.NOT_A_CODE) }
        }
    }

    fun cancelPairing() {
        pairJob?.cancel()
        _ui.update { it.copy(screen = LoginScreen.FORM, busy = false) }
    }

    private fun pair(addr: BridgeAddress, code: String) {
        _ui.update {
            it.copy(screen = LoginScreen.PAIRING, address = addr.display, pairDigits = "",
                pairDeadline = 0, error = null)
        }
        pairJob?.cancel()
        pairJob = viewModelScope.launch {
            try {
                val ticket = app.pairing.request(addr, code)
                _ui.update {
                    it.copy(pairDigits = ticket.digits,
                        pairDeadline = System.currentTimeMillis() + ticket.waitSeconds * 1000)
                }
                when (val out = app.pairing.await(addr, ticket)) {
                    is PairOutcome.Approved -> {
                        _ui.update { it.copy(screen = LoginScreen.FORM, token = out.token) }
                        connect(addr, out.token)
                    }
                    PairOutcome.Denied -> backToForm(LoginError.DENIED)
                    PairOutcome.Expired -> backToForm(LoginError.PAIR_EXPIRED)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: PairException) {
                backToForm(
                    when (e.reason) {
                        PairException.Reason.EXPIRED -> LoginError.CODE_EXPIRED
                        PairException.Reason.NO_HOST -> LoginError.NO_HOST
                        else -> LoginError.UNREACHABLE
                    }
                )
            }
        }
    }

    /** Opens the real link; saving the credentials switches the app to the chat. */
    private suspend fun connect(addr: BridgeAddress, token: String) {
        _ui.update { it.copy(busy = true, error = null) }
        app.link.start(addr, token)
        val result = withTimeoutOrNull(CONNECT_TIMEOUT_MS) {
            app.link.status.first {
                it == LinkStatus.Up || it == LinkStatus.Rejected ||
                    (it is LinkStatus.Down && it.failures > 0)
            }
        }
        when (result) {
            LinkStatus.Up -> app.credentials.save(Credentials(addr, token))
            LinkStatus.Rejected -> { app.link.stop(); fail(LoginError.TOKEN_REFUSED) }
            else -> { app.link.stop(); fail(LoginError.UNREACHABLE) }
        }
        _ui.update { it.copy(busy = false) }
    }

    private fun backToForm(e: LoginError) =
        _ui.update { it.copy(screen = LoginScreen.FORM, busy = false, error = e) }

    private fun fail(e: LoginError) = _ui.update { it.copy(error = e, busy = false) }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 10_000L
    }
}
