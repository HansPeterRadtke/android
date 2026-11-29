# Android03: retained manual recording and reconnect identity

This is an **opt-in source-only client change** paired with the DevTests voice WebSocket server `manual-recording-idempotent-reconnect` protocol. It preserves one manual PCM recording and one upload identity when the user explicitly requests transcription, then temporarily loses the server acknowledgement. No phone app was installed, no credential was embedded in an APK, no production Jetson service was restarted, and no user recording was sent during development.

## What the user does and what the app must preserve

The user may switch automatic transcription off, explicitly record speech on the phone, listen to the saved recording, then press **Transcribe**. That action records exact PCM data. The client calculates SHA-256 over the **exact byte sequence it will transmit**, not a text transcript or WAV file wrapper. A new random 128-bit hexadecimal ID identifies that explicit capture. Both the ID and SHA are committed synchronously to the app-private `voice_agent_history` preferences before the first outgoing WebSocket frame, rather than relying on a volatile in-memory retry flag. The independent audio file retains its original durable on-disk copy; this source change does not replace audio persistence.

Each manual upload sends `begin_manual_utterance` with optional `manual_upload_id` and `manual_audio_sha256`, followed by unchanged binary PCM and `end_utterance`. If the network disappears or the app is recreated while this same recording is retained, a later explicit retry reuses the **same** ID and SHA. A different explicit capture resets the prior ID before deleting prior saved audio and receives a fresh one even when the new PCM is byte-identical to the old recording. The stored identity is never built into the APK, embedded in the URL, nor printed into ordinary diagnostics.

An existing persisted ID with a missing/mismatched digest is ambiguous: the app **refuses** to silently generate another operation identity, leaves the original recording available, and presents a manual-review state. Invalid server upload identity or a content collision similarly inhibits repeated automatic upload. Only the user’s separate Send after review can submit text to SWAAG. The upload ID never authorizes execution, and the client still requires a separately provisioned private WebSocket credential.

The new server includes `manual_upload_id` with a final manual ASR acknowledgement and with its matching restored draft. The app refuses a returned ID that conflicts with the currently retained recording. A **nonempty** manual ID is also refused when that recording is no longer locally relevant, even if it matches a previously valid ID: a late reply on the still-open socket must not replace the next recording's draft. Non-manual ASR has no manual ID and is unaffected. The paired November 29 protocol now requires an explicit compatible receiver before uploading a saved manual recording. Older receivers that omit the capability or the exact ID/hash do not receive automatic or explicit manual PCM uploads from the new client; the saved recording remains local for review. The shared release string is not sufficient capability evidence. An old client omitting the two request fields also continues using its legacy protocol. A stale WebSocket listener is still ignored via the existing generation fencing.

## Important concurrency and effect boundaries

One uploader at a time owns raw PCM. While that uploader remains in flight, pressing Record cannot delete its saved PCM or durable ID; the app instead shows the existing manual-review status and waits for the original uploader to release its socket. After an uploader has finished, an **explicit new recording** revokes the old locally queued retry and pending manual-submit cleanup before replacing the recording identity; a late old-ID ASR final cannot be applied to the new audio. Its original socket pointer must remain the current connection while transmitting frames and before ending the recording. If that connection is replaced mid-upload, the old uploader stops, leaves the PCM/ID intact, releases its single-flight guard and may schedule one same-ID retry only after the replacement socket has a healthy hello and manual recording remains pending. A local cancellation disables further frames/end markers and never causes a newly generated request ID. An answer arriving with a conflicting manual ID cannot clear an unrelated local recording’s pending state.

The **server** deduplicates only after a complete matching manual recording has been recognized and persisted as the **latest unsubmitted, unedited** speech draft. It is not a guarantee of in-flight recognition deduplication, packet-level resumable upload, speaker authorization or arbitrary at-most-once action execution. The actual model and tool handoff remains separately guarded by SWAAG’s durable operation identity. Do not promote the audio retry to automatic agent submission while the separate semantic turn detector and speaker identity remain unqualified.

