# XC1 Launcher

Android launcher prototype (XC1 Console) built with Kotlin + ViewBinding.

## Features in MVP
- Horizontal onboarding: splash, language, time, gamepad setup
- Console home with tile row, app details, launch animation
- PC desktop mode with virtual cursor, taskbar, Start menu
- Two-finger quick menu
- GitHub Actions workflow for debug APK build

## Build
Push to GitHub and run the `Build APK` workflow, or locally:

```bash
gradle assembleDebug
```

APK output: `app/build/outputs/apk/debug/*.apk`
