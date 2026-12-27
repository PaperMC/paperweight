plugins {
    `config-kotlin`
    id("net.kyori.blossom") version "2.2.0"
}

repositories {
    gradlePluginPortal()
}

sourceSets.main {
    blossom {
        kotlinSources {
            properties.put("tinyRemapper_version", libs.versions.tinyRemapper)
            properties.put("checkstyle_version", libs.versions.checkstyle)
        }
    }
}

dependencies {
    // ASM for inspection
    implementation(libs.bundles.asm)

    implementation(libs.cadix.atlas)
    implementation(libs.cadix.at)
    implementation(libs.cadix.bombe)

    testImplementation(libs.mockk)
}

val testClassesJar = tasks.register<Jar>("testClassesJar") {
    archiveClassifier.set("test-classes")
    from(sourceSets.test.get().output.classesDirs)
    dependsOn(sourceSets.test.get().classesTaskName)
}
configurations.consumable("testClassesJar") {
    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
        attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE, objects.named(LibraryElements.JAR))
    }
    outgoing.artifact(testClassesJar)
}
