plugins {
    kotlin("jvm") version "2.5.0"
    application
    id("org.jetbrains.dokka") version "2.3.1"
}

group = "br.com.dhionata"
version = "1.18.0.0"

dependencies {
    testImplementation(kotlin("test"))
    implementation("org.apache.commons:commons-text:1.15.0")
    implementation("com.squareup.okhttp3:okhttp:5.5.1")
    implementation("net.jthink:jaudiotagger:3.0.1")
    implementation("org.jflac:jflac-codec:1.5.2")
    implementation("com.github.wendykierp:JTransforms:3.2")
    implementation("com.google.code.gson:gson:2.15.0")
}

tasks.test {
    useJUnitPlatform()
    systemProperty("flac.lyric.log.dir", layout.buildDirectory.dir("test-runs/logs").get().asFile.absolutePath)
}

tasks.jar {
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
    manifest {
        attributes(
            "Main-Class" to "MainKt",
            "Implementation-Title" to project.name,
            "Implementation-Version" to project.version.toString(),
        )
    }

    from(
        configurations.runtimeClasspath.get().map { file ->
            if (file.isDirectory) file else zipTree(file)
        },
    ) {
        exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA")
    }
}

kotlin {
    jvmToolchain(25)
}

application {
    mainClass.set("MainKt")
}
