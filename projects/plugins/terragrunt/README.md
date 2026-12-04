<img src="src/main/resources/META-INF/pluginIcon.svg" width="64" alt="Terragrunt Support [dd]">

# Terragrunt Support [dd]

**Beta:** this is a beta build. Current version: **0.0.1-beta**.

Terragrunt and HCL editing for any JetBrains IDE (IntelliJ IDEA, WebStorm, CLion and others). The plugin understands the Terragrunt include hierarchy, dependencies and the Terraform modules behind each unit, so completion and navigation follow your configuration across files.

### Editing

- Own HCL lexer and parser with syntax highlighting for `*.hcl`, `*.tf` and `*.tfvars`: block types, attribute names, function calls, `local`/`include`/`dependency`/`var` roots and interpolation braces get their own colours.
- Brace matching, commenting and Find Usages for HCL files.

### Completion

- `local.*`, `include.<name>.locals.*`, `dependency.<name>.outputs.*` and values read with `read_terragrunt_config()`, each with the file it comes from.
- Keys of `inputs = { ... }`: variables of the Terraform module from `terraform { source = ... }` that are not set yet, with their type; `= ` is inserted for you.
- Built-in Terraform and Terragrunt functions with parameter hints, top-level blocks, and environment variable names inside `get_env("...")`.
- Attributes of resources and data sources inside Terraform modules, including indexed access such as `my_resource.main[0].`

### Navigation

- Go to Declaration for locals, include locals, dependency outputs and module variables.
- Keys of `inputs` jump to the matching `variable` block of the module.
- File paths open the target file: `find_in_parent_folders()` (with or without an argument), `read_terragrunt_config()`, `include` paths built with `get_terragrunt_dir()`, `config_path` and `source`.
- Resource attributes in modules resolve without a provider schema, so custom providers work too.

### Running Terragrunt

- Run icon on the first line of every `terragrunt.hcl`: Run, Modify Run Configuration, quick `plan`, `apply`, `init`, `validate`, and `plan`/`apply` with a variables dialog.
- **Terragrunt** run configuration: command presets (including `run --all`), working directory, executable, extra arguments, `--non-interactive`, Terraform variables passed as `TF_VAR_*` or `-var` (with an *Add Module Variables* button), var files and environment variables.

### Inspection

- *Unresolved Terragrunt reference* warns about typos in `local.*`, `include.*`, `dependency.*`, `var.*`, `module.*` and resource names. It only reports names it can check completely, so there are no false positives for provider-computed attributes.
- Configure it in **Settings | Editor | Inspections | Terragrunt**.

Note: the plugin registers its own file type for `*.hcl`, `*.tf` and `*.tfvars`. Source code (Apache-2.0): [github.com/lunarflare12/intellij-plugins-mono](https://github.com/lunarflare12/intellij-plugins-mono).

## Screenshots

![Syntax highlighting](docs/screenshots/01-syntax-highlighting.png)

*Syntax highlighting*

![Inputs completion](docs/screenshots/02-inputs-completion.png)

*Inputs completion*

![Run gutter menu](docs/screenshots/03-run-gutter-menu.png)

*Run gutter menu*

![File path navigation](docs/screenshots/04-file-path-navigation.png)

*File path navigation*

![Unresolved reference inspection](docs/screenshots/05-unresolved-reference-inspection.png)

*Unresolved reference inspection*

![Inspection settings](docs/screenshots/06-inspection-settings.png)

*Inspection settings*

![Inputs completion (close-up)](docs/screenshots/02b-inputs-completion-closeup.png)

*Inputs completion (close-up)*

![Run gutter menu (close-up)](docs/screenshots/03b-run-gutter-menu-closeup.png)

*Run gutter menu (close-up)*

![File path navigation (close-up)](docs/screenshots/04b-file-path-navigation-closeup.png)

*File path navigation (close-up)*

![Unresolved reference inspection (close-up)](docs/screenshots/05b-unresolved-reference-inspection-closeup.png)

*Unresolved reference inspection (close-up)*

## Build and install

Plugin id: `dev.dd.terragrunt`

From the monorepo root:

```bash
./gradlew :projects:plugins:terragrunt:buildPlugin
```

The zip is written to:

`projects/plugins/terragrunt/build/distributions/terragrunt-jetbrains-plugin-0.0.1-beta.zip`

Install it in the IDE: **Settings | Plugins | ⚙ | Install Plugin from Disk…**, pick the zip, then restart.
