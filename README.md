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

## Licences

The [Geist](https://github.com/vercel/geist-font) typeface is used under the [SIL Open Font License 1.1](licenses/Geist-OFL.txt).

This is an independent project, not affiliated with Gladen or Mosconi.
