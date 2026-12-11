import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("com.chaquo.python")
}

// ===================================================================
// 版本号 / 开发语言自动检测（v13.9.0 起统一在此声明，所有页面经 BuildConfig 读取）
// 1) 版本号：-PversionName=xxx 或环境变量 > git 最近 v* tag > 当前默认值
// 2) 开发语言：扫描 src/main 源码扩展名占比自动识别
// 3) 分支语言变体：-Plang=python 时包名自动变为 com.notebook.dlam.python
// ===================================================================
val defaultAppVersion = "14.0.6"
val defaultVersionCode = 306

fun runGit(vararg args: String): String = try {
    val proc = ProcessBuilder(listOf("git") + args.toList())
        .directory(rootDir)
        .redirectErrorStream(true)
        .start()
    val text = proc.inputStream.bufferedReader().readText().trim()
    proc.waitFor()
    text
} catch (_: Throwable) {
    ""
}

val gitBranch: String = (project.findProperty("gitBranch") as String?)
    ?: runGit("rev-parse", "--abbrev-ref", "HEAD")
val gitSha: String = (project.findProperty("gitSha") as String?)
    ?: runGit("rev-parse", "--short", "HEAD")
val gitTagVersion: String = runGit("describe", "--tags", "--abbrev=0", "--match", "v*")
    .removePrefix("v")

// 版本号优先读取仓库根目录 version.properties（唯一可信来源），
// 其次命令行 -P / 环境变量 / git tag / 默认值。
val versionProps = java.util.Properties().apply {
    val f = rootProject.file("version.properties")
    if (f.exists()) {
        f.inputStream().use { load(it) }
    }
}

val autoVersionName: String =
    versionProps.getProperty("versionName")?.takeIf { it.isNotBlank() }
        ?: (project.findProperty("versionName") as String?)?.takeIf { it.isNotBlank() }
        ?: System.getenv("APP_VERSION_NAME")?.takeIf { it.isNotBlank() }
        ?: gitTagVersion.takeIf { it.matches(Regex("\\d+\\.\\d+\\.\\d+.*")) }
        ?: defaultAppVersion
val autoVersionCode: Int = versionProps.getProperty("versionCode")?.toIntOrNull()
    ?: (project.findProperty("versionCode") as String?)?.toIntOrNull()
    ?: defaultVersionCode

// 开发语言自动检测：统计各语言源文件数量，取占比最高者
fun detectDevLanguage(): String {
    val srcDir = file("src/main")
    if (!srcDir.exists()) return "Kotlin"
    val counts = mutableMapOf(
        "Kotlin" to 0, "Java" to 0, "C/C++" to 0, "Python" to 0,
        "Go" to 0, "Rust" to 0, "Ruby" to 0, "TypeScript" to 0,
        "JavaScript" to 0, "Assembly" to 0
    )
    srcDir.walkTopDown().filter { it.isFile }.forEach { f ->
        when (f.extension.lowercase()) {
            "kt", "kts" -> counts["Kotlin"] = counts["Kotlin"]!! + 1
            "java" -> counts["Java"] = counts["Java"]!! + 1
            "c", "h", "cpp", "cc", "cxx" -> counts["C/C++"] = counts["C/C++"]!! + 1
            "py" -> counts["Python"] = counts["Python"]!! + 1
            "go" -> counts["Go"] = counts["Go"]!! + 1
            "rs" -> counts["Rust"] = counts["Rust"]!! + 1
            "rb" -> counts["Ruby"] = counts["Ruby"]!! + 1
            "ts", "tsx" -> counts["TypeScript"] = counts["TypeScript"]!! + 1
            "js", "jsx", "mjs" -> counts["JavaScript"] = counts["JavaScript"]!! + 1
            "s", "asm" -> counts["Assembly"] = counts["Assembly"]!! + 1
        }
    }
    return counts.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.key ?: "Kotlin"
}

val devLanguage: String = (project.findProperty("devLanguage") as String?) ?: detectDevLanguage()
val devLanguageVersion: String = try {
    org.jetbrains.kotlin.config.KotlinCompilerVersion.VERSION
} catch (_: Throwable) {
    "2.0.21"
}
val buildTime: String = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA)
    .format(Date())

