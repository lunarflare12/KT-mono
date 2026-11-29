package dev.dd.taskssidebar.config

import com.intellij.credentialStore.CredentialAttributes
import com.intellij.credentialStore.Credentials
import com.intellij.credentialStore.generateServiceName
import com.intellij.ide.passwordSafe.PasswordSafe

/**
 * Секреты профиля (API-токены). Значения не пишутся в настройки и не логируются.
 */
interface SecretStore {
    fun getToken(profileId: String): String?

    fun setToken(
        profileId: String,
        token: String?,
    )

    fun removeToken(profileId: String) {
        setToken(profileId, null)
    }
}

class InMemorySecretStore : SecretStore {
    private val tokens = mutableMapOf<String, String>()

    override fun getToken(profileId: String): String? = tokens[profileId]

    override fun setToken(
        profileId: String,
        token: String?,
    ) {
        val trimmed = token?.trim().orEmpty()
        if (trimmed.isEmpty()) {
            tokens.remove(profileId)
        } else {
            tokens[profileId] = trimmed
        }
    }
}

class PasswordSafeSecretStore : SecretStore {
    override fun getToken(profileId: String): String? {
        val safe = passwordSafe() ?: return null
        return safe.getPassword(attributes(profileId))?.trim()?.ifEmpty { null }
    }

    override fun setToken(
        profileId: String,
        token: String?,
    ) {
        val safe = passwordSafe() ?: return
        val trimmed = token?.trim().orEmpty()
        if (trimmed.isEmpty()) {
            safe.set(attributes(profileId), null)
        } else {
            safe.set(attributes(profileId), Credentials(profileId, trimmed))
        }
    }

    private fun passwordSafe(): PasswordSafe? = runCatching { PasswordSafe.instance }.getOrNull()

    companion object {
        fun attributes(profileId: String): CredentialAttributes =
            CredentialAttributes(generateServiceName("dev.dd.tasks-sidebar", profileId))
    }
}
