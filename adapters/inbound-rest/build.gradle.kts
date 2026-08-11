plugins {
    kotlin("jvm")
    kotlin("plugin.spring")
    id("org.springframework.boot")
    id("io.spring.dependency-management")
}

dependencies {
    implementation(project(":usecase"))
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("com.yandex.divkit.kotlin-json-builder:divan-dsl:32.45.0")
    implementation("tools.jackson.module:jackson-module-kotlin")
    testImplementation(kotlin("test"))
}