// 分支语言变体：main 无后缀，其余分支包名 = com.notebook.dlam.<语言名>
val channelLang: String = (project.findProperty("lang") as String?)?.lowercase()?.trim().orEmpty()
val langApplicationId: String =
    if (channelLang.isEmpty() || channelLang == "main") "com.notebook.dlam"
    else "com.notebook.dlam.$channelLang"

android {
    namespace = "com.notebook.dlam"
    compileSdk = 35

    defaultConfig {
        applicationId = langApplicationId
        minSdk = 32
        targetSdk = 37
        versionCode = autoVersionCode
        versionName = autoVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }

        // 仅保留真机 arm64（minSdk32 设备均为 64 位），去除 x86_64 模拟器库以压缩体积
        ndk {
            abiFilters += listOf("arm64-v8a")
        }

        // ===== 构建/技术信息自动填充（关于页面等统一读取） =====
        buildConfigField("String", "GIT_BRANCH", "\"${gitBranch.replace("\"", "\\\"")}\"")
        buildConfigField("String", "GIT_SHA", "\"${gitSha.replace("\"", "\\\"")}\"")
        buildConfigField("String", "BUILD_TIME", "\"$buildTime\"")
        buildConfigField("String", "DEV_LANGUAGE", "\"$devLanguage\"")
        buildConfigField("String", "DEV_LANGUAGE_VERSION", "\"$devLanguageVersion\"")
        buildConfigField("String", "CHANNEL_LANG", "\"$channelLang\"")
        buildConfigField("String", "BASE_VERSION_NAME", "\"$defaultAppVersion\"")
    }

    signingConfigs {
        create("official") {
            storeFile = file("../keystore/notebook-release.jks")
            storePassword = "NoteBook By 2026"
            keyAlias = "notebook for duolaameng"
            keyPassword = "NoteBook By 2026"
        }
        create("pro") {
            storeFile = file("../keystore/glassnotes-release.jks")
            storePassword = "GlassNotes2026"
            keyAlias = "glassnotes"
            keyPassword = "GlassNotes2026"
        }
    }

    flavorDimensions += "version"
    productFlavors {
        create("official") {
            dimension = "version"
            applicationIdSuffix = ""
            versionNameSuffix = ""
        }
        create("pro") {
            dimension = "version"
            applicationIdSuffix = ".pro"
            versionNameSuffix = "-Pro版"
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // 使用正式版签名
            signingConfig = signingConfigs.getByName("official")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        // 【16KB 页大小支持】Android 15+ 起系统可能以 16KB 页大小运行，
        // 此时 .so 必须按 16KB 对齐，否则加载 native 库会失败（Chaquopy 的 CPython、
        // pdfbox/commons 等预编译库都带 .so）。AGP 8.5.1+ 只有在
        // useLegacyPackaging = false（不压缩、不解压）时才会做 16KB 对齐；
        // 这里显式写死，避免以后有人改回 legacy 打包把 16KB 支持弄丢。
        jniLibs {
            useLegacyPackaging = false
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/DEPENDENCIES"
            excludes += "/META-INF/LICENSE"
            excludes += "/META-INF/LICENSE.txt"
            excludes += "/META-INF/NOTICE"
            excludes += "/META-INF/NOTICE.txt"
            excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
            excludes += "org/apache/xmlbeans/impl/schema/*"
        }
    }
}

// ===== Chaquopy：内置 CPython 3.12，源码位于 src/main/python =====
// Chaquopy 15.x：项目级扩展为 ChaquopyExtension，Python 版本在 defaultConfig.version 设置
configure<com.chaquo.python.ChaquopyExtension> {
    defaultConfig {
        version = "3.12"
    }
}

