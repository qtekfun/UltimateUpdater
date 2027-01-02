# UltimateUpdater

[Español](README.es.md)

[![CI](https://github.com/alforjadigital/UltimateUpdater/actions/workflows/ci.yml/badge.svg)](https://github.com/alforjadigital/UltimateUpdater/actions/workflows/ci.yml)
[![Latest release](https://img.shields.io/github/v/release/alforjadigital/UltimateUpdater?sort=semver)](https://github.com/alforjadigital/UltimateUpdater/releases/latest)

<p align="center">
  <a href="https://github.com/alforjadigital/UltimateUpdater/releases/latest"><img src="https://raw.githubusercontent.com/rubenpgrady/get-it-on-github/refs/heads/main/get-it-on-github.png" alt="Get it on GitHub" height="80"></a>
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/alforjadigital/UltimateUpdater"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="80"></a>
</p>

Updates the `play` build of [UltimateMaps](https://github.com/alforjadigital/UltimateMaps) in a way that keeps it visible in Android Auto.

## Why it exists

Android Auto shows a navigation app only when Android's own record says two things about it:

| Record | Value it needs | What a normal download leaves |
| --- | --- | --- |
| Who asked for the installation | the system installer (`com.google.android.packageinstaller`) | the browser or the updater that did it |
| Who installed it | the Play Store (`com.android.vending`) | the same browser or updater |

*Unknown sources* in Android Auto's developer settings covers music apps, not navigation apps. And every update writes the record again, so
one update from anywhere else makes Maps disappear from the car.

`pm install -i com.android.vending` is not enough: it sets the second value, but the first one becomes the shell. The way that works is to
open the system installer and tell it where the file comes from. Android accepts that statement only from a caller with the rights of adb,
and that is what [Shizuku](https://shizuku.rikka.app) provides.

## How an update goes

The screen has three cards: **1. Permissions** (Shizuku), **2. Look for updates** and **3. Install**. Nothing is downloaded or installed until you tap the button.

1. **Check.** When you open the app it asks GitHub for the releases of UltimateMaps and picks the highest version, test versions included,
   that has a `-play.apk` file with a checksum.
2. **Compare.** It reads the installed version and its record. It offers an update when there is a newer version, and *Install again* when
   the version is the latest but the record is one the car rejects.
3. **Your approval.** It shows the version and the size. You tap *Download and install*.
4. **Shizuku.** The button works once Shizuku is running and you have given the permission, in the first card.
5. **Download and checks.** The file goes to the app's private cache. It is deleted, and nothing is installed, unless all of these match:
   - the SHA-256 that GitHub publishes for the file;
   - the package name and the version code;
   - the certificate UltimateMaps is signed with, which is written in this app.
6. **System installer.** Through Shizuku it opens Android's installer on that file with the Play Store as origin. **You confirm there.**
   Your maps and places stay, because it is an update.
7. **Result.** Back in the app, it reads the record again and says whether the version arrived in the way Android Auto accepts.

## What runs with Shizuku's rights

One class, [`InstallerService`](app/src/main/kotlin/com/alforjadigital/ultimateupdater/InstallerService.kt), with one operation: this command, with a
file of this app's own cache as `<file>`. Any other address is refused, and no shell interprets it.

```
am start -a android.intent.action.INSTALL_PACKAGE -p com.google.android.packageinstaller
  --grant-read-uri-permission -d <file> -t application/vnd.android.package-archive
  --es android.intent.extra.INSTALLER_PACKAGE_NAME com.android.vending
  --ez android.intent.extra.NOT_UNKNOWN_SOURCE true
```

## Setting it up

1. Install [Shizuku](https://shizuku.rikka.app) and start it (after every restart of the phone, unless it is set to start by itself).
2. Install UltimateUpdater and open it.
3. Stop any other updater, such as Obtainium, from updating Maps.
4. After the first installation, force stop Android Auto, look for Maps in *Customize launcher*, and connect to the car.

## Limits

- Android 12 or later, with Google's package installer. It does not work on GrapheneOS, which does not have it.
- Samsung's installer is reported to ignore the origin when the request comes from Shizuku.
- Google can change how Android Auto checks apps at any time.
- It checks only while it is open: there are no background checks or notifications.

## Privacy

It talks only to GitHub (`api.github.com`, `github.com` and the file host GitHub redirects to). No accounts, no analytics, nothing stored
except the last downloaded file.

## Building

`./gradlew assembleDebug testDebugUnitTest lintDebug`, with JDK 21 and the Android SDK 37.1.

Releases are built by this repository. The **Release** workflow runs when a `vX.Y.Z` tag that matches `appVersion` is pushed: it runs the
tests and lint, builds the APK, signs it with the key kept in the repository secrets (`UU_KEYSTORE_BASE64`, `UU_KEYSTORE_PASSWORD`) and
publishes it as a GitHub Release with the notes of that version from `CHANGELOG.md`.

License: GPL-3.0-or-later. It uses the Shizuku API (MIT).
