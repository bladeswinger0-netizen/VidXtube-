import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.OutputDirectory

plugins { id("com.android.library") }

android {
    namespace = "app.vidxtube.core.sabr"
    compileSdk = 37
    compileSdkMinor = 1
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:network"))
    implementation(libs.serialization.json)
    implementation("androidx.media3:media3-common:1.11.1")
    implementation("androidx.media3:media3-datasource:1.11.1")
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.annotation:annotation:1.9.1")
    implementation(libs.okhttp)
    implementation(libs.coroutines.android)
    testImplementation(libs.junit)
}


// Pinned, reproducible SABR protobuf generation (protocol schemas are retained with provenance).
val sabrProtoc = configurations.create("sabrProtoc")
dependencies {
    add(sabrProtoc.name, "com.google.protobuf:protoc:3.22.3:linux-x86_64@exe")
    implementation("com.google.protobuf:protobuf-javalite:3.22.3")
}

abstract class GenerateSabrProto : Exec() {
    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty
}

val protoRoot = layout.projectDirectory.dir("src/main/proto")
val generatedSabrProto = layout.buildDirectory.dir("generated/sabrProto/java")
val generateSabrProto = tasks.register<GenerateSabrProto>("generateSabrProto") {
    inputs.files(fileTree(protoRoot) { include("**/*.proto") })
    inputs.files(sabrProtoc)
    outputDirectory.set(generatedSabrProto)
    doFirst {
        val compiler = sabrProtoc.singleFile
        if (!compiler.canExecute() && !compiler.setExecutable(true)) {
            throw GradleException("Cannot execute pinned SABR protoc compiler")
        }
        val protoFiles = fileTree(protoRoot) { include("**/*.proto") }.files.sortedBy { it.path }
        val output = outputDirectory.get().asFile
        output.mkdirs()
        commandLine(
            listOf(
                compiler.absolutePath,
                "--proto_path=${protoRoot.asFile.absolutePath}",
                "--java_out=lite:${output.absolutePath}"
            ) + protoFiles.map { it.absolutePath }
        )
    }
}

// Register the generated tree with AGP itself so compile, lint and IDE variants all see it.
androidComponents {
    onVariants(selector().all()) { variant ->
        variant.sources.java?.addGeneratedSourceDirectory(generateSabrProto) { it.outputDirectory }
    }
}
