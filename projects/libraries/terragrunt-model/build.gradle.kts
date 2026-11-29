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
    implementation(project(":projects:libraries:hcl"))

    intellijPlatform {
        intellijIdea(libs.versions.platform.get())
    }
}
