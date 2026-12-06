plugins {
  `kotlin-dsl`
}

dependencies {
  implementation(libs.kotlin.gradle.plugin)
  implementation(libs.intellij.platform.gradle.plugin)
}

kotlin {
  jvmToolchain(21)
}
