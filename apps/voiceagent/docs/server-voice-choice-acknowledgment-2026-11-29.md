# Server voice-choice feedback in Android Voice Agent — 29 November 2026

The existing General Voice Agent setting `Requested server voice ID` was
transmitted in the authenticated `client_state` but there was no verified
server-side response. Now the client explicitly sends `voice_id` even when
blank (the user's default choice), and accepts the new nonfatal server `voice`
selection receipt. The settings panel shows exactly the *configured* server
voice or a rejection. If the requested voice is unavailable, a foreground
notification explains that Easton remains the configured voice. The display
never echoes the raw untrusted requested voice or claims that sound was
heard. The receipt is protected by the existing paired WebSocket, not a
separate anonymous endpoint.

Only the running Phonon Easton service is currently verified. Selecting KITT,
Maeve or another name in the field does not load or switch the remote model.
The new protocol makes unsupported choices visible instead of pretending
they succeeded. Generic Android03 clients which do not include `voice_id`
receive no new server events. Configuration feedback does not change the
user's recording, manual review, draft-claim state, auto-send authority,
reconnect, speaker routes or playback receipts.

The pure deterministic receipt test checks supported Easton, unsupported
names and malicious/malformed server labels; full Android03 and VoiceAgent
unit tests and an actual private debug APK build are required after edits.
The change is not proven on the physical Blackview, and the installed
Jetson voice server predates this protocol until a coordinated safe rollout.


The first private debug package of this source was built as Voice Agent
version 0.4, which duplicates the previous installed-version identifier.
The final source candidate is therefore explicitly versioned 0.5, build
code 5, so later private package checks can identify the revised client
without guessing from file timestamps. This is not evidence of an actual
installation on the Blackview. The Android03 application is a distinct
package and retains its own version.
