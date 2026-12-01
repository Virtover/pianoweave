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
 * Reads the one BILLING_PROVIDER line of config.txt. A value source, so the configuration cache keeps only the
 * provider's name (never the rest of the file) and notices when it changes.
 */
abstract class BillingProviderSource : ValueSource<String, BillingProviderSource.Parameters> {
    interface Parameters : ValueSourceParameters {
        val configFile: RegularFileProperty
        /** -PbillingProvider=..., which wins over the file. */
        val override: Property<String>
    }

    override fun obtain(): String {
        val fromOverride = parameters.override.orNull
        val file = parameters.configFile.get().asFile
        val values = when {
            fromOverride != null -> listOf(fromOverride.trim())
            file.isFile -> file.readLines().map(String::trim)
                .filter { !it.startsWith("#") && it.substringBefore('=', "").trim() == "BILLING_PROVIDER" }
                .map { it.substringAfter('=').trim().removeSurrounding("\"") }
            else -> emptyList()
        }
        if (values.isEmpty()) return "google_play"
        val value = values.singleOrNull()
        if (value != "google_play" && value != "stripe") {
            val where = if (fromOverride != null) "-PbillingProvider" else "BILLING_PROVIDER in ${file.path}"
            throw GradleException("$where must be google_play or stripe, exactly one of them, but is: ${values.joinToString(" and ") { "\"$it\"" }}")
        }
        return value
    }
}

/** How this build sells credits and plans: "google_play" (also without a config.txt) or "stripe". */
val billingProvider: String = providers.of(BillingProviderSource::class) {
    parameters.configFile.set(layout.projectDirectory.file("src/main/assets/config/config.txt"))
    parameters.override.set(providers.gradleProperty("billingProvider"))
}.get()
val sellsThroughStripe = billingProvider == "stripe"
val billingSourceSet = if (sellsThroughStripe) "stripeBilling" else "googlePlayBilling"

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

        versionCode = 69
        versionName = "1.2"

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

    // Exactly one billing provider's code is in a build: its source set beside main's and its tests beside test's
    sourceSets {
        getByName("main").kotlin.directories.add("src/$billingSourceSet/java")
        getByName("test").kotlin.directories.add("src/test${billingSourceSet.replaceFirstChar(Char::uppercase)}/java")
    }

    // The example is for people who build the app, not for the package
    androidResources {
        ignoreAssetsPatterns += "config.example.txt"
    }

    buildFeatures {
        compose = true
        prefab = true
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
    implementation(libs.app.update)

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

// app-stripe-release.apk / .aab, so the two builds are never mixed up
if (sellsThroughStripe) base.archivesName = "app-stripe"

androidComponents.onVariants { variant ->
    if (sellsThroughStripe) variant.sources.manifests.addStaticManifestFile("src/stripeBilling/AndroidManifest.xml")

    val name = variant.name.replaceFirstChar(Char::uppercase)
    val checkApk = tasks.register<BillingPackageCheck>("check${name}ApkBilling") {
        stripe = sellsThroughStripe
        packages.set(variant.artifacts.get(SingleArtifact.APK))
        report = layout.buildDirectory.file("reports/billing/${variant.name}-apk.txt")
    }
    val checkBundle = tasks.register<BillingPackageCheck>("check${name}BundleBilling") {
        stripe = sellsThroughStripe
        bundle.set(variant.artifacts.get(SingleArtifact.BUNDLE))
        report = layout.buildDirectory.file("reports/billing/${variant.name}-bundle.txt")
    }
    if (variant.buildType == "release") {
        tasks.matching { it.name == "assemble$name" }.configureEach { dependsOn(checkApk) }
        tasks.matching { it.name == "bundle$name" }.configureEach { dependsOn(checkBundle) }
    }
}

/**
 * Fails unless a package holds only its own billing provider: "stripe" (in any case) anywhere in a Google Play
 * package, or Play Billing's classes in a Stripe one. Run for every release APK and bundle.
 */
abstract class BillingPackageCheck : DefaultTask() {
    @get:Input
    abstract val stripe: Property<Boolean>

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

    @TaskAction
    fun check() {
        val files = bundle.orNull?.let { listOf(it.asFile) }
            ?: packages.get().asFile.walkTopDown().filter { it.extension == "apk" }.toList()
        if (files.isEmpty()) throw GradleException("No package to check")
        val forbidden = if (stripe.get()) listOf("com/android/billingclient", "com.android.billingclient") else listOf("stripe")
        val found = files.flatMap { file -> findIn(file, forbidden) }
        report.get().asFile.writeText(found.joinToString("\n", postfix = "\n").ifBlank { "clean\n" })
        if (found.isNotEmpty()) {
            throw GradleException(
                "This ${if (stripe.get()) "Stripe" else "Google Play"} package contains the other billing provider " +
                    "(${forbidden.first()}):\n" + found.take(40).joinToString("\n") { "  $it" }
            )
        }
    }

    private fun findIn(file: File, forbidden: List<String>): List<String> = ZipFile(file).use { zip ->
        zip.entries().asSequence().filter { !it.isDirectory }.flatMap { entry ->
            var bytes = zip.getInputStream(entry).use { it.readBytes() }
            if (entry.name.endsWith("assets/config/config.txt")) {
                // The line that chooses the provider (and its description) may name the other one
                bytes = String(bytes, Charsets.UTF_8).lines().filter { "BILLING_PROVIDER" !in it }.joinToString("\n").toByteArray()
            }
            // One byte per character finds UTF-8; dropping the zero bytes finds UTF-16 (manifest and resources) too
            val text = String(bytes, Charsets.ISO_8859_1).lowercase()
            val narrowBytes = ByteArray(bytes.size)
            var length = 0
            for (b in bytes) if (b != 0.toByte()) narrowBytes[length++] = b
            val narrow = String(narrowBytes, 0, length, Charsets.ISO_8859_1).lowercase()
            forbidden.mapNotNull { word ->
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
