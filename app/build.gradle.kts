import com.android.build.api.artifact.SingleArtifact
import java.util.Properties
import java.util.zip.ZipFile

val keystoreProperties = Properties()
val keystorePropertiesFile = rootProject.file("keystore.properties")

if (keystorePropertiesFile.exists()) {
    keystoreProperties.load(keystorePropertiesFile.inputStream())
}

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

/**
 * Reads the lines of config.txt that set one key. A value source, so the configuration cache keeps only those
 * values (never the rest of the file) and notices when they change.
 */
abstract class ConfigValuesSource : ValueSource<List<String>, ConfigValuesSource.Parameters> {
    interface Parameters : ValueSourceParameters {
        val configFile: RegularFileProperty
        val key: Property<String>
    }

    override fun obtain(): List<String> {
        val file = parameters.configFile.get().asFile
        val key = parameters.key.get()
        if (!file.isFile) return emptyList()
        return file.readLines().map(String::trim)
            .filter { !it.startsWith("#") && it.substringBefore('=', "").trim() == key }
            .map { it.substringAfter('=').trim().removeSurrounding("\"") }
    }
}

val configFile: RegularFile = layout.projectDirectory.file("src/main/assets/config/config.txt")

/** The values of [key] in config.txt, or the one of -P[property], which wins; and where they came from. */
fun configValues(key: String, property: String): Pair<List<String>, String> {
    val fromOverride = providers.gradleProperty(property).orNull
    if (fromOverride != null) return listOf(fromOverride.trim()) to "-P$property"
    val values = providers.of(ConfigValuesSource::class) {
        parameters.configFile.set(configFile)
        parameters.key.set(key)
    }.get()
    return values to "$key in ${configFile.asFile.path}"
}

/** One of [allowed] from config.txt or -P[property]; missing means the first. Anything else fails the build. */
fun configChoice(key: String, property: String, allowed: List<String>): String {
    val (values, where) = configValues(key, property)
    if (values.isEmpty()) return allowed.first()
    val value = values.singleOrNull()
    if (value == null || value !in allowed) {
        throw GradleException(
            "$where must be ${allowed.joinToString(" or ")}, exactly one of them, but is: ${values.joinToString(" and ") { "\"$it\"" }}"
        )
    }
    return value
}

/** How this build sells credits and plans: "google_play" (also without a config.txt) or "stripe". */
val billingProvider: String = configChoice("BILLING_PROVIDER", "billingProvider", listOf("google_play", "stripe"))
val sellsThroughStripe = billingProvider == "stripe"
val billingSourceSet = if (sellsThroughStripe) "stripeBilling" else "googlePlayBilling"

/** Where this build finds new versions: "google_play" (Play in-app updates; also when missing) or "github" (releases). */
val updateSource: String = configChoice("UPDATE_SOURCE", "updateSource", listOf("google_play", "github"))
val updatesFromGithub = updateSource == "github"
val updateSourceSet = if (updatesFromGithub) "githubUpdates" else "googlePlayUpdates"

/** owner/repo whose latest release a github build installs; the app checks the same pattern (UpdateRepository). */
val updateRepository: String = if (!updatesFromGithub) "" else {
    val (values, where) = configValues("UPDATE_REPOSITORY", "updateRepository")
    val value = values.singleOrNull()
    val valid = value != null && Regex("[A-Za-z0-9][A-Za-z0-9-]{0,38}/[A-Za-z0-9._-]{1,100}").matches(value) &&
        value.substringAfter('/') != "." && value.substringAfter('/') != ".."
    if (!valid) {
        throw GradleException(
            "UPDATE_SOURCE=github needs exactly one UPDATE_REPOSITORY=owner/repo (e.g. Virtover/pianoweave); " +
                "$where is: ${values.joinToString(" and ") { "\"$it\"" }.ifEmpty { "missing" }}"
        )
    }
    value!!
}

