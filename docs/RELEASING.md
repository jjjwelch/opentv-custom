# Releasing

Pushing to the `release` branch publishes a new version. GitHub Actions does the rest.

1. In `app/build.gradle.kts`, raise `versionCode` by one and set the new `versionName`. Android uses
   `versionCode` to decide what counts as an upgrade, so it must go up every time.
2. Add a section for the version at the top of `CHANGELOG.md`. It becomes the release notes.
3. Commit, then push:

   ```bash
   git push origin main
   git push origin HEAD:release
   ```

`.github/workflows/release.yml` runs the tests, builds and signs the APK, tags the commit as
`v<versionName>` and attaches `opentv.apk` to a GitHub release. Pushing a `v*` tag works too.

Installed copies check for new releases and offer the update.

## Version numbers

`0.14.4-18` means the 18th version of this fork built on OpenTV 0.14.4.

## Signing

Releases are signed with this fork's own key, supplied through four repository secrets:
`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. Without them the build falls
back to the Android debug key, and the result won't install over an existing copy.

**Keep a backup of the keystore somewhere other than GitHub.** Secrets can't be read back once saved.
If the key is lost, every installed copy has to be uninstalled before it can take a new version.

If you fork this repository, create your own key:

```bash
keytool -genkeypair -v -keystore upload.jks -keyalg RSA -keysize 4096 \
  -validity 10000 -alias opentv
```

`KEYSTORE_BASE64` is that file encoded with `base64`.
