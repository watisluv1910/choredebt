import org.springframework.boot.gradle.tasks.bundling.BootJar

plugins {
    kotlin("jvm")
    kotlin("plugin.spring")
    id("org.springframework.boot")
    id("io.spring.dependency-management")
}

dependencies {
    implementation("org.hibernate.validator:hibernate-validator:9.1.0.Final")
    implementation(project(":adapters:inbound-rest"))
    implementation(project(":adapters:outbound-db"))
    implementation(project(":adapters:inbound-tg"))
    implementation(project(":usecase"))
    implementation(project(":domain"))
    implementation("org.springframework.boot:spring-boot-starter")
    implementation("org.jetbrains.kotlin:kotlin-reflect")
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit5")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.getByName<BootJar>("bootJar") {
    archiveFileName.set("bootstrap.jar")
}
