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

package io.papermc.paperweight.util

import io.papermc.paperweight.PaperweightException
import java.nio.file.Path
import kotlin.io.path.*
import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory

/** Runs Git from a build script. */
class Git(private val repo: Path) {

    @Suppress("unused")
    constructor(repo: Any) : this(repo.convertToPath())

    init {
        if (!repo.exists()) {
            throw PaperweightException("Git directory does not exist: $repo")
        }
    }

    fun exec(providers: ProviderFactory, vararg args: String): Provider<String> {
        val cmd = listOf("git", "-c", "commit.gpgsign=false", "-c", "core.safecrlf=false", *args)
        val exec = providers.exec {
            workingDir = repo.toFile()
            commandLine = cmd
        }
        return exec.standardOutput.asText.zip(exec.result) { output, result ->
            if (result.exitValue != 0) {
                throw PaperweightException("Failed to execute command: '${cmd.joinToString(separator = " ")}'; Exit code ${result.exitValue}")
            }
            return@zip output
        }
    }

    companion object {
        fun checkForGit(providers: ProviderFactory) {
            val result = providers.exec {
                commandLine("git", "--version")
            }.result.get()
            if (result.exitValue != 0) {
                throw PaperweightException("You must have git installed and available on your PATH in order to use paperweight.")
            }
        }
    }
}
