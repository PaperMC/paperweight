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

package io.papermc.paperweight.tasks.mache

import io.papermc.paperweight.tasks.*
import io.papermc.paperweight.util.*
import java.nio.file.Path
import kotlin.io.path.*
import org.gradle.api.file.FileCollection
import org.gradle.api.tasks.*
import org.gradle.jvm.toolchain.JavaLauncher

fun runCodebook(
    launcher: JavaLauncher,
    codebookClasspath: FileCollection,
    outputJar: Path,
    remapperArgs: List<String>,
    tempDir: Path,
    remapperClasspath: FileCollection?,
    serverMappings: Path?,
    paramMappings: Path?,
    constants: Path?,
    serverJar: Path,
    minecraftClasspath: List<Path>,
) {
    val out = outputJar.cleanFile()

    val logFile = tempDir.resolve("${out.name}.log")

    val args = mutableListOf<String>()

    remapperArgs.forEach { arg ->
        args += arg
            .replace(Regex("\\{tempDir}")) { tempDir.absolutePathString() }
            .replace(Regex("\\{remapperFile}")) {
                remapperClasspath?.singleFile?.absolutePath ?: error("{remapperFile} in args, but no remapperClasspath provided")
            }
            .replace(Regex("\\{mappingsFile}")) {
                serverMappings?.absolutePathString() ?: error("{mappingsFile} in args, but no serverMappings provided")
            }
            .replace(Regex("\\{paramsFile}")) {
                paramMappings?.absolutePathString() ?: error("{paramsFile} in args, but no paramMappings provided")
            }
            .replace(Regex("\\{constantsFile}")) {
                constants?.absolutePathString() ?: error("{constantsFile} in args, but no constants provided")
            }
            .replace(Regex("\\{output}")) { outputJar.absolutePathString() }
            .replace(Regex("\\{input}")) { serverJar.absolutePathString() }
            .replace(Regex("\\{inputClasspath}")) { minecraftClasspath.joinToString(":") { it.absolutePathString() } }
    }

    launcher.runJar(
        codebookClasspath,
        tempDir,
        logFile,
        jvmArgs = listOf("-Xmx2G"),
        args = args.toTypedArray()
    )
}
