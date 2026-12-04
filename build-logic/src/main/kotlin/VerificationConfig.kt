import java.io.File

/**
 * Проверка плагинов читается из YAML в корне монорепозитория.
 * Пути установленных IDE туда не записываются: список пустой, пока его не заполнят локально.
 */
data class VerificationConfig(
  val platform: String,
  val build: String,
  val sinceBuild: String,
  val untilBuild: String,
  val localIdePaths: List<String>,
)

fun readVerificationConfig(file: File): VerificationConfig {
  val text = file.readText()

  fun scalar(key: String): String {
    val match =
      Regex("(?m)^$key:\\s*\"?([^\"#\\n]+?)\"?\\s*$").find(text)
        ?: error("${file.name} has no $key")
    return match.groupValues[1].trim()
  }

  val product = scalar("product")
  require(product == "IU") { "${file.name} product must be IU, was $product" }
  val paths =
    Regex("(?m)^\\s+-\\s+\"?([^\"#\\n]+?)\"?\\s*$")
      .findAll(text)
      .map { match -> match.groupValues[1].trim() }
      .filter { path -> path.isNotEmpty() }
      .toList()
  return VerificationConfig(
    platform = scalar("platform"),
    build = scalar("build"),
    sinceBuild = scalar("sinceBuild"),
    untilBuild = scalar("untilBuild"),
    localIdePaths = paths,
  )
}
