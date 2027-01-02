#!/bin/bash
# Configures Gradle, Chaquopy (Python 3.11), Kotlin, LSPlant/hook-core, and plugins-pysdk
# using the exact exteraGram architecture.
set -euo pipefail

python3 - <<'PY'
import pathlib, re, shutil

# 1) settings.gradle: add local Tools/maven to pluginManagement repositories
p = pathlib.Path("settings.gradle")
s = p.read_text(encoding="utf-8")
if "Tools/maven" not in s:
    s = s.replace(
        "pluginManagement {\n",
        "pluginManagement {\n    repositories {\n        maven { url = uri(\"./Tools/maven\") }\n        gradlePluginPortal()\n        google()\n        mavenCentral()\n    }\n",
        1
    )
    p.write_text(s, encoding="utf-8")
    print("plugins-gradle: added Tools/maven to settings.gradle")

# 2) Root build.gradle: add Tools/maven, Chaquopy 17.0.2, and kotlin-serialization
p = pathlib.Path("build.gradle")
s = p.read_text(encoding="utf-8")
if "Tools/maven" not in s:
    s = s.replace(
        "    repositories {\n",
        "    repositories {\n        maven { url = uri(\"$rootDir/Tools/maven\") }\n",
        1
    )
if "com.chaquo.python.gradle.plugin" not in s:
    s = s.replace(
        "classpath 'com.android.tools.build:gradle:",
        "classpath 'com.chaquo.python:com.chaquo.python.gradle.plugin:17.0.2'\n        classpath 'org.jetbrains.kotlin:kotlin-serialization:2.2.10'\n        classpath 'com.android.tools.build:gradle:",
        1
    )
p.write_text(s, encoding="utf-8")
print("plugins-gradle: configured root build.gradle")

# 3) TMessagesProj/build.gradle: Kotlin, serialization, Chaquopy, hook-core, lsplant, shadowhook, plugins-pysdk
p = pathlib.Path("TMessagesProj/build.gradle")
s = p.read_text(encoding="utf-8")
if "com.chaquo.python" not in s:
    s = s.replace(
        "apply plugin: 'com.android.library'\n",
        "apply plugin: 'com.android.library'\napply plugin: 'kotlin-android'\napply plugin: 'org.jetbrains.kotlin.plugin.serialization'\napply plugin: 'com.chaquo.python'\n",
        1
    )
    s = s.replace(
        "repositories {\n",
        "repositories {\n    maven { url = uri(\"$rootDir/Tools/maven\") }\n",
        1
    )
    s = re.sub(r"\bminSdk 23\b", "minSdk 24", s, count=1)
    deps_block = """    implementation "org.jetbrains.kotlin:kotlin-stdlib:2.2.10"
    implementation "org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2"
    implementation "org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2"
    implementation "org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.0"
    implementation "androidx.core:core-ktx:1.16.0"
    implementation "com.google.android.material:material:1.12.0"
    implementation "com.squareup.okhttp3:okhttp:4.12.0"
    implementation "com.exteragram.hook:hook-core:1.0.3"
    implementation "com.exteragram.hook.thirdparty:lsplant:6.4-extera.11"
    implementation "com.bytedance.android:shadowhook:2.0.1"
    implementation "org.lsposed.hiddenapibypass:hiddenapibypass:6.1"
    implementation "com.linkedin.dexmaker:dexmaker:2.28.6"
    implementation "org.mvel:mvel2:2.6.0.Final"
"""
    s = s.replace("dependencies {\n", "dependencies {\n" + deps_block, 1)
    s += """
// exteraGram Python / Chaquopy + plugins-pysdk integration
abstract class PythonSdkBuildTask extends DefaultTask {
    @Inject
    abstract ExecOperations getExecOperations()

    @Input
    abstract ListProperty<String> getPythonCommand()

    @Input
    abstract Property<String> getPythonVersion()

    @InputFile
    @PathSensitive(PathSensitivity.RELATIVE)
    abstract RegularFileProperty getBuildScript()

    @InputFiles
    @PathSensitive(PathSensitivity.RELATIVE)
    abstract ConfigurableFileCollection getSources()

    @InputFile
    @PathSensitive(PathSensitivity.RELATIVE)
    abstract RegularFileProperty getTlNames()

    @Input
    abstract Property<String> getChannel()

    @Input
    abstract ListProperty<String> getAbis()

    @OutputDirectory
    abstract DirectoryProperty getAssetsDir()

    @TaskAction
    void build() {
        def command = pythonCommand.get() + [
                buildScript.get().asFile.absolutePath,
                "--out", assetsDir.get().asFile.absolutePath,
                "--channel", channel.get(),
                "--python", pythonVersion.get(),
                "--tl-names", tlNames.get().asFile.absolutePath
        ] + abis.get().collectMany { ["--abi", it] }
        execOperations.exec { it.commandLine(command) }
    }
}

def kgramBuildPython = System.getenv("BUILD_PYTHON") ?: "python3.11"
chaquopy {
    defaultConfig {
        version = "3.11"
        buildPython(kgramBuildPython)
        pip {
            install("beautifulsoup4")
            install("debugpy")
            install("lxml")
            install("packaging")
            install("pillow")
            install("requests")
            install("PyYAML")
        }
    }
}

androidComponents {
    onVariants(selector().all()) { variant ->
        def variantTaskName = variant.name.capitalize()
        def buildSdkTask = tasks.register("buildPythonSdk${variantTaskName}", PythonSdkBuildTask) {
            pythonCommand.set([kgramBuildPython])
            pythonVersion.set("3.11")
            buildScript.set(rootProject.file("plugins-pysdk/tools/build_sdk.py"))
            sources.from(fileTree(rootProject.file("plugins-pysdk/src")) {
                exclude "**/__pycache__/**", "**/*.pyc", "**/.DS_Store"
            })
            tlNames.set(rootProject.file("Tools/old_method_names.txt"))
            channel.set("stable")
            abis.set(["armeabi-v7a", "arm64-v8a"])
            assetsDir.set(layout.buildDirectory.dir("generated/plugins/pysdk/${variant.name}"))
        }
        variant.sources.assets?.addGeneratedSourceDirectory(buildSdkTask, { it.assetsDir })
    }
}
"""
    p.write_text(s, encoding="utf-8")
    print("plugins-gradle: configured TMessagesProj/build.gradle")

