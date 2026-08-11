plugins {
	kotlin("jvm") version "2.2.20"
    kotlin("plugin.spring") version "2.2.20" apply false
	id("org.springframework.boot") version "4.0.3" apply false
	id("io.spring.dependency-management") version "1.1.7" apply false
    kotlin("plugin.jpa") version "2.2.20" apply false
}

tasks.register("testEnv") {
    group = "env"
    description = "Run dev environment (Postgres in Docker + Spring locally)"
    dependsOn("startPostgres")
    finalizedBy("bootRunTest")
}

tasks.register<Exec>("startPostgres") {
    commandLine(
        "docker", "compose",
        "--env-file", ".db.properties",
        "up", "-d"
    )
}

tasks.register("bootRunTest") {
    dependsOn(":bootstrap:bootRun")

    project(":bootstrap").tasks.withType<org.springframework.boot.gradle.tasks.run.BootRun> {
        systemProperty("spring.profiles.active", "test")
    }
}


subprojects {
    apply(plugin = "org.jetbrains.kotlin.jvm")
    java {
        toolchain {
            languageVersion = JavaLanguageVersion.of(21)
        }
    }

    kotlin {
        compilerOptions {
            freeCompilerArgs.addAll("-Xjsr305=strict", "-Xannotation-default-target=param-property")
        }
    }

    tasks.withType<Test> {
        useJUnitPlatform()
    }
}

allprojects {
    group = "tk.vhhg"
    version = "0.0.1-SNAPSHOT"
    description = "ChoreDebt Service"

    repositories {
        mavenCentral()
    }
}