pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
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

rootProject.name = "My Application"

val localPropsFile = file("local.properties")
val localSdkDir = if (localPropsFile.isFile) {
    java.util.Properties().apply {
        localPropsFile.inputStream().use { load(it) }
    }.getProperty("sdk.dir")?.takeIf { it.isNotBlank() }
} else {
    null
}
val envSdkDir = System.getenv("ANDROID_HOME")?.takeIf { it.isNotBlank() }
    ?: System.getenv("ANDROID_SDK_ROOT")?.takeIf { it.isNotBlank() }

val hasValidAndroidSdk = when {
    localSdkDir != null -> java.io.File(localSdkDir).isDirectory
    envSdkDir != null -> java.io.File(envSdkDir).isDirectory
    else -> false
}
val explicitlyRequestsApp = gradle.startParameter.taskNames.any {
    it == "app" || it.startsWith(":app") || it.startsWith("app:")
}
val skipAndroid = providers.gradleProperty("skipAndroid").orNull?.toBoolean() == true

if (!skipAndroid && (hasValidAndroidSdk || explicitlyRequestsApp)) {
    include(":app")
}
include(":relay")
