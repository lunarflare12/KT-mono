package dev.dd.taskssidebar.provider.clickup

import java.nio.file.Files
import java.nio.file.Path

/**
 * Чтение персонального токена ClickUp из локального файла.
 * Значение токена никуда не логируется и в репозиторий не попадает.
 * У каждого профиля свой файл; общий clickup.token — только явный fallback.
 */
object ClickUpTokenFiles {
    const val DEFAULT_RELATIVE = ".config/dd-tasks-sidebar/clickup.token"

    fun defaultPath(home: Path = Path.of(System.getProperty("user.home"))): Path =
        home.resolve(".config").resolve("dd-tasks-sidebar").resolve("clickup.token")

    fun profileRelative(profileId: String): String {
        val safe = profileId.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return ".config/dd-tasks-sidebar/clickup-$safe.token"
    }

    fun profilePath(
        profileId: String,
        home: Path = Path.of(System.getProperty("user.home")),
    ): Path = home.resolve(profileRelative(profileId))

    fun resolve(
        override: String?,
        home: Path = Path.of(System.getProperty("user.home")),
    ): Path {
        val raw = override?.trim().orEmpty()
        if (raw.isEmpty()) {
            return defaultPath(home)
        }
        val path = Path.of(raw)
        return if (path.isAbsolute) path else home.resolve(path)
    }

    fun read(
        override: String? = null,
        home: Path = Path.of(System.getProperty("user.home")),
    ): String? {
        val path = resolve(override, home)
        if (!Files.isRegularFile(path)) {
            return null
        }
        return Files.readString(path).trim().takeIf { it.isNotEmpty() }
    }

    fun readForProfile(
        profileId: String,
        tokenPath: String?,
        home: Path = Path.of(System.getProperty("user.home")),
        allowSharedFallback: Boolean = false,
    ): String? {
        val explicit = tokenPath?.trim()?.ifEmpty { null }
        if (explicit != null) {
            return read(explicit, home)
        }
        val perProfile = read(profileRelative(profileId), home)
        if (perProfile != null) {
            return perProfile
        }
        if (allowSharedFallback) {
            return read(null, home)
        }
        return null
    }
}
