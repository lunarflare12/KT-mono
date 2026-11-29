import org.jetbrains.intellij.platform.gradle.TestFrameworkType

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.intellij.platform)
    alias(libs.plugins.test.logger)
}

version = "1.8.2"
afterEvaluate {
    version = "1.8.2"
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
        id = "dev.dd.transparent-statusbar"
        name = "Transparent Status Bar"
        version = "1.8.2"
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
    // IntelliJ Platform кладёт старый junit-platform, а Kotest тянет новый Jupiter —
    // поэтому оставляем только движки Kotest и JUnit Vintage (для BasePlatformTestCase).
    useJUnitPlatform {
        includeEngines("kotest", "junit-vintage")
    }
}
