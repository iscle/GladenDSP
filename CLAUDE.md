# GladenDSP2 — Project Conventions

Android client for Mosconi / Gladen DSPs. Ports the Windows tuner (`Gladen6to8` in `/Users/iscle/Documents/SharedFolder/MOSCONI GLADEN DSP v1`) to Android. The Windows source is the authoritative reference for wire protocol, defaults, and feature semantics — check it before guessing.

## Architecture

Clean Architecture + MVVM with Hilt. Three layers, dependencies point inward (data → domain ← ui).

```
ui/feature/<screen>/     Compose screens + HiltViewModels (state holders only)
ui/navigation/           Navigation 3 routes + GladenNavDisplay
ui/designsystem/         Shared composables (FeatureScaffold, LongPressHint, …)

domain/model/            Pure Kotlin data classes (Preset, BiQuadFilter, DspModel, …)
domain/repository/       Repository interfaces — the contract data/ implements
domain/connection/       ConnectionState sealed interface + helpers
domain/usecase/          Use cases that orchestrate multiple repos / encode policy

data/repository/         Repository impls (Hilt @Singleton, injected as interface)
data/protocol/           DataExchanger + Frame + per-opcode Codec objects
data/transport/          BluetoothSppTransport, UsbSerialTransport
data/db/                 Room (PresetDao, entities)
data/prefs/              DataStore wrappers
data/bluetooth/          Scanner / paired-list / permission helpers
```

Cross-layer rules:
- ViewModels depend on repository **interfaces** (`domain/repository`) and use cases — never on `data/` impls directly. Exception: `ConnectionRepositoryImpl` is injected by class into use cases that need `exchanger()`; everywhere else, use the interface.
- Composables receive callbacks and state; never inject ViewModels into child composables — pass values down.
- Domain models stay framework-free (no Android imports, no kotlinx.serialization-only types leaking transport details).

## Use cases — when to write one

Write a use case when the work spans multiple repositories, encodes policy, or has non-trivial logic (e.g. multi-section device read/write, factory reset, time-alignment math).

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
- **Domain math** (`ComputeTimeAlignmentUseCase`, `CrossoverTemplate`, biquad calculator): known inputs → expected outputs; include edge values (zeros, negatives, max).
- **Use cases** that orchestrate repos: drive them with fakes (see `FakeDspDevice`) and assert the side effects (rows written, frames sent in order).
- **ViewModels**: state transitions on input events. Use `kotlinx-coroutines-test` + Turbine.

What not to bother testing:
- Compose layout / pixel-perfect rendering. Trust Material defaults.
- One-liner pass-throughs to a repo.
- Mock-only "did we call the method" tests that re-state the implementation.

Test layout mirrors source: `app/src/test/java/.../<package>/XxxTest.kt`. Run with `./gradlew :app:testDebugUnitTest` (single class: `--tests "<fqcn>"`). The repo already has JUnit 4, MockK, Robolectric, Turbine, and coroutines-test wired in `app/build.gradle.kts`.

## Compose conventions

- One screen = `XxxScreen.kt` (stateless except for hoisted state) + `XxxViewModel.kt` (Hilt). Use `FeatureScaffold` for editor screens so the top-bar / back-arrow chrome stays consistent.
- ViewModels expose a single `StateFlow<UiState>` via `stateIn(viewModelScope, WhileSubscribed(5_000), …)`. Use `data class UiState` even when it's one field — it future-proofs the contract.
- Screens collect with `collectAsStateWithLifecycle()`. Don't `collectAsState()`.
- Navigation lives in `GladenNavDisplay`. Routes are `@Serializable` `data object`s / `data class`es in `ui/navigation/Route.kt`. Pass `onSomething: () -> Unit` callbacks into screens; screens never touch the back stack directly.

## Wire protocol

`DataExchanger` is the only thing that talks to the device. Per-opcode `Codec` objects encode/decode Frames; `DataExchanger.readX / writeX` round-trip them with a `Mutex`, 500 ms timeout, 20 ms inter-call gate. Mirror the PC source's `Gladen.Six2Eight.DataExchanger` — same pacing, same retry behavior. New opcodes need both a Codec and a `DataExchanger` method.

Slot persistence is by **device address**: BT MAC for Bluetooth, `"usb:<vid>:<pid>"` for USB, `"offline:<modelKey>"` for offline editing (`ConnectionState.editorAddress` resolves this).

## Connection lifecycle

`ConnectionState` is a sealed interface (Disconnected / Connecting / Handshaking / Connected / OfflineEditing / Error). `isEditable` / `isOnDevice` extension props are the source of truth for "can the editors run?" and "is a real device on the wire?" — don't re-derive this in ViewModels.

On a real-device connect we now route to `Route.SyncOnConnect` (download / keep / reset) before reaching `Home`. Offline-editing bypasses that screen. Do not auto-replay dirty presets on connect — sync direction is an explicit user choice.

## Build / verify

- `./gradlew :app:compileDebugKotlin` — fastest smoke test that your changes compile + KSP works.
- The repo is Gradle 9.5 + AGP 8.x + Kotlin 2.x with Compose Compiler plugin. Don't add `kapt` — we use KSP (Hilt + Room).
- Pre-existing `-Xannotation-default-target` warnings on `@Inject`-on-constructor-param are noise; ignore them unless they become errors.

## Windows reference

When porting a feature, find the equivalent `frm*.cs` in `Gladen6to8/Gladen.Six2Eight/` and read it before designing the Android equivalent. Note: the Windows app uses modal dialogs for sync direction (`frmSyncDirectionQuestion`), channel usage (`frmChannelUsageQuestion`), and similar flows — on Android we prefer dedicated screens over dialogs when the choice gates the rest of the app.
