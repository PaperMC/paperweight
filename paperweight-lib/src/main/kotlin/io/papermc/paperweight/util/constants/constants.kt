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

package io.papermc.paperweight.util.constants

import org.gradle.api.Task

const val PAPERWEIGHT_EXTENSION = "paperweight"
const val PAPER_CHECKSTYLE_EXTENSION = "paperCheckstyle"

const val MC_LIBRARY_URL = "https://libraries.minecraft.net/"

const val MC_MANIFEST_URL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"

const val PAPER_MAVEN_REPO_URL = "https://repo.papermc.io/repository/maven-public/"

const val MAVEN_CENTRAL_URL = "https://repo.maven.apache.org/maven2/"

const val PARAM_MAPPINGS_CONFIG = "paramMappings"
const val REMAPPER_CONFIG = "remapper"
const val PLUGIN_REMAPPER_CONFIG = "pluginRemapper"
const val DECOMPILER_CONFIG = "decompiler"
const val PAPERCLIP_CONFIG = "paperclip"
const val MACHE_CONFIG = "mache"
const val MACHE_CODEBOOK_CONFIG = "macheCodebook"
const val MACHE_REMAPPER_CONFIG = "macheRemapper"
const val MACHE_DECOMPILER_CONFIG = "macheDecompiler"
const val MACHE_PARAM_MAPPINGS_CONFIG = "macheParamMappings"
const val MACHE_CONSTANTS_CONFIG = "macheConstants"
const val MACHE_MINECRAFT_LIBRARIES_CONFIG = "macheMinecraftLibraries"
const val MINECRAFT_JAR_CONFIG = "minecraftJar"
const val DEV_BUNDLE_CONFIG = "paperweightDevelopmentBundle"
const val MOJANG_MAPPED_SERVER_CONFIG = "mojangMappedServer"
const val MOJANG_MAPPED_SERVER_RUNTIME_CONFIG = "mojangMappedServerRuntime"
const val REOBF_CONFIG = "reobf"

const val PAPER_REPO_NAME = "paperweightPaperRepository"

const val CACHE_PATH = "caches"
private const val PAPER_PATH = "paperweight"

const val LOCK_DIR = "$PAPER_PATH/lock"
const val USERDEV_SETUP_LOCK = "$LOCK_DIR/userdev/setup.lock"

const val OBF_NAMESPACE = "official"
const val SPIGOT_NAMESPACE = "spigot"
const val LEGACY_DEOBF_NAMESPACE = "mojang+yarn"
const val DEOBF_NAMESPACE = "mojang"
const val MAPPINGS_NAMESPACE_MANIFEST_KEY = "paperweight-mappings-namespace"

private const val TASK_CACHE = "$PAPER_PATH/taskCache"

const val DOWNLOAD_SERVICE_NAME = "paperweightDownloadService"

fun Task.paperTaskOutput(ext: String? = null) = paperTaskOutput(name, ext)
fun paperTaskOutput(name: String, ext: String? = null) = "$TASK_CACHE/$name" + (ext?.let { ".$it" } ?: "")

const val GENERAL_TASK_GROUP = "paperweight"
const val INTERNAL_TASK_GROUP = "paperweight internal"
