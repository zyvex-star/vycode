package com.zyvex.vycode

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

// API key dienkripsi AES-GCM dengan kunci yang disimpan di Android Keystore
object Secure {
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey("vycode", null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder("vycode", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }

    fun put(c: Context, name: String, value: String) {
        val prefs = c.getSharedPreferences("vycode", 0)
        if (value.isBlank()) { prefs.edit().remove(name).apply(); return }
        runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
            val data = cipher.iv + cipher.doFinal(value.trim().toByteArray())
            prefs.edit().putString(name, "enc:" + Base64.encodeToString(data, Base64.NO_WRAP)).apply()
        }
    }

    fun get(c: Context, name: String): String {
        val saved = c.getSharedPreferences("vycode", 0).getString(name, "") ?: ""
        // Key lama yang masih polos langsung dienkripsi
        if (!saved.startsWith("enc:")) return saved.also { if (it.isNotEmpty()) put(c, name, it) }
        return runCatching {
            val data = Base64.decode(saved.drop(4), Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data, 0, 12)) }
            String(cipher.doFinal(data, 12, data.size - 12))
        }.getOrDefault("")
    }
}

// Perintah untuk tombol Run, sesuai ekstensi file
fun runCommand(f: File, path: String): String? {
    val p = quote(path)
    return when (f.extension.lowercase()) {
        "js", "mjs", "cjs" -> "node $p"
        "ts" -> "npx -y tsx $p"
        "py" -> "python3 $p"
        "sh" -> "sh $p"
        "php" -> "php $p 2>/dev/null || php83 $p"
        "rb" -> "ruby $p"
        "lua" -> "lua5.4 $p"
        "pl" -> "perl $p"
        "go" -> "go run $p"
        "java" -> "java $p"
        "c" -> "gcc $p -o /tmp/run && /tmp/run"
        "cpp", "cc" -> "g++ $p -o /tmp/run && /tmp/run"
        "rs" -> "rustc $p -o /tmp/run && /tmp/run"
        else -> null
    }
}
