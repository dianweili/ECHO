# Local Android Development Environment (ECHO host)

## Android Studio
- Install path: `/data/software/android-studio/android-studio`
- Launcher: `/data/software/android-studio/android-studio/bin/studio.sh`
- Bundled JBR (recommended for builds): `/data/software/android-studio/android-studio/jbr`
- JBR version: `OpenJDK 21.0.10`

## Android SDK
- SDK root: `/home/lidianwei/Android/Sdk`
- Common env vars:
  - `ANDROID_HOME=/home/lidianwei/Android/Sdk`
  - `ANDROID_SDK_ROOT=/home/lidianwei/Android/Sdk`
- Installed components verified:
  - Platform: `android-36`
  - Build-Tools: `36.0.0`, `36.1.0`, `37.0.0`

## Java / Gradle
- System `java -version`: Java 8 (do not use for Android Gradle builds)
- Use Android Studio JBR for Gradle:
  - `JAVA_HOME=/data/software/android-studio/android-studio/jbr`
- Working Gradle distribution used for successful build:
  - `~/.gradle/wrapper/dists/gradle-9.1.0-bin/local/gradle-9.1.0/bin/gradle`

## Reusable Build Command
Run from Android project root (example: `/data/project/ECHO/android`):

```bash
JAVA_HOME=/data/software/android-studio/android-studio/jbr \
ANDROID_HOME=/home/lidianwei/Android/Sdk \
~/.gradle/wrapper/dists/gradle-9.1.0-bin/local/gradle-9.1.0/bin/gradle \
assembleDebug --no-daemon
```

## Recommended Project Baseline
For new Android projects on this machine, prefer:
- AGP: `9.0+`
- Gradle: `9.1+`
- Kotlin: `2.1.x`
- KSP: matching Kotlin line (e.g. `2.1.20-1.0.31`)

## Mirrors / Network Notes
If Maven Central TLS handshake is unstable, prioritize mirrors in `settings.gradle.kts` repositories:
- `https://maven.aliyun.com/repository/gradle-plugin`
- `https://maven.aliyun.com/repository/google`
- `https://maven.aliyun.com/repository/public`
- `https://mirrors.huaweicloud.com/repository/maven`

## Local Gradle Init Script Note
Global init script exists at:
- `/home/lidianwei/.gradle/init.gradle`

It injects additional repositories. In project `settings.gradle.kts`, use:
- `repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)`

This avoids hard failures caused by `FAIL_ON_PROJECT_REPOS`.

## Local Properties Template
Per-project `local.properties`:

```properties
sdk.dir=/home/lidianwei/Android/Sdk
```
