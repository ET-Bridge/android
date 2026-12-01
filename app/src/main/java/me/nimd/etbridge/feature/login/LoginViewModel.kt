package me.nimd.etbridge.feature.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.nimd.etbridge.core.data.network.ApiException
import me.nimd.etbridge.core.data.prefs.UserPreferencesRepository
import me.nimd.etbridge.core.data.repo.AuthRepository
import me.nimd.etbridge.core.model.Institute
import me.nimd.etbridge.update.UpdateManager
import me.nimd.etbridge.update.UpdateState
import java.io.IOException
import javax.inject.Inject

data class LoginUiState(
    val institutes: List<Institute> = emptyList(),
    val institutesLoading: Boolean = true,
    val selected: Institute? = null,
    val username: String = "",
    val password: String = "",
    val submitting: Boolean = false,
    val error: String? = null,
    /** Seconds left before another sign-in is allowed after repeated failures. */
    val cooldownSeconds: Int = 0,
) {
    val canSubmit: Boolean
        get() = !submitting && cooldownSeconds == 0 && username.isNotBlank() && password.isNotBlank() &&
            (selected != null || (username.trim().equals("demo", true) && password.trim().equals("demo", true)))
}

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val prefs: UserPreferencesRepository,
    private val updates: UpdateManager,
) : ViewModel() {

    private val _state = MutableStateFlow(LoginUiState())
    val state: StateFlow<LoginUiState> = _state.asStateFlow()

    /** Self-update only exists in the GitHub build. */
    val updatesEnabled: Boolean get() = updates.enabled
    val updateState: StateFlow<UpdateState> get() = updates.state

    fun checkForUpdates() = updates.checkNow()

    private var failures = 0
    private var cooldownJob: Job? = null

    companion object {
        private const val FREE_ATTEMPTS = 5
        private const val BASE_COOLDOWN_S = 30
        private const val MAX_COOLDOWN_S = 15 * 60
    }

    /** Courtesy brake after repeated failed sign-ins (30 s, doubling, capped at 15 min). */
    private fun recordFailure() {
        failures++
        if (failures < FREE_ATTEMPTS) return
        val seconds = (BASE_COOLDOWN_S shl (failures - FREE_ATTEMPTS).coerceAtMost(5)).coerceAtMost(MAX_COOLDOWN_S)
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            for (left in seconds downTo 1) {
                _state.update { it.copy(cooldownSeconds = left) }
                delay(1_000)
            }
            _state.update { it.copy(cooldownSeconds = 0) }
        }
    }

    /**
     * A failure that isn't "wrong password" or "offline" may mean ETLab changed its login and this
     * build can't keep up: look for an update and say so (the dialog opens on the login screen).
     */
    private fun checkUpdateAfterFailure() {
        viewModelScope.launch {
            val m = updates.checkForLoginFailure() ?: return@launch
            _state.update { s ->
                s.copy(error = listOfNotNull(s.error, "ETBridge ${m.versionName} is available and may fix this. Update to continue.").joinToString("\n\n"))
            }
        }
    }

    init {
        viewModelScope.launch {
            val list = auth.institutes().sortedBy { it.name.lowercase() }
            val remembered = prefs.snapshot().lastSelectedInstituteId
            _state.update { s ->
                s.copy(
                    institutes = list,
                    institutesLoading = false,
                    selected = s.selected ?: list.firstOrNull { it.id == remembered },
                )
            }
        }
    }

    fun select(institute: Institute) = _state.update { it.copy(selected = institute, error = null) }

    /** Lets students type a code that isn't in the list (it's their portal's subdomain). */
    fun useCustomCode(code: String) {
        val id = code.trim().lowercase().removeSuffix(".etlab.app").substringAfterLast('/')
        if (id.isBlank()) return
        select(Institute(id = id, name = id.uppercase(), shortName = id.uppercase()))
    }

    fun onUsername(v: String) = _state.update { it.copy(username = v, error = null) }
    fun onPassword(v: String) = _state.update { it.copy(password = v, error = null) }

    fun submit() {
        val s = _state.value
        if (!s.canSubmit) return
        _state.update { it.copy(submitting = true, error = null) }
        viewModelScope.launch {
            try {
                val inst = s.selected
                auth.login(s.username, s.password, inst?.id ?: "demo", inst?.shortName ?: inst?.name, inst?.apiBaseUrl)
                // AppViewModel observes the session and swaps to the main UI.
            } catch (e: ApiException) {
                _state.update { it.copy(submitting = false, error = e.message) }
                // Bad credentials come back as 401 (ETLab answers 200 with login:false).
                if (e.isUnauthorized) recordFailure() else checkUpdateAfterFailure()
            } catch (_: IOException) {
                _state.update { it.copy(submitting = false, error = "Couldn't reach ETLab. Check your connection and try again.") }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // Unexpected response shape, serialization errors… likely an ETLab change.
                _state.update { it.copy(submitting = false, error = e.message ?: "Sign-in failed") }
                checkUpdateAfterFailure()
            }
        }
    }

    fun demo() {
        _state.update { it.copy(submitting = true, error = null) }
        viewModelScope.launch { auth.loginDemo() }
    }
}
