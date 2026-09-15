plugins {
    id("dsgl-jvm-publish.conventions")
    id("dsgl-linter.conventions")
    id("dsgl-static-analysis.conventions")
}

val kotlinVersion: String = providers.gradleProperty("kotlinVersion").get()

dependencies {
    compileOnly("org.jetbrains.kotlin:kotlin-compiler-embeddable:$kotlinVersion")
    // The test rig drives that same compiler in-process against source snippets, with this plugin on its
    // plugin classpath, so the transform is verified end to end without depending on `:core`.
    testImplementation("org.jetbrains.kotlin:kotlin-compiler-embeddable:$kotlinVersion")
    testImplementation(kotlin("test-junit"))
    testImplementation(kotlin("test"))
}
