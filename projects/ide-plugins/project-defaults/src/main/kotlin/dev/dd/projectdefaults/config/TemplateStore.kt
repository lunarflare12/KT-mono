package dev.dd.projectdefaults.config

import com.intellij.openapi.diagnostic.Logger
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/**
 * Хранилище шаблонов в ~/.config/dd-project-defaults.
 * При первом запуске копирует встроенный dd-minimal, не перезаписывая уже существующие файлы.
 */
object TemplateStore {
    private val log = Logger.getInstance(TemplateStore::class.java)

    const val BUNDLED_TEMPLATE = "dd-minimal"

    @Volatile
    var rootOverride: Path? = null

    fun root(): Path = rootOverride ?: Path.of(System.getProperty("user.home"), ".config", "dd-project-defaults")

    fun settingsFile(): Path = root().resolve("settings.yaml")

    fun templatesDir(): Path = root().resolve("templates")

    fun ensureInitialized() {
        val dir = templatesDir()
        Files.createDirectories(dir)
        if (!Files.isRegularFile(settingsFile())) {
            writeAtomic(settingsFile(), bundledText("dd-project-defaults/settings.yaml"))
        }
        val bundled = bundledText("dd-project-defaults/templates/dd-minimal.yaml")
        val target = dir.resolve("$BUNDLED_TEMPLATE.yaml")
        if (!Files.isRegularFile(target)) {
            writeAtomic(target, bundled)
            log.info("ProjectDefaults: installed bundled template $target")
        }
    }

    fun loadSettings(): PluginSettings {
        ensureInitialized()
        val text = Files.readString(settingsFile(), StandardCharsets.UTF_8)
        return TemplateMapper.pluginSettings(SimpleYaml.parse(text))
    }

    fun saveSettings(settings: PluginSettings) {
        Files.createDirectories(root())
        writeAtomic(settingsFile(), SimpleYaml.emit(TemplateMapper.pluginSettingsNode(settings)))
    }

    fun listTemplates(): List<ProjectTemplate> {
        ensureInitialized()
        return Files.list(templatesDir()).use { stream ->
            stream
                .filter { path -> Files.isRegularFile(path) && path.fileName.toString().endsWith(".yaml") }
                .sorted()
                .map { path -> loadTemplate(path) }
                .toList()
        }
    }

    fun defaultTemplate(): ProjectTemplate? {
        val settings = loadSettings()
        return loadTemplateByName(settings.defaultTemplate) ?: listTemplates().firstOrNull()
    }

    fun loadTemplateByName(name: String): ProjectTemplate? {
        val file = templatesDir().resolve("$name.yaml")
        if (!Files.isRegularFile(file)) {
            return null
        }
        return loadTemplate(file)
    }

    fun saveTemplate(template: ProjectTemplate) {
        Files.createDirectories(templatesDir())
        val file = templatesDir().resolve("${template.name}.yaml")
        writeAtomic(file, SimpleYaml.emit(TemplateMapper.templateNode(template)))
    }

    fun deleteTemplate(name: String) {
        if (name == BUNDLED_TEMPLATE) {
            throw IllegalArgumentException("cannot delete the bundled $BUNDLED_TEMPLATE template")
        }
        Files.deleteIfExists(templatesDir().resolve("$name.yaml"))
        val settings = loadSettings()
        if (settings.defaultTemplate == name) {
            saveSettings(settings.copy(defaultTemplate = BUNDLED_TEMPLATE))
        }
    }

    fun renameTemplate(
        currentName: String,
        newName: String,
    ) {
        val template = loadTemplateByName(currentName) ?: throw IllegalArgumentException("no template $currentName")
        if (newName != currentName && loadTemplateByName(newName) != null) {
            throw IllegalArgumentException("template $newName already exists")
        }
        saveTemplate(template.copy(name = newName))
        if (currentName != newName) {
            Files.deleteIfExists(templatesDir().resolve("$currentName.yaml"))
        }
        val settings = loadSettings()
        if (settings.defaultTemplate == currentName) {
            saveSettings(settings.copy(defaultTemplate = newName))
        }
    }

    fun setDefault(name: String) {
        if (loadTemplateByName(name) == null) {
            throw IllegalArgumentException("no template $name")
        }
        saveSettings(loadSettings().copy(defaultTemplate = name))
    }

    private fun loadTemplate(path: Path): ProjectTemplate {
        val text = Files.readString(path, StandardCharsets.UTF_8)
        val fallback = path.fileName.toString().removeSuffix(".yaml")
        return TemplateMapper.template(SimpleYaml.parse(text), fallback)
    }

    private fun bundledText(resource: String): String {
        val stream =
            TemplateStore::class.java.classLoader.getResourceAsStream(resource)
                ?: throw IllegalStateException("missing bundled resource $resource")
        return stream.use { it.readBytes().toString(StandardCharsets.UTF_8) }
    }

    private fun writeAtomic(
        path: Path,
        text: String,
    ) {
        Files.createDirectories(path.parent)
        val tmp = path.resolveSibling(path.fileName.toString() + ".tmp")
        Files.writeString(tmp, text, StandardCharsets.UTF_8)
        Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }
}
