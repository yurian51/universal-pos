# UNIVERSAL POS — Ultimate Enterprise
**Developer:** ALTAVOX TECH (`https://altavox.space`)  
**Architecture:** Hybrid Flutter (UI, POS Domain Engine, Offline SQLite, Cross-Platform Apps) + Kotlin (Android Native Hardware, Security Vault, Background Sync & Diagnostics) bridged by **9 Type-Safe Pigeon Channels**.

## Target Platforms
- **Android**: Flutter Application Engine + Kotlin Native Hardware & Services (`universal_pos/android/` & live compiled `:app` Android module `space.altavox.nativebridge`)
- **iOS**: Flutter + Swift `UniversalPosBridgePlugin`
- **Windows**: Flutter + C++/Win32 `UniversalPosWindowsBridge` (Win32 TCP/Spooler + DPAPI)
- **macOS**: Flutter + Swift `UniversalPosMacBridgePlugin` (POSIX TCP/Keychain)
- **Linux**: Flutter + C++/GTK `UniversalPosLinuxBridge` (CUPS/TCP/libsecret)
- **Web**: Flutter Web + Browser `pos_web_bridge.js` (WebUSB/WebNFC/WebAuthn/IndexedDB capability-gated)

## Environment Note
In this cloud AI Studio container, Android Gradle (`:app`) is provisioned and verified directly. Flutter SDK, Xcode, and desktop toolchains run via CI or local workstations using `scripts/verify_hybrid_builds.sh`.
