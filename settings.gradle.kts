pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io") {
            content {
                includeGroupByRegex("com\\.github.*")
            }
        }
    }
}

val localProperties = java.util.Properties().apply {
    val file = file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

localProperties.getProperty("luna.dir")?.let { lunaDir ->
    includeBuild(lunaDir) {
        dependencySubstitution {
            substitute(module("com.github.kylecorry31:luna")).using(project(":"))
        }
    }
}

rootProject.name = "Andromeda"
include(":haptics")
include(":notify")
include(":sense")
include(":torch")
include(":qr")
include(":core")
include(":sms")
include(":canvas")
include(":xml")
include(":sound")
include(":gpx")
include(":preferences")
include(":files")
include(":clipboard")
include(":permissions")
include(":background")
include(":camera")
include(":connection")
include(":speech")
include(":battery")
include(":compression")
include(":json")
include(":markdown")
include(":signal")
include(":fragments")
include(":list")
include(":alerts")
include(":pickers")
include(":forms")
include(":csv")
include(":pdf")
include(":wkt")
include(":exceptions")
include(":print")
include(":tensorflow")
include(":views")
include(":widgets")
include(":bitmaps")
include(":ipc")
include(":net")
include(":geojson")
