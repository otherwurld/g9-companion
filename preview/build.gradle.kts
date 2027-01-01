// Draws the app's real screens to PNG on any computer, without the Android SDK.
//   gradle -p preview run --args="out-folder"
plugins {
    kotlin("jvm") version "2.0.21"
    kotlin("plugin.compose") version "2.0.21"
    application
}
repositories { mavenCentral() }
kotlin.sourceSets.main {
    kotlin.srcDir("../protocol/src/main/kotlin")
    kotlin.srcDir("../app/src/main/kotlin/com/otherwurld/g9/ui")
}
dependencies {
    implementation("org.jetbrains.compose.desktop:desktop-jvm-linux-x64:1.5.12")
}
application { mainClass.set("PreviewKt") }
