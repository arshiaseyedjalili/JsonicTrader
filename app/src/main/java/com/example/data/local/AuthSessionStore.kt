package com.example.data.local

import android.content.Context
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Local session & salted SHA-256 passcode verifier for Jsonic Trader accounts.
 * Persists last authenticated email & biometric quick-login enrollment across app restarts.
 */
class AuthSessionStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("jsonic_auth_prefs", Context.MODE_PRIVATE)

    var lastEmail: String
        get() = prefs.getString("last_email", "") ?: ""
        set(value) { prefs.edit().putString("last_email", value.trim().lowercase()).apply() }

    var biometricEmail: String?
        get() = prefs.getString("biometric_email", null)?.takeIf { it.isNotBlank() }
        set(value) {
            if (value.isNullOrBlank()) {
                prefs.edit().remove("biometric_email").apply()
            } else {
                prefs.edit().putString("biometric_email", value.trim().lowercase()).apply()
            }
        }

    var activeSessionEmail: String?
        get() = prefs.getString("active_session_email", null)?.takeIf { it.isNotBlank() }
        set(value) {
            if (value.isNullOrBlank()) {
                prefs.edit().remove("active_session_email").apply()
            } else {
                prefs.edit().putString("active_session_email", value.trim().lowercase()).apply()
            }
        }

    companion object {
        fun generateSalt(): String {
            val bytes = ByteArray(16)
            SecureRandom().nextBytes(bytes)
            return bytes.joinToString("") { "%02x".format(it) }
        }

        fun hashPasscode(salt: String, passcode: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val hashBytes = digest.digest("$salt:$passcode:jsonic_v3".toByteArray(Charsets.UTF_8))
            return hashBytes.joinToString("") { "%02x".format(it) }
        }

        fun isValidEmail(email: String): Boolean {
            val trimmed = email.trim()
            if (trimmed.length < 5 || !trimmed.contains("@")) return false
            val parts = trimmed.split("@")
            return parts.size == 2 && parts[0].isNotEmpty() && parts[1].contains(".") && parts[1].length >= 3
        }
    }
}
