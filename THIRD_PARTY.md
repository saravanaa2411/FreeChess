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
| Stockfish | 19 (tag `sf_19`, commit `edb0d9db`) | GPLv3 | https://github.com/official-stockfish/Stockfish/tree/sf_19 | Chess engine. Shipped in the APK as `libstockfish.so` for arm64-v8a, armeabi-v7a and x86_64. Built from source with the Android NDK |
| kotlinx.coroutines | 1.9.0 | Apache-2.0 | https://github.com/Kotlin/kotlinx.coroutines | Coroutines and Flow for the engine API |
| kotlin-test | 2.5.0 | Apache-2.0 | https://github.com/JetBrains/kotlin | Test helpers for `core-engine`. Test only, not shipped in the APK |
| JUnit 4 | 4.13.2 | EPL-1.0 | https://github.com/junit-team/junit4 | Test runner for `core-engine`. Test only, not shipped in the APK |

## Stockfish details

- Source: official repository, tag `sf_19`, commit `edb0d9db`, released 5 September 2026.
- Build: `make build ARCH=armv8|armv7|x86-64 COMP=ndk` with Android NDK r29.
  The script is `tools/build-stockfish.sh`.
- Network file: the NNUE network `nn-1a298aa575a0.nnue` (98,511,183 bytes) is
  compiled into the binary. No separate `.nnue` file is in the APK and no
  network download happens on the phone.
- The Stockfish license text is `Copying.txt` in the Stockfish source. The full
  GPLv3 text is also in `LICENSE` at the root of this repository.

## To add later

Nothing yet.

## License check

Apache-2.0 code can be included in a GPLv3 project. Keep the Apache-2.0 notices
and license text with the copied files.
