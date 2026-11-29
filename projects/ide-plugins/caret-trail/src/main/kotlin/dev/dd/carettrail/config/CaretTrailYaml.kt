package dev.dd.carettrail.config

import java.io.File
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.regex.Pattern

/**
 * Пишет ключи в YAML config на месте, сохраняя комментарии и неизвестные поля.
 * Путь по умолчанию — ~/.config/dd-caret-trail/config.yaml, как в исходном плагине.
 */
object CaretTrailYaml {
    /** Возвращает стандартный файл конфигурации в домашнем каталоге пользователя. */
    fun defaultFile(): File = File(System.getProperty("user.home"), ".config/dd-caret-trail/config.yaml")

    /**
     * Обновляет указанные ключи в [file]. Если файла нет, создаёт его.
     * Запись идёт через временный файл и атомарный перенос.
     */
    fun upsert(
        file: File,
        values: Map<String, String>,
    ) {
        val lines =
            if (file.isFile) {
                ArrayList(Files.readAllLines(file.toPath(), StandardCharsets.UTF_8))
            } else {
                ArrayList()
            }
        values.forEach { (key, value) ->
            val pattern = Pattern.compile("^(\\s*" + Pattern.quote(key) + "\\s*:\\s*)([^#]*?)(\\s*(#.*)?)\$")
            val index = lines.indexOfFirst { pattern.matcher(it).matches() }
            if (index < 0) {
                lines.add("$key: $value")
            } else {
                val matcher = pattern.matcher(lines[index])
                matcher.matches()
                val comment = matcher.group(3).orEmpty()
                lines[index] = matcher.group(1) + value + comment
            }
        }
        val dir = file.parentFile
        if (!dir.isDirectory && !dir.mkdirs()) {
            throw IOException("cannot create $dir")
        }
        val tmp = File(dir, "config.yaml.tmp")
        Files.write(tmp.toPath(), lines, StandardCharsets.UTF_8)
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }
}
