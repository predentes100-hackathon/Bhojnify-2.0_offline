package com.bhojnify.android.utils

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import android.util.Base64
import java.security.MessageDigest

/**
 * PIN (+ optional fingerprint) lock, fully offline. The PIN is stored as a salted PBKDF2 hash.
 * After 5 wrong tries the keypad locks for 30 seconds, doubling each further miss (max 15 min).
 */
object AppLock {
    private const val PREFS = "bhojnify_lock"
    private const val ITERATIONS = 20_000
    const val RELOCK_AFTER_MS = 60_000L

    sealed interface Check {
        data object Ok : Check
        data class Wrong(val attemptsLeft: Int) : Check
        data class LockedOut(val seconds: Long) : Check
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(context: Context) = prefs(context).getString("hash", null) != null

    fun setPin(context: Context, pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs(context).edit()
            .putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("hash", Base64.encodeToString(derive(pin, salt), Base64.NO_WRAP))
            .putInt("failed", 0).putLong("lockout_until", 0)
            .apply()
    }

    fun disable(context: Context) {
        prefs(context).edit().clear().apply()
    }

    fun verify(context: Context, pin: String): Check {
        val p = prefs(context)
        val now = System.currentTimeMillis()
        val until = p.getLong("lockout_until", 0)
        if (until > now) return Check.LockedOut((until - now + 999) / 1000)
        val salt = Base64.decode(p.getString("salt", "") ?: "", Base64.NO_WRAP)
        val stored = Base64.decode(p.getString("hash", "") ?: "", Base64.NO_WRAP)
        if (MessageDigest.isEqual(derive(pin, salt), stored)) {
            p.edit().putInt("failed", 0).putLong("lockout_until", 0).apply()
            return Check.Ok
        }
        val failed = p.getInt("failed", 0) + 1
        val editor = p.edit().putInt("failed", failed)
        return if (failed >= 5) {
            val seconds = minOf(900L, 30L shl (failed - 5).coerceAtMost(5))
            editor.putLong("lockout_until", now + seconds * 1000).apply()
            Check.LockedOut(seconds)
        } else {
            editor.apply()
            Check.Wrong(5 - failed)
        }
    }

    fun biometricEnabled(context: Context) = prefs(context).getBoolean("biometric", false)
    fun setBiometricEnabled(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean("biometric", enabled).apply()

    fun biometricAvailable(context: Context) =
        BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

    fun promptBiometric(activity: FragmentActivity, title: String, cancelLabel: String, onSuccess: () -> Unit) {
        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
        })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setNegativeButtonText(cancelLabel)
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                .build()
        )
    }

    private fun derive(pin: String, salt: ByteArray): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, 256))
            .encoded
}
