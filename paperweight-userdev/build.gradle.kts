plugins {
    `config-kotlin`
    `config-publish`
}

dependencies {
    shade(projects.paperweightLib)
    shade(libs.httpclient5)
    shade(libs.bundles.kotson)
    shade(libs.coroutines)
    shade(libs.bundles.asm)

    // Only for dev bundles older than version 9. papercut sets up the rest.
    shade(libs.bundles.hypo)
    shade(libs.bundles.lorenz)
    shade(variantOf(libs.diffpatch) { classifier("all") }) {
        isTransitive = false
    }
}

gradlePlugin {
    setupPlugin("userdev") {
        description = "Gradle plugin for developing Paper plugins using server internals"
        implementationClass = "io.papermc.paperweight.userdev.PaperweightUser"
    }
}
