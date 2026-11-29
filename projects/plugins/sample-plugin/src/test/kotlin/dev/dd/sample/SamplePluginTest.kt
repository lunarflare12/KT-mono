package dev.dd.sample

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import dev.dd.common.SampleInfo
import dev.dd.platformutils.SampleNotifier

/**
 * Проверяет, что плагин берёт текст уведомления из общего модуля.
 */
class SamplePluginTest : BasePlatformTestCase() {
    fun testGreetingComesFromSharedLibrary() {
        assertEquals(SampleInfo.greeting(), SampleNotifier.greetingText())
    }
}
