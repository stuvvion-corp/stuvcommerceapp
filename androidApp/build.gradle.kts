plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

// URLs por ambiente: -Pstuvcommerce.<env>.managementUrl / commerceUrl (o ~/.gradle/gradle.properties). Nunca en el repo.
fun envProp(env: String, name: String, default: String = ""): String = (findProperty("stuvcommerce.$env.$name") as String?) ?: default

android {
    namespace = "org.stuvvion.commerce.app.android"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "org.stuvvion.commerce"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = (findProperty("stuvcommerce.versionCode") as String?)?.toInt() ?: 1
        versionName = (findProperty("stuvcommerce.versionName") as String?) ?: "1.0.0"
    }
    buildFeatures { buildConfig = true }

    flavorDimensions += "env"
    productFlavors {
        // dev: 10.0.2.2 es el host desde el emulador. prod: direcciones públicas; se pueden cambiar por propiedades de Gradle.
        create("dev") {
            dimension = "env"
            applicationIdSuffix = ".dev"
            buildConfigField("String", "MANAGEMENT_URL", "\"${envProp("dev", "managementUrl", "http://10.0.2.2:8080")}\"")
            buildConfigField("String", "COMMERCE_URL", "\"${envProp("dev", "commerceUrl", "http://10.0.2.2:8081")}\"")
        }
        create("prod") {
            dimension = "env"
            buildConfigField("String", "MANAGEMENT_URL", "\"${envProp("prod", "managementUrl", "https://api.stuvvion.com")}\"")
            buildConfigField("String", "COMMERCE_URL", "\"${envProp("prod", "commerceUrl", "https://shop.stuvvion.com")}\"")
        }
    }
    buildTypes { release { isMinifyEnabled = false } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(project(":sharedUI"))
    implementation(libs.androidx.activity.compose)
}
