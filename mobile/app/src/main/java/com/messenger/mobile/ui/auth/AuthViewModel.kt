package com.messenger.mobile.ui.auth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.messenger.mobile.data.AppContainer
import com.messenger.mobile.data.container
import com.messenger.mobile.data.toUserMessage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

enum class SessionState { Loading, LoggedOut, LoggedIn }

class AuthViewModel(private val container: AppContainer) : ViewModel() {

    var session by mutableStateOf(SessionState.Loading); private set
    var isBusy by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set

    init {
        viewModelScope.launch {
            val remember = container.sessionStore.remember.first()
            if (container.repo.currentUid != null && remember) {
                session = SessionState.LoggedIn
            } else {
                container.repo.logout()
                session = SessionState.LoggedOut
            }
        }
    }

    fun submit(isRegister: Boolean, username: String, displayName: String, password: String, remember: Boolean) {
        if (isBusy) return
        viewModelScope.launch {
            isBusy = true
            error = null
            try {
                if (isRegister) container.repo.register(username.trim(), displayName.trim(), password)
                else container.repo.login(username, password)
                container.sessionStore.save(remember)
                session = SessionState.LoggedIn
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.toUserMessage()
            } finally {
                isBusy = false
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            container.repo.logout()
            container.sessionStore.save(false)
            session = SessionState.LoggedOut
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { AuthViewModel(container()) }
        }
    }
}