# 4) TMessagesProj_App/build.gradle: minSdk 24 and jniLibs pickFirsts
p = pathlib.Path("TMessagesProj_App/build.gradle")
s = p.read_text(encoding="utf-8")
s = re.sub(r"\bminSdk 23\b", "minSdk 24", s, count=1)
if "libshadowhook.so" not in s:
    s = s.replace(
        "useLegacyPackaging = true",
        "useLegacyPackaging = true\n            pickFirsts += ['**/libc++_shared.so', '**/libshadowhook.so']",
        1
    )
p.write_text(s, encoding="utf-8")
print("plugins-gradle: configured TMessagesProj_App/build.gradle")

# 5) Copy exteraGram plugin Java/Kotlin sources and resources into TMessagesProj
shutil.copytree("plugins/extera/java", "TMessagesProj/src/main/java", dirs_exist_ok=True)
shutil.copytree("plugins/extera/res", "TMessagesProj/src/main/res", dirs_exist_ok=True)
print("plugins-gradle: copied exteraGram plugin sources & resources")

# 6) Add ProGuard / R8 keep rules for hook-core, lsplant, chaquopy, and plugins
pg = pathlib.Path("TMessagesProj/proguard-rules.pro")
pg_txt = pg.read_text(encoding="utf-8")
if "com.exteragram.hook.**" not in pg_txt:
    pg_txt += """
# exteraGram Plugins & Hooks Runtime
-keep class com.exteragram.hook.** { *; }
-keep class de.robv.android.xposed.** { *; }
-keep class org.lsposed.lsplant.** { *; }
-keep class com.chaquo.python.** { *; }
-keep class com.exteragram.messenger.plugins.** { *; }
-keep class com.exteragram.messenger.ExteraConfig { *; }
-keep class com.exteragram.messenger.utils.** { *; }
-keep class org.telegram.tgnet.** { *; }
"""
    pg.write_text(pg_txt, encoding="utf-8")
    print("plugins-gradle: updated proguard-rules.pro")
PY
