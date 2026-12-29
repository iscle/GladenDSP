# GladenDSP2 — Project Conventions

Android client for Mosconi / Gladen DSPs, a port of the Windows tuner `Gladen6to8`. The Windows source is the authoritative reference for wire protocol, defaults, and feature semantics — check it before guessing. It is a .NET app: download [MOSCONI-GLADEN_GUI_1.zip](https://www.gladen-audio.de/download/DSP_GUI/MOSCONI-GLADEN_GUI_1.zip) and decompile `Gladen6to8.exe` (e.g. with `ilspycmd`).

## Architecture

Clean Architecture + MVVM with Hilt. Three layers, dependencies point inward (data → domain ← ui).

```
ui/feature/<screen>/     Compose screens + HiltViewModels (state holders only)
ui/navigation/           Navigation 3 routes, AppNavigation, reconcile()
ui/designsystem/         Shared composables (Panel, Segmented, ValueSlider, Fader, ResponseGraph, …) and Format
ui/theme/                Colours (one hue per output), type, shapes

domain/model/            Pure Kotlin data classes (Preset, BiQuadFilter, DspModel, …)
domain/dsp/              Biquad design and frequency response
domain/repository/       Repository interfaces — the contract data/ implements
domain/connection/       ConnectionState, ConnectionEvent, SavedDevice
domain/usecase/          Logic that belongs to no single model

data/repository/         Repository impls (Hilt @Singleton, injected as interface)
data/protocol/           DataExchanger, ReplyAssembler, PresetTransfer, planWrites + per-opcode Codec objects
data/transport/          SerialTransport with a Bluetooth SPP and a USB implementation
data/presetio/           Preset files: the Windows app's .628 XML and the app's own JSON
data/db/                 Room (devices and their presets)
data/bluetooth/          Scanner / permission helpers
```

Cross-layer rules:
- ViewModels depend on repository **interfaces** (`domain/repository`) and use cases — never on `data/` impls directly.
- `TuningRepository` is the only way to change a preset. ViewModels call `edit { preset -> … }`; the repository works out what to send. Screens never talk to the device.
- Composables receive callbacks and state. The tabs of `WorkspaceScreen` receive their ViewModel from it, because they share one navigation entry; everything below a screen gets values.
- Domain models stay framework-free (no Android imports).

## Use cases — when to write one

Write a use case when the work spans multiple repositories, encodes policy, or has non-trivial logic (e.g. time-alignment math).

**Skip the use case** when the call is a one-line pass-through. ViewModels can call `repository.foo(...)` directly — wrapping that in `FooUseCase.invoke()` adds a file and an indirection for nothing. If a use case body is `repo.x(y)`, delete the use case.

Suffix non-trivial use cases with `UseCase`. Constructor-inject dependencies; expose a single `operator fun invoke(...)`. Return a typed `Report` data class when callers need success/failure detail.

## Code hygiene

- **Always delete unused code.** When a refactor removes the last caller of a function, delete the function. When an import becomes unused, delete it. No `@Suppress("unused")` placeholders. No commented-out blocks. No "kept for backwards compatibility" stubs unless we have an actual caller.
- Avoid speculative abstractions. Three similar lines beat a premature helper.
- Don't add error handling for cases that can't happen. Trust internal code; only validate at system boundaries.
- Default to no comments. Add one only when the **why** is non-obvious (hidden constraint, workaround, surprising behavior). KDoc on public domain types and use cases is welcome — explain semantics, not syntax.

## Testing

**Always write tests alongside the implementation.** Every non-trivial change should ship with tests — protocol fixes, codec changes, use-case logic, math helpers, repository contracts, ViewModel state transitions. Tests are not a follow-up; they're part of the diff that introduces the behavior.

What to test:
- **Wire codecs**: byte-exact assertions against the Windows source's formulas (e.g. `MixerCodec` scales percent × 1.28 — assert 0%→0, 50%→64, 100%→128/-128 explicitly, plus a full round-trip sweep over the valid domain).
- **Domain math** (`ComputeTimeAlignmentUseCase`, `CrossoverTemplate`, `domain/dsp`): known inputs → expected outputs; include edge values (zeros, negatives, max).
- **Repositories**: drive them with `FakeDspDevice`, which answers byte for byte like a processor and deliberately shares no code with the codecs. Inject faults there (lost replies, rejected writes, pulled cable).
- **ViewModels**: state transitions on input events, with the fakes in `testing/` and `ViewModelRule`.
- **The whole app**: `AppTest` drives `MainActivity` against `FakeDspDevice`.

Files made by the Windows app's own code are the reference for biquads, response curves and `.628` files; see `testing/Fixtures.kt`. Do not regenerate them from this app.

What not to bother testing:
- Pixel-perfect rendering. `ScreenshotTest` draws every screen in several themes and sizes to `app/build/outputs/screenshots`; look at them after changing the UI.
- One-liner pass-throughs to a repo.
- Mock-only "did we call the method" tests that re-state the implementation.

Test layout mirrors source: `app/src/test/java/.../<package>/XxxTest.kt`. Run with `./gradlew :app:testDebugUnitTest` (single class: `--tests "<fqcn>"`). The repo already has JUnit 4, MockK, Robolectric, Turbine, and coroutines-test wired in `app/build.gradle.kts`.

## Compose conventions

- One screen = `XxxScreen.kt` (stateless except for hoisted state) + `XxxViewModel.kt` (Hilt). Use `FlowScreen` for pages outside the workspace and `TwoPane` for its tabs.
- Every number the user can change is a `ValueSlider` (drag, step, or type) and is formatted by `Format`.
- No text in code: strings live in `res/values` and `res/values-es`, and lint fails when one is missing. Units, numbers and names such as "Butterworth" stay in code. ViewModels hold a `UiText`; layers below report a `Problem`, whose text is a full sentence so that it can follow another one.
- Respect large fonts: labels in a fixed space use `FittingText`.
- ViewModels expose a single `StateFlow<UiState>` via `stateIn(viewModelScope, WhileSubscribed(5_000), …)`. Use `data class UiState` even when it's one field — it future-proofs the contract.
- Screens collect with `collectAsStateWithLifecycle()`. Don't `collectAsState()`.
- Navigation lives in `AppNavigation`. Routes are `@Serializable` and in `ui/navigation/Route.kt`. Pass `onSomething: () -> Unit` callbacks into screens; screens never touch the back stack directly. Entering and leaving a session is not navigation: `reconcile()` derives it from the connection.

## Wire protocol

`DataExchanger` is the only thing that talks to the device, one request at a time. Per-opcode `Codec` objects turn values into frames and back. `ReplyAssembler` finds replies in the byte stream by the opcode and length that are expected.

`TuningRepositoryImpl` keeps the state the device has confirmed. `planWrites(from, to)` lists the writes that lead from there to what the user sees; the repository sends the first one and plans again. That makes edits, preset copies and retries after an error the same thing. Full transfers (`PresetTransfer`) mute the outputs like the Windows app does.

Traps:
- Levels are attenuations: raw 0 is loudest. Delays start at 1, not 0, and a unit is exactly 1/48 ms at every sample rate; the Windows app shows it as 0.02 ms.
- Trigger thresholds run backwards: a lower value is more sensitive.
- The volume-adaption flag exists once per device, and can only be read from the identification reply.
- The input equalizer is mono but stored twice; both copies must stay equal.
- A device that was never written answers with 0xFF everywhere. Never load that as a preset.

Presets are stored by **device address**: Bluetooth MAC, `usb:…` for USB, `offline:<modelKey>` for offline setups (`DspModel.offlineAddress`).

## Connection lifecycle

`ConnectionState` is a sealed interface (Disconnected / Connecting / Handshaking / Locked / Connected / OfflineEditing / Error). `Locked` is a device with a PIN: nothing may be read or written before `unlock`.

After connecting, the user chooses on `SyncScreen` whether to load the presets from the device or to overwrite them. Never send stored presets on connect without that choice.

## Build / verify

- `./gradlew :app:compileDebugKotlin` — fastest smoke test that your changes compile + KSP works.
- `./gradlew :app:lintDebug :app:testDebugUnitTest :app:assembleDebug` — what CI runs.
- The repo is Gradle 9.5 + AGP 9.x + Kotlin 2.x with Compose Compiler plugin. Don't add `kapt` — we use KSP (Hilt + Room).

## Windows reference

When porting a feature, find the equivalent `frm*.cs` in `Gladen6to8/Gladen.Six2Eight/` and read it before designing the Android equivalent. Note: the Windows app uses modal dialogs for sync direction (`frmSyncDirectionQuestion`), channel usage (`frmChannelUsageQuestion`), and similar flows — on Android we prefer dedicated screens over dialogs when the choice gates the rest of the app.
