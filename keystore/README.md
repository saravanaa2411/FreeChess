# Debug keystore (NOT the release key)

`freechess-debug-only-not-release.keystore` is the shared **debug-only** signing key
for KuttyKnight.

- Local debug builds and CI debug builds both use this key.
- Every debug APK uses the same key, so a new debug APK installs over an older
  debug APK, from any computer or CI run.
- This is **NOT the release key**. Never sign a release with it.
- It is safe to commit: it is a public debug key with the standard Android debug
  password. The password and alias have no secret value.

| Item | Value |
|---|---|
| File | `keystore/freechess-debug-only-not-release.keystore` |
| Store type | PKCS12 |
| Store password | `android` |
| Key alias | `freechess-debug-only` |
| Key password | `android` |
| Certificate owner | `CN=FreeChess DEBUG ONLY - NOT RELEASE KEY, O=FreeChess Debug Key, C=US` |
| Certificate SHA-256 | `8E:13:1B:0D:C7:94:4D:46:87:47:B3:7A:5B:87:99:B7:0D:99:CA:7D:5B:14:E2:8E:FC:16:6B:8D:16:04:3E:86` |

To check the key on your computer:

```bash
keytool -list -v -keystore keystore/freechess-debug-only-not-release.keystore -storepass android
```

## Release key

The future release (upload) key is **not** in this repo. Keep it in GitHub
secrets (and in a safe backup). Never reuse the debug key for a release.

The release build takes its signing data from these environment variables.
A release workflow will map GitHub secrets to them:

| Environment variable | GitHub secret | Meaning |
|---|---|---|
| `RELEASE_KEYSTORE_FILE` | (path to the decoded file) | Path to the release keystore file |
| `RELEASE_KEYSTORE_PASSWORD` | `RELEASE_KEYSTORE_PASSWORD` | Keystore password |
| `RELEASE_KEY_ALIAS` | `RELEASE_KEY_ALIAS` | Key alias |
| `RELEASE_KEY_PASSWORD` | `RELEASE_KEY_PASSWORD` | Key password |

Store the release keystore in GitHub as a base64 secret (for example
`RELEASE_KEYSTORE_BASE64`). When a release workflow is added, it should decode
that secret to a temporary file and set `RELEASE_KEYSTORE_FILE` to that path.
If these variables are not set, release builds stay unsigned.
