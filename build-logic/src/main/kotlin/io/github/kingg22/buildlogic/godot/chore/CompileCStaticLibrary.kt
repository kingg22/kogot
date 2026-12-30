package io.github.kingg22.buildlogic.godot.chore

import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import javax.inject.Inject

/**
 * Compiles one C [source] for a Kotlin/Native target into a static library, with the C compiler of the Kotlin/Native
 * distribution (`run_konan`), which cross compiles to every target the host supports.
 */
abstract class CompileCStaticLibrary : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val source: RegularFileProperty

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val headers: ConfigurableFileCollection

    @get:Internal
    abstract val includeDirs: ConfigurableFileCollection

    @get:Input
    abstract val konanTarget: Property<String>

    /** The version of the Kotlin/Native distribution, part of its directory name. */
    @get:Input
    abstract val kotlinVersion: Property<String>

    /** `kotlin.native.home`, when the build sets it: a different distribution rebuilds the library. */
    @get:Input
    @get:Optional
    abstract val konanHome: Property<String>

    /** Where the Kotlin Gradle plugin unpacks distributions when [konanHome] is not set. */
    @get:Internal
    abstract val konanDataDirectory: Property<String>

    @get:OutputFile
    abstract val library: RegularFileProperty

    @get:Inject
    abstract val exec: ExecOperations

    @TaskAction
    fun compile() {
        val script = if (System.getProperty("os.name").startsWith("Windows")) "run_konan.bat" else "run_konan"
        val runKonan = "${konanHome.orNull ?: defaultKonanHome()}/bin/$script"
        val archive = library.get().asFile
        val objectFile = temporaryDir.resolve("${archive.nameWithoutExtension}.o")
        val includes = includeDirs.map { "-I${it.absolutePath}" }
        exec.exec {
            commandLine(
                listOf(runKonan, "clang", "clang", konanTarget.get(), "-O2", "-c") + includes +
                    listOf(source.get().asFile.absolutePath, "-o", objectFile.absolutePath),
            )
        }
        archive.delete()
        exec.exec { commandLine(runKonan, "llvm", "llvm-ar", "rcs", archive.absolutePath, objectFile.absolutePath) }
    }

    private fun defaultKonanHome(): String {
        val os = System.getProperty("os.name")
        val host = when {
            os.startsWith("Mac") -> "macos"
            os.startsWith("Windows") -> "windows"
            else -> "linux"
        }
        val arch = if (System.getProperty("os.arch") == "aarch64") "aarch64" else "x86_64"
        return "${konanDataDirectory.get()}/kotlin-native-prebuilt-$host-$arch-${kotlinVersion.get()}"
    }
}
