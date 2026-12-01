# Development setup

## Android SDK (cloud containers have none)
```
export ANDROID_HOME=$HOME/android-sdk
mkdir -p $ANDROID_HOME/cmdline-tools && cd /tmp
curl -sO https://dl.google.com/android/repository/commandlinetools-linux-16111833_latest.zip
unzip -q commandlinetools-linux-*_latest.zip -d $ANDROID_HOME/cmdline-tools
mv $ANDROID_HOME/cmdline-tools/cmdline-tools $ANDROID_HOME/cmdline-tools/latest
yes | $ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager --licenses > /dev/null
$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager "platforms;android-37.2" "build-tools;37.0.0" "platform-tools"
echo "sdk.dir=$ANDROID_HOME" > local.properties   # git-ignored
```

## Maven Central rate limits (HTTP 429)
Some cloud hosts get `429 Too Many Requests` from `repo.maven.apache.org` and `repo1.maven.org`.
The fix stays outside the repo: a Gradle init script that sends Central requests to Google's
mirror. Save as `~/.gradle/init.d/central-mirror.init.gradle.kts`:
```kotlin
fun RepositoryHandler.redirectCentral() = all {
    if (this is MavenArtifactRepository &&
        (url.toString().startsWith("https://repo.maven.apache.org") || url.toString().startsWith("https://repo1.maven.org"))
    ) {
        url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
    }
}
beforeSettings {
    pluginManagement.repositories.redirectCentral()
    dependencyResolutionManagement.repositories.redirectCentral()
}
allprojects {
    buildscript.repositories.redirectCentral()
    repositories.redirectCentral()
}
```

## Everyday commands
See CLAUDE.md. A first build downloads ~1 GB of dependencies; later builds take about a minute.