dependencies {
    // 实况通知（NoticeFlow）对外 SDK：上岛能力桥接
    implementation(project(":noticeflow-sdk"))

    // ===== Chaquopy 内置真实 CPython 解释器（运行时由插件自动打包 CPython 与 src/main/python 脚本，无需 NDK） =====
    // Core
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("com.google.zxing:core:3.5.2")
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    // Wear OS 手表版：经蓝牙（Wearable Data Layer）与手表配对、消息与数据同步
    implementation("com.google.android.gms:play-services-wearable:18.2.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-process:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")

    // Compose BOM
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.foundation:foundation")

    // Navigation
    implementation("androidx.navigation:navigation-compose:2.8.4")

    // Room
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // DataStore
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // Coil (image loading)
    implementation("io.coil-kt:coil-compose:2.7.0")

    // Accompanist (permissions, etc.)
    implementation("com.google.accompanist:accompanist-permissions:0.36.0")

    // ===== BiliPai UI & Animation Libraries =====
    // Haze - iOS 风格磨砂玻璃效果 (参考 BiliPai)
    implementation("dev.chrisbanes.haze:haze:1.0.0")

    // Lottie Compose - 矢量动画 (参考 BiliPai)
    implementation("com.airbnb.android:lottie-compose:6.5.2")

    // Orbital - 共享元素转场动画 (参考 BiliPai)
    implementation("com.github.skydoves:orbital:0.4.0")

    // Compose Shimmer - 闪烁加载效果 (参考 BiliPai)
    implementation("com.valentinilk.shimmer:compose-shimmer:1.3.1")

    // ===== 文档处理第三方库 =====
    // Apache POI - DOC/DOCX/XLS/XLSX/PPT/PPTX 解析
    implementation("org.apache.poi:poi:5.2.5")
    implementation("org.apache.poi:poi-ooxml:5.2.5")
    implementation("org.apache.poi:poi-ooxml-lite:5.2.5")
    implementation("org.apache.poi:poi-scratchpad:5.2.5")

    // XML 处理（POI 依赖）
    implementation("xerces:xercesImpl:2.12.2")
    implementation("xalan:xalan:2.7.3")

    // 图片取色/调色板
    implementation("androidx.palette:palette-ktx:1.0.0")

    // 压缩文件处理（支持 iWork 等格式）
    implementation("org.apache.commons:commons-compress:1.26.1")

    // ML Kit - text recognition (Chinese supported)
    implementation("com.google.mlkit:text-recognition:16.0.0")
    implementation("com.google.mlkit:text-recognition-chinese:16.0.0")

    // CameraX - 应用内文档扫描
    implementation("androidx.camera:camera-core:1.4.2")
    implementation("androidx.camera:camera-camera2:1.4.2")
    implementation("androidx.camera:camera-lifecycle:1.4.2")
    implementation("androidx.camera:camera-view:1.4.2")

    // BouncyCastle - 无线调试 ADB 配对密码学 (HKDF/证书/X.509)
    // 使用 jdk15to18 Android 兼容分支并对齐工程内既有 1.72 版本，避免重复类
    implementation("org.bouncycastle:bcprov-jdk15to18:1.72")
    implementation("org.bouncycastle:bcpkix-jdk15to18:1.72")

    // SPAKE2 纯 Java 实现（与 BoringSSL/AOSP adbd 兼容，用于无线调试配对），LGPL-3.0
    implementation("com.github.muntashirakon.spake2-java:spake2-java:2.2.1")

    // Conscrypt 官方库 - TLS1.3 Exporter Keying Material 导出。
    // Android 14/15/16 起系统隐藏 API com.android.org.conscrypt.Conscrypt.exportKeyingMaterial 已失效，
    // 改用本库公开的 org.conscrypt.ExportingKeyManager 接口导出配对密钥材料。
    implementation("org.conscrypt:conscrypt-android:2.5.2")

    // Shizuku 官方 SDK：通过 Shizuku 服务完成授权与系统级调用（替代此前无法生效的反射探测）
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")

    // ===== 新增开源库集成 =====
    // MMKV - 腾讯高性能键值存储（替代 SharedPreferences）
    implementation("com.tencent:mmkv:1.3.9")

    // AndroidUtilCode - Blankj 工具类库（常用工具方法）
    implementation("com.blankj:utilcodex:1.31.1")

    // Coil SVG 支持
    implementation("io.coil-kt:coil-svg:2.7.0")

    // Coil GIF 支持
    implementation("io.coil-kt:coil-gif:2.7.0")

    // ===== 高级文档处理专业库 =====
    // iText 7 Core - PDF文档读写/文本提取/转换
    implementation("com.itextpdf:itext7-core:8.0.3")

    // PDFBox Android - PDF文本提取（Android兼容版本）
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")

    // Apache Commons IO - 文件操作工具
    implementation("commons-io:commons-io:2.15.1")

    // Jsoup - HTML解析
    implementation("org.jsoup:jsoup:1.17.2")

    // Gson - JSON解析
    implementation("com.google.code.gson:gson:2.10.1")

    // PrintHelper - 打印支持
    implementation("androidx.print:print:1.0.0")

    // Testing
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.10.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
