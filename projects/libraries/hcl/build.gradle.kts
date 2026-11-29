plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.intellij.platform.module)
    alias(libs.plugins.test.logger)
}

kotlin {
    explicitApi()
}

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
    }

    testImplementation(libs.bundles.kotest)
}

// Лексер проверяется чистыми тестами Kotest: ему не нужна тестовая среда IDE
tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
