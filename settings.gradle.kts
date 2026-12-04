fun isAdapterEnabled(name: String) = providers.gradleProperty("enable$name").orNull?.toBoolean() ?: false

pluginManagement {
    includeBuild("build-logic")

    fun isAdapterEnabled(name: String) = providers.gradleProperty("enable$name").orNull?.toBoolean() ?: false

    val kotlinVersion: String by settings

    plugins {
        kotlin("jvm") version kotlinVersion
        id("org.jetbrains.kotlin.plugin.serialization") version kotlinVersion
    }

    repositories {
        maven(url = "https://maven.minecraftforge.net")
        gradlePluginPortal()
        mavenCentral()
    }

    if (isAdapterEnabled("MinecraftForge1710")) {
        includeBuild("adapters/mc-forge-1-7-10/adapter-build-logic")
    }
}

rootProject.name = "dsgl"

include(":core")
include(":dsgl-compiler-plugin")

if (isAdapterEnabled("MinecraftForge1710")) {
    include(":adapters:mc-forge-1-7-10")
    include(":adapters:mc-forge-1-7-10:demo")
}
