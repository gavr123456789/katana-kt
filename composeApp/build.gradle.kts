import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.gradle.api.tasks.Exec

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.composeHotReload)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
    }
    
    listOf(
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        val sdkName = if (iosTarget.name == "iosArm64") "iphoneos" else "iphonesimulator"
        val targetTriple = if (iosTarget.name == "iosArm64") {
            "arm64-apple-ios13.0"
        } else {
            "arm64-apple-ios13.0-simulator"
        }
        val cinteropDirectory = project.file("src/nativeInterop/cinterop")
        val decoderSource = cinteropDirectory.resolve("katana_ogg_decoder.c")
        val stbVorbisSource = cinteropDirectory.resolve("stb_vorbis.c")
        val archiveDirectory = layout.buildDirectory.dir("native/ogg/${iosTarget.name}")
        val objectFile = archiveDirectory.map { it.file("katana_ogg_decoder.o") }
        val archiveFile = archiveDirectory.map { it.file("libkatana_ogg_decoder.a") }
        val prepareOggDecoderDirectory = tasks.register<Exec>("prepare${iosTarget.name.replaceFirstChar { it.uppercase() }}OggDecoderDirectory") {
            commandLine("mkdir", "-p", archiveDirectory.get().asFile.absolutePath)
        }
        val compileOggDecoder = tasks.register<Exec>("compile${iosTarget.name.replaceFirstChar { it.uppercase() }}OggDecoder") {
            dependsOn(prepareOggDecoderDirectory)
            inputs.files(decoderSource, stbVorbisSource)
            outputs.file(objectFile)
            commandLine(
                "xcrun", "--sdk", sdkName, "clang",
                "-target", targetTriple,
                "-O2", "-fPIC", "-c", decoderSource.absolutePath,
                "-o", objectFile.get().asFile.absolutePath
            )
        }
        val archiveOggDecoder = tasks.register<Exec>("archive${iosTarget.name.replaceFirstChar { it.uppercase() }}OggDecoder") {
            dependsOn(compileOggDecoder)
            inputs.file(objectFile)
            outputs.file(archiveFile)
            commandLine(
                "xcrun", "--sdk", sdkName, "libtool", "-static",
                "-o", archiveFile.get().asFile.absolutePath,
                objectFile.get().asFile.absolutePath
            )
        }

        iosTarget.compilations.getByName("main").cinterops.create("katanaOgg") {
            defFile(cinteropDirectory.resolve("katana_ogg_decoder.def"))
            includeDirs(cinteropDirectory)
        }

        iosTarget.compilations.getByName("main").cinterops.create("katanaSqlite") {
            defFile(cinteropDirectory.resolve("katana_sqlite.def"))
        }

        iosTarget.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
            linkerOpts(
                "-L${archiveDirectory.get().asFile.absolutePath}",
                "-lkatana_ogg_decoder",
                "-ObjC", "-lz", "-lsqlite3",
                "-framework", "CoreFoundation",
                "-framework", "CoreMedia",
                "-framework", "CoreVideo",
                "-framework", "VideoToolbox",
                "-framework", "AudioToolbox"
            )
        }

        tasks.configureEach {
            if (name.startsWith("link", ignoreCase = true) &&
                name.contains("Framework", ignoreCase = true) &&
                name.contains(iosTarget.name, ignoreCase = true)
            ) {
                dependsOn(archiveOggDecoder)
            }
        }
    }
    
    jvm()
    
    sourceSets {
        androidMain.dependencies {
            implementation(compose.preview)
            implementation(libs.androidx.activity.compose)
        }
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(compose.components.uiToolingPreview)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.ktoml.core)
            implementation(libs.snakeyaml.engine.kmp)
            implementation(libs.ksoup)

            // markdown file preview
            implementation(libs.markdown.renderer)
            implementation(libs.markdown.renderer.m3)

            implementation(libs.material.icons.extended)

            // audio and video previews
            implementation(libs.kiteplayer.compose)

            // images preview
            implementation(libs.coil.compose)
            implementation(libs.coil.svg)

            // PDF preview
            implementation("io.github.yuroyami:kitepdf-pdf:0.12.0")
            implementation("io.github.yuroyami:kitepdf-epub:0.12.0")
            implementation("io.github.yuroyami:kitepdf-compose-viewer:0.12.0")

        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        jvmMain.dependencies {
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutinesSwing)
            implementation(libs.directory.watcher)

            // sqlite file preview
            implementation("org.xerial:sqlite-jdbc:3.49.1.0")

            // ghostty backed terminal
            implementation(libs.composetty)
        }
    }
}

// force skiko to the version matching the compose plugin
configurations.all {
    resolutionStrategy {
        force("org.jetbrains.skiko:skiko:0.144.6")
        force("org.jetbrains.compose.ui:ui:1.12.1")
        force("org.jetbrains.compose.ui:ui-desktop:1.12.1")
        force("org.jetbrains.compose.ui:ui-graphics:1.12.1")
        force("org.jetbrains.compose.ui:ui-text:1.12.1")
        force("org.jetbrains.compose.foundation:foundation:1.12.1")
    }
}

android {
    namespace = "com.github.gavr123456789.katana"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.github.gavr123456789.katana"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    debugImplementation(compose.uiTooling)
}

compose.desktop {
    application {
        mainClass = "com.github.gavr123456789.katana.MainKt"

        nativeDistributions {
            // include modules needed by the sqlite driver
            modules("java.sql", "java.naming")
            macOS {
                infoPlist {
                    extraKeysRawXml = """
                        <key>NSRemovableVolumesUsageDescription</key>
                        <string>Katana needs access to mounted drives so you can browse their files.</string>
                    """.trimIndent()
                }
            }
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "com.github.gavr123456789.katana"
            packageVersion = "1.0.0"
        }
    }
}
