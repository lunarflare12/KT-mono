plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.test.logger)
}

kotlin {
    explicitApi()
}

dependencies {
    // В плагинах stdlib даёт IDE, поэтому глобально он отключён.
    // Общему модулю он нужен только для компиляции и тестов, в ZIP плагина не попадает.
    compileOnly(kotlin("stdlib"))
    testImplementation(kotlin("stdlib"))
    testImplementation(libs.bundles.kotest)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
