# intellij-plugins-mono

Многомодульный Gradle-монорепозиторий плагинов для IntelliJ Platform 2026.3 (сборки 263.*).
Структура каталогов повторяет `mono-devops/kotlin`: каталог версий `gradle/libs.versions.toml`,
общий блок `subprojects {}` в корне, ktlint во всех модулях, Kotest для чистой логики.
Лицензия — Apache License 2.0 (`LICENSE`).

## Плагины

| Плагин | id в JetBrains Marketplace | Версия | Модуль | Что делает |
|---|---|---|---|---|
| Terragrunt Support | `dev.dd.terragrunt` | 1.0.0 | `:projects:plugins:terragrunt` | Собственный HCL-парсер, автодополнение и переход к объявлению для Terragrunt/Terraform, конфигурации запуска |
| Caret Trail | `dev.dd.caret-trail` | 2.3.0 | `:projects:ide-plugins:caret-trail` | Анимированная каретка в стиле Neovide: след с пружинной анимацией, опциональные эффекты |
| Transparent Status Bar | `dev.dd.transparent-statusbar` | 1.8.2 | `:projects:ide-plugins:transparent-statusbar` | Прозрачный статус-бар поверх нижнего края контента, тёмная «пилюля» под виджетами |
| Tasks Sidebar | `dev.dd.tasks-sidebar` | 1.0.0 | `:projects:ide-plugins:tasks-sidebar` | Единый сайдбар задач Jira или ClickUp: список, «только мои», канбан, заглушки API |

Плагины этого репозитория зависят только от `com.intellij.modules.platform` и проверяются верификатором
на CLion и WebStorm 2026.3.

## Модули

| Модуль | Пакет | Содержимое |
|---|---|---|
| `:projects:common` | `dev.dd.common` | Чистый Kotlin без платформы: экранирование строк HCL, разбор `source` модулей Terraform, общие сведения о монорепозитории. Тесты Kotest |
| `:projects:libraries:hcl` | `dev.dd.hcl.lang`, `dev.dd.hcl.psi` | Ядро языка HCL: лексер, парсер, PSI, подсветка, скобки, комментарии. Тесты лексера Kotest |
| `:projects:libraries:terragrunt-model` | `dev.dd.terragruntmodel` | Модель Terragrunt/Terraform: области видимости, символы, include/dependency, ресурсы, вычисление путей |
| `:projects:libraries:platform-utils` | `dev.dd.platformutils` | Пример библиотеки на API IntelliJ Platform |
| `:projects:plugins:terragrunt` | `dev.dd.terragrunt.*` | Плагин Terragrunt. Тесты на тестовой среде IntelliJ (JUnit 4), демо-проект в `test-fixtures/demo-hierarchy` |
| `:projects:plugins:sample-plugin` | `dev.dd.sample` | Пример плагина, который использует `common` и `platform-utils` |
| `:projects:ide-plugins:caret-trail` | `dev.dd.carettrail` | Плагин Caret Trail. Тесты Kotest и тестовая среда IntelliJ |
| `:projects:ide-plugins:transparent-statusbar` | `dev.dd.statusbar` | Плагин Transparent Status Bar. Тесты Kotest и тестовая среда IntelliJ |
| `:projects:ide-plugins:tasks-sidebar` | `dev.dd.taskssidebar` | Плагин Tasks Sidebar. Тесты Kotest слоя задач и заглушек; спецификация в `SPEC.md` |

Каталог называется `ide-plugins` без пробела: путь `IDE plugins` Gradle разобрать не сможет.
Библиотеки `hcl` и `terragrunt-model` входят в jar плагина Terragrunt (`pluginComposedModule`),
`common` кладётся рядом в `lib/`.

## Terragrunt Support: возможности

Плагин «Terraform and HCL» не нужен.

