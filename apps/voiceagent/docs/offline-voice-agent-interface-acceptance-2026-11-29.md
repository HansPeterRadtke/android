# Voice Agent: offline Android UI acceptance, November 2026

The General Voice Agent version **0.6** is the thin Android interface to the
shared server, not a separate on-phone speech or reasoning implementation.
Android03 **1.6.1** supplies its shared capture-mode and reconnect transport.
These are **privately built and signed** debug packages, not installed owner
phone releases.

## Real Android emulator scope

On a newly provisioned Android 14, API 34, x86-64 virtual device, the existing
private Voice Agent debug APK launched and displayed the conversation editor,
microphone control, Customize panel, server-connection button and settings.
When the app had **no private server credential**, the screen showed **Connect
this phone** and explained that the user may edit text without sending it.
No server authorization, Raspi pairing, SWAAG tool execution or microphone
recording was undertaken. The test guest was isolated from outbound IPv4 and
IPv6 networking before any APK was installed. No other QA emulator or owner
phone was used.

The actual rendered settings control switched **automatic transcription OFF**,
which immediately unchecked and disabled **automatic sending**. Turning
transcription back ON did not re-enable automatic sending. An independent
read of the app's saved preferences following an Android process restart
confirmed `transcribe_automatically_v1=true` and `send_automatically_v3=false`.
Manual `adb input text` did not deliver an entire long synthetic string during
a heavily loaded emulator session; the app retained exactly the shorter text
it received. That observation is not classified as application truncation or
as successful full-length text-input acceptance. The reproducible Android
instrumentation test below uses the native editor directly and verifies that
the *complete* text survives Android activity recreation.

## Controlled instrumentation regression

`VoiceAgentOfflineInterfaceTest.java` launches the **real**
`GeneralVoiceAgentActivity` in Android instrumentation, opens its actual
settings dialog, toggles automatic transcription off/on, verifies that
sending remains disabled until the user deliberately requests it, and checks
an exact private draft across activity recreation. It checks both current
visual widget states and saved settings.

This test is deliberately **fail-closed** on any arbitrary device. It assumes
an emulator fingerprint; requires a unique app-private file named
`voice_offline_ui_canary` whose complete value is
`offline-voice-agent-ui-acceptance-v1`; and skips whenever a private Voice
Agent server credential is present. Neither app credentials nor the owner's
network configuration are bundled into the test. The operator must separately
verify the chosen virtual device belongs to the current test worker, prevent
all outbound guest networking, and choose the **exact** test ADB serial.
The `GrantPermissionRule` is intentionally absent: no automatic microphone
or Bluetooth permission can be granted on a physical device by this test.

Rebuild and run only on an independently owned **offline** emulator, not a
shared QA session or physical device. Use the existing Android toolchain and
a separately admitted Gradle/emulator CPU and RAM reservation, then build
`./gradlew :apps:voiceagent:assembleDebugAndroidTest --offline`. Install the
matching exact-version private Voice Agent debug APK and its instrumentation
APK on the owned emulator and explicitly run the test class with AndroidJUnit4.
The private marker is created only within that isolated installed app's
sandbox. Never move any token, live credential, phone settings or user audio
to the emulator. Retire the owned virtual device and process after archiving
its verified results.

## What this does not demonstrate

An emulator UI test is not a physical Blackview speaker, Bluetooth,
microphone, continuous hands-free conversation, owner-speaker identity,
barge-in, or server-side permission acceptance. Only Phonon Easton is the
current proven live English output service. MOSS TTSD is the owner's
relative long-form narration preference, not a measured real-time Voice Agent
backend. Older German KITT experiments are distinct from the approved
server-based assistant and did not authorize a new assistant installation.

The real Jetson voice gateway still runs an earlier pinned source; publishing
server or Android tests does not update the installed service. The Thor
semantic turn detector and SWAAG agent need independent health/authority
acceptance before automatic task submission is enabled. Match installed
client/server revisions, use safe no-action acoustic tests on the real phone,
and verify genuine first-audible latency and interruption before claiming a
usable hands-free release.

## Runtime-test packaging correction

The first actual AndroidJUnitRunner invocation **failed before the intended
UI assertions**, even though javac and the APK build succeeded: the running
test process could not load `com.google.common.util.concurrent.ListenableFuture`
when `ActivityScenario.launch` was reached. Gradle had resolved version 1.0
transitively and the cached JAR contained the interface, but inspection of
the generated *shrunk instrumentation APK* found only DEX references to the
interface, not its class definition. This is an instrumentation packaging
fault, not evidence of a failure in the Voice Agent microphone or mode logic.

The initial test-only dependency and ProGuard retention attempt was
**ineffective**: although Gradle rebuilt an R8 intermediate artifact, the
instrumentation APK checksum remained identical and still lacked the class.
A subsequent test using Android's native `Instrumentation.startActivitySync`
and `Activity.recreate` **still failed** on the same missing class when the
first **Espresso** `onView` action executed. Both failures and the ineffectual
ProGuard experiment are retained with exact private APK hashes. The current
candidate removes **both** the AndroidX `ActivityScenario` and Espresso runtime
calls from this one test, using Android's platform `UiAutomation` accessibility
nodes for actual UI clicks and visible values. The original app build and
minification settings remain unchanged. This **revised instrumentation test
passed on the actual owned, offline Android 14 emulator** with the runner's
`OK (1 test)` and final individual test `INSTRUMENTATION_STATUS_CODE: 0`.
The test verified UI off/on state, disabled automatic sending on manual mode,
full direct-editor draft persistence across activity recreation, and restored
automatic transcription without automatically enabling Send. The native test
APK did not need to define the Guava interface because it never loaded the
AndroidX APIs that require it.

Important: both the failing and passing Android instrumentation runs returned
`INSTRUMENTATION_CODE: -1`, and the host `adb shell am instrument` process
returned status zero. These values **alone do not distinguish success from
failure**. Compare the actual runner summary (`OK (1 test)` versus
`FAILURES!!!`), per-test status code, and absence of errors. Compilation and
APK installation likewise are not behavioral acceptance. Exact red/green
runner logs, APK digests, and isolated test screenshots/accessibility trees
remain in the private evidence folder, not the public repository.
