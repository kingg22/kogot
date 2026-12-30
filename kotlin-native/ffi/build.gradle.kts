import io.github.kingg22.buildlogic.godot.chore.CompileCStaticLibrary
import io.github.kingg22.buildlogic.godot.chore.GodotCodegenChoreExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.konan.target.Family
import org.jetbrains.kotlin.konan.target.HostManager

plugins {
    alias(libs.plugins.kotlin.multiplatform.conventions)
    alias(libs.plugins.kotlin.styles.conventions)
}

kotlin {
    explicitApi()

    compilerOptions {
        optIn.addAll(
            "kotlinx.cinterop.ExperimentalForeignApi",
            "kotlin.experimental.ExperimentalNativeApi",
        )
    }

    applyDefaultHierarchyTemplate()

    linuxX64 { configureGodotInterop() }
    macosArm64 { configureGodotInterop() }
    mingwX64 { configureGodotInterop() }
}

fun KotlinNativeTarget.configureGodotInterop() {
    val cinteropDir = layout.projectDirectory.dir("nativeInterop/cinterop")
    val godotHeaders = rootProject.extensions.getByType<GodotCodegenChoreExtension>().godotVersionDir
    val libraryName = "libkogotptrcall.a"
    // Apple code can only be compiled on macOS. Elsewhere the Apple klib has no shim, and cannot be linked there anyway.
    val canCompileC = konanTarget.family != Family.OSX || HostManager.hostIsMac
    val shimLibrary = layout.buildDirectory.file("kogotPtrcall/$name/$libraryName")
    val compileShim = tasks.register<CompileCStaticLibrary>(
        "compileKogotPtrcall${name.replaceFirstChar(Char::uppercase)}",
    ) {
        source = cinteropDir.file("kogot_ptrcall.c")
        headers.from(cinteropDir.file("kogot_ptrcall.h"), godotHeaders.file("gdextension_interface.h"))
        includeDirs.from(cinteropDir, godotHeaders)
        this.konanTarget = this@configureGodotInterop.konanTarget.name
        this.kotlinVersion = libs.versions.kotlin
        konanHome = providers.gradleProperty("kotlin.native.home")
        konanDataDirectory = providers.environmentVariable("KONAN_DATA_DIR")
            .orElse(providers.systemProperty("user.home").map { "$it/.konan" })
        library = shimLibrary
        dependsOn(tasks.matching { it.name == "downloadKotlinNativeDistribution" })
    }

    compilations.named("main").configure {
        val godot = cinterops.create("godot") {
            this.packageName = "io.github.kingg22.godot.internal.ffi"
            defFile(cinteropDir.file("godot.def"))
            includeDirs.allHeaders(godotHeaders, cinteropDir)
            if (canCompileC) {
                extraOpts(
                    "-libraryPath",
                    shimLibrary.get().asFile.parent,
                    "-staticLibrary",
                    libraryName,
                )
            }
        }
        if (canCompileC) {
            tasks.named(godot.interopProcessingTaskName) {
                inputs.files(compileShim.flatMap { it.library })
                    .withPropertyName("kogotPtrcallLibrary")
                    .withPathSensitivity(PathSensitivity.NONE)
            }
        }
    }
}
