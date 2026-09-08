plugins {
    kotlin("jvm")
    kotlin("plugin.spring")
    id("org.springframework.boot")
    id("io.spring.dependency-management")
    kotlin("plugin.jpa")
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.flywaydb:flyway-database-postgresql")
    implementation(project(":usecase"))
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.postgresql:postgresql")
    implementation("org.springframework.security:spring-security-crypto")
    implementation("com.auth0:java-jwt:4.5.1")
    implementation("org.bouncycastle:bcprov-jdk18on:1.84")
    implementation("com.yandex.divkit.kotlin-json-builder:divan-dsl:32.45.0")
    testImplementation(kotlin("test"))
    testImplementation(project(":test-support"))
    testImplementation("org.springframework.boot:spring-boot-starter-data-jpa-test")
    testImplementation("org.jetbrains.kotlin:kotlin-reflect:2.2.20")
}
