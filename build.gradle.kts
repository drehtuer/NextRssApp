plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
}

// Runs the unit tests of every module and writes their line and branch coverage as JaCoCo XML, the input of the
// SonarCloud analysis (sonar.coverage.jacoco.xmlReportPaths). See design.md §14.
//   domain/build/reports/jacoco/test/jacocoTestReport.xml
//   nextcloud/build/reports/jacoco/test/jacocoTestReport.xml
//   data/build/reports/coverage/test/debug/report.xml
//   app/build/reports/coverage/test/debug/report.xml
tasks.register("coverageReports") {
    group = "verification"
    description = "Runs the unit tests of all modules and writes their coverage reports."
    dependsOn(
        ":domain:jacocoTestReport",
        ":nextcloud:jacocoTestReport",
        ":data:createDebugUnitTestCoverageReport",
        ":app:createDebugUnitTestCoverageReport",
    )
}
