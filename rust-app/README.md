# NAHBAL PHARMA — Rust Native Migration

This directory is the isolated Rust/Slint Android implementation track.
The existing Kotlin application on the `main` branch is intentionally untouched.

## Stack
- Rust for application logic.
- Slint for the native Android UI.
- Android NativeActivity through Slint's Android backend.
- Minimal dependencies; no background polling or network permission in this starter.

## Build locally (Linux)
Install Rust 1.95+, Android SDK/NDK r30+, Java, and cargo-apk2.

```bash
rustup target add aarch64-linux-android
cargo install cargo-apk2
cd rust-app
cargo apk2 build --target aarch64-linux-android --lib --release
```

## Migration safety
The Rust core now contains typed supplier/product/tender models, Arabic/English search normalization, expiry evaluation, CSV escaping, and a SQLite repository with automated persistence and referential-integrity tests. The Slint screen remains a navigation prototype: Android UI forms, media picker/camera integration, scheduled notifications, PDF/XLSX generation, settings/password flows, and full legacy Room migration remain separate implementation milestones and are not claimed complete. Existing production data must be migrated and verified
before changing the application package or publishing an update.

## Size and battery
Release uses size optimization, LTO, one codegen unit, and stripped symbols.
No battery or APK-size claim is made until the produced APK is measured on-device.
