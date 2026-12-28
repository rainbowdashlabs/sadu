plugins {
    id("sadu.java-conventions")
    id("sadu.publishing-conventions")
}

description = "SADU module to map rows onto records and beans with Jackson."

dependencies {
    api(project(":sadu-mapper"))
    api(libs.jackson.databind)

    testImplementation(project(":sadu-queries"))
    testImplementation(project(":sadu-datasource"))
    testImplementation(project(":sadu-postgresql"))
    testImplementation(project(":sadu-mariadb"))
    testImplementation(project(":sadu-mysql"))
    testImplementation(project(":sadu-sqlite"))
    testImplementation(libs.bundles.database.postgresql)
    testImplementation(libs.bundles.database.mariadb)
    testImplementation(libs.bundles.database.mysql)
    testImplementation(libs.driver.sqlite)
}

tasks.test {
    systemProperty("user.timezone", "UTC")
    systemProperty("sadu.expectedZone", "UTC")
}

val testInOtherZone by tasks.registering(Test::class) {
    description = "Runs the tests with the JVM in a zone far from UTC."
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform()
    systemProperty("user.timezone", "Pacific/Chatham")
    systemProperty("sadu.expectedZone", "Pacific/Chatham")
}

tasks.check {
    dependsOn(testInOtherZone)
}
