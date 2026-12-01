# yt2mp3-android
An android port of my Youtube2MP3 Rust application.

Paste or share a YouTube link and the app shows the video's thumbnail, title,
channel, length, views, likes and upload date. Press **Download** to save the
audio as an MP3, tagged with the title and artist and with the thumbnail as
square cover art, in **Music/YouTube to MP3**.

Like the PC version, it uses yt-dlp and ffmpeg. Android has neither, so the
app bundles them through [youtubedl-android](https://github.com/yausername/youtubedl-android).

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

## Using the app

1. Paste a link into **Video link**, or press **Share** in the YouTube app and
   pick **YouTube to MP3**. The video's details appear after a moment. The
   first run takes a little longer while yt-dlp is unpacked.
2. Press **Download**. Progress shows below the button, and the MP3 appears in
   **Music/YouTube to MP3**.

If downloads start failing for videos that play fine, YouTube has changed
something. The app updates yt-dlp once a day when it starts, and **More → Update yt-dlp** updates it right away.

## Tests

```bash
./gradlew testDebugUnitTest
```
