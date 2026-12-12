package com.crazifiedstudios.focuslens.system

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.crazifiedstudios.focuslens.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * The parent PIN and recovery code. Neither is stored. What is stored is a salted hash, keyed with
 * a secret that never leaves the phone's Keystore, so a copied settings file can't be guessed offline.
 */
class Pin(
    private val prefs: Prefs,
    private val keyed: (ByteArray) -> ByteArray,
    /** Time since the phone started, and which start this is. Changing the clock can't shorten a wait. */
    private val uptime: () -> Long,
    private val boot: () -> Int,
) {
    constructor(context: Context, prefs: Prefs) : this(
        prefs, ::keystoreMac, SystemClock::elapsedRealtime,
        { Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0) },
    )

    sealed interface Result {
        data object Right : Result
        data object Wrong : Result
        data class Wait(val ms: Long) : Result
    }

    private val lock = Mutex()
    private val random = SecureRandom()

    suspend fun exists() = prefs.text(PIN) != null

    suspend fun set(pin: String) {
        require(pin.length == 4 && pin.all(Char::isDigit))
        prefs.setText(PIN to hash(pin), TRIES to null, UNTIL to null)
    }

    /** Makes a new recovery code and replaces the old one. It can only be shown now. */
    suspend fun newCode(): String {
        val code = (1..8).joinToString("") { random.nextInt(10).toString() }
        prefs.setText(CODE to hash(code))
        return code
    }

    suspend fun check(pin: String) = verify(PIN, pin)
    suspend fun checkCode(code: String) = verify(CODE, code.filter(Char::isDigit))

    /** How long until another try is allowed, or 0. */
    suspend fun waiting(): Long {
        val (savedBoot, until) = prefs.text(UNTIL)?.split(":") ?: return 0
        if (savedBoot.toInt() != boot()) {
            // The phone restarted during a wait, so the wait starts again.
            prefs.setText(UNTIL to "${boot()}:${uptime() + WAIT}")
            return WAIT
        }
        return (until.toLong() - uptime()).coerceIn(0, WAIT)
    }

    private suspend fun verify(key: String, input: String): Result = lock.withLock {
        val wait = waiting()
        if (wait > 0) return@withLock Result.Wait(wait)
        val saved = prefs.text(key) ?: return@withLock Result.Wrong
        // Count the try before checking it, so closing the app mid-check gains nothing.
        val tries = (prefs.text(TRIES)?.toInt() ?: 0) + 1
        prefs.setText(TRIES to "$tries", UNTIL to null)
        val salt = Base64.decode(saved.substringBefore(":"), Base64.NO_WRAP)
        when {
            MessageDigest.isEqual(hash(input, salt).toByteArray(), saved.toByteArray()) -> {
                prefs.setText(TRIES to null)
                Result.Right
            }
            tries < MAX_TRIES -> Result.Wrong
            else -> {
                prefs.setText(TRIES to null, UNTIL to "${boot()}:${uptime() + WAIT}")
                Result.Wait(WAIT)
            }
        }
    }

    private suspend fun hash(value: String, salt: ByteArray = ByteArray(16).also(random::nextBytes)): String = withContext(Dispatchers.Default) {
        val slow = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(value.toCharArray(), salt, 60_000, 256)).encoded
        Base64.encodeToString(salt, Base64.NO_WRAP) + ":" + Base64.encodeToString(keyed(slow), Base64.NO_WRAP)
    }

    companion object {
        const val MAX_TRIES = 5
        const val WAIT = 5 * 60_000L
        private const val PIN = "pin"
        private const val CODE = "recovery"
        private const val TRIES = "pin_tries"
        private const val UNTIL = "pin_until"
        private const val ALIAS = "focuslens_pin"

        private fun keystoreMac(data: ByteArray): ByteArray {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val key = store.getKey(ALIAS, null) as SecretKey? ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore")
                .apply { init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN).build()) }.generateKey()
            return Mac.getInstance("HmacSHA256").apply { init(key) }.doFinal(data)
        }
    }
}
