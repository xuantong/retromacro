plugins {
    kotlin("jvm")
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}

tasks.test {
    useJUnit()
}

tasks.register<JavaExec>("guardianCatalog") {
    group = "verification"
    description = "Export the actual Android move recipes for device replay and review"
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("retromacro.core.GuardianCatalogKt")
    args(layout.buildDirectory.file("guardian-catalog.tsv").get().asFile.absolutePath)
}
