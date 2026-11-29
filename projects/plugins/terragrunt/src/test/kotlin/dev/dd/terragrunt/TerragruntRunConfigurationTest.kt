package dev.dd.terragrunt

import com.intellij.execution.PsiLocation
import com.intellij.execution.RunManager
import com.intellij.execution.actions.ConfigurationContext
import com.intellij.execution.actions.RunConfigurationProducer
import com.intellij.execution.configuration.EnvironmentVariablesData
import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.configurations.RuntimeConfigurationError
import com.intellij.execution.lineMarker.RunLineMarkerContributor
import com.intellij.psi.PsiManager
import com.intellij.psi.util.PsiTreeUtil
import dev.dd.hcl.lang.HclTokenTypes
import dev.dd.terragrunt.run.ModuleVariables
import dev.dd.terragrunt.run.TerragruntCommandLineBuilder
import dev.dd.terragrunt.run.TerragruntLauncher
import dev.dd.terragrunt.run.TerragruntRunConfiguration
import dev.dd.terragrunt.run.TerragruntRunConfigurationProducer
import dev.dd.terragrunt.run.TerragruntRunConfigurationType
import dev.dd.terragrunt.run.TerragruntRunLineMarkerContributor
import dev.dd.terragrunt.run.TerragruntRunSettings
import dev.dd.terragrunt.run.TerragruntRunSettingsSerializer
import dev.dd.terragrunt.run.TerragruntRunTarget
import dev.dd.terragrunt.run.TerragruntVariable
import dev.dd.terragrunt.run.VariablePassMode
import org.jdom.Element
import java.io.File
import java.nio.file.Files

/** Конфигурация запуска: командная строка, сохранение, проверка, создание из контекста, гуттер. */
class TerragruntRunConfigurationTest : TerragruntTestCase() {
    private val workDir: File by lazy { Files.createTempDirectory("tg-run").toFile().also { it.deleteOnExit() } }

    private fun settings(mode: VariablePassMode) =
        TerragruntRunSettings(
            binaryPath = "/usr/local/bin/terragrunt",
            command = "run --all plan",
            workingDirectory = workDir.path,
            arguments = "-lock=false --terragrunt-log-level \"debug info\"",
            variables =
                listOf(
                    TerragruntVariable("region", "eu-west-1"),
                    TerragruntVariable("tags", "{ team = \"core\" }"),
                    TerragruntVariable("disabled", "x", enabled = false),
                ),
            passMode = mode,
            varFiles = listOf("prod.tfvars", "/abs/common.tfvars"),
            environment = EnvironmentVariablesData.create(mapOf("AWS_PROFILE" to "prod", "TF_VAR_region" to "overridden"), true),
            nonInteractive = true,
        )

    fun testCommandLineWithEnvironmentVariables() {
        val commandLine = TerragruntCommandLineBuilder(settings(VariablePassMode.ENVIRONMENT)).build()
        assertEquals("/usr/local/bin/terragrunt", commandLine.exePath)
        assertEquals(workDir.path, commandLine.workDirectory.path)
        assertEquals(
            listOf(
                "--non-interactive",
                "run",
                "--all",
                "plan",
                "-var-file=${File(workDir, "prod.tfvars").path}",
                "-var-file=/abs/common.tfvars",
                "-lock=false",
                "--terragrunt-log-level",
                "debug info",
            ),
            commandLine.parametersList.list,
        )
        assertEquals(
            mapOf("AWS_PROFILE" to "prod", "TF_VAR_region" to "eu-west-1", "TF_VAR_tags" to "{ team = \"core\" }"),
            commandLine.environment,
        )
        assertEquals(GeneralCommandLine.ParentEnvironmentType.CONSOLE, commandLine.parentEnvironmentType)
    }

    fun testCommandLineWithVarArguments() {
        val commandLine =
            TerragruntCommandLineBuilder(
                settings(VariablePassMode.ARGUMENTS).copy(nonInteractive = false, varFiles = emptyList()),
            ).build()
        assertEquals(
            listOf(
                "run",
                "--all",
                "plan",
                "-var",
                "region=eu-west-1",
                "-var",
                "tags={ team = \"core\" }",
                "-lock=false",
                "--terragrunt-log-level",
                "debug info",
            ),
            commandLine.parametersList.list,
        )
        assertEquals(mapOf("AWS_PROFILE" to "prod", "TF_VAR_region" to "overridden"), commandLine.environment)
    }

    fun testSerializationRoundTrip() {
        val original = settings(VariablePassMode.ARGUMENTS)
        val element = Element("configuration")
        TerragruntRunSettingsSerializer.write(original, element)
        assertEquals(original, TerragruntRunSettingsSerializer.read(element))
        assertEquals(TerragruntRunSettings(), TerragruntRunSettingsSerializer.read(Element("configuration")))
    }

    fun testConfigurationPersistsThroughExternalization() {
        val type = TerragruntRunConfigurationType.getInstance()
        val configuration = type.factory.createTemplateConfiguration(project) as TerragruntRunConfiguration
        configuration.settings = settings(VariablePassMode.ENVIRONMENT)
        val element = Element("configuration")
        configuration.writeExternal(element)
        val restored = type.factory.createTemplateConfiguration(project) as TerragruntRunConfiguration
        restored.readExternal(element)
        assertEquals(configuration.settings, restored.settings)
    }

