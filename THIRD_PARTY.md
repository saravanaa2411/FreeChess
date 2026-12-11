# Third-party software and data

This project is licensed under GPLv3. Every dependency below must have a
GPLv3-compatible license.

| Name | Version | License | Source | Use |
|---|---|---|---|---|
| Kotlin | 2.5.0 | Apache-2.0 | https://github.com/JetBrains/kotlin | Language and standard library |
| Jetpack Compose BOM | 2026.12.00 | Apache-2.0 | https://developer.android.com/jetpack/compose | UI toolkit (ui, foundation) |
| Jetpack Compose Material 3 | 1.5.0 (from BOM) | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/compose-material3 | Design system |
| AndroidX Activity Compose | 1.13.0 | Apache-2.0 | https://developer.android.com/jetpack/androidx/releases/activity | `ComponentActivity` and `setContent` |
| Android Gradle Plugin | 9.4.1 | Apache-2.0 | https://developer.android.com/build | Build tool. Not shipped in the APK |
| Gradle | 9.6.1 | Apache-2.0 | https://gradle.org | Build tool. Not shipped in the APK |

## To add later

| Name | License | Use | Status |
|---|---|---|---|
| Stockfish | GPLv3 | Chess engine | Not added yet. Record the exact version (tag or commit hash) and the source link here when it is added |

## License check

Apache-2.0 code can be included in a GPLv3 project. Keep the Apache-2.0 notices
and license text with the copied files.
