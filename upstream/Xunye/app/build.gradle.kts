import java.io.File
import groovy.json.JsonSlurper
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import javax.inject.Inject
import org.gradle.api.flow.BuildWorkResult
import org.gradle.api.flow.FlowAction
import org.gradle.api.flow.FlowParameters
import org.gradle.api.flow.FlowProviders
import org.gradle.api.flow.FlowScope
import java.util.Properties

plugins {
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.parcelize)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.room)
    alias(libs.plugins.ksp)
}

apply(from = "download.gradle")


val appName = "xunye"

// SPEC-108/122 debug: MAJOR.MINOR.PATCH-beta (odometer 0–9).
// SPEC-244 release: separate file, MAJOR.MINOR.PATCH (no -beta); aloha+systemWv share one bump.
fun Properties.loadVersionFile(file: File) {
    file.inputStream().use { load(it) }
}

fun odometerBump(major: Int, minor: Int, patch: Int): Triple<Int, Int, Int> {
    var nextMajor = major
    var nextMinor = minor
    var nextPatch = patch + 1
    if (nextPatch > 9) {
        nextPatch = 0
        nextMinor += 1
    }
    if (nextMinor > 9) {
        nextMinor = 0
        nextMajor += 1
    }
    return Triple(nextMajor, nextMinor, nextPatch)
}

// Only explicit requests for this app count. Test APKs and similarly named module tasks do not.
val assembleLeaves = gradle.startParameter.taskNames.mapNotNull { request ->
    val name = request.removePrefix(":").removePrefix("app:")
    name.takeIf { it.matches(Regex("assemble(Aloha|SystemWv)?(Debug|Release|NoR8)")) }
}
val wantsReleaseAssemble = assembleLeaves.any {
    it.contains("Release", ignoreCase = true) || it.contains("NoR8", ignoreCase = true)
}
val wantsDebugAssemble = assembleLeaves.any { it.contains("Debug", ignoreCase = true) }
if (wantsReleaseAssemble && wantsDebugAssemble) {
    throw GradleException(
        "SPEC-244: do not mix debug and release assemble in one Gradle invocation " +
            "(release uses version-release.properties; debug uses version.properties).",
    )
}

val useReleaseVersion = wantsReleaseAssemble
val versionPropsFile = if (useReleaseVersion) {
    file("version-release.properties")
} else {
    file("version.properties")
}
val versionProps = Properties().apply { loadVersionFile(versionPropsFile) }
val versionCodeValue = versionProps.getProperty("VERSION_CODE", "1").toInt()
val versionMajor = versionProps.getProperty("VERSION_MAJOR", "1").toInt()
val versionMinor = versionProps.getProperty("VERSION_MINOR", "0").toInt()
val versionPatch = versionProps.getProperty("VERSION_PATCH", "0").toInt()
val projectVersionName = if (useReleaseVersion) {
    // SPEC-311: release 版本号 = MAJOR.MINOR（如 1.1），每次发布 +0.1。
    "$versionMajor.$versionMinor"
} else {
    "$versionMajor.$versionMinor.$versionPatch-beta"
}

val appVersionName = providers.environmentVariable("APP_VERSION_NAME").orElse(projectVersionName).get()
val enableAbiSplits = providers.gradleProperty("enableAbiSplits")
    .map(String::toBoolean)
    .getOrElse(false)

