plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    `java-test-fixtures`
    jacoco
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    api(libs.kotlinx.coroutines.core)
    // EntryList and ReaderSettings are @Serializable: the navigation routes, the widget configuration and the settings
    // file carry them as JSON.
    api(libs.kotlinx.serialization.json)
    implementation(libs.jsoup)

    testImplementation(platform(libs.junit5.bom))
    testImplementation(libs.junit5.jupiter)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
    testRuntimeOnly(libs.junit5.launcher)

    // Fakes of the domain interfaces, shared by the tests of :domain, :nextcloud, :data and :app.
    testFixturesApi(libs.kotlinx.coroutines.core)
    testFixturesApi(libs.kotlin.test)
}

tasks.test {
    useJUnitPlatform()
}

jacoco {
    toolVersion = libs.versions.jacoco.get()
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        xml.required = true
        html.required = true
    }
}
