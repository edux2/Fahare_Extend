plugins {
    id("xyz.jpenilla.run-paper") version "3.0.2"
}

val paperOldest: String by project
val paperChecked: String by project
val runServerVersion: String by project

// The plugin is a single jar, so the classes of the core go inside
val bundled: Configuration by configurations.creating {
    isTransitive = false
}

dependencies {
    implementation(project(":core"))
    bundled(project(":core"))
    compileOnly("io.papermc.paper:paper-api:$paperOldest")
}

tasks.jar {
    archiveBaseName = "Fahare"
    from(bundled.elements.map { files -> files.map { zipTree(it) } }) {
        exclude("META-INF/**")
    }
    from(rootProject.file("LICENSE"))
}

tasks.processResources {
    val properties = mapOf("version" to project.version)
    inputs.properties(properties)
    filteringCharset = "UTF-8"
    filesMatching("plugin.yml") {
        expand(properties)
    }
}

paperChecked.split(',').forEach { api ->
    val name = "paperApi" + api.substringBefore(".build").substringBefore("-R0").replace('.', '_')
    val classpath = configurations.create(name) {
        isCanBeConsumed = false
        attributes.attribute(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 25)
    }
    dependencies.add(name, "io.papermc.paper:paper-api:$api")
    dependencies.add(name, project(":core"))

    val compile = tasks.register<JavaCompile>("compileAgainst${name.removePrefix("paperApi")}") {
        group = "verification"
        description = "Checks that the plugin also compiles against Paper $api"
        source = sourceSets.main.get().java
        this.classpath = classpath
        destinationDirectory = layout.buildDirectory.dir("api-check/$name")
        javaCompiler = javaToolchains.compilerFor {
            languageVersion = JavaLanguageVersion.of(25)
        }
        options.release = 25
        // Being told about deprecations early is useful, but it is not a failure
        options.compilerArgs.clear()
        options.compilerArgs.addAll(listOf("-Xlint:deprecation,removal"))
    }
    tasks.check {
        dependsOn(compile)
    }
}

tasks.runServer {
    minecraftVersion(runServerVersion)
}