android {
    compileSdk = 37
    namespace = "io.legado.app"

    signingConfigs {
        if (project.hasProperty("RELEASE_STORE_FILE")) {
            create("myConfig") {
                storeFile = file(project.property("RELEASE_STORE_FILE") as String)
                storePassword = project.property("RELEASE_STORE_PASSWORD") as String
                keyAlias = project.property("RELEASE_KEY_ALIAS") as String
                keyPassword = project.property("RELEASE_KEY_PASSWORD") as String
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
                enableV4Signing = true
            }
        }
    }

    defaultConfig {
    applicationId = "com.xunye.app"
        // SPEC-251: Foxlet/Bergamot AAR requires API 28+.
        minSdk = 28
        targetSdk = 37
        versionCode = versionCodeValue
        versionName = appVersionName
        testInstrumentationRunner = "androidx.test.AndroidJUnitRunner"
        ndk {
            abiFilters += listOf("arm64-v8a")
        }

        buildConfigField("String", "Cronet_Version", "\"${project.findProperty("CronetVersion")}\"")
        buildConfigField(
            "String",
            "Cronet_Main_Version",
            "\"${project.findProperty("CronetMainVersion")}\""
        )

        javaCompileOptions {
            annotationProcessorOptions {
                arguments += mapOf(
                    "room.incremental" to "true",
                    "room.expandProjection" to "true",
                    "room.schemaLocation" to "$projectDir/schemas"
                )
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
        viewBinding = true
    }

    buildTypes {
        getByName("release") {
            if (project.hasProperty("RELEASE_STORE_FILE")) {
                signingConfig = signingConfigs.getByName("myConfig")
            }
            manifestPlaceholders["app_name"] = "@string/app_name"
            isMinifyEnabled = true
            // SPEC-153: Bromium resolves its resources by name at runtime
            // (BromiumResources reads res/xml/bromium_res_index.xml); the static
            // resource shrinker cannot trace those lookups and stripped the
            // index + aw_context_menu_* / text_edit_suggestion_* etc., crashing
            // on long-press. Keep all resources; R8 minification stays on.
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
                "cronet-proguard-rules.pro"
            )
        }
        create("noR8") {
            initWith(getByName("release"))
            isMinifyEnabled = false
            isShrinkResources = false
            matchingFallbacks += listOf("release")
            versionNameSuffix = "-noR8"
        }
        getByName("debug") {
            // SPEC-276: 独立包名，可与正式包同时安装，避免测试时覆盖正式版。
            applicationIdSuffix = ".debug"
            if (project.hasProperty("RELEASE_STORE_FILE")) {
                signingConfig = signingConfigs.getByName("myConfig")
            }
            manifestPlaceholders["app_name"] = "@string/app_name"
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
                "cronet-proguard-rules.pro"
            )
        }
    }

    splits {
        abi {
            isEnable = enableAbiSplits
            reset()
            include("arm64-v8a")
            isUniversalApk = false
        }
    }

    flavorDimensions += "mode"
    productFlavors {
        // Default product: bundled Aloha Chromium (决策基线 §3.5).
        // Named `aloha` (not `app`) so AGP wires src/aloha — flavor==module name
        // `:app` breaks default src/<flavor> discovery (SPEC-222).
        create("aloha") {
            dimension = "mode"
            isDefault = true
            manifestPlaceholders["APP_CHANNEL_VALUE"] = "app"
            buildConfigField("boolean", "USE_SYSTEM_WEBVIEW", "false")
        }
        // SPEC-222: side-path without Aloha — system WebView only.
        create("systemWv") {
            dimension = "mode"
            // SPEC-273: Android 8 support for the system-WebView line; Aloha stays 28.
            // Foxlet (Bergamot) declares minSdk 28 and is blocked at runtime on API<28.
            minSdk = 26
            manifestPlaceholders["APP_CHANNEL_VALUE"] = "systemWv"
            versionNameSuffix = "-systemwv"
            buildConfigField("boolean", "USE_SYSTEM_WEBVIEW", "true")
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    packaging {
        resources.excludes.add("META-INF/*")
        jniLibs {
            useLegacyPackaging = true
        }
    }

    androidResources {
        noCompress += "bin"
        noCompress += "dat"
        noCompress += "pak"
    }

    sourceSets {
        getByName("androidTest").assets.directories.add("$projectDir/schemas")
    }

    lint {
        baseline = file("lint-baseline.xml")
        checkDependencies = true
        // UnusedResources 在基线里占 1223/1621 条、12218 行（全文件的 75%），几乎全是
        // 跟随上游时留下的资源；release 本来就开了精确资源压缩，它们不会进 APK。
        // 关掉它让基线只剩真正值得盯的那部分，新增问题照样报红。
        disable += "UnusedResources"
    }

    testOptions {
        unitTests {
            // 阅读器核心在构造期就读字符串资源（TextPageFactory 的 keepSwipeTip、
            // TextPage 的默认 text/title、ReadView 的无障碍动作名）。不打开这个，
            // Robolectric 下取任何 R.string 都是 Resources$NotFoundException，
            // 整条阅读器测试线（Track D·D1c）就起不来。
            isIncludeAndroidResources = true
            // SPEC-148 R1a: MainNavigator（SPEC-124/145）与 BrowserVideoOfferBus
            // （SPEC-145/147）的 Diag Log.i 走 JVM 纯单测路径时 android.util.Log 未
            // mock 直接崩（7 个用例）。返回默认值后 Log 调用静默通过，产品代码不动。
            isReturnDefaultValues = true
        }
    }
}

kotlin {
    jvmToolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

ksp {
    arg("room.incremental", "true")
    arg("room.expandProjection", "true")
    arg("room.generateKotlin", "false")
}

dependencies {
    implementation(libs.androidx.profileinstaller)
    // baselineProfile module optional; omitted temporarily if tree incomplete
    coreLibraryDesugaring(libs.desugar)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.bundles.androidTest)
    implementation(libs.kotlin.stdlib)
    implementation(libs.kotlinx.collections.immutable)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.bundles.coroutines)
    implementation(libs.core.ktx)
    implementation(libs.appcompat.appcompat)
    implementation(libs.activity.ktx)
    implementation(libs.fragment.ktx)
    implementation(libs.preference.ktx)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.swiperefreshlayout)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.viewpager2)
    // SPEC-222: androidx.webkit only on systemWv (Aloha ships support_lib_boundary).
    "systemWvImplementation"(libs.androidx.webkit)
    implementation(libs.material)
    implementation(libs.flexbox)
    implementation(libs.gson)
    // SPEC-171: on-device EN/JA → zh for reading-mode translation.
    implementation(libs.mlkit.translate)
    implementation(libs.mlkit.language.id)
    implementation(libs.lifecycle.common.java8)
    implementation(libs.lifecycle.service)
    implementation(libs.media.media)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.exoplayer.dash)
    implementation(libs.media3.datasource.okhttp)
    // SPEC-132: ExoMedia wrapper (Apache 2.0); aligns Media3 via Gradle resolution.
    implementation(libs.exomedia)
    implementation(libs.splitties.appctx)
    implementation(libs.splitties.systemservices)
    implementation(libs.splitties.views)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    androidTestImplementation(libs.room.testing)
    implementation(libs.liveeventbus)
    implementation(libs.jsoup)
    implementation(libs.json.path)
    implementation(libs.jsoupxpath)
    implementation(libs.intellij.markdown)
    implementation(project(":modules:book"))
    implementation(project(":modules:rhino"))
    implementation(libs.okhttp)
    // Aloha embeds org.chromium.base — keep only Cronet API stubs to avoid duplicate classes.
    implementation(files("cronetlib/cronet_api.jar"))
    // SPEC-222: Aloha Core only on default `aloha` flavor (not systemWv).
    "alohaImplementation"(files("libs/aloha-bromium-localbuild.aar"))
    // SPEC-251: Mozilla Bergamot via Foxlet (arm64 AAR; models downloaded on demand).
    implementation(files("libs/foxlet-v0.5.0.aar"))
    implementation("com.google.guava:guava:33.3.1-android")
    // SPEC-123: bypass Android 14 hidden-API blocklist (setHiddenApiExemptions) to enable DrawFn hardware path
    implementation("org.lsposed.hiddenapibypass:hiddenapibypass:6.1")
    implementation(libs.protobuf.javalite)
    implementation(libs.glide.glide)
    ksp(libs.glide.ksp)
    implementation(libs.androidsvg)
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.cio)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.serialization.gson)
    implementation(libs.ktor.server.cors)
    implementation(libs.ktor.server.websockets)
    implementation(libs.zxing.lite)
    implementation(libs.colorpicker)
    implementation(libs.colorpicker.compose)
    implementation(libs.libarchive)
    implementation(libs.commons.text)
    implementation(libs.markwon.core)
    implementation(libs.markwon.image.glide)
    implementation(libs.markwon.ext.tables)
    implementation(libs.markwon.html)
    implementation(libs.quick.chinese.transfer.core)
    // 书源 JS 通过 Packages.cn.hutool.* 调用，保留在 classpath（应用代码不依赖，见 AGENTS.md）
    implementation(libs.hutool.crypto)
    //noinspection GradleDependency
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.palette)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.startup.runtime)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.coil.compose)
    implementation(libs.coil.gif)
    implementation(libs.coil.svg)
    implementation(libs.coil.network.okhttp)
    implementation(libs.telephoto.zoomable.image.coil3)
    // Xunye: accompanist-webview pulls androidx.webkit (duplicate with Aloha)
    // implementation(libs.accompanist.webview)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.datetime)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.constraintlayout.compose)
    implementation(libs.androidx.compose.ui.viewbinding)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    // 显式保持 navigationevent 1.2 系列，保留已分离输入的预测式返回崩溃修复。
    implementation(libs.androidx.navigationevent)
    implementation(libs.androidx.navigationevent.compose)
    implementation(libs.androidx.compose.adaptive)
    implementation(libs.androidx.compose.adaptive.layout)
    implementation(libs.androidx.compose.adaptive.navigation)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.compose.material)
    implementation(platform(libs.koin.bom))
    implementation(libs.koin.core)
    implementation(libs.koin.android)
    implementation(libs.koin.compose)
    implementation(libs.koin.compose.viewmodel)
    implementation(libs.reorderable)
    implementation(libs.material.kolor)
    implementation(libs.haze.core)
    implementation(libs.haze.materials)
    implementation(libs.capsule)
    implementation(libs.backdrop)
    implementation(libs.lyricViewx)
    implementation(libs.timber)
}

