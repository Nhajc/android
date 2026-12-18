# Nhajc Android

The Android app of Nhajc, a music streaming app.

## Build and Run

### Requirements

- JDK 25 and Android Studio or the Android SDK
- A running Nhajc server (see the backend README)

> `adb` is in `<Android SDK>/platform-tools` and `emulator` is in `<Android SDK>/emulator`. On Windows, use `gradlew.bat` instead of `./gradlew`.

### 1. Start a device

#### a. Emulator: start one from Android Studio's Device Manager, or:

```sh
emulator -list-avds
emulator -avd <name> # Pixel_4a for example
```

#### b. Phone or tablet: turn on USB debugging in Developer options, connect it with USB and allow the computer.

### 2. Build and install

#### a. Server on this computer: forward the ports through adb.

```sh
adb reverse tcp:8080 tcp:8080 # API
adb reverse tcp:9000 tcp:9000 # MinIO (images and audio)
./gradlew installDebug
```

> Run `adb reverse` again every time the device reconnects or restarts.

#### b. Server on another address: the device must reach `<address>` and the server's `MINIO_PUBLIC_ENDPOINT` (images and audio).

```sh
./gradlew installDebug -Pnhajc.serverUrl=http://<address>:8080/api/v1/
```

### Other commands

- Build without installing with `./gradlew :app:assembleDebug -x ktlintFormat`.
- Run local tests and style checks with `./gradlew :app:testDebugUnitTest ktlintCheck -x ktlintFormat`.
- List connected devices with `adb devices` and forwarded ports with `adb reverse --list`.
- Stop Gradle daemons with `./gradlew --stop`.

## Home

Home shows saved releases, playlists, followed artists and favorite songs from the local Room library. It refreshes from the server at startup and supports pull-to-refresh and the refresh action. Existing cached content remains visible if refreshing fails; new accounts see guidance and working Search/Library shortcuts.

Release, playlist and artist cards open their detail screens. Favorite songs start playback. **See all** opens the corresponding Library tab. Home and app startup share a concurrent library sync instead of issuing duplicate requests. The server returns changed items, and saved tracks and followed artists’ discographies remain available offline.

## Admin catalog

Catalog browsing uses `GET /api/v1/search/artists`, `GET /api/v1/search/releases`,
and `GET /api/v1/search/genres`. These routes accept an empty query for browsing.
Admin writes use the corresponding `/api/v1/admin` routes. Rebuild the server
image from the current backend checkout if its API is out of date.

```sh
cd ../backend
docker compose up --build -d server
```

## Catalog editing, playlists, comments and offline

The seven implemented feature groups and manual test steps are documented in
[the feature checklist](docs/feature-checklist.md). The backend must include migration
`V14__library_sync.sql` and the current song/genre management endpoints.

Display models live in `data/model`; repositories map network/database objects to these models.
AndroidX ViewModels in `ui` coordinate UI state and actions.

For isolated device tests, `'-Pnhajc.testInstall=true'` builds `com.nhajc.android.featuretest`
without replacing the regular app. A test server can be supplied with
`'-Pnhajc.serverUrl=http://localhost:18080/api/v1/'`.
