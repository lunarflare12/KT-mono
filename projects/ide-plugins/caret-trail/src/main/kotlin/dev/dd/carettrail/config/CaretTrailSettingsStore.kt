package dev.dd.carettrail.config

import com.intellij.openapi.diagnostic.Logger
import java.io.File
import java.nio.file.Files

/**
 * Кэш настроек с перечитыванием файла не чаще раза в секунду,
 * как в исходном CaretTrail.cfg(). Для тестов путь можно подменить.
 */
object CaretTrailSettingsStore {
    private val log = Logger.getInstance(CaretTrailSettingsStore::class.java)

    @Volatile
    private var cached: CaretTrailSettings = CaretTrailSettings()

    @Volatile
    private var lastCheck: Long = 0

    @Volatile
    private var loadedMtime: Long = -2

    /**
     * Файл настроек. Тесты могут подменить его, не трогая ~/.config пользователя.
     */
    @Volatile
    var configFileOverride: File? = null

    /** Выбирает yaml, а если его нет — json, как в исходном плагине. */
    fun resolveFile(): File {
        val override = configFileOverride
        if (override != null) {
            return override
        }
        val yaml = CaretTrailYaml.defaultFile()
        if (!yaml.isFile) {
            val json = File(System.getProperty("user.home"), ".config/dd-caret-trail/config.json")
            if (json.isFile) {
                return json
            }
        }
        return yaml
    }

    /** Возвращает актуальные настройки, при необходимости перечитывая файл. */
    fun current(): CaretTrailSettings {
        val now = System.currentTimeMillis()
        if (now - lastCheck < 1000) {
            return cached
        }
        lastCheck = now
        return reloadFromDisk(force = false)
    }

    /** Принудительно перечитывает файл сразу после сохранения настроек. */
    fun reloadNow(): CaretTrailSettings {
        lastCheck = 0
        loadedMtime = -2
        return current()
    }

    private fun reloadFromDisk(force: Boolean): CaretTrailSettings {
        try {
            val file = resolveFile()
            val mtime = if (file.isFile) file.lastModified() else -1L
            if (!force && mtime == loadedMtime) {
                return cached
            }
            var settings = CaretTrailSettings()
            if (mtime >= 0) {
                val text = Files.readString(file.toPath())
                val parsed = CaretTrailSettingsParser.parse(text)
                settings = parsed.settings
                for (error in parsed.errors) {
                    log.warn("CaretTrail: bad config value $error")
                }
            }
            loadedMtime = mtime
            cached = settings
            log.info(
                "CaretTrail: config " +
                    (if (mtime >= 0) "loaded from $file" else "defaults") +
                    " len=${settings.animationLength} short=${settings.shortAnimationLength}" +
                    " trail=${settings.trailSize} sparks=${settings.particles} glow=${settings.glow}" +
                    " blur=${settings.blur} head=${settings.head}",
            )
        } catch (error: Throwable) {
            log.warn("CaretTrail: config read failed, using defaults", error)
        }
        return cached
    }
}
