# Gladen DSP

[![Build](https://github.com/iscle/GladenDSP2/actions/workflows/build.yml/badge.svg)](https://github.com/iscle/GladenDSP2/actions/workflows/build.yml)

Android tuner for Mosconi / Gladen DSPs. It does what the Windows software does, from the driver's seat.

| Overview | Channels | Crossover | Equalizer |
| --- | --- | --- | --- |
| ![Overview](docs/overview.png) | ![Channels](docs/channels.png) | ![Crossover](docs/crossover.png) | ![Equalizer](docs/equalizer.png) |

## Features

- Levels, mute, polarity and delay for every output, alone or linked, with delays from measured distances
- Crossovers from 6 to 24 dB per octave, plus notch, shelf, band-pass and parametric filters
- 30, 25 and 9 band equalizers, and the input equalizer on models that have one
- Input routing with automatic switching to AUX and optical sources
- Four presets: switch, copy, import and export, including the `.628` files of the Windows software
- PIN protection and reset of the wired remote
- Offline setups to prepare at home and send later
- In English and Spanish, following the language of the phone

Delays are shown as the processor plays them. The Windows software rounds its steps, so for the same tuning it shows about 4 % less.

Supported models: 4to6, 6to8, 6to8 V8, 6to8 Pro, D2-80.6, D2-100.4, One 60.8 DSP and One 130.4 DSP.

Connect with a USB serial cable (USB OTG) or a Bluetooth serial (SPP) adapter. Android 6.0 or newer.

## Download

[Latest debug APK](https://nightly.link/iscle/GladenDSP2/workflows/build/master/app-debug.zip) (from latest successful build on `master`)

## Build

```sh
./gradlew :app:assembleDebug        # APK
./gradlew :app:testDebugUnitTest    # tests, no device needed
```

The conventions are in [CLAUDE.md](CLAUDE.md).

## Release

Raise `versionCode` and `versionName` in `app/build.gradle.kts`, then push a tag with the same version:

```sh
git tag v1.0 && git push origin v1.0
```

The [Release workflow](.github/workflows/release.yml) runs the checks, signs the APK and publishes it as a GitHub release. Started by hand, it only builds the signed APK and attaches it to the run. It needs the repository secrets `SIGNING_KEY_STORE_BASE64`, `SIGNING_STORE_PASSWORD` and `SIGNING_KEY_ALIAS`.

## Licences

The [Geist](https://github.com/vercel/geist-font) typeface is used under the [SIL Open Font License 1.1](licenses/Geist-OFL.txt).

This is an independent project, not affiliated with Gladen or Mosconi.
