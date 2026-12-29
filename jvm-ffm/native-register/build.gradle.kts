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

val isMac = System.getProperty("os.name").startsWith("Mac")
val libraryName = if (isMac) "libgdjava.dylib" else "libgdjava.so"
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
    val output = spikeDir.map { it.file("addons/java_gdext/bin/$libraryName").asFile }
    inputs.files(sources, fileTree(projectDir) { include("*.h") })
    outputs.file(output)
    val jdkHome = spikeJdkHome
    // Local copies: the action below must not capture the build script (configuration cache).
    val platform = if (isMac) "darwin" else "linux"
    val extraLibraries = if (isMac) emptyList() else listOf("-ldl", "-lpthread")
    doFirst {
        val include = "${jdkHome.get()}/include"
        commandLine(
            listOf("cc", "-shared", "-fPIC", "-O2", "-Wall", "-I$include", "-I$include/$platform", "-o") +
                output.get().absolutePath + sources.files.map { it.absolutePath } +
                extraLibraries,
        )
    }
}

tasks.register<Exec>("runSpike") {
    dependsOn(compileLauncher)
    val jdkHome = spikeJdkHome
    val dir = spikeDir
    val godot = providers.environmentVariable("GODOT_BIN")
    doFirst {
        environment("JAVA_HOME", jdkHome.get())
        commandLine(godot.get(), "--headless", "--path", dir.get().asFile.absolutePath, "--quit-after", "2")
    }
}
