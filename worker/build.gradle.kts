import org.springframework.boot.gradle.tasks.bundling.BootJar
import org.springframework.boot.gradle.tasks.run.BootRun

plugins {
    kotlin("jvm")
    kotlin("plugin.spring")
    id("org.springframework.boot")
    id("io.spring.dependency-management")
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation(project(":adapters:inbound-tg"))
    implementation(project(":adapters:outbound-db"))
    implementation(project(":adapters:outbound-push"))
    implementation(project(":usecase"))
    implementation(project(":domain"))
    implementation("org.springframework.boot:spring-boot-starter")
    implementation("org.jetbrains.kotlin:kotlin-reflect")
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit5")
    testImplementation(project(":test-support"))
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.getByName<BootJar>("bootJar") {
    archiveFileName.set("worker.jar")
}

tasks.register<BootRun>("bootRunLocal") {
    group = "application"
    description = "Run the worker with the local Spring profile"
    workingDir = rootProject.projectDir
    systemProperty("spring.profiles.active", "local")
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("tk.vhhg.choredebt.ChoredebtWorkerApplicationKt")
}
