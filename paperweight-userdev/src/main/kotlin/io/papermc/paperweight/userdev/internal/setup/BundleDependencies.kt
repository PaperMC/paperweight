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
import io.papermc.paperweight.attribute.DevBundleOutput
import io.papermc.paperweight.tasks.*
import io.papermc.paperweight.util.*
import io.papermc.paperweight.util.constants.*
import org.gradle.api.artifacts.Configuration
import org.gradle.api.artifacts.DependencySet
import org.gradle.api.artifacts.dsl.DependencyFactory
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import org.gradle.api.artifacts.result.UnresolvedDependencyResult
import org.gradle.api.file.ProjectLayout
import org.gradle.api.tasks.TaskProvider

/**
 * What a dev bundle adds to a project. For version 9 this comes from its Gradle metadata. Older bundles only have it in the zip, so asking for it
 * downloads and opens that. Only ask when Gradle needs the answer.
 */
interface BundleDependencies {
    fun populateCompileConfiguration(context: Context, dependencySet: DependencySet)

    fun populateRuntimeConfiguration(context: Context, dependencySet: DependencySet)

    val minecraftVersion: String

    val deobfNamespace: String
        get() = DEOBF_NAMESPACE

    val pluginRemapArgs: List<String>

    /** The Java version to run the setup with, or null for the project's. */
    val defaultJavaVersion: Int?
        get() = null

    val hasLegacyPaperclipResult: Boolean
        get() = false

    val paramMappings: MavenDep?
        get() = null

    val decompiler: MavenDep?
        get() = null

    val remapper: MavenDep?
        get() = null

    val mache: MavenDep?
        get() = null

    class Context(
        val dependencyFactory: DependencyFactory,
        val layout: ProjectLayout,
        val devBundleCoordinates: String,
        val setupTask: TaskProvider<UserdevSetupTask>,
    )
}

/** A version 9 bundle. mache and its tools are resolved through the bundle, so they aren't listed here. */
class CurrentBundleDependencies(override val minecraftVersion: String) : BundleDependencies {
    override fun populateCompileConfiguration(context: BundleDependencies.Context, dependencySet: DependencySet) {
        dependencySet.add(context.dependencyFactory.create(context.layout.files(context.setupTask.flatMap { it.mappedServerJar })))
        dependencySet.add(context.dependencyFactory.create(context.devBundleCoordinates))
    }

    override fun populateRuntimeConfiguration(context: BundleDependencies.Context, dependencySet: DependencySet) {
        populateCompileConfiguration(context, dependencySet)
    }

    override val pluginRemapArgs: List<String>
        get() = TinyRemapper.pluginRemapArgs
}

/** The dev bundle Gradle picked, which it knows without downloading the zip. */
class ResolvedBundle(
    /** Unique per version, and per build of a snapshot. */
    val id: String,
    /** Null for bundles older than version 9. */
    val current: CurrentBundleDependencies?,
)

fun Configuration.resolveBundle(): ResolvedBundle {
    val dependency = incoming.resolutionResult.root.dependencies.singleOrNull { !it.isConstraint }
    if (dependency !is ResolvedDependencyResult) {
        val message = "Unable to resolve a dev bundle, which is required for paperweight to function.\n" +
            "Add a dev bundle to the 'paperweightDevelopmentBundle' configuration (the dependencies.paperweight extension can" +
            " help with this), and ensure there is a repository to resolve it from (the Paper repository is used by default)."
        throw PaperweightException(message, (dependency as? UnresolvedDependencyResult)?.failure)
    }
    val attributes = dependency.resolvedVariant.attributes
    val values = attributes.keySet().associate { it.name to attributes.getAttribute(it).toString() }
    val id = dependency.selected.id.displayName
    val version = values[DevBundleOutput.VERSION_ATTRIBUTE.name]?.toInt() ?: return ResolvedBundle(id, null)
    checkSupported(version)
    val minecraft = values[DevBundleOutput.MINECRAFT_VERSION_ATTRIBUTE.name]
        ?: throw PaperweightException("$id doesn't say which Minecraft version it's for")
    return ResolvedBundle(id, CurrentBundleDependencies(minecraft))
}
