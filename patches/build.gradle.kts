import com.android.tools.r8.CompilationMode
import com.android.tools.r8.D8
import com.android.tools.r8.D8Command
import com.android.tools.r8.OutputMode
import com.android.tools.r8.utils.ArchiveResourceProvider
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import ru.vyarus.gradle.plugin.animalsniffer.AnimalSniffer

plugins {
    // Fails the build if the patches file uses JDK APIs that do not exist on Android.
    alias(libs.plugins.animalsniffer)
}

group = "app.morphvideoid"

patches {
    about {
        name = "YouTube Music Video ID Broadcast & Lyrics Patch"
        description = "Broadcasts the video ID of the currently playing track from YouTube Music via Android broadcast intents and bundles the official Third-party lyrics providers"
        source = "https://github.com/RaShuFernando/morphvideoId"
        author = "RaShuFernando"
        contact = "https://github.com/RaShuFernando/morphvideoId/issues"
        website = "https://github.com/RaShuFernando/morphvideoId"
        license = "GNU General Public License v3.0, with additional GPL section 7 requirements"
    }
}

// Separate configuration so gson is available at runtime for the
// generatePatchesList task but never bundled into the APK.
val patchListGeneratorClasspath = configurations.create("patchListGeneratorClasspath")

dependencies {
    implementation(libs.morphe.patches.library)

    compileOnly(libs.gson)
    patchListGeneratorClasspath(libs.gson)

    // Android API level 26 is the minimum API the patches are compiled for (see buildAndroid).
    signature(libs.android.api.signature) { artifact { type = "signature" } }
}

animalsniffer {
    // Checking only the compiled sources would miss bundled dependencies,
    // so the whole patches file is checked by checkAndroidApi below.
    sourceSets = emptyList()
}

// The official Morphe bundle bundled into this patch package for the
// Third-party lyrics patch and its 23 providers.
val officialMorpheVersion = "2.7.0"
val officialMorpheMppUrl =
    "https://github.com/MorpheApp/morphe-patches/releases/download/v$officialMorpheVersion/patches-$officialMorpheVersion.mpp"
val officialMorpheMppSha256 =
    "4675b30ebb182f081ef9ca307588721b3b9d56f1de9eb8bb11a4b059676cc5dc"

val bundledExtensionFiles = setOf(
    "extensions/music.mpe",
    "extensions/shared-youtube.mpe",
    "extensions/shared.mpe",
    "extensions/assistant.mpe",
)

val bundledResourceApps = setOf("music", "shared-youtube", "shared")

// Resources required by Third-party lyrics and the patches it depends on.
// Unrelated YouTube/Reddit resources and captions assets are left out.
val bundledResourceGroups = setOf(
    "settings",
    "addresources",
    "addresources-json",
    "copyvideolinkbutton",
    "lyricsbrand",
    "lyricsfullscreenbutton",
    "lyricscurrentbutton",
    "romanisationbutton",
    "license",
)

val bundledPatchClasses = listOf(
    "app.morphe.patches.music.broadcast.BroadcastVideoIdPatchKt",
    "app.morphe.patches.music.lyrics.LyricsProvidersPatchKt",
)

fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(1 shl 16)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

fun isBundledOfficialEntry(name: String): Boolean {
    if (name.startsWith("META-INF/")) return false
    if (name == "classes.dex") return false
    if (name == "generated/extensions/signature.dex") return false
    if (name.startsWith("extensions/")) return name in bundledExtensionFiles
    if (name.startsWith("addresources-json/")) {
        return name.substringAfterLast('/').removeSuffix(".json") in bundledResourceApps
    }
    if (name.startsWith("addresources/")) {
        return name.split('/').getOrNull(2) in bundledResourceApps
    }
    if (name.endsWith(".class")) return true
    return name.substringBefore('/') in bundledResourceGroups
}

