package dev.dd.terragrunt

import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.psi.PsiFile
import com.intellij.testFramework.fixtures.TempDirTestFixture
import com.intellij.testFramework.fixtures.impl.TempDirTestFixtureImpl
import dev.dd.hcl.psi.HclAttribute

/**
 * Навигация по путям на демонстрационном проекте test-fixtures/demo-hierarchy.
 * Файлы копируются на настоящий диск (LocalFileSystem), как в IDE, а не во временную ФС в памяти.
 */
class TerragruntDemoHierarchyTest : TerragruntTestCase() {
    override fun createTempDirTestFixture(): TempDirTestFixture = TempDirTestFixtureImpl()

    override fun getTestDataPath(): String = System.getProperty("terragrunt.testFixtures")

    override fun setUp() {
        super.setUp()
        myFixture.copyDirectoryToProject("demo-hierarchy", "")
    }

    /** Открывает файл демо-проекта и ставит каретку внутрь [snippet] перед символом с индексом [offsetInSnippet]. */
    private fun openAt(
        path: String,
        snippet: String,
        offsetInSnippet: Int,
    ) {
        myFixture.configureFromTempProjectFile(path)
        val start =
            myFixture.editor.document.text
                .indexOf(snippet)
        assertTrue("Snippet not found in $path: $snippet", start >= 0)
        myFixture.editor.caretModel.moveToOffset(start + offsetInSnippet)
    }

    /** Путь найденного по ссылке под кареткой файла относительно корня демо-проекта. */
    private fun resolvedPath(): String {
        val target = resolveAtCaret() as? PsiFile
        assertNotNull("Reference at caret is not resolved to a file", target)
        val file = target!!.virtualFile
        assertTrue("Demo files must live on the real file system", file.fileSystem is LocalFileSystem)
        return VfsUtilCore.getRelativePath(file, myFixture.tempDirFixture.getFile("")!!).orEmpty()
    }

    fun testFindInParentFoldersFileFromUnit() {
        openAt("prod/app/terragrunt.hcl", "find_in_parent_folders(\"common.hcl\")", "find_in_parent_folders(\"comm".length)
        assertEquals("common.hcl", resolvedPath())
    }

    fun testFindInParentFoldersSkipsOwnFileAndStopsAtEnvironment() {
        openAt("prod/app/terragrunt.hcl", "find_in_parent_folders(\"terragrunt.hcl\")", "find_in_parent_folders(\"terra".length)
        assertEquals("prod/terragrunt.hcl", resolvedPath())
    }

    fun testRootIncludeFromEnvironmentLevel() {
        openAt("prod/terragrunt.hcl", "find_in_parent_folders(\"terragrunt.hcl\")", "find_in_parent_folders(\"terra".length)
        assertEquals("terragrunt.hcl", resolvedPath())
    }

    fun testRootIncludeByInterpolatedPath() {
        openAt("prod/app/terragrunt.hcl", "/../../terragrunt.hcl", "/../../terra".length)
        assertEquals("terragrunt.hcl", resolvedPath())
    }

    fun testFindInParentFoldersWithoutArgumentsByFunctionName() {
        openAt("prod/monitoring/terragrunt.hcl", "find_in_parent_folders()", "find_in".length)
        assertEquals("prod/terragrunt.hcl", resolvedPath())
    }

    fun testFunctionNameWithArgumentNavigatesToFoundFile() {
        openAt("prod/app/terragrunt.hcl", "find_in_parent_folders(\"common.hcl\")", "find".length)
        assertEquals("common.hcl", resolvedPath())
    }

    fun testReadTerragruntConfigNameNavigatesToReadFile() {
        openAt("prod/app/terragrunt.hcl", "read_terragrunt_config(", "read".length)
        assertEquals("common.hcl", resolvedPath())
    }

    fun testCustomProviderResourceFieldInModuleOutput() {
        openAt("modules/app/outputs.tf", "my_resource_1.main.name", "my_resource_1.main.na".length)
        val target = resolveAtCaret() as? HclAttribute
        assertNotNull("my_resource_1.main.name is not resolved", target)
        assertEquals("main.tf", target!!.containingFile.name)
        assertEquals("name", target.name)
    }

    fun testRootLocalThroughIntermediateInclude() {
        openAt("prod/terragrunt.hcl", "include.root.locals.project", "include.root.locals.pro".length)
        val target = resolveAtCaret() as? HclAttribute
        assertNotNull("include.root.locals.project is not resolved", target)
        assertEquals("terragrunt.hcl", target!!.containingFile.name)
        assertEquals("project", target.name)
        assertEquals("", VfsUtilCore.getRelativePath(target.containingFile.virtualFile.parent, myFixture.tempDirFixture.getFile("")!!))
    }
}
