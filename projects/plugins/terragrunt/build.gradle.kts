import org.jetbrains.intellij.platform.gradle.TestFrameworkType

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.intellij.platform)
    alias(libs.plugins.test.logger)
}

// Корневой subprojects выставляет 1.0.0; для бета-сборки 0.0.1-beta фиксируем версию в модуле,
// чтобы не менять общую строку, затрагивающую остальные плагины.
version = "0.0.1-beta"
afterEvaluate {
    version = "0.0.1-beta"
}

// Каталоги установленных IDE, под которые проверяется совместимость плагина
val localIdes = listOf("/Applications/CLion.app", "/Applications/WebStorm.app")

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    implementation(project(":projects:common"))

    intellijPlatform {
        intellijIdea(libs.versions.platform.get())
        pluginComposedModule(implementation(project(":projects:libraries:hcl")))
        pluginComposedModule(implementation(project(":projects:libraries:terragrunt-model")))
        testFramework(TestFrameworkType.Platform)
    }

    testImplementation(libs.junit)
    testImplementation(libs.opentest4j)
}

intellijPlatform {
    // Имя архива и каталога плагина прежнее, чтобы переустановка заменяла уже установленный плагин
    projectName = "terragrunt-jetbrains-plugin"
    buildSearchableOptions = false
    pluginConfiguration {
        id = "dev.dd.terragrunt"
        name = "Terragrunt Support [dd]"
        version = project.version.toString()
        ideaVersion {
            sinceBuild = "263"
            untilBuild = "263.*"
        }
    }
    pluginVerification {
        ides {
            localIdes
                .map(::file)
                .filter { it.exists() }
                .forEach { local(it) }
        }
    }
}

// Тесты на тестовой среде IntelliJ (BasePlatformTestCase) работают на JUnit 4
tasks.test {
    useJUnit()
    // Демо-проект test-fixtures лежит в каталоге модуля плагина
    systemProperty("terragrunt.testFixtures", project.file("test-fixtures").path)
}
