# Local demo catalog

Run from the Android repository root in PowerShell:

```powershell
# Prepare and inspect files without touching Docker, PostgreSQL or MinIO.
.\tools\Seed-DemoData.ps1

# Import into the local development stack after reviewing the preview.
.\tools\Seed-DemoData.ps1 -Apply
```

On Windows PowerShell 5.1 where script execution is disabled, use a policy override for this process only:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\tools\Seed-DemoData.ps1 -Apply
```

The preparation step has been exercised on both PowerShell 7 and Windows PowerShell 5.1. Import requires access to the local Docker daemon and MinIO; preparation alone does not populate the database.

The script reads the sibling `backend/.env` in memory. It targets **nhajc_search_dev** and the existing user **phudai**. Passwords, access keys and JWT secrets are never included in generated files or console output. You can explicitly change the existing owner with `-Username`; `-DatabaseName` must still match the backend's configured database. Start the PostgreSQL/MinIO services and build the backend server Docker image first.

The catalog contains:

- 6 genres, 6 fictional artists, 8 releases and 32 songs.
- 18 locally generated PNGs: 6 portrait illustrations, 8 release covers and 4 playlist covers.
- 32 original synthesized musical samples, 16 seconds each, with low/medium/high AAC and lossless FLAC (128 stored audio objects).
- 4 playlists for the existing owner (3 public, 1 private), all 8 saved releases, 6 followed artists, 24 favorite songs and 16 comments.

All artist/release/song/playlist names include `(Demo)`. Search for **demo** to exercise multiple pages, or search **Chill**, **Mưa**, **Harbor**, **Mira**. These are original demo assets, not commercial recordings or real artist photographs.

Reviewable output is under `build/demo-data/` (already ignored by Git):

```text
artwork-preview.png    Contact sheet of all 18 images
manifest.json         Target, counts and stable IDs; no credentials
seed.sql              Transactional SQL with explicit insert columns
images/               PNG artwork
audio/                Original WAVs, then FLAC/AAC after applying
```

The apply step verifies the owner/schema first, runs the audio encoders from the existing backend image in a temporary container with networking disabled, uploads to **127.0.0.1:9000** using the local MinIO credentials, and checks every uploaded object's length. Only then does it execute SQL in one transaction. It verifies the catalog/audio row counts after commit. Docker CLI interaction uses UTF-8 stdin directly, avoiding PowerShell 5.1 nested `sh -c`/SQL quoting issues.

Stable IDs, scoped object keys under `demo/nhajc-v1/`, an advisory lock and conflict handling make reruns idempotent. Existing user accounts, roles, passwords and non-demo catalog entries are preserved. An interrupted run before SQL commit can leave demo files in MinIO; rerunning the same script completes the import. Do not run the generated SQL alone before uploading the media, because its object keys would refer to missing files.

After import, pull to refresh Library (or sign in again) in the Android app. This checkout uses localhost forwarding for both the API and MinIO:

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" reverse tcp:8080 tcp:8080
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" reverse tcp:9000 tcp:9000
```

For a physical phone without forwarding, configure reachable backend and MinIO public endpoints. Do not rewrite already signed image/audio URLs in Android: the signed host must match the requested host.
