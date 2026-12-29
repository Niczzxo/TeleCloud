package app.telecloud.cloud

import android.content.Context
import android.util.Log
import androidx.compose.ui.unit.dp
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Spacing tokens preserving UI-file parity values (no redesign). */
object TcSpacing {
    val xs = 4.dp; val sm = 8.dp; val md = 12.dp; val lg = 16.dp
    val xl = 20.dp; val xxl = 24.dp; val xxxl = 32.dp
    val screen = 16.dp; val card = 15.dp; val sheet = 20.dp
}

/** Structured, privacy-safe logging: event code + exception class only.
 * Never log phone, OTP, PIN, API hash, file names/paths or payloads. */
object TcLog {
    @Volatile var enabled: Boolean = true
    fun redact(text: String): String = text
        .replace(Regex("\\+?\\d[\\d\\s-]{6,}\\d"), "[number]")
        .replace(Regex("(?i)(pin|otp|password|hash|token)\\s*[:=]\\s*\\S+"), "$1=[redacted]")
        .take(160)
    fun w(event: String, error: Throwable? = null) {
        if (!enabled) return
        try { Log.w("TeleCloud", redact(event) + (error?.let { " " + it.javaClass.simpleName } ?: "")) }
        catch (_: Exception) { }
    }
    fun i(event: String) {
        if (!enabled) return
        try { Log.i("TeleCloud", redact(event)) } catch (_: Exception) { }
    }
}

/** App-lock PIN: PBKDF2-HmacSHA256, per-install salt, constant-time
 * compare, exponential lockout. Legacy salted-SHA256 hashes migrate on
 * first correct entry. Vault PIN already uses VaultCrypto PBKDF2 600k. */
object PinSecurity {
    const val ITERATIONS = 210_000
    fun newRecord(pin: String): String {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = derive(pin, salt, ITERATIONS)
        return "pbkdf2:$ITERATIONS:${salt.toHex()}:${hash.toHex()}"
    }
    fun verify(pin: String, record: String): Boolean {
        val parts = record.split(":")
        if (parts.size == 4 && parts[0] == "pbkdf2") {
            val iterations = parts[1].toIntOrNull() ?: return false
            val salt = parts[2].fromHex() ?: return false
            val expected = parts[3].fromHex() ?: return false
            return MessageDigest.isEqual(expected, derive(pin, salt, iterations))
        }
        // Legacy record: hex SHA-256 of "telecloud_app_lock:<pin>".
        val legacy = MessageDigest.getInstance("SHA-256")
            .digest("telecloud_app_lock:$pin".toByteArray(Charsets.UTF_8)).toHex()
        return MessageDigest.isEqual(record.toByteArray(), legacy.toByteArray())
    }
    fun isLegacy(record: String): Boolean = !record.startsWith("pbkdf2:")
    private fun derive(pin: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally { spec.clearPassword() }
    }
    private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }
    private fun String.fromHex(): ByteArray? = try {
        if (length % 2 != 0) null else ByteArray(length / 2) {
            substring(it * 2, it * 2 + 2).toInt(16).toByte()
        }
    } catch (_: Exception) { null }
}

/** Exponential lockout: 5 free tries, then 30s doubling to 30 min. */
object PinLockout {
    fun lockMillis(failedAttempts: Int): Long = when {
        failedAttempts < 5 -> 0L
        else -> minOf(30_000L shl minOf(failedAttempts - 5, 6), 30 * 60_000L)
    }
    fun remainingMs(untilMs: Long, nowMs: Long = System.currentTimeMillis()): Long =
        maxOf(0L, untilMs - nowMs)
    fun label(remainingMs: Long): String {
        val s = (remainingMs + 999) / 1000
        return if (s < 60) "Try again in ${s}s" else "Try again in ${(s + 59) / 60} min"
    }
}

class PinAttemptStore(context: Context, name: String) {
    private val prefs = context.getSharedPreferences("telecloud_pin_guard_$name", Context.MODE_PRIVATE)
    fun lockedRemainingMs(): Long = PinLockout.remainingMs(prefs.getLong("until", 0L))
    fun recordFailure(): Long {
        val attempts = prefs.getInt("attempts", 0) + 1
        val lock = PinLockout.lockMillis(attempts)
        prefs.edit().putInt("attempts", attempts)
            .putLong("until", if (lock > 0) System.currentTimeMillis() + lock else 0L).apply()
        TcLog.w("pin_failure")
        return lock
    }
    fun recordSuccess() { prefs.edit().remove("attempts").remove("until").apply() }
}
