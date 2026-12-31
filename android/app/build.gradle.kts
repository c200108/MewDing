import java.security.MessageDigest
import java.util.Properties
import java.util.zip.ZipFile

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// 测试包自带立体场景：-PscenePack=<zip 的完整路径>。装上就用这份，不用下载；不带这个参数就和以前一样去下载（见 logic/ScenePack.kt）
val scenePack = project.findProperty("scenePack")?.toString()?.takeIf { it.isNotBlank() }?.let { File(it) }

// 正式签名：android/keystore.properties（不要外传，丢了以后的新版就装不上旧版之上）
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    // 音效、背景音乐要用 openFd 直接读，不能压缩
    androidResources { noCompress += listOf("wav", "ogg", "mp3", "pak", "pack") }   // pak：HD-2D 资源包，里面已经是 WebP / PNG，不再压
    namespace = "com.mengding.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.mengding.app"
        minSdk = 29
        targetSdk = 35
        versionCode = 72
        versionName = "1.4.1"
        // 首页 3D 小屋的 Unity 运行库只带 64 位 ARM（真机）；调试包另外带 x86_64 方便电脑模拟器
        ndk { abiFilters += listOf("arm64-v8a") }
        // 开发版 / test 版（4.0.15 起每次都出两个包）：gradlew assembleRelease -PdevTools 出开发版（带开发菜单，只留本机）；
        // 不带 -PdevTools 就是给用户的 test 版：DEV_TOOLS = false，R8 把开发菜单的代码和字符串整个裁掉
        // 开发版允许连电脑上的测试下载服务（http），用户包一律只走 HTTPS
        manifestPlaceholders["cleartext"] = if (project.hasProperty("devTools")) "true" else "false"
        buildConfigField("boolean", "DEV_TOOLS", if (project.hasProperty("devTools")) "true" else "false")
        if (scenePack != null) {
            if (versionName?.contains("test") != true) throw GradleException("只有测试包能自带场景包：现在的版本名是 $versionName，去掉 -PscenePack 再打")
            if (!scenePack.isFile) throw GradleException("找不到场景包：$scenePack")
        }
        val packSha = scenePack?.let { f -> MessageDigest.getInstance("SHA-256").digest(f.readBytes()).joinToString("") { b -> "%02x".format(b) } } ?: ""
        val packFiles = scenePack?.let { f -> ZipFile(f).use { z -> z.size() } } ?: 0
        buildConfigField("String", "SCENE_PACK_NAME", "\"${scenePack?.name ?: ""}\"")
        buildConfigField("long", "SCENE_PACK_SIZE", "${scenePack?.length() ?: 0}L")
        buildConfigField("String", "SCENE_PACK_SHA", "\"$packSha\"")
        buildConfigField("int", "SCENE_PACK_FILES", "$packFiles")
    }

    signingConfigs {
        if (keystoreProps.isNotEmpty()) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            ndk { abiFilters += listOf("x86_64") }
        }
        // gradlew assembleRelease -PwithX86 ：正式签名但带 x86_64，只用来在电脑模拟器上覆盖安装测试，不发给用户
        if (project.hasProperty("withX86")) getByName("release") { ndk { abiFilters += listOf("x86_64") } }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystoreProps.isNotEmpty()) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    // Unity 运行库要求安装时解压 .so；场景数据文件不压缩
    packaging { jniLibs { useLegacyPackaging = true } }
    androidResources { noCompress += listOf(".unity3d", ".ress", ".resource", ".obb", ".bundle", ".unityexp") }
}

/** 把场景包放进安装包的 assets，名字固定叫 scene3d.pack */
abstract class ScenePackAsset : DefaultTask() {
    @get:InputFile abstract val zip: RegularFileProperty
    @get:OutputDirectory abstract val out: DirectoryProperty
    @TaskAction fun copy() { zip.get().asFile.copyTo(out.get().file("scene3d.pack").asFile, overwrite = true) }
}
if (scenePack != null) {
    val copy = tasks.register<ScenePackAsset>("scenePackAsset") { zip.set(scenePack) }
    androidComponents { onVariants { v -> v.sources.assets?.addGeneratedSourceDirectory(copy, ScenePackAsset::out) } }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    // 首页 3D 小屋：tools/unity/build_unity_library.ps1 从 unity/ 编出来的库
    implementation(files("libs/unityLibrary.aar"))
    implementation("androidx.games:games-frame-pacing:2.1.2")
    // 便签视频播放：只用播放内核，不带 media3-ui，控制条自己画（跟随界面风格）
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    // 便签导出时「压缩视频」：手机硬件编码转成 H.265（不支持时退回 H.264），只在本机处理，不联网
    implementation("androidx.media3:media3-transformer:1.4.1")
    implementation("androidx.media3:media3-effect:1.4.1")
    testImplementation("junit:junit:4.13.2")
}