tasks {
    val patchesFile = jar.flatMap { it.archiveFile }

    val mergeOfficialLyrics = register("mergeOfficialLyrics") {
        description = "Merges the official Morphe Third-party lyrics patch and its providers into the patch file."
        group = "build"

        // Must run after buildAndroid; buildAndroid also finalizes with this task.
        mustRunAfter("buildAndroid")

        doLast {
            val builtMpp = patchesFile.get().asFile
            check(builtMpp.isFile) { "Built patch bundle not found: ${builtMpp.absolutePath}" }

            val overridePath = (project.findProperty("morpheOfficialMpp") as String?)
                ?: System.getenv("MORPHE_OFFICIAL_MPP")
            val officialMpp = if (!overridePath.isNullOrBlank()) {
                val file = project.file(overridePath)
                check(file.isFile) { "Official Morphe bundle not found: ${file.absolutePath}" }
                val actual = sha256(file)
                check(actual == officialMorpheMppSha256) {
                    "Official Morphe bundle SHA-256 mismatch: expected $officialMorpheMppSha256 " +
                        "but got $actual for ${file.absolutePath}"
                }
                file
            } else {
                val target = layout.buildDirectory
                    .file("official/patches-$officialMorpheVersion.mpp").get().asFile
                if (target.isFile && sha256(target) == officialMorpheMppSha256) {
                    target
                } else {
                    target.parentFile.mkdirs()
                    logger.lifecycle("Downloading official Morphe Patches v$officialMorpheVersion bundle...")
                    val connection = URI(officialMorpheMppUrl).toURL().openConnection().apply {
                        connectTimeout = 30_000
                        readTimeout = 120_000
                        setRequestProperty("User-Agent", "morphvideoId-build")
                    }
                    val part = File(target.parentFile, target.name + ".part")
                    connection.getInputStream().use { input ->
                        part.outputStream().use { output -> input.copyTo(output) }
                    }
                    val actual = sha256(part)
                    if (actual != officialMorpheMppSha256) {
                        part.delete()
                        error(
                            "Downloaded official Morphe bundle SHA-256 mismatch: expected " +
                                "$officialMorpheMppSha256 but got $actual"
                        )
                    }
                    Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
                    target
                }
            }

            val tempDir = Files.createTempDirectory("morphvideo-lyrics-merge").toFile()
            try {
                val builtEntries = LinkedHashMap<String, ByteArray>()
                ZipFile(builtMpp).use { zip ->
                    for (entry in zip.entries()) {
                        if (entry.isDirectory) continue
                        builtEntries[entry.name] = zip.getInputStream(entry).use { it.readBytes() }
                    }
                }
                val officialEntries = LinkedHashMap<String, ByteArray>()
                ZipFile(officialMpp).use { zip ->
                    for (entry in zip.entries()) {
                        if (entry.isDirectory) continue
                        officialEntries[entry.name] = zip.getInputStream(entry).use { it.readBytes() }
                    }
                }

                val officialClassNames = officialEntries.keys.filterTo(mutableSetOf()) { it.endsWith(".class") }
                val uniqueClassEntries = builtEntries.filterKeys { it.endsWith(".class") && it !in officialClassNames }
                val uniqueClassesJar = File(tempDir, "unique-classes.jar")
                ZipOutputStream(uniqueClassesJar.outputStream().buffered()).use { out ->
                    for ((name, bytes) in uniqueClassEntries) {
                        out.putNextEntry(ZipEntry(name))
                        out.write(bytes)
                        out.closeEntry()
                    }
                }

                val officialDex = File(tempDir, "official-classes.dex")
                officialDex.writeBytes(
                    officialEntries["classes.dex"]
                        ?: error("Official Morphe bundle has no classes.dex")
                )
                val dexOutputDir = File(tempDir, "dex").apply { mkdirs() }
                D8.run(
                    D8Command.builder()
                        .addProgramFiles(officialDex.toPath(), uniqueClassesJar.toPath())
                        .setMode(CompilationMode.DEBUG)
                        .setMinApiLevel(26)
                        .setOutput(dexOutputDir.toPath(), OutputMode.DexIndexed)
                        .build()
                )
                val mergedDex = File(dexOutputDir, "classes.dex")
                check(mergedDex.isFile) { "D8 did not produce a merged classes.dex" }

                val basePatchClasses = builtEntries["META-INF/morphe/patch-classes"]
                    ?.toString(Charsets.UTF_8)
                    ?: error("Built patch bundle has no META-INF/morphe/patch-classes")
                val patchClassNames = mutableListOf<String>()
                for (line in basePatchClasses.lineSequence()) {
                    val trimmed = line.trim()
                    if (trimmed.isEmpty() ||
                        trimmed.startsWith("version=") ||
                        trimmed.startsWith("max-class-file-version=")
                    ) continue
                    if (trimmed !in patchClassNames) patchClassNames += trimmed
                }
                for (required in bundledPatchClasses.reversed()) {
                    if (required !in patchClassNames) patchClassNames.add(0, required)
                }
                // Official classes are compiled for Java 17 (class file version 61).
                val mergedPatchClasses = buildString {
                    appendLine("version=1")
                    appendLine("max-class-file-version=61")
                    patchClassNames.forEach { appendLine(it) }
                }

                val outputEntries = LinkedHashMap<String, ByteArray>()
                builtEntries["META-INF/MANIFEST.MF"]?.let {
                    outputEntries["META-INF/MANIFEST.MF"] = it
                }
                outputEntries["META-INF/morphe/patch-classes"] =
                    mergedPatchClasses.toByteArray(Charsets.UTF_8)
                outputEntries["classes.dex"] = mergedDex.readBytes()

                for ((name, bytes) in builtEntries) {
                    if (name == "META-INF/MANIFEST.MF" ||
                        name == "META-INF/morphe/patch-classes" ||
                        name == "classes.dex"
                    ) continue
                    outputEntries[name] = bytes
                }

                var addedOfficialEntries = 0
                for ((name, bytes) in officialEntries) {
                    if (!isBundledOfficialEntry(name)) continue
                    if (name in outputEntries) continue
                    outputEntries[name] = bytes
                    addedOfficialEntries++
                }

                val mergedFile = File(builtMpp.parentFile, builtMpp.name + ".merged.tmp")
                ZipOutputStream(mergedFile.outputStream().buffered()).use { out ->
                    for ((name, bytes) in outputEntries) {
                        out.putNextEntry(ZipEntry(name))
                        out.write(bytes)
                        out.closeEntry()
                    }
                }
                Files.move(mergedFile.toPath(), builtMpp.toPath(), StandardCopyOption.REPLACE_EXISTING)
                logger.lifecycle(
                    "Bundled official Morphe lyrics patch v$officialMorpheVersion " +
                        "(${addedOfficialEntries} entries added, ${outputEntries.size} total, " +
                        "merged classes.dex ${mergedDex.length() / 1024} KiB) into ${builtMpp.name}"
                )
            } finally {
                tempDir.deleteRecursively()
            }
        }
    }

    val generatorClassesDir = layout.buildDirectory.dir("patch-list-generator-classes")
    val preparePatchListGeneratorClasses = register<Sync>("preparePatchListGeneratorClasses") {
        dependsOn("classes")
        from(sourceSets["main"].output) {
            include("util/**")
        }
        into(generatorClassesDir)
    }

    register<JavaExec>("generatePatchesList") {
        description = "Build patch with patch list"

        dependsOn(build, mergeOfficialLyrics, preparePatchListGeneratorClasses)

        // Keep project patch classes off the generator's parent classpath so the
        // patch loader resolves our patch and the bundled official classes from
        // the merged patch bundle itself.
        classpath = files(generatorClassesDir) +
            configurations["runtimeClasspath"] +
            patchListGeneratorClasspath
        mainClass.set("util.PatchListGeneratorKt")
        argumentProviders.add(CommandLineArgumentProvider {
            listOf(patchesFile.get().asFile.absolutePath)
        })
    }

    // Runs D8 on every class in the patches file (the patches and all bundled dependencies)
    // but outputs class files instead of dex, so the check sees the code as it runs on Android,
    // after D8 has replaced methods it backports such as List.of() and Optional.isEmpty().
    val desugarPatchesClasses = register("desugarPatchesClasses") {
        val classpath = sourceSets["main"].compileClasspath
        val output = layout.buildDirectory.file("animalsniffer/patches-desugared.jar")

        inputs.file(patchesFile)
        inputs.files(classpath)
        outputs.file(output)

        doLast {
            val patchesPath = patchesFile.get().asFile.toPath()
            val outputPath = output.get().asFile.toPath()

            D8.run(
                D8Command.builder()
                    .addProgramResourceProvider(ArchiveResourceProvider.fromArchive(patchesPath, true))
                    .addClasspathFiles(classpath.files.filter { it.exists() }.map { it.toPath() })
                    .setMode(CompilationMode.DEBUG)
                    .setMinApiLevel(26)
                    .setOutput(outputPath, OutputMode.ClassFile)
                    .build()
            )
        }
    }

    val extractPatchesClasses = register<Sync>("extractPatchesClasses") {
        from(desugarPatchesClasses.map { zipTree(it.outputs.files.singleFile) }) {
            include("**/*.class")
        }
        into(layout.buildDirectory.dir("animalsniffer/patches-classes"))
    }

    val checkAndroidApi = register<AnimalSniffer>("checkAndroidApi") {
        description = "Checks that the patches file only uses APIs available on Android."
        group = "verification"

        source(extractPatchesClasses)
        classpath = sourceSets["main"].compileClasspath
        animalsnifferSignatures = configurations["signature"]
        animalsnifferClasspath = configurations["animalsniffer"]
        // Only used to show source lines in the report.
        sourcesDirs = sourceSets["main"].allSource.sourceDirectories
        reports.text.outputLocation = layout.buildDirectory.file("reports/animalsniffer/patches.text")
        reports.csv.outputLocation = layout.buildDirectory.file("reports/animalsniffer/patches.csv")
    }

    check {
        dependsOn(checkAndroidApi)
    }

    // buildAndroid does not depend on check.
    named("buildAndroid") {
        dependsOn(checkAndroidApi)
        finalizedBy(mergeOfficialLyrics)
    }

    named("build") {
        dependsOn(mergeOfficialLyrics)
    }

    // Used by gradle-semantic-release-plugin.
    publish {
        dependsOn("generatePatchesList")
    }
}
