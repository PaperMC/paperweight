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

package io.papermc.paperweight.tasks

import io.papermc.paperweight.util.*
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream
import javax.tools.ToolProvider
import kotlin.io.path.*
import org.gradle.testfixtures.ProjectBuilder
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue

open class TaskTest {

    fun setupProject() = ProjectBuilder.builder()
        .withGradleUserHomeDir(File("build"))
        .withProjectDir(File(""))
        .build()

    fun setupFile(tempDir: Path, testResource: Path, name: String): Path {
        val temp = tempDir.resolve(name)
        testResource.resolve(name).copyTo(temp)
        return temp
    }

    fun compareFile(tempDir: Path, testResource: Path, name: String) {
        val actualOutput = tempDir.resolve(name)
        val expectedOutput = testResource.resolve(name)

        compareFile(actualOutput, expectedOutput)
    }

    private fun compareFile(actual: Path, expected: Path) {
        assertTrue(actual.exists(), "Expected file $actual doesn't exist")
        assertEquals(expected.readText(), actual.readText(), "File $actual doesn't match expected")
    }

    fun createJar(tempDir: Path, testResource: Path, name: String): Path {
        val sourceFile = tempDir.resolve("$name.java")
        testResource.resolve("$name.java").copyTo(sourceFile)

        val compiler = requireNotNull(ToolProvider.getSystemJavaCompiler()) { "Tests must run on a JDK" }
        assertEquals(0, compiler.run(null, null, null, "-d", tempDir.toString(), sourceFile.toString()))

        val jar = tempDir.resolve("$name.jar")
        JarOutputStream(Files.newOutputStream(jar)).use { output ->
            output.putNextEntry(JarEntry("$name.class"))
            Files.copy(tempDir.resolve("$name.class"), output)
            output.closeEntry()
        }
        return jar
    }
}
