import java.net.URI
import java.util.Properties
import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import com.google.gms.googleservices.GoogleServicesTask

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

val supabaseProperties = providers.fileContents(rootProject.layout.projectDirectory.file("supabase.properties"))
    .asText.map { text -> Properties().apply { text.reader().use { load(it) } } }

fun supabaseSetting(name: String): String = providers.environmentVariable(name)
    .orElse(supabaseProperties.map { it.getProperty(name, "") })
    .getOrElse("")
    .trim()

val supabaseUrl = supabaseSetting("SUPABASE_URL").trimEnd('/')
val supabasePublishableKey = supabaseSetting("SUPABASE_PUBLISHABLE_KEY")
val googleWebClientId = supabaseSetting("SUPABASE_GOOGLE_WEB_CLIENT_ID")
require(supabaseUrl.isEmpty() == supabasePublishableKey.isEmpty()) {
    "Set both SUPABASE_URL and SUPABASE_PUBLISHABLE_KEY, or leave both unset for a local-only build."
}
if (supabaseUrl.isNotEmpty()) {
    val origin = runCatching { URI(supabaseUrl) }.getOrNull()
    require(
        origin != null && origin.scheme == "https" && origin.host != null && origin.userInfo == null &&
            origin.rawPath.isNullOrEmpty() && origin.rawQuery == null && origin.rawFragment == null,
    ) { "SUPABASE_URL must be the HTTPS project origin, without a service path such as /rest/v1/." }
    require(Regex("sb_publishable_[A-Za-z0-9_-]+").matches(supabasePublishableKey)) {
        "SUPABASE_PUBLISHABLE_KEY must be a Supabase publishable client key (sb_publishable_...)."
    }
}
require(googleWebClientId.isEmpty() || Regex("[A-Za-z0-9_-]+\\.apps\\.googleusercontent\\.com").matches(googleWebClientId)) {
    "SUPABASE_GOOGLE_WEB_CLIENT_ID must be a Google OAuth Web Client ID."
}

if (file("google-services.json").isFile) {
    apply(plugin = "com.google.gms.google-services")
    androidComponents {
        onVariants(selector().withBuildType("qa")) {
            tasks.named<GoogleServicesTask>("processQaGoogleServices") {
                googleServicesJsonFiles.set(emptyList())
                missingGoogleServicesStrategy.set(MissingGoogleServicesStrategy.IGNORE)
                outputs.upToDateWhen { !outputDirectory.get().asFile.exists() }
                doLast {
                    check(outputDirectory.get().asFile.deleteRecursively()) {
                        "Could not clear generated Google Services resources for QA."
                    }
                }
            }
        }
    }
}

android {
    namespace = "com.tradelogfa"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.tradelogfa"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "SUPABASE_URL", "\"$supabaseUrl\"")
        buildConfigField("String", "SUPABASE_PUBLISHABLE_KEY", "\"$supabasePublishableKey\"")
        buildConfigField("String", "SUPABASE_GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")
        resValue("bool", "debug_account_mode_enabled", "true")
    }

    buildTypes {
        create("qa") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".qa"
            versionNameSuffix = "-qa"
            buildConfigField("String", "SUPABASE_URL", "\"\"")
            buildConfigField("String", "SUPABASE_PUBLISHABLE_KEY", "\"\"")
            buildConfigField("String", "SUPABASE_GOOGLE_WEB_CLIENT_ID", "\"\"")
            matchingFallbacks += "debug"
            resValue("bool", "debug_account_mode_enabled", "false")
        }
        release {
            isMinifyEnabled = false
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
        buildConfig = true
        compose = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    // Room and test versions are pinned but have not been resolved in this environment.
    val roomVersion = "2.7.1"
    val credentialsVersion = "1.5.0"
    val coroutinesVersion = "1.10.2"
    // Supabase 3.1.4 targets Kotlin 2.1.x and is built against Ktor 3.1.2.
    val supabaseVersion = "3.1.4"
    val ktorVersion = "3.1.2"

    implementation(platform("androidx.compose:compose-bom:2025.05.01"))
    implementation(platform("io.github.jan-tennert.supabase:bom:$supabaseVersion"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.credentials:credentials:$credentialsVersion")
    implementation("androidx.credentials:credentials-play-services-auth:$credentialsVersion")
    implementation("androidx.fragment:fragment:1.5.7")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("androidx.room:room-ktx:$roomVersion")
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("io.github.jan-tennert.supabase:auth-kt")
    implementation("io.github.jan-tennert.supabase:postgrest-kt")
    implementation("io.github.jan-tennert.supabase:storage-kt")
    implementation("io.ktor:ktor-client-okhttp:$ktorVersion")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:$coroutinesVersion")

    ksp("androidx.room:room-compiler:$roomVersion")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("io.ktor:ktor-client-mock:$ktorVersion")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:$coroutinesVersion")

    androidTestImplementation("androidx.room:room-testing:$roomVersion")
    androidTestImplementation("androidx.test:core-ktx:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:$coroutinesVersion")
}