- **Подсветка и разбор** `*.hcl`, `*.tf`, `*.tfvars`, включая интерполяции `${...}`, директивы `%{...}` и heredoc.
- **Автодополнение переменных** с указанием, откуда они берутся (тип и путь к файлу справа в списке):
  `local.*`, `include.<name>.locals/inputs.*`, `dependency.<name>.outputs.*` (блоки `output` модуля зависимости
  и `mock_outputs`), поля `read_terragrunt_config(...)`, ключи объектов, ключи `inputs = { }` из `variable`
  модуля Terraform, имена в `get_env("...")`, встроенные функции Terragrunt/Terraform, блоки верхнего уровня,
  `var.*`, `local.*`, типы и имена ресурсов, их объявленные поля, `data.*` и `module.<name>.<output>` в `*.tf`.
- **Переход к объявлению** (Cmd+клик / Cmd+B) по всем сегментам пути, по ключам `inputs` (к `variable` модуля),
  по путям в `find_in_parent_folders(...)`, `read_terragrunt_config(...)`, `include.path`,
  `dependency.config_path`, `terraform.source` и `module.source`, а также по имени функции
  `find_in_parent_folders` (в том числе без аргументов) и `read_terragrunt_config` — к найденному файлу.
  Поиск использований и переименование `local` и имён ресурсов.
- **Ресурсы без схем провайдеров** в `*.tf`: `<type>.<name>`, `data.<type>.<name>`, `module.<name>.<output>`,
  включая индексы `[0]`, `["key"]`, splat `[*]` и `.*`, интерполяции и выражения `for`. Работает для любых
  провайдеров, в том числе самописных и нигде не объявленных: объявленное поле или вложенный блок ведёт к своей
  строке, а поле, которое возвращает провайдер (например, `id`), — к самому блоку ресурса.
- **Вычисление путей**: `find_in_parent_folders`, `get_terragrunt_dir`, `get_parent_terragrunt_dir`,
  `path_relative_to_include`, `get_repo_root`, `get_path_from_repo_root`, `get_env` и ссылки на `local.*`.
- **Конфигурация запуска «Terragrunt»**: команда (`plan`, `apply`, `run --all plan`, ...), рабочий каталог,
  путь к бинарнику, доп. аргументы, таблица переменных (передаются как `TF_VAR_*` или `-var name=value`),
  кнопка «Add Module Variables», var-файлы, переменные окружения, `--non-interactive`.
- **Гуттер** на первой строке `terragrunt.hcl`: Run/Debug, `plan`/`apply`/`init`/`validate` и
  «with variables…» — диалог с переменными модуля перед запуском (настройки сохраняются для каталога).
- **Инспекция** неразрешённых `local.*`, `include.*`, `dependency.*`, `var.*`, `module.*` и имён ресурсов
  известного типа; поля ресурсов не проверяются, так как без схемы провайдера их состав неизвестен.

## Сборка

Нужен JDK 21 или новее (для запуска Gradle подходит JBR из CLion).
Целевой байткод — Java 21, API Kotlin — 2.2 (не новее того, что входит в IDE 2026.3).

```bash
export JAVA_HOME="/Applications/CLion.app/Contents/jbr/Contents/Home"
./gradlew build buildPlugin verifyPlugin ktlintCheck
./gradlew buildAllPlugins
./gradlew :projects:plugins:sample-plugin:runIde
```

Проверка и автоисправление стиля: `./cli--run-gradle-ktlint.sh` и `./cli--run-gradle-ktlint-format.sh`.

Архивы плагинов:

- `projects/plugins/terragrunt/build/distributions/terragrunt-jetbrains-plugin-1.0.0.zip`
- `projects/ide-plugins/caret-trail/build/distributions/caret-trail-2.3.0.zip`
- `projects/ide-plugins/transparent-statusbar/build/distributions/transparent-statusbar-1.8.2.zip`
- `projects/ide-plugins/tasks-sidebar/build/distributions/tasks-sidebar-1.0.0.zip`

Установка вручную: Settings → Plugins → ⚙ → Install Plugin from Disk… → выбрать zip → перезапустить IDE.

## Версии

Kotlin 2.4.21, Gradle 9.9.3, IntelliJ Platform Gradle Plugin 2.20.1.
Это не версии исходного `mono-devops/kotlin` (Kotlin 1.9.25, Gradle 8.13, Java 11):
плагин платформы 2.x требует Gradle 9, а IDE 2026.3 — Java 21 и Kotlin 2.x.