android {
    namespace = "com.lumenchord.pianoweave"

    ndkVersion = "30.0.16248370"

    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.lumenchord.pianoweave"

        minSdk = 26
        targetSdk = 37

        versionCode = 82
        versionName = "1.5.1"

        buildConfigField("String", "UPDATE_SOURCE", "\"$updateSource\"")
        buildConfigField("String", "UPDATE_REPOSITORY", "\"$updateRepository\"")

        testInstrumentationRunner =
            "androidx.test.runner.AndroidJUnitRunner"

        externalNativeBuild {
            cmake {
                arguments(
                    "-DANDROID_STL=c++_shared"
                )
            }
        }
    }

    signingConfigs {
        create("release") {
            storeFile = file(keystoreProperties["storeFile"] as String)
            storePassword = keystoreProperties["storePassword"] as String
            keyAlias = keystoreProperties["keyAlias"] as String
            keyPassword = keystoreProperties["keyPassword"] as String
        }
    }

    buildTypes {
        release {
//            ndk {
//                //noinspection ChromeOsAbiSupport
//                abiFilters += listOf("arm64-v8a", "armeabi-v7a")
//            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")
        }

        debug {
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Exactly one billing provider's and one update source's code is in a build: their source sets beside
    // main's and their tests beside test's
    sourceSets {
        // What tests on the JVM and on a device both use
        for (set in listOf("test", "androidTest")) getByName(set).kotlin.directories.add("src/sharedTest/java")
        // Answers of the server, as the JVM tests read them
        getByName("androidTest").assets.directories.add("src/test/resources")
        for (set in listOf(billingSourceSet, updateSourceSet)) {
            getByName("main").kotlin.directories.add("src/$set/java")
            getByName("main").res.directories.add("src/$set/res")
            getByName("test").kotlin.directories.add("src/test${set.replaceFirstChar(Char::uppercase)}/java")
        }
    }

    // The example is for people who build the app, not for the package
    androidResources {
        ignoreAssetsPatterns += "config.example.txt"
    }

    // The language can be chosen in the app: Play would deliver only the phone's languages otherwise
    bundle {
        language {
            enableSplit = false
        }
    }

    buildFeatures {
        compose = true
        prefab = true
        buildConfig = true
    }

    externalNativeBuild {
        cmake {
            path("src/main/cpp/CMakeLists.txt")
        }
    }
    buildToolsVersion = "36.0.0"
}

dependencies {
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.fragment.ktx)

    implementation(libs.retrofit)
    implementation(libs.converter.gson)
    implementation(libs.androidx.work.runtime.ktx)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    implementation(libs.fluidsynth.kmp)
    implementation(libs.jtransforms)

    implementation(libs.litert)
    implementation(libs.litert.gpu)
    implementation(libs.vosk.android)
    // The Android build of JNA (with its native library); the plain jar would fail at runtime
    implementation(libs.jna) { artifact { type = "aar" } }

//    implementation("com.google.android.filament:filament-android:1.77.1")
//    implementation("io.github.sceneview:sceneview:4.47.0")

    if (!sellsThroughStripe) implementation(libs.billing.ktx)
    if (!updatesFromGithub) implementation(libs.app.update)

    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)
    implementation(libs.play.services.auth)

    debugImplementation(libs.androidx.compose.ui.tooling)
    // The empty activity Compose UI tests draw into
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}

tasks.register("downloadModel") {
    val modelUrl = "https://storage.googleapis.com/magentadata/models/onsets_frames_transcription/tflite/onsets_frames_wavinput_no_offset_uni.tflite"
    val targetFile = file("src/main/assets/onsets_frames_wavinput_no_offset_uni.tflite")
    outputs.file(targetFile)
    doLast {
        if (!targetFile.exists()) {
            targetFile.parentFile.mkdirs()
            println("Downloading model...")
            ant.invokeMethod("get", mapOf("src" to modelUrl, "dest" to targetFile))
            println("Download complete.")
        }
    }
}

tasks.named("preBuild") {
    dependsOn("downloadModel")
}

// app-stripe-release.apk, app-github-release.apk, app-stripe-github-release.apk (and .aab), so builds are never mixed up
if (sellsThroughStripe || updatesFromGithub) {
    base.archivesName = listOfNotNull("app", "stripe".takeIf { sellsThroughStripe }, "github".takeIf { updatesFromGithub })
        .joinToString("-")
}

androidComponents.onVariants { variant ->
    if (sellsThroughStripe) variant.sources.manifests.addStaticManifestFile("src/stripeBilling/AndroidManifest.xml")
    if (updatesFromGithub) variant.sources.manifests.addStaticManifestFile("src/githubUpdates/AndroidManifest.xml")

    val name = variant.name.replaceFirstChar(Char::uppercase)
    val checks = listOf(
        // A Google Play package never names Stripe; a Stripe one has no Play Billing
        "Billing" to fun(check: PackageCheck) {
            check.title = "${if (sellsThroughStripe) "Stripe" else "Google Play"} billing package contains the other billing provider"
            check.forbidden = if (sellsThroughStripe) listOf("com/android/billingclient", "com.android.billingclient") else listOf("stripe")
            check.skippedConfigKeys = listOf("BILLING_PROVIDER")
        },
        // A Play-updated package installs no APKs (Play's policy on REQUEST_INSTALL_PACKAGES); a GitHub one has no Play updates
        "Updates" to fun(check: PackageCheck) {
            check.title = "${if (updatesFromGithub) "GitHub" else "Google Play"} update package contains the other update source"
            check.forbidden = if (updatesFromGithub) listOf("com/google/android/play/core/appupdate", "com.google.android.play.core.appupdate")
                else listOf("api.github.com")
            check.forbiddenInManifest = if (updatesFromGithub) emptyList() else listOf("request_install_packages")
            check.skippedConfigKeys = listOf("UPDATE_SOURCE", "UPDATE_REPOSITORY")
        }
    )
    for ((kind, configure) in checks) {
        val checkApk = tasks.register<PackageCheck>("check${name}Apk$kind") {
            configure(this)
            packages.set(variant.artifacts.get(SingleArtifact.APK))
            report = layout.buildDirectory.file("reports/${kind.lowercase()}/${variant.name}-apk.txt")
        }
        val checkBundle = tasks.register<PackageCheck>("check${name}Bundle$kind") {
            configure(this)
            bundle.set(variant.artifacts.get(SingleArtifact.BUNDLE))
            report = layout.buildDirectory.file("reports/${kind.lowercase()}/${variant.name}-bundle.txt")
        }
        if (variant.buildType == "release") {
            tasks.matching { it.name == "assemble$name" }.configureEach { dependsOn(checkApk) }
            tasks.matching { it.name == "bundle$name" }.configureEach { dependsOn(checkBundle) }
        }
    }
}

