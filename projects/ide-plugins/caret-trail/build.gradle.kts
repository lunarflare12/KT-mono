import org.jetbrains.intellij.platform.gradle.TestFrameworkType

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.intellij.platform)
    alias(libs.plugins.test.logger)
}

// Корневой subprojects выставляет 1.0.0, поэтому фиксируем 0.0.1-beta и после оценки проекта.
version = "0.0.1-beta"
afterEvaluate {
    version = "0.0.1-beta"
}

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        intellijIdea(libs.versions.platform.get())
        testFramework(TestFrameworkType.Platform)
    }

    testImplementation(libs.bundles.kotest)
    testImplementation(libs.junit)
    testImplementation(libs.junit.vintage.engine)
    testImplementation(libs.opentest4j)
}

intellijPlatform {
    buildSearchableOptions = false
    pluginConfiguration {
        id = "dev.dd.caret-trail"
        name = "Caret Trail [dd]"
        version = "0.0.1-beta"
        ideaVersion {
            sinceBuild = "263"
            untilBuild = "263.*"
        }
    }
    pluginVerification {
        ides {
            // Плагин стоит в CLion и WebStorm; проверяем оба локальных IDE.
            val clion = file("/Applications/CLion.app")
            val webstorm = file("/Applications/WebStorm.app")
            if (clion.exists()) local(clion)
            if (webstorm.exists()) local(webstorm)
        }
    }
}

tasks.test {
    // IntelliJ Platform кладёт старый junit-platform, а Kotest тянет новый Jupiter —
    // поэтому оставляем только движки Kotest и JUnit Vintage (для BasePlatformTestCase).
    useJUnitPlatform {
        includeEngines("kotest", "junit-vintage")
    }
}
