package dev.dd.common

/** Разбор поля `source` блока terraform / module. */
public object ModuleSources {
    private val localPrefixes = listOf("/", "./", "../")

    /**
     * Локальный путь к каталогу модуля или null для удалённых источников (git::, tfr://, реестр).
     * Двойной слэш `modules//vpc` обозначает подкаталог и сводится к обычному пути.
     */
    public fun localPath(source: String): String? {
        val path = source.substringBefore('?')
        if (path.contains("::") || path.contains("://")) return null
        if (path != "." && path != ".." && localPrefixes.none { path.startsWith(it) }) return null
        val leadingSlash = if (path.startsWith("/")) "/" else ""
        return leadingSlash + path.split('/').filter { it.isNotEmpty() }.joinToString("/")
    }
}
