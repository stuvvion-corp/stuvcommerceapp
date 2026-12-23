import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

dependencies {
    implementation(project(":sharedUI"))
    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.java.keyring)
    testImplementation(libs.kotlin.testJunit)
}

// Mismas propiedades que Android: -Pstuvcommerce.env=dev|prod, -Pstuvcommerce.<env>.managementUrl y -Pstuvcommerce.<env>.commerceUrl.
// Quedan dentro del instalador; son URLs públicas, nunca secretos.
val appEnv = (findProperty("stuvcommerce.env") as String?) ?: "dev"
fun envUrl(name: String, dev: String, prod: String): String =
    (findProperty("stuvcommerce.$appEnv.$name") as String?) ?: if (appEnv == "dev") dev else prod
val managementUrl = envUrl("managementUrl", "http://localhost:8080", "https://api.stuvvion.com")
val commerceUrl = envUrl("commerceUrl", "http://localhost:8081", "https://shop.stuvvion.com")

compose.desktop {
    application {
        mainClass = "org.stuvvion.commerce.app.desktop.MainKt"
        jvmArgs("-Dstuvcommerce.managementUrl=$managementUrl", "-Dstuvcommerce.commerceUrl=$commerceUrl")
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Dmg, TargetFormat.Deb)
            packageName = "StuvCommerce"
            packageVersion = (findProperty("stuvcommerce.versionName") as String?) ?: "1.0.0"
            description = "StuvCommerce"
            vendor = "STUVVION"
            // jdk.crypto.ec: TLS con curvas elípticas. jdk.unsupported y java.management: Compose y la biblioteca del llavero.
            modules("java.logging", "java.management", "java.naming", "java.sql", "jdk.crypto.ec", "jdk.unsupported")
            windows {
                iconFile.set(file("icons/icon.ico"))
                menuGroup = "STUVVION"
                shortcut = true
                dirChooser = true
                perUserInstall = true // no pide permisos de administrador
                upgradeUuid = "2a4fce66-f17a-4f71-aa84-2bc6983fb78d" // no cambiar: así una versión nueva reemplaza a la anterior
            }
            macOS {
                iconFile.set(file("icons/icon.icns"))
                bundleID = "org.stuvvion.commerce"
                // Firma y notarización: -Pcompose.desktop.mac.sign=true y -Pcompose.desktop.mac.signing.identity=…
            }
            linux { iconFile.set(file("icons/icon.png")) }
        }
    }
}
