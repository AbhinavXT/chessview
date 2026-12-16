import java.net.URI
import java.security.MessageDigest
import java.util.Properties
import javax.inject.Inject
import org.gradle.process.ExecOperations

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.androidx.room)
}

// Official Stockfish Android build, shipped as libstockfish.so (the only exec-able location since Android 10).
abstract class FetchStockfish @Inject constructor(private val exec: ExecOperations) : DefaultTask() {
    @get:Input abstract val tag: Property<String>
    @get:Input abstract val sha256: Property<String>
    @get:Internal abstract val cacheDir: DirectoryProperty
    @get:OutputDirectory abstract val outDir: DirectoryProperty

    @TaskAction
    fun fetch() {
        val dir = cacheDir.get().asFile.also { it.mkdirs() }
        val tgz = File(dir, "stockfish-android-arm64-universal.tar.gz")
        fun ok() = tgz.exists() && sha256Of(tgz) == sha256.get()
        if (!ok()) {
            val url = "https://github.com/official-stockfish/Stockfish/releases/download/${tag.get()}/stockfish-android-arm64-universal.tar.gz"
            val out = try {
                tgz.outputStream()
            } catch (e: Exception) {
                throw GradleException("Could not write $tgz (${e.message}); check disk space and permissions", e)
            }
            try {
                val conn = URI(url).toURL().openConnection().apply { connectTimeout = 30_000; readTimeout = 120_000 }
                out.use { o -> conn.getInputStream().use { it.copyTo(o) } }
            } catch (e: Exception) {
                tgz.delete()
                throw GradleException("Could not download Stockfish from $url (${e.javaClass.simpleName}: ${e.message}); check the network and retry", e)
            }
            if (!ok()) {
                val got = sha256Of(tgz)
                tgz.delete()
                throw GradleException("Stockfish sha256 mismatch: expected ${sha256.get()}, got $got")
            }
        }
        val dest = File(outDir.get().asFile, "arm64-v8a").also { it.mkdirs() }.resolve("libstockfish.so")
        dest.outputStream().use { o ->
            exec.exec {
                commandLine("tar", "-xzOf", tgz.path, "stockfish/stockfish-android-arm64-universal")
                standardOutput = o
            }
        }
    }

    private fun sha256Of(f: File) = MessageDigest.getInstance("SHA-256").let { md ->
        f.inputStream().use { i -> val b = ByteArray(1 shl 16); while (true) { val n = i.read(b); if (n < 0) break; md.update(b, 0, n) } }
        md.digest().joinToString("") { "%02x".format(it) }
    }
}

val fetchStockfish = tasks.register<FetchStockfish>("fetchStockfish") {
    tag.set("sf_19")
    sha256.set("ebb24051aa4a222b4daaf049b882ecf1163d370c128fe02316602643f4d5e426")
    cacheDir.set(gradle.gradleUserHomeDir.resolve("caches/chessview-stockfish/sf_19"))
    outDir.set(layout.buildDirectory.dir("stockfish"))
}

// Release signing values live in keystore.properties (git-ignored); without it the release APK is unsigned.
val keystoreProps = rootProject.file("keystore.properties").takeIf { it.exists() }
    ?.let { f -> Properties().apply { f.inputStream().use(::load) } }

android {
    namespace = "com.abhinavxt.chessview"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.abhinavxt.chessview"
        minSdk = 30
        targetSdk = 37
        versionCode = 15
        versionName = "0.15.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters += "arm64-v8a" }
    }

    signingConfigs {
        if (keystoreProps != null) create("release") {
            storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
            storePassword = keystoreProps.getProperty("storePassword")
            keyAlias = keystoreProps.getProperty("keyAlias")
            keyPassword = keystoreProps.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    packaging {
        jniLibs {
            useLegacyPackaging = true
            keepDebugSymbols += "**/libstockfish.so"
        }
    }
    buildFeatures {
        compose = true
    }
    sourceSets.getByName("androidTest").assets.directories.add("$projectDir/schemas")
}

androidComponents {
    onVariants { v -> v.sources.jniLibs?.addGeneratedSourceDirectory(fetchStockfish, FetchStockfish::outDir) }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.room.testing)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}