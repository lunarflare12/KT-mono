plugins {
  alias(libs.plugins.kotlin.jvm)
  id("dev.dd.intellij-library")
  alias(libs.plugins.test.logger)
}

kotlin {
  explicitApi()
}

dependencies {
  implementation(project(":projects:common"))

  testImplementation(libs.bundles.kotest)
}

tasks.withType<Test>().configureEach {
  useJUnitPlatform()
}
