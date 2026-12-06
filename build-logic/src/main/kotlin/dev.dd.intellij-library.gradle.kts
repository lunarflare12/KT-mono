plugins {
  id("org.jetbrains.intellij.platform.module")
}

val verification = readVerificationConfig(rootProject.file("config/verification.yaml"))

repositories {
  mavenCentral()
  intellijPlatform {
    defaultRepositories()
  }
}

dependencies {
  intellijPlatform {
    intellijIdea(verification.platform)
  }
}
