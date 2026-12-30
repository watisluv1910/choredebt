import org.springframework.boot.gradle.tasks.bundling.BootJar
import org.springframework.boot.gradle.tasks.run.BootRun

plugins {
    kotlin("jvm")
    kotlin("plugin.spring")
    id("org.springframework.boot")
    id("io.spring.dependency-management")
}

dependencies {
    implementation("org.hibernate.validator:hibernate-validator:9.1.0.Final")
    implementation(project(":adapters:inbound-rest"))
    implementation(project(":adapters:inbound-web"))
    implementation(project(":adapters:outbound-db"))
    implementation(project(":adapters:outbound-keycloak"))
    implementation(project(":adapters:outbound-push"))
    implementation(project(":usecase"))
    implementation(project(":domain"))
    implementation("org.springframework.boot:spring-boot-starter")
    implementation("org.jetbrains.kotlin:kotlin-reflect")
    implementation("org.postgresql:postgresql")
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit5")
    testImplementation(project(":test-support"))
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.getByName<BootJar>("bootJar") {
    archiveFileName.set("web.jar")
}

tasks.register<BootRun>("bootRunLocal") {
    group = "application"
    description = "Run the web app with the local Spring profile"
    workingDir = rootProject.projectDir
    systemProperty("spring.profiles.active", "local")
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("tk.vhhg.choredebt.ChoredebtWebApplicationKt")
}
