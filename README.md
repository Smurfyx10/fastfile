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


## Compatibility

- Minimum: Android 4.0 (API 14)
- Target and compile SDK: 34
