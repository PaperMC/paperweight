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
import io.papermc.paperweight.tasks.*
import io.papermc.paperweight.util.constants.*
import java.io.File
import java.io.InputStream
import java.nio.file.FileSystem
import java.nio.file.Path
import java.security.MessageDigest
import java.util.concurrent.ThreadLocalRandom
import java.util.jar.Attributes
import java.util.jar.Manifest
import kotlin.io.path.*
import org.gradle.api.Project
import org.gradle.api.attributes.Attribute
import org.gradle.api.file.FileSystemLocation
import org.gradle.api.file.ProjectLayout
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.invocation.Gradle
import org.gradle.api.logging.LogLevel
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.provider.Provider
import org.gradle.jvm.toolchain.JavaLanguageVersion
import org.gradle.jvm.toolchain.JavaLauncher
import org.gradle.jvm.toolchain.JavaToolchainService
import org.gradle.kotlin.dsl.*

val ProjectLayout.cache: Path
    get() = projectDirectory.dir(".gradle/$CACHE_PATH").path

/**
 * Deletes this path recursively if it exists, and ensures it's parent directory exists.
 *
 * @return this path
 */
fun Path.cleanFile(): Path {
    deleteRecursive()
    return createParentDirectories()
}

fun Any.convertToPath(): Path {
    return when (this) {
        is Path -> this
        is File -> this.toPath()
        is FileSystemLocation -> this.path
        is Provider<*> -> this.get().convertToPath()
        else -> throw PaperweightException("Unknown type representing a file: ${this.javaClass.name}")
    }
}

fun ensureParentExists(vararg files: Any) {
    for (file in files) {
        val parent = file.convertToPath().parent
        try {
            parent.createDirectories()
        } catch (e: Exception) {
            throw PaperweightException("Failed to create directory $parent", e)
        }
    }
}

fun ensureDeleted(vararg files: Any) {
    for (file in files) {
        val f = file.convertToPath()
        try {
            f.deleteRecursive()
        } catch (e: Exception) {
            throw PaperweightException("Failed to delete file or directory $f", e)
        }
    }
}

fun BaseTask.defaultOutput(name: String, ext: String): RegularFileProperty {
    return objects.fileProperty().convention {
        layout.cache.resolve(paperTaskOutput(name, ext)).toFile()
    }
}

fun BaseTask.defaultOutput(ext: String): RegularFileProperty {
    return defaultOutput(name, ext)
}

fun BaseTask.defaultOutput(): RegularFileProperty {
    return defaultOutput("jar")
}

fun findOutputDir(baseFile: Path): Path {
    var dir: Path
    do {
        dir = baseFile.resolveSibling("${baseFile.name}-" + ThreadLocalRandom.current().nextInt())
    } while (dir.exists())
    return dir
}

enum class HashingAlgorithm(val algorithmName: String) {
    SHA256("SHA-256"),
    SHA1("SHA-1");

    private val threadLocalMessageDigest = ThreadLocal.withInitial { createDigest() }

    fun createDigest(): MessageDigest = MessageDigest.getInstance(algorithmName)

    val threadLocalDigest: MessageDigest
        get() = threadLocalMessageDigest.get()
}

fun String.hash(algorithm: HashingAlgorithm): ByteArray = algorithm.threadLocalDigest.let {
    it.update(toByteArray())
    it.digest()
}

fun InputStream.hash(algorithm: HashingAlgorithm, bufferSize: Int = 8192): ByteArray {
    return listOf(InputStreamProvider.wrap(this)).hash(algorithm, bufferSize)
}

interface InputStreamProvider {
    fun <T> use(op: (InputStream) -> T): T

    companion object {
        fun file(path: Path): InputStreamProvider = object : InputStreamProvider {
            override fun <T> use(op: (InputStream) -> T): T {
                return path.inputStream().use(op)
            }
        }

        fun dir(path: Path): List<InputStreamProvider> = path.walk()
            .sortedBy { it.absolutePathString() }
            .map { file -> file(file) }
            .toList()

        fun wrap(input: InputStream): InputStreamProvider = object : InputStreamProvider {
            override fun <T> use(op: (InputStream) -> T): T {
                return op(input)
            }
        }

        fun string(value: String) = wrap(value.byteInputStream())
    }
}

fun Iterable<InputStreamProvider>.hash(algorithm: HashingAlgorithm, bufferSize: Int = 8192): ByteArray {
    val digest = algorithm.threadLocalDigest
    val buffer = ByteArray(bufferSize)
    for (provider in this) {
        provider.use { input ->
            while (true) {
                val count = input.read(buffer)
                if (count == -1) {
                    break
                }
                digest.update(buffer, 0, count)
            }
        }
    }
    return digest.digest()
}

private val hexChars = "0123456789abcdef".toCharArray()

fun ByteArray.asHexString(): String {
    val chars = CharArray(2 * size)
    forEachIndexed { i, byte ->
        val unsigned = byte.toInt() and 0xFF
        chars[2 * i] = hexChars[unsigned / 16]
        chars[2 * i + 1] = hexChars[unsigned % 16]
    }
    return String(chars)
}

fun JavaToolchainService.defaultJavaLauncher(project: Project): Provider<JavaLauncher> {
    // If the java plugin isn't applied, or no toolchain value was set
    val fallback = launcherFor {
        languageVersion.set(JavaLanguageVersion.of(25))
    }

    val ext = project.extensions.findByType<JavaPluginExtension>() ?: return fallback
    return launcherFor(ext.toolchain).orElse(fallback)
}

inline fun <reified P> printId(pluginId: String, gradle: Gradle) {
    if (gradle.startParameter.logLevel == LogLevel.QUIET) {
        return
    }
    println("$pluginId v${P::class.java.`package`.implementationVersion} (running on '${System.getProperty("os.name")}')")
}

fun FileSystem.modifyManifest(create: Boolean = true, op: Manifest.() -> Unit) {
    modifyManifest(getPath("META-INF/MANIFEST.MF"), create, op)
}

fun modifyManifest(path: Path, create: Boolean = true, op: Manifest.() -> Unit) {
    val exists = path.exists()
    if (exists || create) {
        val mf = if (exists) {
            path.inputStream().buffered().use { Manifest(it) }
        } else {
            path.parent.createDirectories()
            val manifest = Manifest()
            manifest.mainAttributes[Attributes.Name.MANIFEST_VERSION] = "1.0"
            manifest
        }
        op(mf)
        path.outputStream().buffered().use { mf.write(it) }
    }
}

val mainCapabilityAttribute: Attribute<String> = Attribute.of("io.papermc.paperweight.main-capability", String::class.java)
