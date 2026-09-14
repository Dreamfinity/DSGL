plugins {
    id("dsgl-jvm-publish.conventions")
    id("dsgl-linter.conventions")
    id("dsgl-static-analysis.conventions")
}

val kotlinVersion: String = providers.gradleProperty("kotlinVersion").get()

dependencies {
    compileOnly("org.jetbrains.kotlin:kotlin-compiler-embeddable:$kotlinVersion")
    testImplementation(kotlin("test"))
}
