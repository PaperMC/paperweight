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
import io.papermc.paperweight.util.data.*
import java.nio.file.Path
import kotlin.io.path.*
import org.gradle.api.NamedDomainObjectContainer
import org.gradle.api.artifacts.component.ComponentArtifactIdentifier
import org.gradle.api.artifacts.result.ResolvedVariantResult
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.*
import org.gradle.kotlin.dsl.*

abstract class CreateBundlerJar : ZippedTask() {

    interface VersionArtifact {
        @get:Input
        val name: String

        @get:Input
        val id: Property<String>

        @get:Classpath
        val file: RegularFileProperty
    }

    @get:Classpath
    abstract val paperclip: ConfigurableFileCollection

    @get:Input
    abstract val mainClass: Property<String>

    @get:Nested
    val versionArtifacts: NamedDomainObjectContainer<VersionArtifact> = createVersionArtifactContainer()

    @get:Nested
    @get:Optional
    abstract val libraryArtifacts: ListProperty<LibraryArtifact>

    // Gradle wants us to split the file inputs from the metadata inputs, but then we would lose association.
    // So we include the file input (not properly tracked as produced by the configuration) in LibraryArtifact, but also
    // depend on the configuration normally without meta to ensure the file's dependencies run.
    @get:Classpath
    @get:Optional
    abstract val libraryArtifactsFiles: ConfigurableFileCollection

    @get:Classpath
    abstract val vanillaBundlerJar: RegularFileProperty

    @get:Input
    @get:Optional
    abstract val extraManifestMainAttributes: MapProperty<String, String>

    private fun createVersionArtifactContainer(): NamedDomainObjectContainer<VersionArtifact> =
        objects.domainObjectContainer(VersionArtifact::class) { objects.newInstance(it) }

    override fun run(rootDir: Path) {
        paperclip.singleFile.toPath().openZipSafe().use { zip ->
            zip.getPath("/").copyRecursivelyTo(rootDir)
        }

        val versions = handleVersions(rootDir)
        val libraries = handleServerDependencies(rootDir)

        val versionsFile = rootDir.resolve(FileEntry.VERSIONS_LIST).also { it.parent.createDirectories() }
        val librariesFile = rootDir.resolve(FileEntry.LIBRARIES_LIST).also { it.parent.createDirectories() }

        versionsFile.bufferedWriter().use { writer ->
            for (v in versions.sortedBy { it.id }) {
                writer.append(v.toString()).append('\n')
            }
        }
        librariesFile.bufferedWriter().use { writer ->
            for (l in libraries.sortedBy { it.id }) {
                writer.append(l.toString()).append('\n')
            }
        }

        if (extraManifestMainAttributes.isPresent) {
            modifyManifest(rootDir.resolve("META-INF/MANIFEST.MF")) {
                extraManifestMainAttributes.get().forEach { (k, v) -> mainAttributes.putValue(k, v) }
            }
        }

        rootDir.resolve("META-INF/main-class").writeText(mainClass.get())

        // copy version.json file
        vanillaBundlerJar.path.openZipSafe().use { fs ->
            fs.getPath("/").resolve(FileEntry.VERSION_JSON).copyTo(rootDir.resolve("version.json"))
        }
    }

    private fun handleServerDependencies(rootDir: Path): List<FileEntry<ModuleId>> {
        val libraries = mutableListOf<FileEntry<ModuleId>>()

        val serverLibraryEntries = vanillaBundlerJar.path.openZipSafe().use { fs ->
            FileEntry.parse(fs.getPath(FileEntry.LIBRARIES_LIST), ModuleId::parse)
        }

        val outputDir = rootDir.resolve("META-INF/libraries")

        for (dep in libraryArtifacts.get()) {
            val serverLibrary = serverLibraryEntries.firstOrNull {
                it.id.group == dep.module.group &&
                    it.id.name == dep.module.name &&
                    it.id.classifier == dep.module.classifier
            }
            if (serverLibrary != null) {
                if (serverLibrary.id.version == dep.module.version) {
                    // nothing to do
                    libraries += serverLibrary

                    dep.copyTo(outputDir.resolve(dep.module.toPath()))
                } else {
                    // we have a different version of this library
                    val newId = dep.module
                    val newPath = newId.toPath()

                    val jarFile = dep.copyTo(outputDir.resolve(newPath))

                    libraries += FileEntry(jarFile.sha256asHex(), newId, newPath)
                }
            } else {
                // New dependency
                val id = dep.module
                val path = id.toPath()
                val jarFile = dep.copyTo(outputDir.resolve(path))

                libraries += FileEntry(jarFile.sha256asHex(), id, path)
            }
        }

        return libraries
    }

    private fun handleVersions(rootDir: Path): List<FileEntry<String>> {
        val outputDir = rootDir.resolve("META-INF/versions")

        return versionArtifacts.map { versionArtifact ->
            val id = versionArtifact.id.get()
            val versionPath = "$id/${versionArtifact.name}-$id.jar"

            val inputFile = versionArtifact.file.path

            val outputFile = outputDir.resolve(versionPath)
            ensureParentExists(outputFile)
            inputFile.copyTo(outputFile)

            FileEntry(inputFile.sha256asHex(), id, versionPath)
        }
    }

    abstract class LibraryArtifact {
        @get:Internal
        abstract val path: RegularFileProperty

        @get:Input
        abstract val id: Property<ComponentArtifactIdentifier>

        @get:Input
        abstract val variant: Property<ResolvedVariantResult>

        fun copyTo(path: Path): Path {
            ensureParentExists(path)
            return this.path.path.copyTo(path, overwrite = true)
        }

        @get:Internal
        val module: ModuleId
            get() = ModuleId.of(id.get(), variant.get())
    }
}
