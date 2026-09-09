import org.gradle.api.tasks.SourceSetContainer
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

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
        value = value.replace("\${HOME}", home).replace($$"$HOME", home)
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
val dockerWorkerImage = dockerSetting("CHOREDEBT_WORKER_IMAGE", "watisluv/choredebt-worker")
val dockerImageTag = dockerSetting("CHOREDEBT_IMAGE_TAG", "latest")
val dockerPlatform = dockerSetting("DOCKER_PLATFORM", "linux/amd64")
val dockerPlatforms = dockerSetting("DOCKER_PLATFORMS", "linux/amd64,linux/arm64")
val dockerRegistry = providers.environmentVariable("DOCKER_REGISTRY").orElse("docker.io")
val dockerUsername = providers.environmentVariable("DOCKER_USERNAME")
val dockerPassword = providers.environmentVariable("DOCKER_PASSWORD")

fun dockerImageReferences(image: Provider<String> = dockerImage): List<String> {
    val repository = image.get().trim()
    val deploymentTag = dockerImageTag.get().trim()

    require(repository.isNotEmpty()) { "Docker image repository must not be blank" }
    require(deploymentTag.isNotEmpty()) { "CHOREDEBT_IMAGE_TAG must not be blank" }

    return listOf(
        "$repository:$deploymentTag",
        "$repository:${project.version}",
    ).distinct()
}

