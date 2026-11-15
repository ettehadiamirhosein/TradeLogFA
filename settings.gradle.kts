pluginManagement {
    repositories {
        maven {
            name = "GoogleRedirector"
            url = uri("https://redirector.gvt1.com/edgedl/android/maven2/")
        }
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven {
            name = "GoogleRedirector"
            url = uri("https://redirector.gvt1.com/edgedl/android/maven2/")
        }
        google()
        mavenCentral()
    }
}

rootProject.name = "TradeLogFA"
include(":app")
