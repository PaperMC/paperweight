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

package io.papermc.paperweight.core.taskcontainers

import io.papermc.papercut.gradle.PapercutPaperclip
import io.papermc.paperweight.tasks.*
import io.papermc.paperweight.util.constants.*
import java.nio.file.Path
import org.gradle.api.NamedDomainObjectContainer
import org.gradle.api.Project
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.file.RegularFile
import org.gradle.api.plugins.JavaPlugin
import org.gradle.api.provider.Provider
import org.gradle.kotlin.dsl.*

class PaperclipTasks(
    project: Project,
    projectFolder: Path,
    bundlerJarName: Provider<String>,
    mainClassString: Provider<String>,
    vanillaJar: Provider<RegularFile>,
    serverJar: Provider<RegularFile>,
    minecraftVersion: Provider<String>,
) {
    init {
        fun jar(kind: String) = project.layout.buildDirectory.file(bundlerJarName.map { "libs/$it-$kind-${project.version}.jar" })

        val runtimeClasspath = project.configurations.named(JavaPlugin.RUNTIME_CLASSPATH_CONFIGURATION_NAME)
        val createBundlerJar = project.tasks.register<CreateBundlerJar>("createBundlerJar") {
            group = "bundling"
            description = "Build a runnable bundler jar"

            paperclip.from(project.configurations.named(PAPERCLIP_CONFIG))
            mainClass = mainClassString
            vanillaBundlerJar = vanillaJar
            libraryArtifacts = runtimeClasspath.flatMap { it.incoming.artifacts.resolvedArtifacts }.map { artifacts ->
                artifacts.filter { it.id.componentIdentifier is ModuleComponentIdentifier || it.id.componentIdentifier is ProjectComponentIdentifier }
                    .sortedBy { it.id.displayName }
                    .map { artifact ->
                        objects.newInstance(CreateBundlerJar.LibraryArtifact::class).apply {
                            id = artifact.id
                            path = artifact.file
                            variant = artifact.variant
                        }
                    }
            }
            libraryArtifactsFiles.from(runtimeClasspath)
            versionArtifacts { registerVersionArtifact(bundlerJarName.get(), minecraftVersion, serverJar) }
            outputZip = jar("bundler")
        }
        project.tasks.register<PapercutPaperclip>("createPaperclipJar") {
            group = "bundling"
            description = "Build a runnable paperclip jar"

            folder = projectFolder.toFile()
            bundlerJar = createBundlerJar.flatMap { it.outputZip }
            output = jar("paperclip")
        }
    }

    companion object {
        fun NamedDomainObjectContainer<CreateBundlerJar.VersionArtifact>.registerVersionArtifact(
            name: String,
            minecraftVersion: Provider<String>,
            serverJar: Provider<RegularFile>
        ) = register(name) {
            id.set(minecraftVersion)
            file.set(serverJar)
        }
    }
}
