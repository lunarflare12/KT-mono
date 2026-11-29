package dev.dd.terragruntmodel

import com.intellij.openapi.vfs.VirtualFile

/** Операции с путями поверх VFS, чтобы одинаково работать с диском и с тестовой файловой системой. */
public object VfsPaths {
    /** Находит файл по относительному или абсолютному пути от каталога [base]. */
    public fun resolve(
        base: VirtualFile,
        path: String,
    ): VirtualFile? {
        if (path.isEmpty()) return null
        var current: VirtualFile? = if (path.startsWith("/")) fileSystemRoot(base) else base
        for (segment in path.split('/')) {
            current =
                when (segment) {
                    "", "." -> current
                    ".." -> current?.parent
                    else -> current?.findChild(segment)
                }
            if (current == null) return null
        }
        return current
    }

    /** Относительный путь от каталога [from] до [to], например `../../modules`. */
    public fun relative(
        from: VirtualFile,
        to: VirtualFile,
    ): String {
        val fromChain = ancestors(from)
        val toChain = ancestors(to)
        var common = 0
        while (common < fromChain.size && common < toChain.size && fromChain[common] == toChain[common]) common++
        val ups = List(fromChain.size - common) { ".." }
        val downs = toChain.drop(common).map { it.name }
        return (ups + downs).joinToString("/").ifEmpty { "." }
    }

    /** Ближайший предок (включая сам каталог), содержащий каталог `.git`. */
    public fun repositoryRoot(directory: VirtualFile): VirtualFile? =
        generateSequence(directory) { it.parent }.firstOrNull { it.findChild(".git") != null }

    private fun ancestors(file: VirtualFile): List<VirtualFile> = generateSequence(file) { it.parent }.toList().asReversed()

    private fun fileSystemRoot(file: VirtualFile): VirtualFile = generateSequence(file) { it.parent }.last()
}
