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
import io.papermc.paperweight.userdev.internal.setup.v2.DevBundleV2
import io.papermc.paperweight.userdev.internal.setup.v2.SetupHandlerImplV2
import io.papermc.paperweight.userdev.internal.setup.v5.DevBundleV5
import io.papermc.paperweight.userdev.internal.setup.v5.SetupHandlerImplV5
import io.papermc.paperweight.userdev.internal.setup.v7.DevBundleV7
import io.papermc.paperweight.userdev.internal.setup.v7.SetupHandlerImplV7
import io.papermc.paperweight.userdev.internal.setup.v8.DevBundleV8
import io.papermc.paperweight.userdev.internal.setup.v8.SetupHandlerImplV8
import io.papermc.paperweight.util.*
import java.nio.file.Path
import org.gradle.api.file.FileCollection
import org.gradle.api.file.ProjectLayout
import org.gradle.api.logging.Logger
import org.gradle.internal.logging.progress.ProgressLogger
import org.gradle.internal.logging.progress.ProgressLoggerFactory
import org.gradle.jvm.toolchain.JavaLauncher
import org.gradle.workers.WorkerExecutor

/** Makes the server jar from a dev bundle. */
interface SetupHandler {
    data class ArtifactsResult(
        val mainOutput: Path,
        val legacyOutput: Path?,
    )

    fun generateArtifacts(context: ExecutionContext): ArtifactsResult

    fun extractReobfMappings(output: Path)

    data class ExecutionContext(
        val workerExecutor: WorkerExecutor,
        val javaLauncher: JavaLauncher,
        val layout: ProjectLayout,
        val logger: Logger,
        val progressLoggerFactory: ProgressLoggerFactory,

        val decompilerConfig: FileCollection,
        val paramMappingsConfig: FileCollection,
        val macheDecompilerConfig: FileCollection,
        val macheConfig: FileCollection,
        val remapperConfig: FileCollection,
        val macheRemapperConfig: FileCollection,
        val macheParamMappingsConfig: FileCollection,
        val macheConstantsConfig: FileCollection,
        val macheCodebookConfig: FileCollection,
        val papercut: FileCollection,
    ) {
        fun <T> withProgressLogger(
            name: String = "execute",
            description: String = "paperweight userdev setup",
            action: (ProgressLogger) -> T
        ): T {
            val progressLogger = progressLoggerFactory.newOperation(name)
            progressLogger.start(name, description)
            return try {
                action(progressLogger)
            } finally {
                progressLogger.completed()
            }
        }
    }

    companion object {
        @Suppress("unchecked_cast")
        fun create(parameters: UserdevSetup.Parameters): SetupHandler {
            val bundleInfo = readBundleInfo(parameters.bundleZip.path)
            return when (bundleInfo.config) {
                is DevBundleInfo -> SetupHandlerImpl(
                    parameters,
                    bundleInfo as BundleInfo<DevBundleInfo>
                )

                is DevBundleV8.Config -> SetupHandlerImplV8(
                    parameters,
                    bundleInfo as BundleInfo<DevBundleV8.Config>
                )

                is DevBundleV7.Config -> SetupHandlerImplV7(
                    parameters,
                    bundleInfo as BundleInfo<DevBundleV7.Config>
                )

                is DevBundleV5.Config -> SetupHandlerImplV5(
                    parameters,
                    bundleInfo as BundleInfo<DevBundleV5.Config>
                )

                is DevBundleV2.Config -> SetupHandlerImplV2(
                    parameters,
                    bundleInfo as BundleInfo<DevBundleV2.Config>
                )

                else -> throw PaperweightException("Unknown dev bundle config type: ${bundleInfo.config::class.java.typeName}")
            }
        }
    }
}
