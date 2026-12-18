# Feature verification checklist

## Setup

Run the current backend with PostgreSQL and MinIO. Flyway applies
`V14__library_sync.sql`. Sign in with an admin account for catalog edits.
For USB port forwarding and APK installation, see [the Android README](../README.md).

## 1. Artists

Open Admin → Artists. Browse or filter with `GET /search/artists`. Edit an
artist's name and optionally upload a JPEG or PNG with `PUT /admin/artists/{id}`.
Saving without a new file preserves the avatar. Deletion requires confirmation
and returns 409 while the artist has credits. Check the updated name and avatar
in Search, Library and Player.

## 2. Releases

Open Admin → Releases. Browse or filter with `GET /search/releases`. Edit the
title, type, date, ordered artist credits, genres or cover. Saving without a
new file preserves the cover. Deleting a release removes its tracks and related
records and schedules its media for cleanup.

## 3. Published songs

Open a release in Admin and tap a published track. Edit its title, description
or ordered credits. Its audio and track number stay in place, and the artwork
comes from its release. Delete a test track and check that sync removes it from
the queue, downloads, playlists and favorites.

## 4. Playlists

Open an owned playlist in Library and choose Edit. Rename it, change privacy or
cover, remove or reorder tracks, then save. Cancel discards the draft. Save a new
version on one device and submit a stale draft on a second device. Check that the
second device can reload after the conflict.

Save and download another user's public playlist with a cover. Have the owner
make it private. Refresh Library and open the unavailable playlist. **Save a copy**
creates a private playlist with the same order and download selection. A cover
already saved on the device is uploaded for the copy, and local audio is reused.

## 5. Comments and replies

Open Comments in Player. Post a comment, reply, and page through comments and
replies. Authors and admins can delete comments. Deleting a parent deletes its
replies. An interrupted submission keeps the draft available for retry.

## 6. Downloads and offline playback

Download a song from a release, then open a playlist that contains it. Check that
the playlist still offers **Download** until you choose to download that playlist.
Download two collections that share a track. After removing one collection's
download, check that the other collection and any individually downloaded tracks
still play offline.

Interrupt a download until it fails, restore the connection and choose
**Download** again in the same app session. Check that the transfer restarts.
When changing quality, the previous complete copy should play until the replacement
finishes. Evict the ordinary image cache and relaunch offline to check that the
downloaded cover and audio are both available. Check that changing accounts clears
the previous account's downloaded media.

## 7. Genres

Open Admin → Genres. Browse or filter with `GET /search/genres`. Create a unique
name, rename the genre and check that its slug stays the same. Deleting a genre
unlinks it from releases and leaves the releases and songs available.

## Build and automated checks

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest ktlintCheck -x ktlintFormat
./gradlew --stop
```
