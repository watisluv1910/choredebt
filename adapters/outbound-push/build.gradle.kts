plugins {
    kotlin("jvm")
    kotlin("plugin.spring")
    id("org.springframework.boot")
    id("io.spring.dependency-management")
}

dependencies {
    implementation(project(":usecase"))
    implementation("org.springframework.boot:spring-boot-starter")
    implementation("tools.jackson.module:jackson-module-kotlin")
    implementation("com.interaso:webpush:1.3.0")
    testImplementation(kotlin("test"))
}
