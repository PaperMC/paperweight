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

package io.papermc.paperweight.userdev

import io.papermc.paperweight.DownloadService
import io.papermc.paperweight.PaperweightException
import io.papermc.paperweight.attribute.DevBundleOutput
import io.papermc.paperweight.attribute.MacheOutput
import io.papermc.paperweight.tasks.*
import io.papermc.paperweight.userdev.attribute.Obfuscation
import io.papermc.paperweight.userdev.internal.JunitExclusionRule
import io.papermc.paperweight.userdev.internal.setup.BundleDependencies
import io.papermc.paperweight.userdev.internal.setup.CurrentBundleDependencies
import io.papermc.paperweight.userdev.internal.setup.UserdevSetup
import io.papermc.paperweight.userdev.internal.setup.UserdevSetupTask
import io.papermc.paperweight.userdev.internal.setup.papercutExecutable
import io.papermc.paperweight.userdev.internal.setup.resolveBundle
import io.papermc.paperweight.userdev.internal.util.cleanSharedCaches
import io.papermc.paperweight.userdev.internal.util.delayCleanupBy
import io.papermc.paperweight.userdev.internal.util.expireUnusedAfter
import io.papermc.paperweight.userdev.internal.util.genSources
import io.papermc.paperweight.userdev.internal.util.isIDEASync
import io.papermc.paperweight.userdev.internal.util.performCleanupAfter
import io.papermc.paperweight.userdev.internal.util.sharedCaches
import io.papermc.paperweight.util.*
import io.papermc.paperweight.util.constants.*
import io.papermc.paperweight.util.data.mache.*
import java.nio.file.Path
import javax.inject.Inject
import org.gradle.api.Action
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.DependencySet
import org.gradle.api.artifacts.dsl.DependencyFactory
import org.gradle.api.attributes.Bundling
import org.gradle.api.attributes.Category
import org.gradle.api.attributes.LibraryElements
import org.gradle.api.attributes.Usage
import org.gradle.api.plugins.JavaPlugin
import org.gradle.api.plugins.jvm.internal.JvmLanguageUtilities
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Delete
import org.gradle.api.tasks.TaskProvider
import org.gradle.api.tasks.bundling.Jar
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.build.event.BuildEventsListenerRegistry
import org.gradle.internal.DefaultTaskExecutionRequest
import org.gradle.jvm.toolchain.JavaLanguageVersion
import org.gradle.jvm.toolchain.JavaToolchainService
import org.gradle.kotlin.dsl.*
import org.gradle.kotlin.dsl.support.serviceOf
import org.gradle.util.internal.NameMatcher

abstract class PaperweightUser : Plugin<Project> {

    @get:Inject
    abstract val dependencyFactory: DependencyFactory

    @get:Inject
    abstract val buildEventsListenerRegistry: BuildEventsListenerRegistry

    @get:Inject
    abstract val javaToolchainService: JavaToolchainService