    fun testValidation() {
        File(workDir, "prod.tfvars").writeText("region = \"eu\"")
        File(workDir, "common.tfvars").writeText("")
        val valid = settings(VariablePassMode.ENVIRONMENT).copy(varFiles = listOf("prod.tfvars", File(workDir, "common.tfvars").path))
        assertNull(valid.validate())
        assertEquals("Terragrunt executable is not specified", valid.copy(binaryPath = " ").validate())
        assertEquals("Working directory does not exist: /no/such/dir", valid.copy(workingDirectory = "/no/such/dir").validate())
        assertEquals("Invalid variable name: '1bad'", valid.copy(variables = listOf(TerragruntVariable("1bad", ""))).validate())
        assertEquals(
            "Duplicate variable: 'a'",
            valid.copy(variables = listOf(TerragruntVariable("a", "1"), TerragruntVariable("a", "2"))).validate(),
        )
        assertNull(valid.copy(variables = listOf(TerragruntVariable("a", "1"), TerragruntVariable("a", "2", enabled = false))).validate())
        assertEquals("Var file does not exist: missing.tfvars", valid.copy(varFiles = listOf("missing.tfvars")).validate())

        val configuration =
            TerragruntRunConfigurationType.getInstance().factory.createTemplateConfiguration(
                project,
            ) as TerragruntRunConfiguration
        configuration.settings = valid.copy(command = "")
        assertThrows(RuntimeConfigurationError::class.java) { configuration.checkConfiguration() }
    }

    fun testMergedVariablesKeepExistingValues() {
        val base = TerragruntRunSettings(variables = listOf(TerragruntVariable("region", "us-east-1")))
        val merged = base.withMergedVariables(listOf(TerragruntVariable("region", ""), TerragruntVariable("cidr", "", enabled = true)))
        assertEquals(listOf(TerragruntVariable("region", "us-east-1"), TerragruntVariable("cidr", "")), merged.variables)
    }

    fun testModuleVariablesForDirectory() {
        addLiveLayout()
        val file = addFile(VPC, vpcConfig().replace("  cidr = \"10.0.0.0/16\"\n", ""))
        val variables = ModuleVariables.forDirectory(project, file.virtualFile.parent)
        assertEquals(
            listOf(
                TerragruntVariable("cidr", "", enabled = true),
                TerragruntVariable("name", "main", enabled = false),
                TerragruntVariable("enable_nat", "false", enabled = false),
            ),
            variables,
        )
    }

    fun testProducerCreatesConfigurationFromTerragruntFile() {
        val file = addFile("live/app/terragrunt.hcl", "terraform {\n  source = \"../x\"\n}")
        val context = ConfigurationContext.createEmptyContextForLocation(PsiLocation(file.firstChild))
        val producer = RunConfigurationProducer.getInstance(TerragruntRunConfigurationProducer::class.java)
        val created = producer.createConfigurationFromContext(context)
        assertNotNull(created)
        val configuration = created!!.configuration as TerragruntRunConfiguration
        assertEquals(file.virtualFile.parent.path, configuration.settings.workingDirectory)
        assertEquals("plan", configuration.settings.command)
        assertEquals("terragrunt plan (app)", configuration.name)
        assertTrue(producer.isConfigurationFromContext(configuration, context))
    }

    fun testRunTargetForDirectories() {
        addFile("live/prod/app/terragrunt.hcl", "")
        addFile("live/prod/db/terragrunt.hcl", "")
        val manager = PsiManager.getInstance(project)
        val live = manager.findDirectory(myFixture.findFileInTempDir("live"))
        val app = manager.findDirectory(myFixture.findFileInTempDir("live/prod/app"))
        val modules = manager.findDirectory(myFixture.tempDirFixture.findOrCreateDir("empty"))
        assertEquals("run --all plan", TerragruntRunTarget.of(live)?.command)
        assertEquals("plan", TerragruntRunTarget.of(app)?.command)
        assertNull(TerragruntRunTarget.of(modules))
    }

    fun testGutterMarkerOnFirstItemOnly() {
        val file = open("live/app/terragrunt.hcl", "terraform {\n  source = \"../x\"\n}\ninputs = {}")
        val identifiers = PsiTreeUtil.collectElements(file) { it.node.elementType == HclTokenTypes.IDENTIFIER }
        val contributor = TerragruntRunLineMarkerContributor()
        val infos = identifiers.map { contributor.getInfo(it) }
        assertNotNull(infos.first())
        assertTrue(infos.drop(1).all { it == null })
        val actionNames = infos.first()!!.actions.mapNotNull { it.templatePresentation.text }
        assertContainsElements(actionNames, "terragrunt plan", "terragrunt apply", "terragrunt plan with variables…")
        assertNull(contributor.getInfo(addFile("live/root.hcl", "locals {}").firstChild.firstChild))
    }

    fun testLauncherReusesSettingsOfExistingConfiguration() {
        val file = addFile("live/app/terragrunt.hcl", "locals {}")
        val directory = file.virtualFile.parent
        val runManager = RunManager.getInstance(project)
        val existing = runManager.createConfiguration("app", TerragruntRunConfigurationType.getInstance().factory)
        (existing.configuration as TerragruntRunConfiguration).settings =
            TerragruntRunSettings(workingDirectory = directory.path, variables = listOf(TerragruntVariable("region", "eu")))
        runManager.addConfiguration(existing)
        try {
            assertSame(existing.configuration, TerragruntLauncher.findForDirectory(project, directory))
        } finally {
            runManager.removeConfiguration(existing)
        }
    }

    override fun tearDown() {
        try {
            workDir.deleteRecursively()
        } finally {
            super.tearDown()
        }
    }
}
