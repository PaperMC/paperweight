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

package io.papermc.paperweight.core

import io.papermc.papercut.gradle.Papercut
import io.papermc.papercut.gradle.PapercutJar
import io.papermc.papercut.gradle.PapercutLock
import io.papermc.papercut.gradle.PapercutProjectPlugin
import io.papermc.paperweight.PaperweightException
import io.papermc.paperweight.attribute.MacheOutput
import io.papermc.paperweight.attribute.MacheSide
import io.papermc.paperweight.core.extension.PaperweightCoreExtension
import io.papermc.paperweight.core.taskcontainers.DevBundleTasks
import io.papermc.paperweight.core.taskcontainers.PaperclipTasks
import io.papermc.paperweight.util.*
import io.papermc.paperweight.util.constants.*
import java.nio.file.Path
import javax.inject.Inject
import kotlin.io.path.*
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.ModuleDependency
import org.gradle.api.component.SoftwareComponentFactory
import org.gradle.api.plugins.JavaPlugin
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Delete
import org.gradle.api.tasks.SourceSet
import org.gradle.api.tasks.TaskProvider
import org.gradle.api.tasks.bundling.AbstractArchiveTask
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.kotlin.dsl.*

abstract class PaperweightCore : Plugin<Project> {
    @get:Inject
    abstract val softwareComponents: SoftwareComponentFactory

    override fun apply(target: Project) = with(target) {
        Git.checkForGit(providers)
        printId<PaperweightCore>("paperweight-core", gradle)
        apply<PapercutProjectPlugin>()

        val folder = Papercut.folder(this) ?: throw PaperweightException("There's no papercut.json for $path")
        val lock = PapercutLock.of(this)
        val ext = extensions.create<PaperweightCoreExtension>(PAPERWEIGHT_EXTENSION, lock.map { it.minecraft })

        tasks.register<Delete>("cleanCache") {
            group = GENERAL_TASK_GROUP
            description = "Delete the project setup cache and task outputs."
            delete(layout.cache)
        }

        configurations.register(PAPERCLIP_CONFIG)
        configureMinecraftLibraries(lock)

        val serverJar = registerPapercutJar("mojangServerJar", "server-jar", folder)
        val minecraftJar = registerPapercutJar("minecraftJar", "minecraft-jar", folder)
        configurations.consumable(MINECRAFT_JAR_CONFIG) {
            // For source generator modules
            outgoing.artifact(minecraftJar.flatMap { it.output })
        }

        val jar = tasks.named<AbstractArchiveTask>(JavaPlugin.JAR_TASK_NAME).flatMap { it.archiveFile }
        PaperclipTasks(
            this,
            folder,
            ext.bundlerJarName,
            ext.mainClass,
            serverJar.flatMap { it.output },
            jar,
            ext.minecraftVersion,
        )

        val devBundleTasks = DevBundleTasks(this, folder, serverJar.flatMap { it.output }, jar)
        // Only when asked for, so other projects don't see these variants
        if (providers.gradleProperty("publishDevBundle").isPresent) {
            devBundleTasks.createComponent(this, softwareComponents)
        }

        val sources = layout.projectDirectory.dir("src/minecraft/java")
        tasks.named<JavaCompile>(JavaPlugin.COMPILE_JAVA_TASK_NAME) {
            doFirst {
                if (sources.path.notExists()) {
                    throw PaperweightException("There are no Minecraft sources yet. Run `./papercutw apply` first")
                }
            }
        }

        afterEvaluate {
            // for some reason doing this in #apply instead of afterEvaluate causes fork compileJava to take 5x longer (due to order of source dirs)
            extensions.configure<JavaPluginExtension> {
                sourceSets.named(SourceSet.MAIN_SOURCE_SET_NAME) {
                    java.srcDir(sources)
                    resources.srcDir(layout.projectDirectory.dir("src/minecraft/resources"))
                }
            }
        }
    }

    /** Puts the libraries of the mache papercut uses on the server's classpath. */
    private fun Project.configureMinecraftLibraries(lock: Provider<PapercutLock>) {
        val mache = configurations.register(MACHE_CONFIG) {
            attributes.attribute(MacheOutput.ATTRIBUTE, objects.named(MacheOutput.ZIP))
            dependencies.addLater(lock.map { dependencyFactory.create(it.mache) })
        }
        val libraries = configurations.register(MACHE_MINECRAFT_LIBRARIES_CONFIG) {
            dependencies.addAllLater(
                mache.map { config ->
                    config.dependencies.withType<ModuleDependency>().map {
                        it.copy().attributes {
                            attribute(MacheOutput.ATTRIBUTE, objects.named(MacheOutput.LIBRARIES))
                            attribute(MacheSide.ATTRIBUTE, objects.named(MacheSide.SERVER))
                        }
                    }
                }
            )
        }
        configurations.named(JavaPlugin.IMPLEMENTATION_CONFIGURATION_NAME) {
            extendsFrom(libraries.get())
        }
    }

    private fun Project.registerPapercutJar(name: String, papercutCommand: String, projectFolder: Path): TaskProvider<PapercutJar> =
        tasks.register<PapercutJar>(name) {
            group = INTERNAL_TASK_GROUP
            folder = projectFolder.toFile()
            command = papercutCommand
            output = layout.buildDirectory.file("papercut/$papercutCommand.jar")
        }
}
