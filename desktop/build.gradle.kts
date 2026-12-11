import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.0.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
    id("org.jetbrains.compose") version "1.7.3"
}

group = "com.example.eventtimer"
version = "1.1.0"

kotlin {
    jvmToolchain(17)
}

dependencies {
    // واجهة سطح المكتب + مكتبة المواد
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    // نفس صيغة JSON اللي التطبيق الأندرويد بيستخدمها، عشان النسخ الاحتياطية تتبادل بينهم
    implementation("org.json:json:20240303")
    // تشغيل نغمات mp3 من ملفات المستخدم
    implementation("com.googlecode.soundlibs:mp3spi:1.9.5.4")
}

compose.desktop {
    application {
        mainClass = "com.example.eventtimer.MainKt"

        jvmArgs += listOf("-Xmx512m", "-Dfile.encoding=UTF-8")

        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = "EventTimer"
            packageVersion = "1.1.0"
            description = "Event Timer - countdown timers for game events"
            vendor = "Event Timer"
            copyright = "(c) 2026 Event Timer"
            windows {
                menu = true
                shortcut = true
                perUserInstall = true
                dirChooser = false
                upgradeUuid = "6f3a1c9e-2b7e-4f2a-9c31-8d5b7a4e2f10"
                iconFile.set(project.file("icons/app.ico"))
            }
        }
    }
}

tasks.register("printRuntimeClasspath") {
    doLast { println("CP=" + configurations.runtimeClasspath.get().asPath) }
}