## Interrupted replacement of a saved manual recording — November 29

A source review found a real **crash consistency window** in the preserved
W115 client. On an explicit NEW capture it committed removal of the prior
upload ID before removing the prior saved PCM. If Android died between those
two operations, the old PCM could later be restored without its ID, and the
next transcription would generate a different ID for the old recording. This
is a source-ordering fact, not a reproduced physical power-loss result.

The corrected client commits a `manual_recording_replacement_pending_v1`
tombstone in the **same** app-private preference transaction that removes the
old upload ID/hash. Only after this transaction succeeds may it clear old PCM
and begin a new capture. If that write fails, old audio and identity remain
unchanged. While the marker is present, restoring a lingering file on launch
and uploading a manual recording both fail closed, retaining the private
bytes without treating them as newly recorded speech. The marker is removed
only after fresh PCM is written to the app-private file and `fsync`-ed, and
the marker-removal preference `commit` succeeds. A failed finalization keeps
transcription disabled rather than silently generating a new operation ID.

The capture finalization guard is held through the posted UI-thread save:
pressing Record again between Stop and the previous save callback cannot
clear the in-progress audio. The same guard also pins the microphone mode
that was active when recording began: changing the settings checkbox after
Stop (but before finalization) cannot redirect previously captured manual PCM
to automatic WebSocket uplink or bypass its pending save callback. If storage failed, a local status instructs the
user to review storage rather than sending or retrying; the file and any
previous original evidence are never reused with an invented ID. These
source-level guards are deterministic; Android process-kill, filesystem
power-loss and actual Blackview microphone/reconnect outcomes remain
separate acceptance checks and have not been claimed.

`VoiceManualCaptureEpochPolicyTest` covers a legitimate prior recording,
interrupted replacement, failed persistence, uncommitted tombstone and
concurrent uploader refusal. Original W115 client and server source remains
preserved; no physical device state or shared voice service was changed.

## Tested source scope and remaining acceptance

The independent pure-Java `VoiceManualUploadIdentityTest` checks new random IDs, exact PCM SHA-256, stable reuse, malformed or mismatching retained identity, and stale server acknowledgement. The Android module’s offline Gradle unit/compile checks must also pass on a clean authoritative `origin/main` snapshot. All previous tests and source owned by the voicebutton/keyboard/Android workers in the separate dirty Nitro checkout are preserved and excluded from staging.

No source-only test proves that the Blackview XPLORE 1 has installed this SWAAG Android03 app or that its microphone and speaker work. As of this date, the Blackview has a different project’s app, and one earlier credential-free Android03 APK installation **failed** without a reliable Android installer error. The denied/uncertain install is not repeated or evaded by this work. Production remains the previously pinned installed Jetson WebSocket source with `ready=false` due to the missing Thor turn classifier. Real release must first reconcile the client/server versions, inspect concurrent repository work, obtain an authorized safe install/update path, and verify the full physical recording/transcription/editor/Send/playback/reconnect experience without executing any real external command.

## Negotiated recording retry, November 29

The paired server announces integer `manual_upload_protocol: 1` in its
authenticated hello and emits `manual_upload_ready` for that same connection
generation only after history and any pending review draft are restored.
The client waits for both before sending any manual PCM, even for a new
explicit request. An old server continues to support its existing clients;
the new client retains local audio rather than sending to a receiver without
the capability. This intentionally withholds manual upload on the currently
older deployed receiver until the paired upgrade is separately accepted.

A correlated final or restored draft includes both upload ID and original PCM
SHA-256. An unrelated typed receipt cannot clear saved audio. Duplicate
negotiated uploads are drained and verified before a final receipt, so an early
ACK cannot stop the client's end marker. Rejected uploads fence late binary
frames. This is completed-draft retry protection, not speaker authentication
or proof of deduplicated in-flight model inference. Legacy clients retain their
existing early acknowledgement sequence. Physical phone and installed server
acceptance remain separate.
