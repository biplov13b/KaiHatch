<p align="center">
  <img src="docs/assets/kaihatch-banner.png" alt="KaiHatch. Extract smarter. Use less space. Opens ZIP, 7Z, RAR and TAR archives. Two phones show an archive being unpacked in place and the finished folder." width="100%" />
</p>

<p align="center">
  <strong>An Android port of <a href="https://github.com/xevrion/hatchzip">HatchZip</a> by <a href="https://github.com/xevrion">xevrion</a>, with additional features.</strong>
</p>

<p align="center">
  <a href="https://github.com/biplov13b/KaiHatch/releases"><strong>Download APK</strong></a>
  &nbsp;·&nbsp;
  <a href="https://github.com/biplov13b/KaiHatch/issues">Report an issue</a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white" alt="Android 7.0 or later" />
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin and Jetpack Compose" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-Apache%202.0-blue" alt="Apache License 2.0" /></a>
</p>

<p align="center">
  <a href="#why-kaihatch">Why KaiHatch?</a> ·
  <a href="#features">Features</a> ·
  <a href="#supported-formats">Formats</a> ·
  <a href="#installation--updates">Install</a> ·
  <a href="#safety--limitations">Safety</a>
</p>

<p align="center">
  <img src="docs/media/inplace.webp" width="270" alt="Unpack in place is tapped for Holiday 2026.zip and confirmed. The progress runs to 100 percent while the archive frees its space, and the finished folder opens." />
  <img src="docs/media/check.webp" width="270" alt="Quick check and Full verify pass for a RAR file. Compare storage then shows that Standard needs 2.9 GB at its peak and In place 1.7 GB." />
  <img src="docs/media/resume.webp" width="270" alt="An interrupted unpack is resumed at 40 percent, paused, resumed again and finished." />
</p>

<p align="center">
  <sub>Unpack in place &nbsp;·&nbsp; Check first, compare storage &nbsp;·&nbsp; Resume after an interruption</sub>
</p>

<p align="center">
  <img src="docs/media/browse.webp" width="270" alt="In Explorer the Photos folder of an archive is opened and a photo is shown without unpacking the archive." />
  <img src="docs/media/pack.webp" width="270" alt="In Pack Studio the format is changed to 7Z and the compression to Smallest. The archive is then created." />
  <img src="docs/media/look.webp" width="270" alt="In Settings the accent color changes from blue to green, violet and red, the theme changes to light, and the language list opens." />
</p>

<p align="center">
  <sub>Look inside and preview &nbsp;·&nbsp; Make archives &nbsp;·&nbsp; Your theme, color and language</sub><br />
  <sub>The app's own screens, played with sample files.</sub>
</p>

---

## Why KaiHatch?

Unpacking a large archive usually means keeping **the archive and the unpacked files** on your phone at the same time. When storage is almost full, that can be a problem.

KaiHatch gives you two choices:

| **Standard** | **In place (Hatch Mode)** |
| --- | --- |
| Keeps the archive untouched. | Shrinks the archive while its files come out, so its space is freed along the way. |
| Best when you want to keep the archive. | Best when storage is short and you no longer need the archive. |

<p align="center">
  <img src="docs/media/two-ways.webp" alt="Two storage bars. With Standard the archive stays while the files are added, and the phone runs out of space. With In place the archive shrinks as the files grow, and everything fits." width="760" />
</p>

For example, when a 1 GB archive holds 2 GB of files, Standard needs roughly 2 GB of **extra** free space. In place reuses the space that the archive gives back. The real peak depends on the archive, the working space and your storage, so KaiHatch shows an estimate under **Compare storage** before you start.

> **Important:** In place removes the archive as it unpacks. Choose **Standard** when you need to keep it.

## Features

### Know before you start

- **Compare storage:** See the estimated peak of Standard and In place, with working space and a safety reserve.
- **Quick check and Full verify:** Check the structure and headers, or read every file against its checksum. Neither changes the archive.
- **Explorer:** Look inside an archive, preview photos and text, and unpack only the files you pick.

### Unpack

