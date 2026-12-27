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

import io.papermc.papercut.gradle.PapercutDevBundle
import io.papermc.paperweight.attribute.DevBundleOutput
import io.papermc.paperweight.core.taskcontainers.PaperclipTasks.Companion.registerVersionArtifact
import io.papermc.paperweight.core.util.coreExt
import io.papermc.paperweight.tasks.*
import io.papermc.paperweight.util.*
import io.papermc.paperweight.util.constants.*
import io.papermc.paperweight.util.data.*
import java.nio.file.Path
import org.gradle.api.Project
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.attributes.Usage
import org.gradle.api.component.SoftwareComponentFactory
import org.gradle.api.file.RegularFile
import org.gradle.api.plugins.JavaPlugin
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.TaskContainer
import org.gradle.kotlin.dsl.*

@Suppress("MemberVisibilityCanBePrivate")
class DevBundleTasks(
    project: Project,
    projectFolder: Path,
    mojangServerJar: Provider<RegularFile>,
    serverJar: Provider<RegularFile>,
    tasks: TaskContainer = project.tasks,
) {
    val serverBundlerForDevBundle = tasks.register<CreateBundlerJar>("serverBundlerForDevBundle") {
        mainClass.set(project.coreExt.mainClass)
        paperclip.from(project.configurations.named(PAPERCLIP_CONFIG))
        vanillaBundlerJar.set(mojangServerJar)
        versionArtifacts {
            registerVersionArtifact(project.coreExt.bundlerJarName.get(), project.coreExt.minecraftVersion, serverJar)
        }
    }

    val generateDevelopmentBundle = tasks.register<PapercutDevBundle>("generateDevelopmentBundle") {
        group = "bundling"

        folder = projectFolder.toFile()
        bundlerJar = serverBundlerForDevBundle.flatMap { it.outputZip }
        sources.from(project.extensions.getByType<JavaPluginExtension>().sourceSets.named("main").map { it.java.sourceDirectories })
        compileLibraries = project.libraries(JavaPlugin.COMPILE_CLASSPATH_CONFIGURATION_NAME)
        runtimeLibraries = project.libraries(JavaPlugin.RUNTIME_CLASSPATH_CONFIGURATION_NAME)
        output = project.layout.buildDirectory.file("libs/paperweight-development-bundle-${project.version}.zip")
    }

    /** The exact names of everything on a classpath. */
    private fun Project.libraries(classpath: String): Provider<List<String>> =
        configurations.named(classpath).flatMap { it.incoming.artifacts.resolvedArtifacts }.map { artifacts ->
            artifacts
                .filter { it.id.componentIdentifier is ModuleComponentIdentifier || it.id.componentIdentifier is ProjectComponentIdentifier }
                .map { ModuleId.of(it.id, it.variant) }
                .distinct()
                .sorted()
                .map { it.toString() }
        }

    /** Makes the `devBundle` component, which a build file only has to publish. */
    fun createComponent(project: Project, components: SoftwareComponentFactory) {
        val component = components.adhoc("devBundle")
        project.components.add(component)

        val zip = project.configurations.consumable("devBundle") {
            attributes {
                attribute(DevBundleOutput.ATTRIBUTE, project.objects.named(DevBundleOutput.ZIP))
                attribute(DevBundleOutput.VERSION_ATTRIBUTE, PapercutDevBundle.FORMAT_VERSION)
                attributeProvider(DevBundleOutput.MINECRAFT_VERSION_ATTRIBUTE, project.coreExt.minecraftVersion)
            }
            outgoing.artifact(generateDevelopmentBundle.flatMap { it.output })
        }
        component.addVariantsFromConfiguration(zip.get()) {}

        val mache = project.configurations.consumable("devBundleMache") {
            attributes.attribute(DevBundleOutput.ATTRIBUTE, project.objects.named(DevBundleOutput.MACHE))
            extendsFrom(project.configurations.getByName(MACHE_CONFIG))
        }
        component.addVariantsFromConfiguration(mache.get()) {}

        val runtime = project.configurations.consumable("serverRuntimeClasspath") {
            attributes {
                attribute(DevBundleOutput.ATTRIBUTE, project.objects.named(DevBundleOutput.SERVER_DEPENDENCIES))
                attribute(Usage.USAGE_ATTRIBUTE, project.objects.named(Usage.JAVA_RUNTIME))
            }
            extendsFrom(project.configurations.getByName(JavaPlugin.RUNTIME_CLASSPATH_CONFIGURATION_NAME))
        }
        component.addVariantsFromConfiguration(runtime.get()) { mapToMavenScope("runtime") }

        val compile = project.configurations.consumable("serverCompileClasspath") {
            attributes {
                attribute(DevBundleOutput.ATTRIBUTE, project.objects.named(DevBundleOutput.SERVER_DEPENDENCIES))
                attribute(Usage.USAGE_ATTRIBUTE, project.objects.named(Usage.JAVA_API))
            }
            extendsFrom(project.configurations.getByName(JavaPlugin.COMPILE_CLASSPATH_CONFIGURATION_NAME))
        }
        component.addVariantsFromConfiguration(compile.get()) { mapToMavenScope("compile") }
    }
}
