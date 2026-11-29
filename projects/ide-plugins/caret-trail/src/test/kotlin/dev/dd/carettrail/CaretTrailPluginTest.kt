package dev.dd.carettrail

import com.intellij.ide.plugins.PluginManagerCore
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.extensions.PluginId
import com.intellij.testFramework.fixtures.BasePlatformTestCase

/**
 * Проверяет регистрацию плагина, действия и страницы настроек в IDE.
 * Идентификатор плагина — публичный id JetBrains Marketplace, версия 0.0.1-beta.
 */
class CaretTrailPluginTest : BasePlatformTestCase() {
    fun testPluginIsLoaded() {
        val plugin = PluginManagerCore.getPlugin(PluginId.getId("dev.dd.caret-trail"))
        assertNotNull("плагин Caret Trail [dd] должен быть загружен в тестовой IDE", plugin)
        assertEquals("0.0.1-beta", plugin!!.version)
        assertEquals("Caret Trail [dd]", plugin.name)
        assertEquals("Dmitriy Dovguchev", plugin.vendor)
        assertEquals("ddovguchev@gmail.com", plugin.vendorEmail)
        assertEquals("https://github.com/lunarflare12", plugin.vendorUrl)
    }

    fun testSettingsActionIsRegistered() {
        val action = ActionManager.getInstance().getAction("dd.caret.CursorTrailSettings")
        assertNotNull("действие Tools | Cursor Trail… должно быть зарегистрировано", action)
        assertEquals("Cursor Trail...", action!!.templatePresentation.text)
        assertEquals(CursorTrailSettingsAction::class.java, action.javaClass)
    }

    fun testActionIsInToolsMenu() {
        val tools = ActionManager.getInstance().getAction("ToolsMenu")
        assertTrue(tools is DefaultActionGroup)
        val ids =
            (tools as DefaultActionGroup).getChildActionsOrStubs().mapNotNull { child ->
                ActionManager.getInstance().getId(child)
            }
        assertTrue("Cursor Trail должен быть в меню Tools", ids.contains("dd.caret.CursorTrailSettings"))
    }

    fun testConfigurableIdAndName() {
        val page = CaretTrailConfigurable()
        assertEquals("dd.caret.trail", page.id)
        assertEquals("Cursor Trail", page.displayName)
        page.disposeUIResources()
    }
}
