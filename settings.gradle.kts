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
    }
}

rootProject.name = "CarDialer"

include(":app")
include(":core:model")
include(":core:data")
include(":telephony:api")
include(":telephony:aosp")
include(":telephony:fyt")
include(":tools:fakefyt")