    override fun apply(target: Project) {
        target.plugins.apply("java")

        val sharedCacheRoot = target.gradle.gradleUserHomeDir.toPath().resolve("caches/paperweight-userdev")

        target.gradle.sharedServices.registerIfAbsent(DOWNLOAD_SERVICE_NAME, DownloadService::class) {
            parameters.projectPath.set(target.projectDir)
        }

        val cleanCache = target.tasks.register<Delete>("cleanCache") {
            group = GENERAL_TASK_GROUP
            description = "Delete the project-local paperweight-userdev setup cache."
            delete(target.layout.cache)
            delete(target.rootCache.resolve("paperweight-userdev"))
        }
        val cleanAll = target.tasks.register<Delete>("cleanAllPaperweightUserdevCaches") {
            group = GENERAL_TASK_GROUP
            description = "Delete the project-local & all shared paperweight-userdev setup caches."
            delete(sharedCacheRoot)
            dependsOn(cleanCache)
        }

        target.configurations.register(DEV_BUNDLE_CONFIG) {
            attributes.attribute(DevBundleOutput.ATTRIBUTE, target.objects.named(DevBundleOutput.ZIP))
        }

        val bundle by lazy { target.configurations.getByName(DEV_BUNDLE_CONFIG).resolveBundle() }
        val userdevSetup by lazy { createSetup(target, bundle.id) }
        // Only ask for this when Gradle needs it. It resolves the dev bundle, and reads the zip of ones older than version 9.
        val dependencies: Provider<BundleDependencies> = target.provider { bundle.current ?: userdevSetup.get().dependencies }

        val userdev = target.extensions.create(
            PAPERWEIGHT_EXTENSION,
            PaperweightUserExtension::class,
            dependencies,
            target.objects,
            target,
        )

        val setupTask = target.tasks.register("paperweightUserdevSetup", UserdevSetupTask::class) {
            group = GENERAL_TASK_GROUP
            launcher.set(userdev.javaLauncher)
            setupService.set(target.provider { userdevSetup }.flatMap { it })
            legacyPaperclipResult.set(
                target.layout.file(
                    dependencies.map { it.hasLegacyPaperclipResult }.filter { it }
                        .map { target.layout.cache.resolve(paperTaskOutput("legacyPaperclipResult", "jar")).toFile() }
                )
            )
        }

        target.dependencies.extensions.create(
            PAPERWEIGHT_EXTENSION,
            PaperweightUserDependenciesExtension::class,
            target.dependencies,
            target.dependencyFactory,
        )

        createConfigurations(target, dependencies, setupTask)
        val papercutExecutable = target.papercutExecutable()
        setupTask.configure {
            devBundle.from(target.configurations.named(DEV_BUNDLE_CONFIG))
            decompilerConfig.from(target.configurations.named(DECOMPILER_CONFIG))
            paramMappingsConfig.from(target.configurations.named(PARAM_MAPPINGS_CONFIG))
            remapperConfig.from(target.configurations.named(REMAPPER_CONFIG))
            macheConfig.from(target.configurations.named(MACHE_CONFIG))
            macheCodebookConfig.from(target.configurations.named(MACHE_CODEBOOK_CONFIG))
            macheRemapperConfig.from(target.configurations.named(MACHE_REMAPPER_CONFIG))
            macheDecompilerConfig.from(target.configurations.named(MACHE_DECOMPILER_CONFIG))
            macheParamMappingsConfig.from(target.configurations.named(MACHE_PARAM_MAPPINGS_CONFIG))
            macheConstantsConfig.from(target.configurations.named(MACHE_CONSTANTS_CONFIG))
            papercut.from(target.provider { if (bundle.current != null) papercutExecutable else target.files() })
        }

        val reobfJar = target.tasks.register<RemapJar>("reobfJar") {
            group = GENERAL_TASK_GROUP
            description = "Remap the compiled plugin jar to Spigot's obfuscated runtime names."

            mappingsFile.set(
                setupTask.flatMap { task ->
                    task.reobfMappings.map { mappings ->
                        if (mappings.asFile.exists()) {
                            mappings
                        } else {
                            throw PaperweightException("The current dev bundle does not provide reobf mappings.")
                        }
                    }
                }
            )
            remapClasspath.from(setupTask.flatMap { it.mappedServerJar })
            toNamespace.set(SPIGOT_NAMESPACE)
            remapper.from(project.configurations.named(PLUGIN_REMAPPER_CONFIG))
            remapperArgs.convention(dependencies.map { it.pluginRemapArgs })
            fromNamespace.convention(dependencies.map { it.deobfNamespace })
        }

        val compileJava = target.tasks.named<JavaCompile>(JavaPlugin.COMPILE_JAVA_TASK_NAME)
        val jvmLanguageUtilities = target.serviceOf<JvmLanguageUtilities>()

        target.configurations.register(REOBF_CONFIG) {
            jvmLanguageUtilities.useDefaultTargetPlatformInference(this, compileJava)
            isCanBeConsumed = true
            isCanBeResolved = false
            attributes {
                attribute(Usage.USAGE_ATTRIBUTE, target.objects.named(Usage.JAVA_RUNTIME))
                attribute(Category.CATEGORY_ATTRIBUTE, target.objects.named(Category.LIBRARY))
                attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE, target.objects.named(LibraryElements.JAR))
                attribute(Bundling.BUNDLING_ATTRIBUTE, target.objects.named(Bundling.EXTERNAL))
                attribute(Obfuscation.OBFUSCATION_ATTRIBUTE, target.objects.named(Obfuscation.OBFUSCATED))
            }
            outgoing.artifact(reobfJar)
        }