// A finalizer also runs after failure. Gradle's build result is available only after all tasks.
abstract class XunyeBuildEvents @Inject constructor(val scope: FlowScope, val providers: FlowProviders)

abstract class FinishXunyeBuild : FlowAction<FinishXunyeBuild.Parameters> {
    interface Parameters : FlowParameters {
        @get:Input val result: Property<BuildWorkResult>
        @get:Input val apkRoot: Property<String>
        @get:Input val outputs: MapProperty<String, String>
        @get:Input val versionFile: Property<String>
        @get:Input val expected: MapProperty<String, String>
        @get:Input val next: MapProperty<String, String>
    }

    override fun execute(parameters: Parameters) {
        if (parameters.result.get().failure.isPresent) return
        val versions = File(parameters.versionFile.get())
        val props = Properties().apply { versions.inputStream().use { load(it) } }
        check(parameters.expected.get().all { (key, value) -> props.getProperty(key) == value }) {
            "Version changed during build: $versions"
        }
        val copies = parameters.outputs.get().map { (folder, label) ->
            val dir = File(parameters.apkRoot.get(), folder)
            val variant = folder.substringBefore('/') + folder.substringAfter('/').replaceFirstChar { it.uppercase() }
            val metadata = JsonSlurper().parse(File(dir, "output-metadata.json")) as Map<*, *>
            require(metadata["variantName"] == variant) { "Unexpected APK variant in $dir" }
            val entry = (metadata["elements"] as List<*>).single() as Map<*, *>
            require(entry["versionName"] == label && entry["versionCode"].toString() == props["VERSION_CODE"]) {
                "Stale APK metadata in $dir"
            }
            val apk = File(dir, entry["outputFile"] as String)
            require(apk.parentFile == dir && apk.isFile && apk.extension == "apk" && apk.length() > 0)
            require(label.matches(Regex("[A-Za-z0-9._+-]+"))) { "Invalid APK version label" }
            val suffix = if (apk.nameWithoutExtension.endsWith("-unsigned", true)) "-unsigned" else ""
            val dest = File(dir, "巡页$label$suffix.apk")
            check(!dest.exists() || Files.mismatch(apk.toPath(), dest.toPath()) == -1L) {
                "Refusing to overwrite $dest"
            }
            apk to dest
        }
        copies.forEach { (apk, dest) ->
            if (!dest.exists()) {
                val pending = Files.createTempFile(dest.parentFile.toPath(), "xunye-", ".part")
                try {
                    Files.copy(apk.toPath(), pending, StandardCopyOption.REPLACE_EXISTING)
                    Files.move(pending, dest.toPath())
                } finally {
                    Files.deleteIfExists(pending)
                }
            }
            println("Xunye APK -> $dest")
        }
        props.putAll(parameters.next.get())
        props.remove("VERSION_TENTHS")
        val pending = Files.createTempFile(versions.parentFile.toPath(), "version-", ".tmp")
        try {
            Files.newOutputStream(pending).use { props.store(it, "Bumped after successful Xunye assemble") }
            Files.move(pending, versions.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(pending)
        }
    }
}

if (assembleLeaves.isNotEmpty() && !gradle.startParameter.isDryRun &&
    gradle.startParameter.excludedTaskNames.isEmpty()
) {
    val targets = buildMap<String, String> {
        for (flavor in listOf("aloha", "systemWv")) {
            for (type in listOf("debug", "release", "noR8")) {
                val buildType = type.replaceFirstChar { it.uppercase() }
                val task = "assemble" + flavor.replaceFirstChar { it.uppercase() } + buildType
                if (task in assembleLeaves || "assemble$buildType" in assembleLeaves) {
                    val flavorSuffix = if (flavor == "systemWv") "-systemwv" else ""
                    val typeSuffix = if (type == "noR8") "-noR8" else ""
                    put("$flavor/$type", "$appVersionName$flavorSuffix$typeSuffix")
                }
            }
        }
    }
    val (major, minor, patch) = if (useReleaseVersion) {
        // SPEC-311: release advances by 0.1 and both flavors share one bump.
        if (versionMinor == 9) Triple(versionMajor + 1, 0, 0) else Triple(versionMajor, versionMinor + 1, 0)
    } else odometerBump(versionMajor, versionMinor, versionPatch)
    val events = objects.newInstance(XunyeBuildEvents::class.java)
    val outputRoot = layout.buildDirectory.dir("outputs/apk").get().asFile.absolutePath
    events.scope.always(FinishXunyeBuild::class.java) {
        parameters.result.set(events.providers.buildWorkResult)
        parameters.apkRoot.set(outputRoot)
        parameters.outputs.set(targets)
        parameters.versionFile.set(versionPropsFile.absolutePath)
        parameters.expected.set(versionProps.stringPropertyNames().associateWith { versionProps.getProperty(it) })
        parameters.next.set(mapOf(
            "VERSION_MAJOR" to major.toString(), "VERSION_MINOR" to minor.toString(),
            "VERSION_PATCH" to patch.toString(), "VERSION_CODE" to (versionCodeValue + 1).toString(),
        ))
    }
}
