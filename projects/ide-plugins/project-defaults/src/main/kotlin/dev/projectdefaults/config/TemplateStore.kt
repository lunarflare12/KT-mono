package dev.projectdefaults.config

import com.intellij.openapi.diagnostic.Logger
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/**
 * Хранилище шаблонов в ~/.config/project-defaults.
 * При первом запуске копирует встроенный minimal, не перезаписывая уже существующие файлы.
 * Прежний каталог ~/.config/dd-project-defaults переносится сюда, если новый ещё не создан;
 * шаблон dd-minimal переименовывается в minimal.
 */
object TemplateStore {
  private val log = Logger.getInstance(TemplateStore::class.java)

  const val BUNDLED_TEMPLATE = "minimal"

  const val TASKS_SIDEBAR_ID = "Tasks Sidebar"

  private const val LEGACY_CONFIG_DIR = "dd-project-defaults"
  private const val LEGACY_BUNDLED_TEMPLATE = "dd-minimal"

  @Volatile
  var rootOverride: Path? = null

  fun root(): Path = rootOverride ?: Path.of(System.getProperty("user.home"), ".config", "project-defaults")

  fun settingsFile(): Path = root().resolve("settings.yaml")

  fun templatesDir(): Path = root().resolve("templates")

  fun ensureInitialized() {
    migrateLegacyLayout()
    val dir = templatesDir()
    Files.createDirectories(dir)
    if (!Files.isRegularFile(settingsFile())) {
      writeAtomic(settingsFile(), bundledText("project-defaults/settings.yaml"))
    }
    val bundled = bundledText("project-defaults/templates/minimal.yaml")
    val target = dir.resolve("$BUNDLED_TEMPLATE.yaml")
    if (!Files.isRegularFile(target)) {
      writeAtomic(target, bundled)
      log.info("ProjectDefaults: installed bundled template $target")
    }
    ensureTasksSidebarPlacement(target)
  }

  /**
   * Если в пользовательской копии шаблона нет Tasks Sidebar, добавляет его
   * в нижнюю группу правой полосы. Уже заданную позицию не переписывает.
   */
  internal fun ensureTasksSidebarPlacement(templateFile: Path) {
    if (!Files.isRegularFile(templateFile)) {
      return
    }
    val text = Files.readString(templateFile, StandardCharsets.UTF_8)
    val fallback = templateFile.fileName.toString().removeSuffix(".yaml")
    val template = TemplateMapper.template(SimpleYaml.parse(text), fallback)
    if (template.toolWindows.any { window -> window.id == TASKS_SIDEBAR_ID }) {
      return
    }
    val updated =
      template.copy(
        toolWindows =
          template.toolWindows +
            ToolWindowSpec(
              id = TASKS_SIDEBAR_ID,
              anchor = "right",
              showStripeButton = true,
              split = true,
            ),
      )
    writeAtomic(templateFile, SimpleYaml.emit(TemplateMapper.templateNode(updated)))
    log.info("ProjectDefaults: в шаблон ${template.name} добавлен $TASKS_SIDEBAR_ID справа внизу")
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

  /**
   * Переносит пользовательский конфиг со старых имён (префикс dd) на текущие.
   * При подмене корня в тестах домашний каталог не трогаем — только файлы внутри override.
   */
  private fun migrateLegacyLayout() {
    if (rootOverride == null) {
      val current = root()
      val legacy = Path.of(System.getProperty("user.home"), ".config", LEGACY_CONFIG_DIR)
      if (!Files.exists(current) && Files.isDirectory(legacy)) {
        Files.createDirectories(current.parent)
        Files.move(legacy, current)
        log.info("ProjectDefaults: перенесён каталог настроек $legacy -> $current")
      }
    }
    migrateBundledTemplateName()
  }

  private fun migrateBundledTemplateName() {
    val templates = templatesDir()
    if (Files.isDirectory(templates)) {
      val legacyFile = templates.resolve("$LEGACY_BUNDLED_TEMPLATE.yaml")
      val currentFile = templates.resolve("$BUNDLED_TEMPLATE.yaml")
      if (Files.isRegularFile(legacyFile) && !Files.isRegularFile(currentFile)) {
        Files.move(legacyFile, currentFile)
        log.info(
          "ProjectDefaults: шаблон $LEGACY_BUNDLED_TEMPLATE переименован в $BUNDLED_TEMPLATE",
        )
      }
    }
    val settingsPath = settingsFile()
    if (!Files.isRegularFile(settingsPath)) {
      return
    }
    val settings =
      TemplateMapper.pluginSettings(
        SimpleYaml.parse(Files.readString(settingsPath, StandardCharsets.UTF_8)),
      )
    if (settings.defaultTemplate == LEGACY_BUNDLED_TEMPLATE) {
      writeAtomic(
        settingsPath,
        SimpleYaml.emit(
          TemplateMapper.pluginSettingsNode(
            settings.copy(defaultTemplate = BUNDLED_TEMPLATE),
          ),
        ),
      )
    }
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
