package com.tradelogfa.data.account

import android.content.Context
import com.tradelogfa.domain.model.AuthUserId
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.UUID

@JvmInline
value class AccountVaultId(val value: String) {
    init {
        val canonicalValue = runCatching { UUID.fromString(value).toString() }.getOrNull()
        require(canonicalValue == value) { "An account vault ID must be a canonical UUID." }
    }
}

interface AccountVaultRegistry {
    fun getOrCreate(accountId: AuthUserId): AccountVaultId
}

class SharedPreferencesAccountVaultRegistry(context: Context) : AccountVaultRegistry {
    private val preferences = context.applicationContext.getSharedPreferences(
        REGISTRY_PREFERENCES_NAME,
        Context.MODE_PRIVATE,
    )

    override fun getOrCreate(accountId: AuthUserId): AccountVaultId = synchronized(preferences) {
        val registryKey = accountRegistryKey(accountId)
        preferences.getString(registryKey, null)?.let(::AccountVaultId)
            ?: AccountVaultId(UUID.randomUUID().toString()).also { newVaultId ->
                check(preferences.edit().putString(registryKey, newVaultId.value).commit()) {
                    "Unable to persist the account vault mapping."
                }
            }
    }
}

internal fun accountRegistryKey(accountId: AuthUserId): String =
    "account_" + accountId.value.sha256()

private fun String.sha256(): String = MessageDigest.getInstance("SHA-256")
    .digest(toByteArray(StandardCharsets.UTF_8))
    .joinToString(separator = "") { byte -> "%02x".format(byte.toInt() and 0xff) }

private const val REGISTRY_PREFERENCES_NAME = "account_vault_registry_v1"
