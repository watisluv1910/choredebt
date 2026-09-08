import java.io.ByteArrayInputStream
import java.io.File

plugins {
	kotlin("jvm") version "2.2.20"
    kotlin("plugin.spring") version "2.2.20" apply false
	id("org.springframework.boot") version "4.0.3" apply false
	id("io.spring.dependency-management") version "1.1.7" apply false
    kotlin("plugin.jpa") version "2.2.20" apply false
}

fun loadDotEnv(file: File): Map<String, String> {
    if (!file.isFile) return emptyMap()
    val home = System.getProperty("user.home")
    return file.readLines().mapNotNull { raw ->
        val line = raw.trim()
        if (line.isEmpty() || line.startsWith("#")) return@mapNotNull null
        val eq = line.indexOf('=')
        if (eq <= 0) return@mapNotNull null
        val key = line.substring(0, eq).trim()
        var value = line.substring(eq + 1).trim()
        if (value.length >= 2 &&
            ((value.startsWith("\"") && value.endsWith("\"")) ||
                (value.startsWith("'") && value.endsWith("'")))
        ) {
            value = value.substring(1, value.length - 1)
        }
        value = value.replace("\${HOME}", home).replace("\$HOME", home)
        if (value == "~" || value.startsWith("~/")) {
            value = home + value.substring(1)
        }
        key to value
    }.toMap()
}

fun dockerSetting(name: String, default: String) =
    providers.environmentVariable(name)
        .orElse(providers.provider { loadDotEnv(file(".env"))[name] ?: default })

val dockerExecutable = dockerSetting("DOCKER", "docker")
val dockerImage = dockerSetting("CHOREDEBT_IMAGE", "watisluv/choredebt")
val dockerImageTag = dockerSetting("CHOREDEBT_IMAGE_TAG", "latest")
val dockerPlatform = dockerSetting("DOCKER_PLATFORM", "linux/amd64")
val dockerPlatforms = dockerSetting("DOCKER_PLATFORMS", "linux/amd64,linux/arm64")
val dockerRegistry = providers.environmentVariable("DOCKER_REGISTRY").orElse("docker.io")
val dockerUsername = providers.environmentVariable("DOCKER_USERNAME")
val dockerPassword = providers.environmentVariable("DOCKER_PASSWORD")

fun dockerImageReferences(): List<String> {
    val repository = dockerImage.get().trim()
    val deploymentTag = dockerImageTag.get().trim()
    require(repository.isNotEmpty()) { "CHOREDEBT_IMAGE must not be blank" }
    require(deploymentTag.isNotEmpty()) { "CHOREDEBT_IMAGE_TAG must not be blank" }
    return listOf(
        "$repository:$deploymentTag",
        "$repository:${project.version}",
    ).distinct()
}

fun Exec.configureDockerBuild(output: String, platforms: Provider<String>) {
    group = "publishing"
    dependsOn(":bootstrap:bootJar")
    workingDir = rootDir
    inputs.file(layout.projectDirectory.file("Dockerfile"))
    inputs.file(layout.projectDirectory.file("bootstrap/build/libs/bootstrap.jar"))

    doFirst {
        loadDotEnv(file(".env")).forEach { (key, value) -> environment(key, value) }
        val arguments = mutableListOf(
            dockerExecutable.get(),
            "buildx",
            "build",
            "--pull",
            "--platform",
            platforms.get(),
            "--file",
            file("Dockerfile").absolutePath,
            "--build-arg",
            "APP_VERSION=${project.version}",
        )
        dockerImageReferences().forEach {
            arguments += listOf("--tag", it)
        }
        arguments += output
        arguments += rootDir.absolutePath
        commandLine(arguments)
    }
}

tasks.register("ensureLocalEnv") {
    group = "application"
    description = "Create .env.local from env.local.example if it is missing"
    doLast {
        val dest = file(".env.local")
        if (!dest.exists()) {
            file("env.local.example").copyTo(dest)
        }
    }
}

tasks.register("ensureDotEnv") {
    group = "application"
    description = "Create .env from .env.example if it is missing"
    doLast {
        val dest = file(".env")
        if (!dest.exists()) {
            file(".env.example").copyTo(dest)
        }
    }
}

tasks.register<Exec>("startLocalPostgres") {
    group = "application"
    description = "Start Postgres for the local profile"
    dependsOn("ensureLocalEnv", "ensureDotEnv")
    commandLine("docker", "compose")
    doFirst {
        val fileEnv = loadDotEnv(file(".env"))
        setOf("DOCKER_HOST", "DOCKER_CONFIG").forEach { key ->
            fileEnv[key]?.takeIf { it.isNotBlank() }?.let { environment(key, it) }
        }
        environment("AUTH_JWT_SECRET", "local-compose-validation-only")
        val docker = fileEnv["DOCKER"] ?: "docker"
        val dockerFile = File(docker)
        if (dockerFile.isAbsolute) {
            dockerFile.parent?.let { dir ->
                environment("PATH", dir + File.pathSeparator + (System.getenv("PATH") ?: ""))
            }
        }
        commandLine(
            docker, "compose",
            "-p", "choredebt-local",
            "--env-file", ".env.local",
            "up", "-d", "postgres",
        )
    }
}

tasks.register("local") {
    group = "application"
    description = "Start local Postgres and run the app with Spring profile local"
    dependsOn("startLocalPostgres")
    finalizedBy(":bootstrap:bootRunLocal")
}

val dockerLogin by tasks.registering(Exec::class) {
    group = "publishing"
    description = "Log in to the Docker registry when CI credentials are provided"

    onlyIf {
        val hasUsername = !dockerUsername.orNull.isNullOrBlank()
        val hasPassword = !dockerPassword.orNull.isNullOrBlank()
        require(hasUsername == hasPassword) {
            "DOCKER_USERNAME and DOCKER_PASSWORD must be provided together"
        }
        hasUsername
    }

    doFirst {
        loadDotEnv(file(".env")).forEach { (key, value) -> environment(key, value) }
        standardInput = ByteArrayInputStream("${dockerPassword.get()}\n".toByteArray())
        commandLine(
            dockerExecutable.get(),
            "login",
            dockerRegistry.get(),
            "--username",
            dockerUsername.get(),
            "--password-stdin",
        )
    }
}

val dockerBuild by tasks.registering(Exec::class) {
    description = "Build and load the ChoreDebt image for one platform"
    configureDockerBuild("--load", dockerPlatform)
}

val dockerPush by tasks.registering(Exec::class) {
    description = "Build and push the multi-platform ChoreDebt image"
    dependsOn(dockerLogin)
    dependsOn(subprojects.map { "${it.path}:check" })
    configureDockerBuild("--push", dockerPlatforms)
}

tasks.register("deploy") {
    group = "publishing"
    description = "Verify ChoreDebt and publish its Docker image"
    dependsOn(dockerPush)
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
        systemProperty("spring.profiles.active", "test")
    }

    val libraryModule = name != "bootstrap"
    pluginManager.withPlugin("org.springframework.boot") {
        if (libraryModule) {
            tasks.named<org.springframework.boot.gradle.tasks.bundling.BootJar>("bootJar") {
                enabled = false
            }
            tasks.named<Jar>("jar") {
                enabled = true
            }
        }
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