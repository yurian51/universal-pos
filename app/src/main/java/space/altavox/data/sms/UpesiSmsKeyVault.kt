package space.altavox.data.sms

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import space.altavox.data.security.AndroidKeystoreVault

/**
 * Per-business encrypted local vault for UPESI Direct API keys.
 *
 * Keys are encrypted with [AndroidKeystoreVault] (AndroidKeyStore AES-256-GCM on devices)
 * before being stored in app-private SharedPreferences. Raw keys are never written to Room,
 * Firestore, logs, or BuildConfig.
 */
@Singleton
class UpesiSmsKeyVault private constructor(
    private val context: Context?,
    private val isNoOp: Boolean
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(context.applicationContext, false)

    private val prefs by lazy {
        context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun saveApiKey(businessId: String, rawApiKey: String) {
        if (isNoOp) return
        val biz = businessId.trim()
        val key = rawApiKey.trim()
        if (biz.isBlank() || key.isBlank()) return
        val sealed = AndroidKeystoreVault.encrypt(key)
        prefs?.edit()?.putString(prefKey(biz), sealed)?.apply()
    }

    fun getApiKey(businessId: String): String? {
        if (isNoOp) return null
        val biz = businessId.trim()
        if (biz.isBlank()) return null
        val sealed = prefs?.getString(prefKey(biz), null)?.takeIf { it.isNotBlank() } ?: return null
        return runCatching { AndroidKeystoreVault.decrypt(sealed) }.getOrNull()
    }

    fun hasApiKey(businessId: String): Boolean = !getApiKey(businessId).isNullOrBlank()

    fun deleteApiKey(businessId: String) {
        if (isNoOp) return
        val biz = businessId.trim()
        if (biz.isBlank()) return
        prefs?.edit()?.remove(prefKey(biz))?.apply()
    }

    fun clearAll() {
        if (isNoOp) return
        prefs?.edit()?.clear()?.apply()
    }

    private fun prefKey(businessId: String): String = "upesi_key_$businessId"

    companion object {
        const val PREFS_NAME = "upesi_sms_vault_v1"

        fun createStandalone(context: Context): UpesiSmsKeyVault =
            UpesiSmsKeyVault(context.applicationContext, false)

        internal fun noOp(): UpesiSmsKeyVault = UpesiSmsKeyVault(null, true)

        fun maskApiKey(rawKey: String): String {
            val clean = rawKey.trim()
            if (clean.isEmpty()) return ""
            if (clean.length <= 10) return "••••${clean.takeLast(2)}"
            return "${clean.take(10)}…${clean.takeLast(4)}"
        }
    }
}
