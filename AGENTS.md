# Repository notes for agents

Native Android app (Kotlin, Jetpack Compose, Material 3). Package `com.boardified.printing`.

## Build
```bash
export ANDROID_HOME=$HOME/android-sdk
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
./gradlew assembleDebug testDebugUnitTest     # debug APK + JVM tests
./gradlew assembleRelease                     # needs keystore.properties (git-ignored)
```
`local.properties` must point at the SDK. No emulator is available in this container
(no `/dev/kvm`), so UI and printing changes cannot be runtime-verified here.

## Conventions
- No DI framework: `AppContainer` wires repositories, engines and view models manually.
- Long work goes through `Dispatchers.IO/Default`; page rendering must stay per-page and
  recycle bitmaps (see `PrintPreparer`).
- Never report a printer as connected or a job as printed unless the IPP response or the
  print service says so.
- Enhancement parameters are non-destructive; page operations create a new document
  revision instead of overwriting.
- Strings live in `res/values/strings.xml` with `values-es` and `values-hi` translations.
  Prefer `stringResource` in composables; compute strings before non-composable lambdas.
- Brand colours: magenta `#F01E82`, purple `#872DDC`, blue `#244EDC`, ink `#0B1020`.

## Tests
`app/src/test/java/com/boardified/printing/` covers preset codec, enhancement presets and
model rules. Run with `./gradlew testDebugUnitTest`.

## Release
APKs are attached to GitHub releases, not committed. See `docs/TESTING.md` for what has
and has not been verified (physical printing is NOT verified).
