package com.example.realapidemo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.realapidemo.data.AuthRepository
import com.example.realapidemo.data.LoginResponse
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed class LoginState {
    data object Idle : LoginState()
    data object Loading : LoginState()
    data class Success(val data: LoginResponse) : LoginState()
    data class Error(val message: String) : LoginState()
}

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val repo: AuthRepository
) : ViewModel() {

    private val _state = MutableStateFlow<LoginState>(LoginState.Idle)
    val state: StateFlow<LoginState> = _state

    fun login(username: String, password: String) {
        if (username.isBlank() || password.isBlank()) {
            _state.value = LoginState.Error("Username and password are required")
            return
        }
        _state.value = LoginState.Loading
        viewModelScope.launch {
            repo.login(username, password)
                .onSuccess { _state.value = LoginState.Success(it) }
                .onFailure { _state.value = LoginState.Error(it.message ?: "Unknown error") }
        }
    }
}
