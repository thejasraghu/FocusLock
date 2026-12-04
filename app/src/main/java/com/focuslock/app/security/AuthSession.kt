package com.focuslock.app.security

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Short-lived "recently authenticated" window so the user isn't asked for the PIN on every tap while
 * editing limits. Held in memory only: killing the app or waiting [DEFAULT_WINDOW_MS] ends it.
 */
@Singleton
class AuthSession @Inject constructor() {
    private val until = MutableStateFlow(0L)
    val authenticatedUntil: StateFlow<Long> = until.asStateFlow()

    fun isValid(now: Long = System.currentTimeMillis()): Boolean = until.value > now

    fun grant(windowMs: Long = DEFAULT_WINDOW_MS) {
        until.value = System.currentTimeMillis() + windowMs
    }

    fun clear() {
        until.value = 0L
    }

    companion object {
        const val DEFAULT_WINDOW_MS = 5 * 60_000L
    }
}