fun Exec.configureDockerBuild(
    output: String,
    platforms: Provider<String>,
    bootJarTask: String,
    jarRelativePath: String,
    dockerfile: String,
    imageRefs: () -> List<String>,
) {
    group = "publishing"
    dependsOn(bootJarTask)
    workingDir = rootDir
    inputs.file(layout.projectDirectory.file(dockerfile))
    inputs.file(layout.projectDirectory.file(jarRelativePath))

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
            file(dockerfile).absolutePath,
            "--build-arg",
            "APP_VERSION=${project.version}",
            "--build-arg",
            "APP_JAR=$jarRelativePath",
        )
        imageRefs().forEach {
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

fun Project.mainRuntimeClasspath(): FileCollection =
    extensions.getByType(SourceSetContainer::class.java).named("main").get().runtimeClasspath

val localRuntimeClasspathFileName = "local-runtime.classpath"

fun startLocalProcess(
    javaExecutable: String,
    workingDir: File,
    classpath: String,
    mainClass: String,
    label: String,
    logger: Logger,
): Process {
    val process = ProcessBuilder(
        javaExecutable,
        "-Dspring.profiles.active=local",
        "-cp",
        classpath,
        mainClass,
    ).directory(workingDir).start()
    fun relay(stream: java.io.InputStream, error: Boolean) {
        thread(isDaemon = true, name = "$label-log") {
            stream.bufferedReader().forEachLine { line ->
                if (error) logger.error("[$label] $line") else logger.lifecycle("[$label] $line")
            }
        }
    }
    relay(process.inputStream, error = false)
    relay(process.errorStream, error = true)
    return process
}

fun stopLocalProcess(process: Process) {
    process.destroy()
    if (!process.waitFor(10, TimeUnit.SECONDS)) {
        process.destroyForcibly()
        process.waitFor(5, TimeUnit.SECONDS)
    }
}

val localJavaLauncher = javaToolchains.launcherFor {
    languageVersion.set(JavaLanguageVersion.of(21))
}

tasks.register("local") {
    group = "application"
    description = "Start local Postgres, then one web process and one worker process"
    dependsOn("startLocalPostgres", ":web:writeLocalClasspath", ":worker:writeLocalClasspath")
    outputs.upToDateWhen { false }
    notCompatibleWithConfigurationCache("Starts long-running web and worker processes")
    doLast {
        val javaExecutable = localJavaLauncher.get().executablePath.asFile.absolutePath
        val processes = mutableListOf<Pair<String, Process>>()
        try {
            processes += "worker" to startLocalProcess(
                javaExecutable,
                project.rootDir,
                file("worker/build/$localRuntimeClasspathFileName").readText(),
                "tk.vhhg.choredebt.ChoredebtWorkerApplicationKt",
                "worker",
                logger,
            )
            processes += "web" to startLocalProcess(
                javaExecutable,
                project.rootDir,
                file("web/build/$localRuntimeClasspathFileName").readText(),
                "tk.vhhg.choredebt.ChoredebtWebApplicationKt",
                "web",
                logger,
            )
            logger.lifecycle("Local web and worker are running. Ctrl+C stops both.")
            Thread.sleep(2_000)
            val failed = processes.filterNot { it.second.isAlive }
            if (failed.isNotEmpty()) {
                throw GradleException(
                    failed.joinToString { (name, process) -> "$name exited with ${process.exitValue()}" },
                )
            }
            while (processes.all { it.second.isAlive }) {
                Thread.sleep(250)
            }
            processes.filterNot { it.second.isAlive }.forEach { (name, process) ->
                logger.error("$name exited with ${process.exitValue()}")
            }
        } finally {
            processes.asReversed().forEach { (_, process) ->
                if (process.isAlive) stopLocalProcess(process)
            }
        }
    }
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

val dockerBuildWeb by tasks.registering(Exec::class) {
    description = "Build and load the ChoreDebt web image for one platform"
    configureDockerBuild(
        "--load",
        dockerPlatform,
        ":web:bootJar",
        "web/build/libs/web.jar",
        "Dockerfile",
    ) { dockerImageReferences(dockerImage) }
}

val dockerBuildWorker by tasks.registering(Exec::class) {
    description = "Build and load the ChoreDebt worker image for one platform"
    configureDockerBuild(
        "--load",
        dockerPlatform,
        ":worker:bootJar",
        "worker/build/libs/worker.jar",
        "Dockerfile.worker",
    ) { dockerImageReferences(dockerWorkerImage) }
}

val dockerBuild by tasks.registering {
    group = "publishing"
    description = "Build and load the web and worker images for one platform"
    dependsOn(dockerBuildWeb, dockerBuildWorker)
}

val dockerPushWeb by tasks.registering(Exec::class) {
    description = "Build and push the multi-platform ChoreDebt web image"
    dependsOn(dockerLogin)
    dependsOn(subprojects.map { "${it.path}:check" })
    configureDockerBuild(
        "--push",
        dockerPlatforms,
        ":web:bootJar",
        "web/build/libs/web.jar",
        "Dockerfile",
    ) { dockerImageReferences(dockerImage) }
}

val dockerPushWorker by tasks.registering(Exec::class) {
    description = "Build and push the multi-platform ChoreDebt worker image"
    dependsOn(dockerLogin)
    dependsOn(subprojects.map { "${it.path}:check" })
    configureDockerBuild(
        "--push",
        dockerPlatforms,
        ":worker:bootJar",
        "worker/build/libs/worker.jar",
        "Dockerfile.worker",
    ) { dockerImageReferences(dockerWorkerImage) }
}

val dockerPush by tasks.registering {
    group = "publishing"
    description = "Build and push the web and worker images"
    dependsOn(dockerPushWeb, dockerPushWorker)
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

    val libraryModule = name !in setOf("web", "worker")
    pluginManager.withPlugin("org.springframework.boot") {
        if (libraryModule) {
            tasks.named<org.springframework.boot.gradle.tasks.bundling.BootJar>("bootJar") {
                enabled = false
            }
            tasks.named<Jar>("jar") {
                enabled = true
            }
        } else {
            tasks.register("writeLocalClasspath") {
                val classpath = mainRuntimeClasspath()
                val output = layout.buildDirectory.file(localRuntimeClasspathFileName)
                inputs.files(classpath)
                outputs.file(output)
                doLast {
                    output.get().asFile.writeText(classpath.asPath)
                }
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