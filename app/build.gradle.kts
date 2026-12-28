import com.android.build.api.variant.FilterConfiguration
import java.util.Properties
import org.gradle.kotlin.dsl.support.uppercaseFirstChar

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.roborazzi)
    alias(libs.plugins.ktfmt.gradle)
}

val keystoreProperties =
    Properties().apply {
        val file = rootProject.file("keystore.properties")
        if (file.exists()) file.inputStream().use(::load)
    }

/** Comes from the environment in the release workflow and from a file on the own computer. */
fun signingValue(variable: String, property: String): String? =
    providers.environmentVariable(variable).orNull ?: keystoreProperties.getProperty(property)

val splitApks = !providers.gradleProperty("noSplits").isPresent

val abiFilterList = providers.gradleProperty("ABI_FILTERS").get().split(';')

val selkieVersion = SelkieVersion(providers.gradleProperty("selkie.version").get())

android {
    namespace = "app.brokoli5191.selkie"
    compileSdk {
        version =
            release(libs.versions.compileSdk.get().toInt()) {
                minorApiLevel = libs.versions.compileSdkMinor.get().toInt()
            }
    }

    defaultConfig {
        applicationId = "app.brokoli5191.selkie"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = selkieVersion.code
        versionName = selkieVersion.name
        buildConfigField("String", "YT_DLP_VERSION", "\"${libs.versions.ytDlp.get()}\"")

        if (!splitApks) {
            ndk { abiFilters.addAll(abiFilterList) }
        }
    }

    splits {
        abi {
            isEnable = splitApks
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
            isUniversalApk = true
        }
    }

    buildFeatures {
        buildConfig = true
        resValues = true
    }

    signingConfigs {
        signingValue("SIGNING_STORE_FILE", "storeFile")?.let { keystore ->
            create("release") {
                storeFile = file(keystore)
                storePassword = signingValue("SIGNING_STORE_PASSWORD", "storePassword")
                keyAlias = signingValue("SIGNING_KEY_ALIAS", "keyAlias")
                keyPassword = signingValue("SIGNING_KEY_PASSWORD", "keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.findByName("release")
        }
        debug {
            signingConfigs.findByName("release")?.let { signingConfig = it }
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            // Two languages that nobody speaks. They show what cannot be translated yet.
            isPseudoLocalesEnabled = true
            resValue("string", "app_name", "Selkie Debug")
        }
    }

    flavorDimensions += "publishChannel"

    productFlavors {
        create("generic") {
            dimension = "publishChannel"
            isDefault = true
        }
        // Can be on a phone together with the real app and needs no key that has to be kept.
        create("preview") {
            dimension = "publishChannel"
            applicationIdSuffix = ".preview"
            resValue("string", "app_name", "Selkie Preview")
        }
    }

    lint { disable += listOf("MissingTranslation", "ExtraTranslation", "MissingQuantity") }

    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
        // Python, ffmpeg, aria2c and QuickJS are programs that are packed as lib*.so. Android can
        // only start them when it extracts them at install time.
        jniLibs { useLegacyPackaging = true }
    }

    androidResources { generateLocaleConfig = true }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { test ->
                test.maxHeapSize = "2g"
                test.maxParallelForks = 1
                test.jvmArgs("-XX:+UseParallelGC", "-XX:MaxMetaspaceSize=1g")
                test.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
                // Numbers and dates look the same on every computer, and files can have any name.
                // If this came earlier, Gradle would keep the whole environment for later runs.
                test.doFirst { (this as Test).environment("LC_ALL", "C.UTF-8") }
                test.systemProperty("user.timezone", "UTC")
                // -ProbolectricJars=<dir> runs without network.
                providers.gradleProperty("robolectricJars").orNull?.let { dir ->
                    test.systemProperty("robolectric.offline", "true")
                    test.systemProperty("robolectric.dependency.dir", dir)
                }
            }
        }
    }
}

val textFiles = fileTree("src/main/res") { include("values*/strings*.xml") }

tasks.register<MissingTexts>("missingTexts") {
    group = "help"
    description = "Prints the texts that are not translated into a --language yet."
    texts.from(textFiles)
}

androidComponents {
    onVariants { variant ->
        // Has the same name as the resource in youtubedl-android and thereby replaces it.
        val bundleYtDlp =
            tasks.register<DownloadRawResource>(
                "bundleYtDlpFor${variant.name.uppercaseFirstChar()}",
            ) {
                val version = libs.versions.ytDlp.get()
                url = "https://github.com/yt-dlp/yt-dlp/releases/download/$version/yt-dlp"
                sha256 = libs.versions.ytDlpSha256
                resourceName = "ytdlp"
            }
        variant.sources.res?.addGeneratedSourceDirectory(
            bundleYtDlp,
            DownloadRawResource::outputDirectory,
        )
        val countTranslations =
            tasks.register<CountTranslations>(
                "countTranslationsFor${variant.name.uppercaseFirstChar()}",
            ) {
                texts.from(textFiles)
            }
        variant.sources.res?.addGeneratedSourceDirectory(
            countTranslations,
            CountTranslations::outputDirectory,
        )
        variant.androidResources.localeFilters.addAll(
            textFiles.elements.map { files ->
                Translations(files.map { it.asFile }).readyQualifiers
            },
        )
        // -PytDlp=<file> runs the tests with another one than that of the app.
        val ytDlpForTests =
            layout.settingsDirectory
                .file(providers.gradleProperty("ytDlp"))
                .orElse(bundleYtDlp.flatMap { it.outputDirectory.file("raw/ytdlp") })
        variant.hostTests.values.forEach { tests ->
            tests.configureTestTask { it.jvmArgumentProviders += YtDlpLocation(ytDlpForTests) }
        }

        variant.outputs.forEach { output ->
            val abi =
                output.filters
                    .find { it.filterType == FilterConfiguration.FilterType.ABI }
                    ?.identifier
            output.versionCode =
                selkieVersion.codeFor(if (splitApks) abi else abiFilterList.singleOrNull())

            // The updater finds the right file by the ABI at the end of the name.
            val target = abi ?: if (splitApks) "universal" else abiFilterList.joinToString("+")
            val suffix = listOf(variant.flavorName, variant.buildType)
            val variantName = suffix.filterNot { it == "generic" || it == "release" }
            output.outputFileName =
                (listOf("Selkie", selkieVersion.name) + variantName + target).joinToString("-") +
                    ".apk"
        }
    }
}

room { schemaDirectory("$projectDir/schemas") }

roborazzi { outputDir = layout.projectDirectory.dir("src/test/screenshots") }

ktfmt { kotlinLangStyle() }

kotlin { jvmToolchain(21) }

dependencies {
    implementation(project(":color"))

    implementation(libs.bundles.core)
    implementation(libs.androidx.lifecycle.runtimeCompose)
    implementation(libs.androidx.lifecycle.service)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.bundles.androidxCompose)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.koin.android)
    implementation(libs.koin.compose)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.okhttp)

    implementation(libs.bundles.youtubedlAndroid)

    implementation(libs.mmkv)

    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.bundles.unitTest)
}
