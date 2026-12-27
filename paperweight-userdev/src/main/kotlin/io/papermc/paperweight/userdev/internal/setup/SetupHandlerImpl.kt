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

package io.papermc.paperweight.userdev.internal.setup

import io.papermc.paperweight.PaperweightException
import io.papermc.paperweight.util.*
import java.nio.file.Path
import kotlin.io.path.*

/** Sets up version 9 bundles with papercut. */
class SetupHandlerImpl(
    private val parameters: UserdevSetup.Parameters,
    private val bundleZip: Path,
) : SetupHandler {
    @Volatile
    private var completedOutput: SetupHandler.ArtifactsResult? = null

    @Synchronized
    override fun generateArtifacts(context: SetupHandler.ExecutionContext): SetupHandler.ArtifactsResult {
        if (completedOutput != null) {
            return requireNotNull(completedOutput)
        }

        val args = mutableListOf(
            "--bundle",
            bundleZip.absolutePathString(),
            "--java",
            context.javaLauncher.metadata.installationPath.path.absolutePathString(),
        )
        if (parameters.genSources.get()) {
            args += listOf(
                "--mache",
                context.macheConfig.singleFile.absolutePath,
                "--codebook",
                context.macheCodebookConfig.singleFile.absolutePath,
                "--constants",
                context.macheConstantsConfig.singleFile.absolutePath,
                "--decompiler",
                context.macheDecompilerConfig.singleFile.absolutePath,
            )
        }
        val serverJar = context.withProgressLogger { progressLogger ->
            runPapercut(context.papercut.singleFile.absolutePath, parameters.papercutStore.orNull?.path, args) {
                context.logger.lifecycle(it)
                progressLogger.progress(it)
            }
        }
        return SetupHandler.ArtifactsResult(serverJar, null)
            .also { completedOutput = it }
    }

    /** Runs `papercut userdev`, which prints its progress to stderr and the path of the jar to stdout. */
    private fun runPapercut(papercut: String, store: Path?, args: List<String>, onProgress: (String) -> Unit): Path {
        val process = ProcessBuilder(listOf(papercut, "userdev") + args)
            .apply { store?.let { environment()["PAPERCUT_STORE"] = it.absolutePathString() } }
            .start()
        process.outputStream.close()
        // stdout is one line, so it can't fill up while stderr is being read
        val progress = process.errorStream.bufferedReader().useLines { lines -> lines.onEach(onProgress).toList() }
        val output = process.inputStream.bufferedReader().readText().trim()
        if (process.waitFor() != 0) {
            throw PaperweightException("papercut failed to set up the dev bundle:\n${progress.takeLast(30).joinToString("\n")}")
        }
        return Path(output)
    }

    override fun extractReobfMappings(output: Path) = Unit
}
