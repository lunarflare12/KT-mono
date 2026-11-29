package dev.dd.taskssidebar.config

import dev.dd.taskssidebar.provider.clickup.ClickUpTokenFiles
import java.nio.file.Path

/**
 * Разрешение токена профиля: сначала PasswordSafe (ключ — id профиля),
 * для ClickUp затем файл этого профиля. Общий clickup.token не подставляется
 * второму профилю, только как fallback, когда ClickUp-профиль один.
 * Значение токена никуда не логируется.
 */
class ProfileTokens(
    private val secrets: SecretStore,
) {
    fun clickUpToken(
        profile: TaskProfile?,
        home: Path = Path.of(System.getProperty("user.home")),
        allowSharedFallback: Boolean = false,
    ): String? {
        val stored =
            profile
                ?.id
                ?.let { secrets.getToken(it) }
                ?.trim()
                ?.ifEmpty { null }
        if (stored != null) {
            return stored
        }
        val id = profile?.id ?: return if (allowSharedFallback) ClickUpTokenFiles.read(null, home) else null
        return ClickUpTokenFiles.readForProfile(
            profileId = id,
            tokenPath = profile.tokenPath,
            home = home,
            allowSharedFallback = allowSharedFallback,
        )
    }

    fun jiraToken(profile: TaskProfile?): String? =
        profile
            ?.id
            ?.let { secrets.getToken(it) }
            ?.trim()
            ?.ifEmpty { null }
}
