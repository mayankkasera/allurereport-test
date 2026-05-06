package com.example.realapidemo.data

import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepository @Inject constructor(
    private val api: AuthApi
) {
    suspend fun login(username: String, password: String): Result<LoginResponse> = runCatching {
        val resp = api.login(LoginRequest(username, password))
        if (resp.isSuccessful) {
            resp.body() ?: error("Empty body")
        } else {
            val errMsg = resp.errorBody()?.string().orEmpty()
            error("HTTP ${resp.code()}: $errMsg")
        }
    }
}
