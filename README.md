# Soreno

Rovian's app store for Android. Soreno downloads the official Rovian apps from their own GitHub releases, has Rovian Defender check every file before Android sees it, and keeps the apps it installed up to date. It is built in the Rovian design pattern (the "Hey, Catherine" screens).

- **Today**: story cards made only from real things: updates ready, versions being built, dates on the release calendar, new releases, and apps to meet.
- **Apps**: your shelves (All, Installed, Updates, Coming soon) with each app as a big card.
- **App pages**: the app's Liquid Glass icon, a Get button that becomes a progress ring, its version, size and type, what's new from its release notes, and what it can access, read from the APK before you download it.
- **Get**: confirm with your fingerprint, face or PIN; a ring draws round the fingerprint and turns into a tick, then the download starts.
- **Rovian Defender**: before installing, Soreno checks that the file is the one GitHub built (SHA-256 from the catalogue), that it is the app it says it is, that it is signed by the same developer as the version on your phone, and that it is a release build. A mismatch stops the install.
- **Updates**: apps Soreno installed update by themselves on Android 12 and later, each checked by Defender first. A switch on You turns this off.
- **Release calendar** and **You** (Rovian ID sign-in and your Vale storage).

The list of apps is the Rovian catalogue (`rovian-catalog.json` on FORMA's `catalog` branch), built from each app's real GitHub release with its size, SHA-256, version and permissions.

## Building

CI builds `Soreno.apk` on every push and records a film of the screens to the `film` branch. A push to `main` publishes the APK as a pre-release.

Releases are signed with the Rovian release key, which lives only in two GitHub secrets: `ROVIAN_KEYSTORE_BASE64` (the key file, base64) and `ROVIAN_KEY_PASSWORD`. Without them a build is signed with a throwaway key, so a later build won't install over it.

Fonts: Inter (SIL Open Font License, `third_party/Inter-OFL.txt`).
