import java.io.ByteArrayOutputStream

// Builds the C launcher and lays out a runnable Godot project for the Java FFM spike (macOS and Linux).
//   ./gradlew :jvm-ffm:native-register:spikeProject
//   ./gradlew :jvm-ffm:native-register:runSpike      (needs GODOT_BIN)
plugins {
    alias(libs.plugins.java.library.conventions)
}

dependencies {
    runtimeOnly(projects.jvmFfm.runtime)
}

// FFM only needs 22+, but the spike runs on the newest LTS.
val spikeJdk = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(25) }
val spikeJdkHome = spikeJdk.map { it.metadata.installationPath.asFile.absolutePath }

val isMac = providers.systemProperty("os.name").map { it.startsWith("Mac") }
val libraryName = isMac.map { if (it) "libgdjava.dylib" else "libgdjava.so" }
val spikeDir = layout.buildDirectory.dir("spike-project")

val spikeProject = tasks.register<Sync>("spikeProject") {
    from(rootProject.file("jvm-ffm/sample"))
    from(configurations.runtimeClasspath) { into("addons/java_gdext/bin/lib") }
    into(spikeDir)
    // Godot only loads the extensions listed here; the editor would write it on first import.
    val projectDir = spikeDir
    doLast {
        val list = projectDir.get().file(".godot/extension_list.cfg").asFile
        list.parentFile.mkdirs()
        list.writeText("res://gdjava.gdextension\n")
    }
}

val compileLauncher = tasks.register<Exec>("compileLauncher") {
    dependsOn(spikeProject)
    val sources = fileTree(projectDir) { include("*.c") }
    val output = spikeDir.flatMap { dir ->
        dir.file(libraryName.map { libraryName -> "addons/java_gdext/bin/$libraryName" }).map { it.asFile }
    }
    inputs.files(sources, fileTree(projectDir) { include("*.h") })
    outputs.file(output)
    val jdkHome = spikeJdkHome
    val isMac = isMac
    // Local copies: the action below must not capture the build script (configuration cache).
    doFirst {
        val include = "${jdkHome.get()}/include"
        val isMac = isMac.get()
        val platform = if (isMac) "darwin" else "linux"
        val extraLibraries = if (isMac) emptyArray() else arrayOf("-ldl", "-lpthread")
        commandLine(
            "cc",
            "-shared",
            "-fPIC",
            "-O2",
            "-Wall",
            "-I$include",
            "-I$include/$platform",
            "-o",
            output.get().absolutePath,
            *sources.files.map { it.absolutePath }.toTypedArray(),
            *extraLibraries,
        )
    }
}

tasks.register<Exec>("runSpike") {
    dependsOn(compileLauncher)
    val jdkHome = spikeJdkHome
    val dir = spikeDir
    val godot = providers.environmentVariable("GODOT_BIN")
    doFirst {
        // Created here: a stream captured from the script would break the configuration cache.
        standardOutput = ByteArrayOutputStream()
        environment("JAVA_HOME", jdkHome.get())
        commandLine(godot.get(), "--headless", "--path", dir.get().asFile.absolutePath, "--quit-after", "10")
    }
    // The run fails unless the log shows that the engine drove the class and answered its calls.
    doLast {
        val output = (this as Exec).standardOutput.toString()
        println(output)
        val expected =
            listOf("SpikeNode._ready", "SpikeNode children=1 priority=7", "SpikeNode freed after 10 _process")
        val missing = expected.filterNot { it in output }
        check(missing.isEmpty()) { "The spike run did not print: $missing" }
    }
}
