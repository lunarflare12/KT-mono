import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile
import org.jlleitschuh.gradle.ktlint.KtlintExtension
import org.jlleitschuh.gradle.ktlint.KtlintPlugin

plugins {
    base
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.intellij.platform) apply false
    alias(libs.plugins.intellij.platform.module) apply false
    alias(libs.plugins.ktlint)
}

repositories {
    mavenCentral()
}

// Версию ktlint читаем в корне: внутри subprojects каталог libs недоступен
val ktlintToolVersion: String =
    libs.versions.ktlint.tool
        .get()

subprojects {
    group = "dev.dd"
    version = "1.0.0"

    repositories {
        mavenCentral()
    }

    apply<KtlintPlugin>()

    configure<KtlintExtension> {
        version.set(ktlintToolVersion)
        verbose.set(true)
    }

    // Поддержка аннотаций JSR 305 @Nonnull в Kotlin; API Kotlin не новее того, что входит в IDE 2026.3
    tasks.withType<KotlinCompile>().configureEach {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
            apiVersion.set(KotlinVersion.KOTLIN_2_2)
            languageVersion.set(KotlinVersion.KOTLIN_2_2)
            freeCompilerArgs.add("-Xjsr305=strict")
            allWarningsAsErrors.set(true)
        }
    }

    tasks.withType<JavaCompile>().configureEach {
        sourceCompatibility = JavaVersion.VERSION_21.toString()
        targetCompatibility = JavaVersion.VERSION_21.toString()
    }

    tasks.withType<Test>().configureEach {
        testLogging {
            showExceptions = true
            showStandardStreams = true
            exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        }
    }
}

// Собирает дистрибутивы всех плагинов монорепозитория
val pluginBuildTasks =
    listOf(
        ":projects:plugins:sample-plugin:buildPlugin",
        ":projects:plugins:terragrunt:buildPlugin",
        ":projects:ide-plugins:caret-trail:buildPlugin",
        ":projects:ide-plugins:transparent-statusbar:buildPlugin",
        ":projects:ide-plugins:project-defaults:buildPlugin",
        ":projects:ide-plugins:tasks-sidebar:buildPlugin",
    )
val pluginVerifyTasks =
    listOf(
        ":projects:plugins:sample-plugin:verifyPlugin",
        ":projects:plugins:terragrunt:verifyPlugin",
        ":projects:ide-plugins:caret-trail:verifyPlugin",
        ":projects:ide-plugins:transparent-statusbar:verifyPlugin",
        ":projects:ide-plugins:project-defaults:verifyPlugin",
        ":projects:ide-plugins:tasks-sidebar:verifyPlugin",
    )

tasks.register("buildAllPlugins") {
    group = "build"
    description = "Собирает ZIP-дистрибутивы всех плагинов монорепозитория"
    dependsOn(pluginBuildTasks)
}

// Корневые синонимы, чтобы задачи плагинов запускались из корня монорепозитория
tasks.register("buildPlugin") {
    group = "build"
    description = "Собирает ZIP-дистрибутивы всех плагинов монорепозитория"
    dependsOn(pluginBuildTasks)
}

tasks.register("verifyPlugin") {
    group = "verification"
    description = "Проверяет все плагины монорепозитория"
    dependsOn(pluginVerifyTasks)
}
