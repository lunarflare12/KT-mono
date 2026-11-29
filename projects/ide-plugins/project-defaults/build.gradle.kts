import org.jetbrains.intellij.platform.gradle.TestFrameworkType

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.intellij.platform)
    alias(libs.plugins.test.logger)
}

// Сохраняем id установленного плагина 1.1.0; версия сборки 0.0.1-beta.
// В 1.2.2 повторно скрываются кнопки полосы в новом UI.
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
        id = "local.dd.project.defaults"
        name = "DD Project Defaults [dd]"
        version = "0.0.1-beta"
        ideaVersion {
            sinceBuild = "263"
            untilBuild = "263.*"
        }
    }
    pluginVerification {
        ides {
            val clion = file("/Applications/CLion.app")
            val webstorm = file("/Applications/WebStorm.app")
            if (clion.exists()) local(clion)
            if (webstorm.exists()) local(webstorm)
        }
    }
}

tasks.test {
    useJUnitPlatform {
        includeEngines("kotest", "junit-vintage")
    }
}
