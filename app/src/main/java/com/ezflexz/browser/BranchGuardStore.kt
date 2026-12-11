package com.ezflexz.browser

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * BranchGuard's credential vault.
 *
 * Scope IDs must be namespaced ("branch:<stable-id>" / "tab:<stable-id>").
 * The encrypted vault is authenticated with an Android Keystore AES-GCM key;
 * PIN and recovery secrets are stored only as salted Argon2id hashes.
 */
class BranchGuardStore(private val context: Context) {
    data class Policy(
        val pinDigits: Int,
        val passwordMode: Boolean,
        val biometric: Boolean,
        val requirePinAndBiometric: Boolean,
        val recoveryConfigured: Boolean,
        val enabled: Boolean
    )
    sealed class VerifyResult {
        object Success : VerifyResult()
        data class Failed(val remainingDelayMs: Long, val attempts: Int) : VerifyResult()
        data class LockedOut(val remainingDelayMs: Long) : VerifyResult()
        object NotConfigured : VerifyResult()
    }

    private val file = File(context.filesDir, "branchguard.vault")
    private val random = SecureRandom()
    private val alias = "ezflexz.branchguard.v1"
    private val lock = Any()

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .build())
        return generator.generateKey()
    }

    private fun readVault(): JSONObject {
        if (!file.exists()) return JSONObject()
        val bytes = file.readBytes()
        require(bytes.size > 12 + 16) { "BranchGuard vault is damaged" }
        val iv = bytes.copyOfRange(0, 12)
        val cipherText = bytes.copyOfRange(12, bytes.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        return JSONObject(String(cipher.doFinal(cipherText), Charsets.UTF_8))
    }

    private fun writeVault(data: JSONObject) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.doFinal(data.toString().toByteArray(Charsets.UTF_8))
        val output = cipher.iv + encrypted
        val temp = File(context.filesDir, "branchguard.vault.tmp")
        temp.writeBytes(output)
        if (file.exists() && !file.delete()) throw IllegalStateException("Cannot replace BranchGuard vault")
        if (!temp.renameTo(file)) throw IllegalStateException("Cannot commit BranchGuard vault")
    }

    private fun hash(secret: CharArray, salt: ByteArray): ByteArray {
        val params = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withSalt(salt)
            .withIterations(3)
            .withMemoryAsKB(65536)
            .withParallelism(1)
            .build()
        val generator = Argon2BytesGenerator()
        generator.init(params)
        val output = ByteArray(32)
        generator.generateBytes(secret, output)
        secret.fill('\u0000')
        return output
    }

    private fun encode(bytes: ByteArray) = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
    private fun decode(value: String) = android.util.Base64.decode(value, android.util.Base64.NO_WRAP)
    private fun constantTime(a: ByteArray, b: ByteArray): Boolean =
        java.security.MessageDigest.isEqual(a, b)

    fun isProtected(scopeId: String): Boolean = synchronized(lock) {
        readVault().optJSONObject(scopeId)?.optBoolean("enabled", false) == true
    }

    fun policy(scopeId: String): Policy? = synchronized(lock) {
        val item = readVault().optJSONObject(scopeId) ?: return@synchronized null
        Policy(item.optInt("digits", 4), item.optBoolean("passwordMode", false),
            item.optBoolean("biometric", false), item.optBoolean("pinAndBiometric", false),
            item.has("recoveryHash"), item.optBoolean("enabled", false))
    }

    /** Returns a one-time recovery code. Show it once and ask the user to save it. */
    fun configure(scopeId: String, pin: String, digits: Int, biometric: Boolean,
                  pinAndBiometric: Boolean): String {
        require(digits == 4 || digits == 6)
        require(pin.length == digits && pin.all { it in '0'..'9' })
        return configureCredential(scopeId, pin, digits, false, biometric, pinAndBiometric)
    }

    fun configurePassword(scopeId: String, password: String, biometric: Boolean,
                          passwordAndBiometric: Boolean): String {
        require(password.length in 8..64) { "Password must be 8–64 characters" }
        require(password.any { it.isLetter() } && password.any { it.isDigit() }) {
            "Password must contain at least one letter and one number"
        }
        return configureCredential(scopeId, password, 0, true, biometric, passwordAndBiometric)
    }

    private fun configureCredential(scopeId: String, credential: String, digits: Int,
                                     passwordMode: Boolean, biometric: Boolean,
                                     requireBoth: Boolean): String {
        val recovery = ByteArray(16).also(random::nextBytes).joinToString("") { "%02X".format(it) }
        val salt = ByteArray(16).also(random::nextBytes)
        val recoverySalt = ByteArray(16).also(random::nextBytes)
        val record = JSONObject()
            .put("enabled", true).put("digits", digits).put("passwordMode", passwordMode)
            .put("pinSalt", encode(salt)).put("pinHash", encode(hash(credential.toCharArray(), salt)))
            .put("recoverySalt", encode(recoverySalt))
            .put("recoveryHash", encode(hash(recovery.toCharArray(), recoverySalt)))
            .put("biometric", biometric).put("pinAndBiometric", requireBoth)
            .put("attempts", 0).put("blockedUntil", 0L).put("updatedAt", System.currentTimeMillis())
        synchronized(lock) { val vault = readVault(); vault.put(scopeId, record); writeVault(vault) }
        return recovery
    }

    /** Call only after AndroidX BiometricPrompt reports successful device authentication. */
    fun verifyBiometric(scopeId: String): VerifyResult = synchronized(lock) {
        val vault = readVault()
        val item = vault.optJSONObject(scopeId) ?: return@synchronized VerifyResult.NotConfigured
        if (!item.optBoolean("enabled", false) || !item.optBoolean("biometric", false))
            return@synchronized VerifyResult.NotConfigured
        val now = System.currentTimeMillis()
        val blockedUntil = item.optLong("blockedUntil", 0L)
        if (blockedUntil > now) return@synchronized VerifyResult.LockedOut(blockedUntil - now)
        item.put("attempts", 0).put("blockedUntil", 0L)
        vault.put(scopeId, item)
        writeVault(vault)
        VerifyResult.Success
    }

    fun verifyCredential(scopeId: String, credential: String): VerifyResult = verify(scopeId, credential, false)
    fun verifyPin(scopeId: String, pin: String): VerifyResult = verify(scopeId, pin, false)
    fun verifyRecovery(scopeId: String, recoveryCode: String): VerifyResult = verify(scopeId, recoveryCode, true)

    private fun verify(scopeId: String, value: String, recovery: Boolean): VerifyResult = synchronized(lock) {
        val vault = readVault()
        val item = vault.optJSONObject(scopeId) ?: return@synchronized VerifyResult.NotConfigured
        if (!item.optBoolean("enabled", false)) return@synchronized VerifyResult.NotConfigured
        val now = System.currentTimeMillis()
        val blockedUntil = item.optLong("blockedUntil", 0L)
        if (blockedUntil > now) return@synchronized VerifyResult.LockedOut(blockedUntil - now)
        val saltKey = if (recovery) "recoverySalt" else "pinSalt"
        val hashKey = if (recovery) "recoveryHash" else "pinHash"
        if (!item.has(saltKey) || !item.has(hashKey)) return@synchronized VerifyResult.NotConfigured
        val actual = hash(value.toCharArray(), decode(item.getString(saltKey)))
        val valid = constantTime(actual, decode(item.getString(hashKey)))
        if (valid) {
            item.put("attempts", 0).put("blockedUntil", 0L)
            if (recovery) { item.remove("recoveryHash"); item.remove("recoverySalt") }
            vault.put(scopeId, item); writeVault(vault)
            VerifyResult.Success
        } else {
            val attempts = item.optInt("attempts", 0) + 1
            val delay = when {
                attempts < 3 -> 0L
                attempts < 5 -> 15_000L
                attempts < 7 -> 60_000L
                attempts < 10 -> 5 * 60_000L
                else -> 30 * 60_000L
            }
            item.put("attempts", attempts).put("blockedUntil", now + delay)
            vault.put(scopeId, item); writeVault(vault)
            if (delay > 0) VerifyResult.LockedOut(delay) else VerifyResult.Failed(0L, attempts)
        }
    }

    fun changePin(scopeId: String, oldPin: String, newPin: String, digits: Int): Boolean {
        require(digits == 4 || digits == 6)
        require(newPin.length == digits && newPin.all { it in '0'..'9' })
        if (verifyPin(scopeId, oldPin) !is VerifyResult.Success) return false
        val salt = ByteArray(16).also(random::nextBytes)
        synchronized(lock) {
            val vault = readVault()
            val item = vault.optJSONObject(scopeId) ?: return false
            item.put("digits", digits).put("pinSalt", encode(salt))
                .put("pinHash", encode(hash(newPin.toCharArray(), salt)))
                .put("updatedAt", System.currentTimeMillis())
            vault.put(scopeId, item); writeVault(vault)
        }
        return true
    }

    fun disable(scopeId: String, verifiedPin: String): Boolean {
        if (verifyPin(scopeId, verifiedPin) !is VerifyResult.Success) return false
        synchronized(lock) { val vault = readVault(); vault.remove(scopeId); writeVault(vault) }
        return true
    }

    /**
     * Remove a policy only after the caller has completed unlockProtectedScope,
     * which enforces the configured PIN/biometric combination for this scope.
     */
    fun disableAfterPolicyVerified(scopeId: String): Boolean = synchronized(lock) {
        val vault = readVault()
        if (vault.optJSONObject(scopeId)?.optBoolean("enabled", false) != true) return@synchronized false
        vault.remove(scopeId)
        writeVault(vault)
        true
    }
}
