plugins {
    java
    id("io.papermc.paperweight.core")
}

repositories {
    maven(rootDir.resolve("repository")) {
        metadataSources.mavenPom()
    }
}

val minecraftVersion = paperweight.minecraftVersion
tasks.register("printMinecraftVersion") {
    val version = minecraftVersion
    doLast { println("Minecraft ${version.get()}") }
}
