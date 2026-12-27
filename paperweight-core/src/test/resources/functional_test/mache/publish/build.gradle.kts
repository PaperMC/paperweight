// Offers its libraries like the real one
group = "io.papermc"

val declared = configurations.dependencyScope("declared")
dependencies.add(declared.name, "org.example:patched:1.1")

configurations.consumable("libraries") {
    extendsFrom(declared.get())
    attributes.attribute(Attribute.of("io.papermc.mache.output", MacheOutput::class.java), objects.named("minecraftLibraries"))
}

interface MacheOutput : Named
