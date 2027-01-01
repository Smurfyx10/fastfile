<p align="center">
  <img src="docs/wordmark.png" alt="Fastfile" width="520">
</p>

Fastfile is an ultra-light file explorer with no trash for Android 4.0+. It is written in plain Java with no third-party libraries, no ads, no analytics, and no network permission.

<img src="docs/screenshot.png" alt="Fastfile file list on a Galaxy Note5" width="320">

## Install

Download [Fastfile.apk](https://github.com/Smurfyx10/fastfile/releases/latest/download/Fastfile.apk) from the latest GitHub release. Then install it with:

```
adb install -r Fastfile.apk
```

You can also copy the APK to the device and open it there. Android may ask you to allow installs from unknown apps.

## Features

- Browse shared storage, folders, and files. The home button opens the main shared storage folder.
- Open files in other apps, and share files through the system share sheet.
- Multi-select with a long press. Selection mode has copy, move, delete, rename, share, and details.
- Copy and move files or complete folders, including nested folders. Paste from the bar at the bottom of the screen.
- Handle name conflicts with **Replace**, **Keep both**, or **Skip**. A copy into the same folder gets a numbered name.
- Create folders and empty files, rename items, and delete items after a confirmation.
- Search the current folder, sort by name, date, size, or type, and toggle **Folders first**.
- Show or hide dot files in settings.
- History: Up and Home navigate the folder tree. Back returns through visited folders.
- **One-click root access** in Settings. When it is on, **Root folder** appears in the main menu.
- The status bar shows the item count and free space for the current file system.

## Root access

Turn on **Root access** in Settings. Fastfile checks for root at that moment. If root is granted, the setting stays on and **Root folder** appears in the main menu. Turn the switch off to return to normal storage access.

Root commands use `su -c` first. AOSP `su` builds that reject `-c` are supported through an interactive root shell. Folder listing understands both modern toybox `ls -la` output and the older Android 4.x toolbox format. Android 4.x has no `cp`, so copying falls back to `mkdir` and `cat`.

The app process still runs without root. Files that only root can read cannot be opened or shared directly; Fastfile shows a message and asks you to copy the file to storage first. Root file operations work from the root browser.

## Storage access

- Android 4.0 to 5.1: storage permission is granted at install time.
- Android 6 to 10: Fastfile asks for storage permission at first start.
- Android 11 and newer: Fastfile opens the system **All files access** screen at first start. This is required for a file manager that can manage every folder. If access is not granted, a banner at the top of the file list opens the same screen again.

## Build from source

Requirements:

- JDK 17
- Android SDK Platform 34
- Android SDK Build-Tools 34.0.0

Set `ANDROID_HOME`, or create `local.properties` with `sdk.dir=/path/to/android-sdk`, then run:

```
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

Lint:

```
./gradlew lintDebug
```

The launcher icons are generated from `artwork/app-icon-900x900.png`. The other PNG icons are drawn by `tools/generate_icons.py` (Python 3 and Pillow). The generated icons are already checked in as Android resources, so the scripts are not needed for a normal build.

## Project layout

```
app/src/main/java/com/fastfile/app/
  MainActivity.java       File list, selection, menus, dialogs, background operations
  FileAdapter.java        List rows and icons
  FileSystem.java         Normal and root file operations
  FileUtils.java          Paths, types, sizes, dates, MIME types
  FastfileProvider.java   Read-only content provider for open and share
  SettingsActivity.java   Root switch, hidden files, folders first
  Prefs.java              Shared preferences
  FileItem.java           One listed item
app/src/main/res/         Layouts, colors, strings, themes, generated icons
artwork/app-icon-900x900.png  Source image for launcher icons
docs/                     README wordmark and phone screenshot
tools/generate_icons.py   Generator for the action and file icons
```

## Compatibility

- Minimum: Android 4.0 (API 14)
- Target and compile SDK: 34
- No AndroidX or third-party dependencies; APK is about 0.4 MB

## Verification notes

- The debug and release APKs build, and `lintDebug` reports warnings only.
- On an Android 14 (API 34) emulator, these flows were checked: first-start permission screen, search, multi-select, select all, copy and move, paste, conflict choices, folder copy, self-copy guard, rename, delete, new folder and file, duplicate-name rejection, sorting, hidden files, open in Google Photos, share chooser, history, and Settings.
- On a rooted Samsung Galaxy Note5 (Android 6.0.1), app launch, file listing, and root access were checked.
- Root code was also checked on the host JVM against a simulated `su` that rejects `-c` and runs commands through its input stream. Both the `cp -R` path and the Android 4.x no-`cp` fallback path passed. The Settings switch and its unavailable-root fallback were checked on the emulator, whose stock `su` denies app UIDs.
- Not yet checked on a physical Android 4.0 device.
- The APK is signed with the Android debug key. A private release signing key is not set up.
