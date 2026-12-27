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

import com.google.gson.JsonObject
import io.papermc.paperweight.util.data.*
import java.nio.file.Path
import kotlin.io.path.*

/** Mojang's server jar, which has the real one and its libraries packed inside. */
object ServerBundler {
    fun extractFromBundler(bundlerJar: Path, serverJar: Path, serverLibraryJars: Path) {
        bundlerJar.openZip().use { bundlerFs ->
            val root = bundlerFs.rootDirectories.first()
            extractServerJar(root, serverJar)
            extractLibraryJars(root, serverLibraryJars)
        }
    }

    private fun extractServerJar(bundlerZip: Path, serverJar: Path) {
        val versionId = gson.fromJson<JsonObject>(bundlerZip.resolve(FileEntry.VERSION_JSON))["id"].asString
        val versions = bundlerZip.resolve(FileEntry.VERSIONS_LIST).readLines()
            .map { it.split('\t') }
            .associate { it[1] to it[2] }
        val serverJarPath = bundlerZip.resolve("${FileEntry.VERSIONS_DIR}/${versions[versionId]}")

        serverJar.parent.createDirectories()
        serverJarPath.copyTo(serverJar, overwrite = true)
    }

    private fun extractLibraryJars(bundlerZip: Path, serverLibraryJars: Path) {
        serverLibraryJars.deleteRecursive()
        serverLibraryJars.parent.createDirectories()
        bundlerZip.resolve(FileEntry.LIBRARIES_DIR).copyRecursivelyTo(serverLibraryJars)
    }
}
