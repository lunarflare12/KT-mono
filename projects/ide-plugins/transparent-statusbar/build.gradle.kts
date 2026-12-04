plugins {
  alias(libs.plugins.kotlin.jvm)
  id("dev.dd.intellij-plugin")
  alias(libs.plugins.test.logger)
}

version = "0.0.1-beta"
afterEvaluate {
  version = "0.0.1-beta"
}

dependencies {
  testImplementation(libs.bundles.kotest)
  testImplementation(libs.junit)
  testImplementation(libs.junit.vintage.engine)
  testImplementation(libs.opentest4j)
}

intellijPlatform {
  pluginConfiguration {
    id = "dev.dd.transparent-statusbar"
    name = "Transparent Status Bar [dd]"
    version = "0.0.1-beta"
  }
}

tasks.test {
  useJUnitPlatform {
    includeEngines("kotest", "junit-vintage")
  }
}
