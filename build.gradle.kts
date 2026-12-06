import java.util.Properties

plugins {
    id("com.android.application") version "8.12.0" apply false
    id("com.android.library") version "8.12.0" apply false
    id("org.jetbrains.kotlin.android") version "2.2.10" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.10" apply false
}

val localProperties = Properties()
val localPropertiesFile = layout.projectDirectory.file("local.properties")
providers.fileContents(localPropertiesFile).asText.orNull?.reader()?.use(localProperties::load)
extra["aerialLocalDir"] = file(localProperties.getProperty("aerial.localDir", "local"))
