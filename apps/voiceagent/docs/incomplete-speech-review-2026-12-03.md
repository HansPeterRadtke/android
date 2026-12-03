# Incomplete recognition: review and replay

## Existing voice conversation screen contract
Mode: action and monitoring. Purpose: understand whether speech was completely
recognized and recover missing words before explicitly sending it. The main
questions are whether recognition succeeded, whether my audio remains available,
and what I can do next. Existing status text gives the answer, the editable
draft contains only recognized/user-entered words, and the existing user-audio
player replays the retained source. A blank audio-only draft remains visible
but Send requires text. No new automatic action, dialog, or microphone permission.

Secondary questions: what text survived, and what was actually recorded?
Use the current editor and replay control. Hidden by default: model errors,
paths, server requests, and technical history identifiers. Trust state: current
authenticated connection, exact draft identity, explicit incomplete recognition,
restored review state, and replay availability. A verified retained draft/audio
identity is a result; an ASR failure is not silence or a complete transcript.
Actions: review, replay, edit, explicitly Send or discard as already supported.
Never auto-send an incomplete draft, label it complete, invent words, or treat
missing audio as available. Check correct readable status, stale connection
fence, blank and partially recognized drafts, saved local manual recording,
reconnect, replay, edit, and no new automatic send path. Device layout and
actual physical-phone playback remain separate release acceptance.

## Protocol
The receiver's new boolean `asr_incomplete: true` on a final/history draft
means some captured speech could not be recognized. A corresponding
`awaiting_send` state uses reason `speech_recognition_incomplete`.
The actual captured PCM remains replayable; recognized text may be empty
or omit words. The existing editor and replay affordances are preserved.
The Android client uses a specific review explanation for all three
paths (initial final, state, restored history), never clears the owner's
manual audio based on an unbound acknowledgement, and does not infer a
complete recording from an error. Older servers lack the new marker and
retain their existing behavior. Older clients receive the existing review
state and explicit false automatic-send flag.

Private development candidates: Android03 1.6.12 (code 19) and Voice Agent
0.6.11 (code 17). The server and app require coordinated live deployment
and actual phone acceptance. Unit/source integration and isolated loopback
tests do not establish live speech recognition accuracy or latency.
