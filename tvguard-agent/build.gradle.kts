plugins {
    id("com.android.library")
}

android {
    namespace = "com.example.tvguard"
    compileSdk = 36

    defaultConfig {
        minSdk = 21
    }

    sourceSets["main"].apply {
        java.srcDir("../../tvguard/agent/src")
        res.srcDir("../../tvguard/agent/res")
    }
}

dependencies {
    implementation(files(
        "../../tvguard/agent/libs/Java-WebSocket-1.4.1.jar",
        "../../tvguard/agent/libs/slf4j-api-1.7.36.jar",
        "../../tvguard/agent/libs/slf4j-nop-1.7.36.jar",
    ))
}
