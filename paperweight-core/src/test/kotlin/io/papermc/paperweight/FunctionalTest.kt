/*
 * paperweight is a Gradle plugin for the PaperMC project.
 *
 * Copyright (c) 2023 Kyle Wood (DenWav)
 *                    Contributors
 *
 * This library is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation;
 * version 2.1 only, no later versions.
 *
 * This library is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this library; if not, write to the Free Software
 * Foundation, Inc., 51 Franklin Street, Fifth Floor, Boston, MA  02110-1301
 * USA
 */

package io.papermc.paperweight

import java.nio.file.Path
import kotlin.io.path.*
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.io.CleanupMode
import org.junit.jupiter.api.io.TempDir

/** The core plugin with a script in place of papercut. */
class FunctionalTest {

    @Test
    fun `the Minecraft version comes from the lock`(@TempDir(cleanup = CleanupMode.ON_SUCCESS) tempDir: Path) {
        val result = tempDir.project().gradleRunner().withArguments("printMinecraftVersion").build()

        assertContains(result.output, "Minecraft 1.2.3")
    }

    @Test
    fun `papercut writes the jars`(@TempDir(cleanup = CleanupMode.ON_SUCCESS) tempDir: Path) {
        val runner = tempDir.project().gradleRunner().withArguments("mojangServerJar", "minecraftJar")

        // Only papercut knows if anything changed, so it's asked every time
        repeat(2) {
            val result = runner.build()
            for ((task, command) in listOf("mojangServerJar" to "server-jar", "minecraftJar" to "minecraft-jar")) {
                assertEquals(TaskOutcome.SUCCESS, result.task(":server:$task")?.outcome)
                assertEquals(command, tempDir.resolve("server/build/papercut/$command.jar").readText().trim())
            }
        }
    }

    @Test
    fun `compiling without sources says what to do`(@TempDir(cleanup = CleanupMode.ON_SUCCESS) tempDir: Path) {
        val project = tempDir.project()
        project.resolve("server/src/main/java").createDirectories().resolve("Test.java").writeText("class Test {}")
        val runner = project.gradleRunner().withArguments("compileJava")

        assertContains(runner.buildAndFail().output, "./papercutw apply")

        project.resolve("server/src/minecraft/java").createDirectories()
        assertEquals(TaskOutcome.SUCCESS, runner.build().task(":server:compileJava")?.outcome)
    }

    @Test
    fun `a local mache is used, and patched libraries have to be the ones it brings`(@TempDir(cleanup = CleanupMode.ON_SUCCESS) tempDir: Path) {
        val project = tempDir.project()
        val runner = project.gradleRunner().withArguments("checkPatchedLibraries")
        val lock = project.resolve("papercut.lock")
        val original = lock.readText()
        fun patched(library: String) =
            lock.writeText(original.replace("\"artifacts\": []", "\"artifacts\": [{ \"name\": \"$library:sources\" }]"))

        patched("org.example:patched:1.1")
        assertEquals(TaskOutcome.SUCCESS, runner.build().task(":server:checkPatchedLibraries")?.outcome)
        assertEquals(TaskOutcome.UP_TO_DATE, runner.build().task(":server:checkPatchedLibraries")?.outcome)

        patched("org.example:patched:1.0")
        assertContains(runner.buildAndFail().output, "org.example:patched:1.0, but the build uses 1.1")

        patched("org.example:other:1.0")
        assertContains(runner.buildAndFail().output, "org.example:other:1.0 isn't on the runtime classpath")
    }

    @Test
    fun `a local mache that is gone`(@TempDir(cleanup = CleanupMode.ON_SUCCESS) tempDir: Path) {
        val project = tempDir.project()
        project.resolve("papercut.lock").apply { writeText(readText().replace("\"path\": \"mache\"", "\"path\": \"../gone\"")) }

        assertContains(project.gradleRunner().withArguments("help").buildAndFail().output, "which isn't there")
    }

    private fun Path.project(): ProjectFiles = copyProject("functional_test").also {
        // Copying doesn't keep it executable
        it.resolve("papercutw").toFile().setExecutable(true)
    }
}
