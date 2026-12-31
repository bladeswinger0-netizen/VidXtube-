import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import javax.inject.Inject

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


// Pinned, reproducible SABR protobuf generation with configuration-cache-safe task inputs.
val sabrProtoc = configurations.create("sabrProtoc")
dependencies {
    add(sabrProtoc.name, "com.google.protobuf:protoc:3.22.3:linux-x86_64@exe")
    implementation("com.google.protobuf:protobuf-javalite:3.22.3")
}

abstract class GenerateSabrProto @Inject constructor(
    private val execOperations: ExecOperations
) : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val protoDirectory: DirectoryProperty

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val protoFiles: ConfigurableFileCollection

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val compilerFiles: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        val compiler = compilerFiles.singleFile
        if (!compiler.canExecute() && !compiler.setExecutable(true)) {
            throw GradleException("Cannot execute pinned SABR protoc compiler")
        }
        val output = outputDirectory.get().asFile
        output.mkdirs()
        val sources = protoFiles.files.sortedBy { it.absolutePath }
        execOperations.exec {
            executable(compiler.absolutePath)
            args(
                listOf(
                    "--proto_path=${protoDirectory.get().asFile.absolutePath}",
                    "--java_out=lite:${output.absolutePath}"
                ) + sources.map { it.absolutePath }
            )
        }
    }
}

val protoRoot = layout.projectDirectory.dir("src/main/proto")
val generatedSabrProto = layout.buildDirectory.dir("generated/sabrProto/java")
val generateSabrProto = tasks.register<GenerateSabrProto>("generateSabrProto") {
    protoDirectory.set(protoRoot)
    protoFiles.from(fileTree(protoRoot) { include("**/*.proto") })
    compilerFiles.from(sabrProtoc)
    outputDirectory.set(generatedSabrProto)
}

// Register the generated tree with AGP itself so compile, lint and IDE variants all see it.
androidComponents {
    onVariants(selector().all()) { variant ->
        variant.sources.java?.addGeneratedSourceDirectory(generateSabrProto) { it.outputDirectory }
    }
}