        target.afterEvaluate {
            val projectJava = javaToolchainService.defaultJavaLauncher(this)
            userdev.javaLauncher.convention(
                dependencies.flatMap { deps ->
                    deps.defaultJavaVersion?.let { version ->
                        javaToolchainService.launcherFor { languageVersion.set(JavaLanguageVersion.of(version)) }
                    } ?: projectJava
                }
            )

            userdev.reobfArtifactConfiguration.get()
                .configure(this, reobfJar)

            decorateJarManifests()

            if (userdev.injectPaperRepository.get()) {
                repositories.maven(PAPER_MAVEN_REPO_URL) {
                    name = PAPER_REPO_NAME
                }
            }

            if (userdev.applyJunitExclusionRule.get()) {
                applyJunitExclusionRule()
            }

            if (isIDEASync()) {
                runOnSync(setupTask.name)
            }

            userdev.addServerDependencyTo.get().forEach {
                it.extendsFrom(configurations.getByName(MOJANG_MAPPED_SERVER_CONFIG))
            }

            // Clean v1 shared caches
            cleanSharedCaches(this, sharedCacheRoot)

            if (cleaningCache(cleanCache, cleanAll)) {
                tasks.withType(UserdevSetupTask::class).configureEach {
                    doFirst { throw PaperweightException("Cannot run setup tasks when cleaning caches") }
                }
            }
        }
    }

    /**
     * IntelliJ has no setting for running a task during a sync, so this adds it to the ones Gradle was asked to run.
     * See https://github.com/gradle/gradle/issues/40283.
     */
    private fun Project.runOnSync(task: String) {
        // An included build's own list isn't used, only the outermost build's.
        val startParameter = generateSequence(gradle) { it.parent }.last().startParameter
        val path = "${buildTreePath.trimEnd(':')}:$task"
        // With isolated projects, other projects do this at the same time. Those only allow replacing the list, not adding to it.
        synchronized(startParameter) {
            startParameter.setTaskRequests(startParameter.taskRequests + DefaultTaskExecutionRequest(listOf(path)))
        }
    }

    // Not through rootProject, because isolated projects can't use each other.
    private val Project.rootCache: Path
        get() = rootDir.toPath().resolve(".gradle/$CACHE_PATH")

    private fun Project.cleaningCache(vararg cleanTasks: TaskProvider<*>): Boolean {
        val cleanTaskNames = cleanTasks.map { it.name }.toSet()

        // Manually check if cleanCache is a target, and skip setup.
        // Gradle moved NameMatcher to internal packages in 7.1, so this solution isn't ideal,
        // but it does work and allows using the cleanCache task without setting up the workspace first
        return gradle.startParameter.taskRequests
            .any { req ->
                req.args.any { arg ->
                    NameMatcher().find(arg, tasks.names) in cleanTaskNames
                }
            }
    }

    private fun Project.decorateJarManifests() {
        val op = Action<Jar> {
            manifest {
                attributes(MAPPINGS_NAMESPACE_MANIFEST_KEY to DEOBF_NAMESPACE)
            }
        }
        tasks.named("jar", Jar::class, op)
        if ("shadowJar" in tasks.names) {
            tasks.named("shadowJar", Jar::class, op)
        }
    }

    private fun Project.applyJunitExclusionRule() = dependencies {
        components {
            withModule<JunitExclusionRule>(JunitExclusionRule.TARGET)
        }
    }

    private fun DependencySet.addDefaults(notations: List<String>, transitive: (String) -> Boolean = { true }) {
        for (notation in notations) {
            val dependency = dependencyFactory.create(notation)
            dependency.isTransitive = transitive(notation)
            add(dependency)
        }
    }

    // when using a fat jar for tiny-remapper we don't need its transitive deps
    private fun remapperIsTransitive(notation: String): Boolean = !notation.contains(":tiny-remapper:") || !notation.endsWith(":fat")

    private fun createConfigurations(
        target: Project,
        bundle: Provider<BundleDependencies>,
        setupTask: TaskProvider<UserdevSetupTask>,
    ) {
        fun devBundleCoordinates() = determineArtifactCoordinates(target.configurations.getByName(DEV_BUNDLE_CONFIG)).single()

        // Version 9 bundles depend on mache, and mache on its tools, so these ask for them through the bundle.
        fun registerMache(name: String, output: String, old: (MacheDependencies) -> List<MavenArtifact>?) =
            target.configurations.register(name) {
                attributes {
                    attribute(DevBundleOutput.ATTRIBUTE, target.objects.named(DevBundleOutput.MACHE))
                    attribute(MacheOutput.ATTRIBUTE, target.objects.named(output))
                }
                defaultDependencies {
                    if (bundle.get() is CurrentBundleDependencies) {
                        addDefaults(listOf(devBundleCoordinates()))
                    } else if (bundle.get().mache != null) {
                        val tools = target.configurations.resolveMacheMeta().dependencies
                        addDefaults(old(tools).orEmpty().map { it.toMavenString() }) { false }
                    }
                }
            }
        target.configurations.register(MACHE_CONFIG) {
            attributes {
                attribute(DevBundleOutput.ATTRIBUTE, target.objects.named(DevBundleOutput.MACHE))
                attribute(MacheOutput.ATTRIBUTE, target.objects.named(MacheOutput.ZIP))
            }
            defaultDependencies {
                if (bundle.get() is CurrentBundleDependencies) {
                    addDefaults(listOf(devBundleCoordinates()))
                } else {
                    addDefaults(bundle.get().mache?.coordinates.orEmpty())
                }
            }
        }
        registerMache(MACHE_CODEBOOK_CONFIG, MacheOutput.CODEBOOK) { it.codebook }
        registerMache(MACHE_CONSTANTS_CONFIG, MacheOutput.CONSTANTS) { it.constants }
        registerMache(MACHE_DECOMPILER_CONFIG, MacheOutput.DECOMPILER) { it.decompiler }

        // Only older bundles have the rest
        fun registerOldMache(name: String, dependencies: (MacheDependencies) -> List<MavenArtifact>?) =
            target.configurations.register(name) {
                defaultDependencies {
                    if (bundle.get().mache != null) {
                        val tools = target.configurations.resolveMacheMeta().dependencies
                        addDefaults(dependencies(tools).orEmpty().map { it.toMavenString() }) { false }
                    }
                }
            }
        registerOldMache(MACHE_REMAPPER_CONFIG) { it.remapper }
        registerOldMache(MACHE_PARAM_MAPPINGS_CONFIG) { it.paramMappings }

        target.configurations.register(DECOMPILER_CONFIG) {
            defaultDependencies { addDefaults(bundle.get().decompiler?.coordinates.orEmpty()) }
        }
        target.configurations.register(PARAM_MAPPINGS_CONFIG) {
            defaultDependencies { addDefaults(bundle.get().paramMappings?.coordinates.orEmpty()) }
        }
        target.configurations.register(REMAPPER_CONFIG) {
            defaultDependencies { addDefaults(bundle.get().remapper?.coordinates.orEmpty(), ::remapperIsTransitive) }
        }
        target.configurations.register(PLUGIN_REMAPPER_CONFIG) {
            defaultDependencies {
                // Join list to avoid relocations breaking the string
                val remapper = "${listOf("net", "fabricmc").joinToString(".")}:tiny-remapper:${LibraryVersions.TINY_REMAPPER}:fat"
                addDefaults(listOf(remapper), ::remapperIsTransitive)
            }
        }

        fun context() = BundleDependencies.Context(dependencyFactory, target.layout, devBundleCoordinates(), setupTask)
        target.configurations.register(MOJANG_MAPPED_SERVER_CONFIG) {
            defaultDependencies { bundle.get().populateCompileConfiguration(context(), this) }
        }
        target.configurations.register(MOJANG_MAPPED_SERVER_RUNTIME_CONFIG) {
            defaultDependencies { bundle.get().populateRuntimeConfiguration(context(), this) }
        }
    }

    private fun createSetup(target: Project, bundleId: String): Provider<UserdevSetup> {
        val bundleConfig = target.configurations.named(DEV_BUNDLE_CONFIG)
        val devBundleZip = bundleConfig.map { it.singleFile }.convertToPath()
        val bundleHash = devBundleZip.sha256asHex()
        val cacheDir = if (!target.sharedCaches) {
            target.rootCache.resolve("paperweight-userdev/v2/work")
        } else {
            target.gradle.gradleUserHomeDir.toPath().resolve("caches/paperweight-userdev/v2/work")
        }

        val serviceName = "paperweight-userdev:setupService:$bundleId"
        val ret = target.gradle.sharedServices.registerIfAbsent(serviceName, UserdevSetup::class) {
            parameters {
                cache.set(cacheDir)
                downloadService.set(target.download)
                genSources.set(target.genSources)
                if (!target.sharedCaches) {
                    papercutStore.set(target.rootCache.resolve("paperweight-userdev/papercut"))
                }

                bundleZip.set(devBundleZip)
                bundleZipHash.set(bundleHash)

                expireUnusedAfter.set(expireUnusedAfter(target))
                performCleanupAfter.set(performCleanupAfter(target))
                delayCleanupBy.set(delayCleanupBy(target))
            }
        }
        buildEventsListenerRegistry.onTaskCompletion(ret)
        return ret
    }
}
