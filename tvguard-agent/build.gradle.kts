plugins {
    id("com.android.library")
}

val aerialLocalDir: File by rootProject.extra

android {
    namespace = "com.example.tvguard"
    compileSdk = 36

    defaultConfig {
        minSdk = 21
    }

    sourceSets["main"].assets.srcDir(aerialLocalDir.resolve("tvguard-assets"))
}

dependencies {
    implementation("org.java-websocket:Java-WebSocket:1.4.1")
    implementation("org.slf4j:slf4j-api:1.7.36")
    runtimeOnly("org.slf4j:slf4j-nop:1.7.36")
}
