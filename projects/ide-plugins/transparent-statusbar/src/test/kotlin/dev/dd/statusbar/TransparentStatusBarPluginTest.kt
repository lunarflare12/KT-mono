package dev.dd.statusbar

import com.intellij.ide.plugins.PluginManagerCore
import com.intellij.openapi.extensions.PluginId
import com.intellij.testFramework.fixtures.BasePlatformTestCase

/**
 * Проверяет, что плагин прозрачной панели загружен с публичным id JetBrains Marketplace и версией 1.8.2.
 */
class TransparentStatusBarPluginTest : BasePlatformTestCase() {
    fun testPluginIsLoaded() {
        val plugin = PluginManagerCore.getPlugin(PluginId.getId("dev.dd.transparent-statusbar"))
        assertNotNull("плагин Transparent Status Bar должен быть загружен в тестовой IDE", plugin)
        assertEquals("1.8.2", plugin!!.version)
        assertEquals("Transparent Status Bar", plugin.name)
        assertEquals("Dmitriy Dovguchev", plugin.vendor)
        assertEquals("ddovguchev@gmail.com", plugin.vendorEmail)
        assertEquals("https://github.com/lunarflare12", plugin.vendorUrl)
    }

    fun testStartupActivityClassIsPresent() {
        assertEquals(
            "dev.dd.statusbar.TransparentStatusBarStartup",
            TransparentStatusBarStartup::class.java.name,
        )
        assertEquals(
            "dev.dd.statusbar.TransparentStatusBar",
            TransparentStatusBar::class.java.name,
        )
    }
}
