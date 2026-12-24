package com.pmfamily.app

import android.app.Application
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

sealed interface UiState {
    object Loading : UiState
    object SignedOut : UiState
    class RecoverySetup(val code: String) : UiState
    object RecoveryEntry : UiState
    object Locked : UiState
    object Unlocked : UiState
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val keys = LocalKeys(app)

    private val _state = MutableStateFlow<UiState>(UiState.Loading)
    val state: StateFlow<UiState> = _state

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    private val _notes = MutableStateFlow<List<String>>(emptyList())
    val notes: StateFlow<List<String>> = _notes

    // The account key lives in memory only while the app is unlocked.
    private var ak: ByteArray? = null
    private var pendingAk: ByteArray? = null
    private var pendingCode: String? = null
    private var listener: ListenerRegistration? = null

    val username: String get() = Backend.username

    init {
        if (Backend.uid != null) afterLogin() else _state.value = UiState.SignedOut
    }

    fun clearError() {
        _error.value = null
    }

    fun setError(message: String) {
        _error.value = message
    }

    private fun friendly(e: Throwable): String = when (e) {
        is FirebaseAuthInvalidUserException,
        is FirebaseAuthInvalidCredentialsException -> "Wrong username or password."
        is FirebaseNetworkException -> "No internet. Check your connection and try again."
        is FirebaseTooManyRequestsException -> "Too many tries. Wait a few minutes."
        else -> "Something went wrong (" + e.javaClass.simpleName + ")."
    }

    fun login(username: String, password: String) {
        if (username.isBlank() || password.isEmpty()) {
            _error.value = "Type your username and password."
            return
        }
        viewModelScope.launch {
            _busy.value = true
            _error.value = null
            try {
                Backend.login(username, password)
                afterLoginSuspend()
            } catch (e: Exception) {
                _error.value = friendly(e)
            } finally {
                _busy.value = false
            }
        }
    }

    private fun afterLogin() {
        viewModelScope.launch {
            _busy.value = true
            try {
                afterLoginSuspend()
            } catch (e: Exception) {
                _error.value = friendly(e)
                _state.value = UiState.SignedOut
            } finally {
                _busy.value = false
            }
        }
    }

    private suspend fun afterLoginSuspend() {
        val uid = Backend.uid ?: run {
            _state.value = UiState.SignedOut
            return
        }
        if (keys.has(uid)) {
            _state.value = UiState.Locked
            return
        }
        val wrapped = Backend.getRecovery(uid)
        if (wrapped == null) {
            // First time for this person: make the account key and a recovery code.
            val code = CryptoCore.newRecoveryCode()
            pendingAk = CryptoCore.randomBytes(32)
            pendingCode = code
            _state.value = UiState.RecoverySetup(CryptoCore.formatCode(code))
        } else {
            // New phone: the person must type the recovery code.
            _state.value = UiState.RecoveryEntry
        }
    }

    /** The person says the code is written on paper. Upload the recovery copy, then keep the key here. */
    fun confirmRecoverySaved() {
        val uid = Backend.uid ?: return
        val k = pendingAk ?: return
        val code = pendingCode ?: return
        viewModelScope.launch {
            _busy.value = true
            _error.value = null
            try {
                val rk = CryptoCore.recoveryKey(code, uid)
                val wrapped = CryptoCore.encrypt(rk, k, uid.toByteArray(Charsets.UTF_8))
                CryptoCore.wipe(rk)
                Backend.putRecovery(uid, Base64.encodeToString(wrapped, Base64.NO_WRAP))
                if (!keys.save(uid, k)) {
                    _error.value = "This phone could not store the key safely."
                    return@launch
                }
                ak = k
                pendingAk = null
                pendingCode = null
                startListening(uid)
                _state.value = UiState.Unlocked
            } catch (e: Exception) {
                _error.value = friendly(e)
            } finally {
                _busy.value = false
            }
        }
    }

    fun submitRecoveryCode(input: String) {
        val uid = Backend.uid ?: return
        val code = CryptoCore.normalizeCode(input)
        if (code == null) {
            _error.value = "The code must have 24 letters and numbers."
            return
        }
        viewModelScope.launch {
            _busy.value = true
            _error.value = null
            try {
                val wrapped = Backend.getRecovery(uid)
                if (wrapped == null) {
                    _error.value = "No recovery data was found for this account."
                    return@launch
                }
                val rk = CryptoCore.recoveryKey(code, uid)
                val key = try {
                    CryptoCore.decrypt(
                        rk,
                        Base64.decode(wrapped, Base64.NO_WRAP),
                        uid.toByteArray(Charsets.UTF_8)
                    )
                } catch (e: java.security.GeneralSecurityException) {
                    null
                } finally {
                    CryptoCore.wipe(rk)
                }
                if (key == null) {
                    _error.value = "That recovery code is not correct."
                    return@launch
                }
                if (!keys.save(uid, key)) {
                    _error.value = "This phone could not store the key safely."
                    return@launch
                }
                ak = key
                startListening(uid)
                _state.value = UiState.Unlocked
            } catch (e: Exception) {
                _error.value = friendly(e)
            } finally {
                _busy.value = false
            }
        }
    }

    /** Called after the fingerprint or screen lock succeeded. */
    fun onUnlocked() {
        val uid = Backend.uid ?: return
        val key = keys.load(uid)
        if (key == null) {
            _error.value = "The key on this phone is gone. Type your recovery code."
            _state.value = UiState.RecoveryEntry
            return
        }
        ak = key
        _error.value = null
        startListening(uid)
        _state.value = UiState.Unlocked
    }

    fun lock() {
        if (_state.value != UiState.Unlocked) return
        stopListening()
        CryptoCore.wipe(ak)
        ak = null
        _notes.value = emptyList()
        _state.value = UiState.Locked
    }

    private fun startListening(uid: String) {
        stopListening()
        listener = Backend.listenItems(
            uid,
            onResult = { items ->
                val key = ak
                val aad = uid.toByteArray(Charsets.UTF_8)
                _notes.value = items.map { item ->
                    if (key == null) {
                        "(locked)"
                    } else {
                        try {
                            String(
                                CryptoCore.decrypt(key, Base64.decode(item.ct, Base64.NO_WRAP), aad),
                                Charsets.UTF_8
                            )
                        } catch (e: Exception) {
                            "(cannot open this item)"
                        }
                    }
                }
            },
            onError = { msg -> _error.value = msg }
        )
    }

    private fun stopListening() {
        listener?.remove()
        listener = null
    }

    fun addNote(text: String) {
        val uid = Backend.uid ?: return
        val key = ak ?: return
        if (text.isBlank()) return
        viewModelScope.launch {
            try {
                val ct = CryptoCore.encrypt(key, text.trim().toByteArray(Charsets.UTF_8), uid.toByteArray(Charsets.UTF_8))
                Backend.addItem(uid, Base64.encodeToString(ct, Base64.NO_WRAP))
            } catch (e: Exception) {
                _error.value = friendly(e)
            }
        }
    }

    fun signOut() {
        stopListening()
        CryptoCore.wipe(ak)
        ak = null
        _notes.value = emptyList()
        Backend.signOut()
        _state.value = UiState.SignedOut
    }

    /** Sign out and delete the key from this phone. The recovery code is needed to come back. */
    fun forgetThisPhone() {
        Backend.uid?.let { keys.remove(it) }
        signOut()
    }
}