/**
 * Fails when a package holds what its build must not: any of [forbidden] (in any case) anywhere in it, or any of
 * [forbiddenInManifest] in its manifest. Run for every release APK and bundle.
 */
abstract class PackageCheck : DefaultTask() {
    @get:Input
    abstract val title: Property<String>

    /** Lowercase words looked for in every file. */
    @get:Input
    abstract val forbidden: ListProperty<String>

    /** Lowercase words looked for in AndroidManifest.xml only. */
    @get:Input
    abstract val forbiddenInManifest: ListProperty<String>

    /** config.txt lines that set these keys are skipped: the line that chooses (and its description) may name the other. */
    @get:Input
    abstract val skippedConfigKeys: ListProperty<String>

    /** The folder with the APKs, or [bundle]. */
    @get:InputDirectory
    @get:Optional
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val packages: DirectoryProperty

    @get:InputFile
    @get:Optional
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val bundle: RegularFileProperty

    @get:OutputFile
    abstract val report: RegularFileProperty

    init {
        forbiddenInManifest.convention(emptyList())
        skippedConfigKeys.convention(emptyList())
    }

    @TaskAction
    fun check() {
        val files = bundle.orNull?.let { listOf(it.asFile) }
            ?: packages.get().asFile.walkTopDown().filter { it.extension == "apk" }.toList()
        if (files.isEmpty()) throw GradleException("No package to check")
        val found = files.flatMap { file -> findIn(file) }
        report.get().asFile.writeText(found.joinToString("\n", postfix = "\n").ifBlank { "clean\n" })
        if (found.isNotEmpty()) {
            throw GradleException("This ${title.get()}:\n" + found.take(40).joinToString("\n") { "  $it" })
        }
    }

    private fun findIn(file: File): List<String> = ZipFile(file).use { zip ->
        val skipped = skippedConfigKeys.get()
        zip.entries().asSequence().filter { !it.isDirectory }.flatMap { entry ->
            var bytes = zip.getInputStream(entry).use { it.readBytes() }
            if (entry.name.endsWith("assets/config/config.txt")) {
                bytes = String(bytes, Charsets.UTF_8).lines().filter { line -> skipped.none { it in line } }
                    .joinToString("\n").toByteArray()
            }
            val words = forbidden.get() +
                if (entry.name.endsWith("AndroidManifest.xml")) forbiddenInManifest.get() else emptyList()
            // One byte per character finds UTF-8; dropping the zero bytes finds UTF-16 (manifest and resources) too
            val text = String(bytes, Charsets.ISO_8859_1).lowercase()
            val narrowBytes = ByteArray(bytes.size)
            var length = 0
            for (b in bytes) if (b != 0.toByte()) narrowBytes[length++] = b
            val narrow = String(narrowBytes, 0, length, Charsets.ISO_8859_1).lowercase()
            words.mapNotNull { word ->
                val source = listOf(text, narrow, entry.name.lowercase()).firstOrNull { word in it } ?: return@mapNotNull null
                val at = source.indexOf(word)
                val context = source.substring(maxOf(0, at - 30), minOf(source.length, at + word.length + 30))
                    .map { if (it in ' '..'~') it else '.' }.joinToString("")
                "${file.name}!${entry.name}: $context"
            }
        }.toList()
    }
}

if (sellsThroughStripe) {
    // A task, not a line at configuration time, so it is printed with a reused configuration cache too
    val warnStripeBuild = tasks.register("warnStripeBuild") {
        doLast { logger.warn("w: STRIPE BILLING BUILD: never upload this package to Google Play.") }
    }
    tasks.named("preBuild") { dependsOn(warnStripeBuild) }
}
