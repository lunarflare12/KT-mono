package dev.dd.projectdefaults.config

/** Преобразует разобранный YAML в модели шаблона и обратно. */
object TemplateMapper {
    fun pluginSettings(node: SimpleYaml.Node.MapNode): PluginSettings {
        val map = node.entries
        val defaultName = SimpleYaml.asString(map["default_template"]) ?: "dd-minimal"
        val exclusions =
            SimpleYaml.asList(map["exclusions"]).mapNotNull { item ->
                SimpleYaml.asString(item)?.takeIf { it.isNotBlank() }
            }
        return PluginSettings(defaultTemplate = defaultName, exclusions = exclusions)
    }

    fun pluginSettingsNode(settings: PluginSettings): SimpleYaml.Node.MapNode {
        val entries = LinkedHashMap<String, SimpleYaml.Node>()
        entries["default_template"] = SimpleYaml.Node.Scalar(settings.defaultTemplate)
        val items = settings.exclusions.map { SimpleYaml.Node.Scalar(it) as SimpleYaml.Node }.toMutableList()
        entries["exclusions"] = SimpleYaml.Node.ListNode(items)
        return SimpleYaml.Node.MapNode(entries)
    }

    fun template(
        node: SimpleYaml.Node.MapNode,
        fallbackName: String,
    ): ProjectTemplate {
        val map = node.entries
        val name = SimpleYaml.asString(map["name"]) ?: fallbackName
        val windows =
            SimpleYaml.asList(map["tool_windows"]).mapNotNull { item ->
                val child = SimpleYaml.asMap(item)
                val id = SimpleYaml.asString(child["id"]) ?: return@mapNotNull null
                ToolWindowSpec(
                    id = id,
                    anchor = SimpleYaml.asString(child["anchor"]),
                    showStripeButton = SimpleYaml.asBoolean(child["show_stripe_button"]),
                    split = SimpleYaml.asBoolean(child["split"]),
                )
            }
        val moreSide = SimpleYaml.asString(SimpleYaml.asMap(map["more_tool_windows"])["side"])
        val removals =
            SimpleYaml.asList(SimpleYaml.asMap(map["toolbar"])["remove"]).mapNotNull { item ->
                val child = SimpleYaml.asMap(item)
                val actionId = SimpleYaml.asString(child["action_id"]) ?: return@mapNotNull null
                val path =
                    SimpleYaml.asList(child["group_path"]).mapNotNull { pathItem ->
                        SimpleYaml.asString(pathItem)
                    }
                ToolbarRemoval(
                    actionId = actionId,
                    groupId = SimpleYaml.asString(child["group_id"]),
                    groupPath = path,
                )
            }
        val editorMap = SimpleYaml.asMap(map["editorconfig"])
        val editorconfig =
            if (editorMap.isEmpty()) {
                null
            } else {
                EditorconfigSpec(
                    createIfMissing = SimpleYaml.asBoolean(editorMap["create_if_missing"]) ?: false,
                    content = SimpleYaml.asString(editorMap["content"]),
                )
            }
        return ProjectTemplate(
            name = name,
            toolWindows = windows,
            moreToolWindowsSide = moreSide,
            toolbarRemovals = removals,
            editorconfig = editorconfig,
            formatOnSave = SimpleYaml.asBoolean(map["format_on_save"]),
        )
    }

    fun templateNode(template: ProjectTemplate): SimpleYaml.Node.MapNode {
        val entries = LinkedHashMap<String, SimpleYaml.Node>()
        entries["name"] = SimpleYaml.Node.Scalar(template.name)
        val windows = mutableListOf<SimpleYaml.Node>()
        for (window in template.toolWindows) {
            val child = LinkedHashMap<String, SimpleYaml.Node>()
            child["id"] = SimpleYaml.Node.Scalar(window.id)
            window.anchor?.let { child["anchor"] = SimpleYaml.Node.Scalar(it) }
            window.showStripeButton?.let { child["show_stripe_button"] = SimpleYaml.Node.Scalar(it.toString()) }
            window.split?.let { child["split"] = SimpleYaml.Node.Scalar(it.toString()) }
            windows.add(SimpleYaml.Node.MapNode(child))
        }
        entries["tool_windows"] = SimpleYaml.Node.ListNode(windows)
        template.moreToolWindowsSide?.let { side ->
            val more = LinkedHashMap<String, SimpleYaml.Node>()
            more["side"] = SimpleYaml.Node.Scalar(side)
            entries["more_tool_windows"] = SimpleYaml.Node.MapNode(more)
        }
        if (template.toolbarRemovals.isNotEmpty()) {
            val items = mutableListOf<SimpleYaml.Node>()
            for (removal in template.toolbarRemovals) {
                val child = LinkedHashMap<String, SimpleYaml.Node>()
                child["action_id"] = SimpleYaml.Node.Scalar(removal.actionId)
                removal.groupId?.let { child["group_id"] = SimpleYaml.Node.Scalar(it) }
                if (removal.groupPath.isNotEmpty()) {
                    child["group_path"] =
                        SimpleYaml.Node.ListNode(
                            removal.groupPath.map { SimpleYaml.Node.Scalar(it) }.toMutableList(),
                        )
                }
                items.add(SimpleYaml.Node.MapNode(child))
            }
            val toolbar = LinkedHashMap<String, SimpleYaml.Node>()
            toolbar["remove"] = SimpleYaml.Node.ListNode(items)
            entries["toolbar"] = SimpleYaml.Node.MapNode(toolbar)
        }
        template.editorconfig?.let { spec ->
            val child = LinkedHashMap<String, SimpleYaml.Node>()
            child["create_if_missing"] = SimpleYaml.Node.Scalar(spec.createIfMissing.toString())
            spec.content?.let { child["content"] = SimpleYaml.Node.Scalar(it) }
            entries["editorconfig"] = SimpleYaml.Node.MapNode(child)
        }
        template.formatOnSave?.let { entries["format_on_save"] = SimpleYaml.Node.Scalar(it.toString()) }
        return SimpleYaml.Node.MapNode(entries)
    }

    fun isExcluded(
        projectPath: String,
        exclusions: List<String>,
    ): Boolean {
        val normalized = projectPath.trimEnd('/')
        return exclusions.any { raw ->
            val exclusion = raw.trim().trimEnd('/')
            exclusion.isNotEmpty() && (normalized == exclusion || normalized.startsWith("$exclusion/"))
        }
    }
}