- **ZIP, 7Z, RAR, TAR and more**, with passwords for supported archives. See [Supported formats](#supported-formats).
- **Live progress** with speed and freed space, in the app and in a notification, with Pause, Resume and Stop.
- **Damaged files don't stop the rest** where the format allows it. KaiHatch names them, so you know what is missing.
- **Split archives:** Pick any part of a split ZIP or 7Z. The parts are removed only after the joined archive has been checked.
- **Safe file names:** A file is renamed only if Android can't store its name or it would overwrite another file. The log lists the original names.

### Make archives

- **Pack Studio** makes ZIP, 7Z, TAR and TAR.GZ archives, with a choice of compression. ZIP archives can have a password.

### Recover from interruptions

- **Resume unpacking:** Progress is saved while In place works, so a supported unpack can continue after the app was closed.
- **Restore the ZIP:** Turn what is left of a ZIP back into a working archive with the files that were not unpacked yet, without a second copy. Stop tries this too.
- **Logs:** Kept between app starts until you clear them.

Recovery and restoration are **conditional**, not guaranteed after every interruption. See [Safety & Limitations](#safety--limitations).

### Built for Android

- **Your look:** Light and dark themes, five accent colors or the colors of your wallpaper.
- **32 language options:** In-app language picker, with system-language selection where supported.
- **Local storage support:** Internal storage, Downloads, and compatible SD/USB storage via Android's Storage Access Framework (SAF). Optional **All Files Access** makes resuming faster and safer.
- **Built-in GitHub updates:** Check for a new stable release in **Settings → About**, receive update notifications, and download an APK verified against its SHA-256, package, version, and signing certificate. Installation uses Android's system installer and requires your confirmation.

<details>
<summary><strong>View all 32 supported language options</strong></summary>

English · Spanish · French · German · Italian · Portuguese (Brazil) · Portuguese (Portugal) · Dutch  
Russian · Ukrainian · Polish · Czech · Romanian · Hungarian · Greek · Turkish  
Swedish · Danish · Norwegian Bokmål · Finnish · Arabic · Hebrew · Persian  
Japanese · Korean · Chinese (Simplified) · Chinese (Traditional) · Indonesian · Malay · Vietnamese · Thai · Filipino

</details>

## Supported formats

| Format | Standard | In place | Notes |
| --- | :---: | :---: | --- |
| ZIP / ZIP64 / JAR / APK | ✅ | ✅ | In-place support for compatible `STORED` and `DEFLATE` entries; eligible ZIP/ZIP64 restoration. |
| TAR (uncompressed) | ✅ | ✅ | Header/checksum validation; TAR does not carry per-file CRC32 checksums. |
| 7z (non-solid) | ✅ | ✅* | In place needs blocks that can be read on their own, and compatible storage. |
| 7z (solid) | ✅ | ❌ | Use Standard. |
| TAR.GZ / TGZ / GZ | ✅ | ❌ | Can only be read from start to end, so Standard only. |
| RAR (RAR4 and RAR5) | ✅ | ✅* | Opening and unpacking only, including passwords. In place needs a non-solid archive with readable file names. Multi-part RARs are not supported yet. |

\* Whether In place works depends on the archive and the storage. KaiHatch never switches between the two on its own.

**Passwords:** Password-protected ZIP (ZipCrypto), 7z and RAR archives are supported. ZIPs with AES encryption are not, and KaiHatch says so before anything is changed.

## How In place works

1. **Inspect and plan.** Read the archive index (the central directory in a ZIP), check storage capabilities, and estimate working-space requirements.
2. **Work backwards.** Process eligible archive entries in reverse physical order, starting near the end of the file.
3. **Extract and verify.** Write output, check applicable checksums, and sync completed data before reclaiming the corresponding source space.
4. **Record progress.** Persist recovery checkpoints in a `.hatchstate.json` journal before destructive changes. Large `STORED`/`DEFLATE` entries use additional bounded/chunked extraction strategies where applicable.
5. **Reclaim space.** Progressively truncate the source archive (`ftruncate()`) as verified work completes.

For recoverable interruptions, KaiHatch validates its saved journal, source archive, and output before offering **Resume unpacking** or **Restore the ZIP**. Restoring rebuilds the remaining archive's directory metadata **without creating a second full archive or recompressing the remaining payloads**.

## Installation & updates

1. Open [**GitHub Releases**](https://github.com/biplov13b/KaiHatch/releases) and download the latest published KaiHatch APK.
2. If supplied, verify the APK using the accompanying `.sha256` checksum file.
3. Open the APK on **Android 7.0 or newer** and approve installation in Android's installer.
4. Complete onboarding: select a language/theme, choose an extraction destination, and optionally allow notifications and **All Files Access** (where supported).

**Updating:** KaiHatch can check GitHub for newer stable releases, download a verified APK, and hand it to Android's installer. You can check manually under **Settings → About → Check for Updates**. Updating an existing installation requires the new APK to have a **higher `versionCode`** and the **same signing certificate**.

Archive extraction, verification, browsing, and compression work **offline**. Network access is used for GitHub update checks/downloads, not for processing your archives.

## Safety & limitations

- **In place uses up the archive.** Already-extracted entries have been removed from it; **Restore the ZIP does not bring back the complete original**.
- **Recovery is eligibility-checked.** It requires intact checkpoints and accessible, consistent source/output files. Unexpected storage errors, external file changes, deleted app data, or unsupported providers may prevent recovery. If checks fail, KaiHatch refuses potentially unsafe recovery.
- **Restoration is format-limited.** **Restore the ZIP** applies to eligible ZIP/ZIP64 archives, not 7z, RAR or TAR.
- **Provider capabilities matter.** In place needs seekable, writable storage with reliable positional I/O, truncation, and syncing. Some SAF/cloud-backed or read-only providers cannot support it. SAF remains available without optional All Files Access, subject to provider capabilities.
- **Pre-verification varies by format.** ZIP CRC32 checks provide payload-integrity verification when supported; TAR's header checksum cannot establish end-to-end payload integrity.
- **A pre-extraction check is not a guarantee.** Hardware failures, damaged archives, or changes in free space can still interrupt extraction. Use Standard when preserving the archive is more important than saving space.

## Build & test

**Requirements:** JDK 17+, an Android SDK compatible with the project's configured SDK, and Android Studio or Gradle.

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

The regression suite covers recovery checkpoints, fault injection, ZIP restoration, SAF compatibility, archive integrity, storage planning, localization, and updating. Some Robolectric SDK dependencies may require network access on the first test run.

## Credits, support & license

KaiHatch brings the storage-saving extraction idea of [**HatchZip**](https://github.com/xevrion/hatchzip), created by **[xevrion](https://github.com/xevrion)**, to Android. KaiHatch's application is implemented in Kotlin and Jetpack Compose, with its own Android interface and additional features.

Built and maintained by Biplov. Feedback and bug reports are welcome in [GitHub Issues](https://github.com/biplov13b/KaiHatch/issues). You can support development on [Ko-fi](https://ko-fi.com/biplov13b).

Copyright 2026 Biplov Biswas. Licensed under the **Apache License, Version 2.0**. See [LICENSE](LICENSE), [NOTICE](NOTICE), and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
