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
import org.gradle.api.Project
import org.gradle.api.artifacts.transform.CacheableTransform
import org.gradle.api.artifacts.transform.InputArtifact
import org.gradle.api.artifacts.transform.TransformAction
import org.gradle.api.artifacts.transform.TransformOutputs
import org.gradle.api.artifacts.transform.TransformParameters
import org.gradle.api.artifacts.type.ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE
import org.gradle.api.attributes.Usage
import org.gradle.api.file.FileCollection
import org.gradle.api.file.FileSystemLocation
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.kotlin.dsl.*
import org.gradle.nativeplatform.MachineArchitecture
import org.gradle.nativeplatform.OperatingSystemFamily

/** The papercut that reads current dev bundles. A new bundle format gets a new version, and this one stays for its own. */
private const val PAPERCUT_VERSION = "0.0.1-SNAPSHOT"

private const val PAPERCUT_CONFIG = "paperweightPapercut"
private const val EXECUTABLE = "papercut-executable"

/** Downloads papercut for this machine. */
fun Project.papercutExecutable(): FileCollection {
    val papercut = configurations.register(PAPERCUT_CONFIG) {
        isCanBeConsumed = false
        attributes {
            attribute(Usage.USAGE_ATTRIBUTE, objects.named(EXECUTABLE))
            attribute(OperatingSystemFamily.OPERATING_SYSTEM_ATTRIBUTE, objects.named(hostOs()))
            attribute(MachineArchitecture.ARCHITECTURE_ATTRIBUTE, objects.named(hostArchitecture()))
        }
        defaultDependencies { add(dependencyFactory.create("io.papermc:papercut:$PAPERCUT_VERSION")) }
    }
    dependencies.registerTransform(MakeExecutable::class) {
        from.attribute(ARTIFACT_TYPE_ATTRIBUTE, "bin")
        to.attribute(ARTIFACT_TYPE_ATTRIBUTE, EXECUTABLE)
    }
    return files(
        papercut.map {
            it.incoming.artifactView { attributes.attribute(ARTIFACT_TYPE_ATTRIBUTE, EXECUTABLE) }.files
        }
    )
}

private fun hostOs(): String {
    val name = System.getProperty("os.name")
    return when {
        name.startsWith("Linux") -> OperatingSystemFamily.LINUX
        name.startsWith("Mac") -> OperatingSystemFamily.MACOS
        name.startsWith("Windows") -> OperatingSystemFamily.WINDOWS
        else -> throw PaperweightException("There's no papercut for $name")
    }
}

private fun hostArchitecture(): String = when (val arch = System.getProperty("os.arch")) {
    "amd64", "x86_64" -> MachineArchitecture.X86_64
    "aarch64" -> MachineArchitecture.ARM64
    else -> throw PaperweightException("There's no papercut for $arch")
}

/** Downloaded files aren't executable, and Gradle's own copy shouldn't be changed. */
@CacheableTransform
abstract class MakeExecutable : TransformAction<TransformParameters.None> {
    @get:InputArtifact
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val input: Provider<FileSystemLocation>

    override fun transform(outputs: TransformOutputs) {
        val file = input.get().asFile
        val executable = outputs.file(if ("windows" in file.name) "papercut.exe" else "papercut")
        file.copyTo(executable)
        executable.setExecutable(true)
    }
}
