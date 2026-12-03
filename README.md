# yt2mp3-android
An android port of my Youtube2MP3 Rust application.

Paste or share a YouTube link and the app shows the video's thumbnail, title,
channel, length, views, likes and upload date. Press **Download** to save the
audio as an MP3, tagged with the title and artist and with the thumbnail as
square cover art.

The side panel (☰) switches between four modes:

- **Download**: the PC app's window.
- **Library**: every MP3 the app holds, with cover art. Tap a song to play it;
  it keeps playing in the background, with controls in the notification and on
  the lock screen. Make playlists from a song's ⋮ menu. The loop button
  cycles through off, loop the playlist and loop the song, and the speed
  button sets 0.5× to 2×. Both are remembered.
- **Find MP3s on phone**: lists the MP3s already on the phone (after you allow
  access to music) so you can search, tick and copy them into the library.
  **Pick files** opens the system file picker instead and needs no permission.
- **Update yt-dlp**: shows the installed version and updates it.

Like the PC version, it uses yt-dlp and ffmpeg. Android has neither, so the
app bundles them through [youtubedl-android](https://github.com/yausername/youtubedl-android).

### Where files are kept

- Songs: the app's own folder, `Android/data/com.amritsanjeev.yt2mp3/files/Music`.
  The app needs no storage permission for it. Android deletes it if the app is
  **uninstalled**, but keeps it when the app is updated.
- Playlists: `playlists.json` in the app's private storage, listing each
  playlist's name and its songs by file name:

  ```json
  {"version": 1, "playlists": [{"name": "Road trip", "songs": ["a.mp3", "b.mp3"]}]}
  ```

## Requirements

- Android 10 or newer (arm64 phones, or an x86_64 emulator).
- To build: Android Studio (it includes the JDK and Android SDK).

## Building

Open the folder in Android Studio and press **Run**, or from a terminal:

```bash
./gradlew assembleDebug
```

The APK is at `app/build/outputs/apk/debug/app-debug.apk`. Install it on a
phone with USB debugging on:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Google Play doesn't allow YouTube downloaders, so the app is installed by
sideloading the APK.

### Release APK for a phone

```bash
./gradlew assembleRelease
```

This makes `app/build/outputs/apk/release/app-arm64-v8a-release.apk` (for
phones) and an x86_64 one (for the emulator). It's signed with `release.jks`,
whose passwords are in `keystore.properties`; git ignores both. **Back them
up**: Android only installs an update signed with the same key, and without it
the app has to be uninstalled first, which deletes its songs.

## Using the app

1. Paste a link into **Video link**, or press **Share** in the YouTube app and
   pick **YouTube to MP3**. The video's details appear after a moment. The
   first run takes a little longer while yt-dlp is unpacked.
2. Press **Download**. Progress shows below the button, and the MP3 appears in
   the **Library**.

If downloads start failing for videos that play fine, YouTube has changed
something. The app updates yt-dlp once a day when it starts, and **☰ → Update
yt-dlp** updates it right away.

## Tests

```bash
./gradlew testDebugUnitTest
```
