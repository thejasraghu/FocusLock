package com.focuslock.app.security

import com.focuslock.app.data.prefs.UserPreferencesRepository
import com.focuslock.app.data.repo.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

sealed interface PinResult {
    data object Success : PinResult
    data class Wrong(val attemptsBeforeDelay: Int) : PinResult
    data class LockedOut(val until: Long) : PinResult
    data object NoPin : PinResult
}

/** What PIN UI components need; implemented by [PinManager]. */
interface PinVerifier {
    suspend fun verify(pin: String): PinResult
    suspend fun lockoutUntil(): Long
}

@Singleton
class PinManager @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val prefs: UserPreferencesRepository,
    private val cipher: KeystoreCipher,
) : PinVerifier {

    private val mutex = Mutex()

    suspend fun hasPin(): Boolean = settingsRepository.get().pinHash != null

    suspend fun setPin(pin: String) {
        require(PinHasher.isValidPin(pin)) { "PIN must be 4 to 6 digits" }
        val blob = withContext(Dispatchers.Default) { cipher.encrypt(PinHasher.hash(pin)) }
        settingsRepository.update { it.copy(pinHash = blob) }
        prefs.resetFailures()
    }

    override suspend fun lockoutUntil(): Long = prefs.lockoutUntil()

    override suspend fun verify(pin: String): PinResult = mutex.withLock {
        val now = System.currentTimeMillis()
        val lockedUntil = prefs.lockoutUntil()
        if (lockedUntil > now) return@withLock PinResult.LockedOut(lockedUntil)

        val blob = settingsRepository.get().pinHash ?: return@withLock PinResult.NoPin
        val ok = withContext(Dispatchers.Default) {
            PinHasher.isValidPin(pin) && runCatching { PinHasher.verify(pin, cipher.decrypt(blob)) }.getOrDefault(false)
        }
        if (ok) {
            prefs.resetFailures()
            PinResult.Success
        } else {
            val failures = prefs.registerFailure()
            if (failures >= FREE_ATTEMPTS) {
                val until = now + lockoutDuration(failures)
                prefs.setLockoutUntil(until)
                PinResult.LockedOut(until)
            } else {
                PinResult.Wrong(FREE_ATTEMPTS - failures)
            }
        }
    }

    companion object {
        /** Wrong attempts allowed before delays start. */
        const val FREE_ATTEMPTS = 5

        /** 30 s after the 5th miss, doubling each further miss, capped at 15 minutes. */
        fun lockoutDuration(failures: Int): Long {
            val exponent = (failures - FREE_ATTEMPTS).coerceIn(0, 5)
            return (30_000L shl exponent).coerceAtMost(15 * 60_000L)
        }
    }
}
