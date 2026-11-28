# Android03 reply playback and durable server acknowledgment

The SWAAG voice server must not treat downloading an assistant's audio as
proof that the user actually heard it. A `WebSocket.send`, receipt of the last
network PCM packet, or successful `AudioTrack.write` only means bytes were
*queued*, not necessarily played through the hardware audio device.

The voice assistant player now waits for Android `AudioTrack`'s **playback
head** (the OS count of PCM frames consumed by the selected output route) to
reach the final written frame after the server has sent the audio-end event.
This confirms software-level playback progress, not whether a person heard
sound: muted volume, headphones or Bluetooth hardware can still fail to make
speech audible, and those require real device acceptance.
A bounded wait runs on the existing playback thread, never the Android UI
thread. No `playback_completed` acknowledgment is sent for audio that is
empty, paused, manually stopped, cancelled, still buffering, an ordinary
user-requested replay, or whose output device never reports completion.
The previously supported playback controls, layout, microphone capture and
bounded PCM buffer remain intact. Pending sound after network EOF still
shows the playback state instead of falsely displaying conversation-ready.

When Android reports that the playback head reached the end, the client
sends the *exact* server-provided `turn_id`, `stream_id`, and audio `generation`
as a
`playback_completed` message through the existing protected WebSocket.
The client retains a pending receipt until an authenticated matching
`playback_ack` confirms that the **server persisted** the completed state.
After a connection failure the pending same-stream proof may be sent again,
which the server already handles idempotently. A different turn, stream ID
or generation cannot acknowledge the current one. A new answer, explicit
cancel or user stop fences stale callbacks and discards old playback state.
This does not grant any new authority to execute SWAAG tools or speech
commands; the unknown-speaker manual review rule remains unchanged.

Source and unit checks:
`VoicePcmPlayerView.java`, `VoicePlaybackCompletionPolicy.java`,
`VoicePlaybackReceiptPolicy.java` and corresponding policy JUnit tests.
The server's existing actual WebSocket no-action test with a previously
recorded reply separately demonstrated **exact PCM restoration and normal
playback ACK with no fourth replay**. That server test was not rerun as part
of this change; it cannot replace actual phone output-device verification.

A successful offline Android debug build with an **empty voice-service
credential** proves compilation and deterministic policy tests only. It
cannot authenticate to the private server and must never be installed or
advertised as a usable voice application. Still required: physical Android
`AudioTrack` measurements on the owner's intended device, Bluetooth
routing and interruption handling, microphone echo, accurate owner-speaker
verification and production-safe server rollout. Those are not proven by
this source patch.

## Streaming startup reserve — November 28, 2026

A measured eight-chunk warm English Phonon/Easton PCM stream through the
existing Jetson-to-Nitro tunnel arrived faster than playback overall, but
the initial packets were irregular: eighty, eighty, and two hundred forty
milliseconds of audio arrived before the next larger packet. A hypothetical
player beginning playback on the first frame would exhaust its PCM by about
three hundred and twelve milliseconds before the fourth packet arrived.
This is a *timing calculation from the real network PCM stream*, not an
Android hardware playback underrun or an owner-rated listening result.
The original client immediately started on the first nonempty packet.

The current shared Android03/Voice Agent player delays automatic streaming
start until at least five hundred milliseconds of PCM are buffered. It
still starts a nonempty shorter reply once the remote audio-end event has
arrived, never leaves an empty reply playing, and respects the user's choice
of manual playback. The queued UI start captures the audio stream serial
and refuses to begin if stop, cancellation, replacement or another playback
start has changed that serial. A manual Play consumes the pending automatic
start so delayed arrival cannot restart playback behind the user.

The buffer is deliberately bounded and does not grow with full utterance
length; it trades some initial latency for fewer early underruns. Observing
new model output, video/audio route changes, different voice selection or
shorter sample generation may alter the optimal startup buffer. Verify
actual first audible sound, pause continuity, automatic interruption, and
real headset/speaker routes on the Blackview before declaring complete
hands-free voice. This source adjustment is not an installation or
permission to send messages or perform SWAAG actions.


## Speaker output failure and playback receipt — November 28, 2026

A disconnected or failed Android audio output can cause `AudioTrack.write` to
return a negative error or repeatedly return no progress. Previously those
values were treated as zero, leaving the player looping and appearing to
speak while no samples advanced. The Voice Agent and Android03 now detect
all negative results and bound consecutive empty writes; transient backpressure
is delayed briefly rather than retried at CPU speed. A concurrent intentional
Stop or stream replacement is checked first and is not reported as a broken
speaker.

For a genuinely failed active stream, the player releases only its own
AudioTrack, invalidates the current playback generation, rejects delayed
callbacks, and never records a `playback_completed` receipt. The UI reports
speaker output unavailable with a route-check/retry hint. An existing
live assistant-audio stream may be muted by the voice transport's narrowly
scoped `stop_audio` control, **not** SWAAG's worker-cancelling `cancel`.
A user-requested replay does not emit any remote control on output failure
and cannot erase a durable playback receipt awaiting confirmation for an
earlier live assistant turn. The actual agent task and durable conversation
remain available.

A new, user-initiated or remote reply stream clears the UI failure latch
before playback, permitting a recovered speaker to work normally; if the
hardware remains absent the same safety check catches the next failure.
This change does not claim to fix route hardware or confirm acoustic sound.
No real Blackview or Bluetooth/headphone disconnect was exercised as part of
these source-only tests; the physical acceptance gate remains required.

`VoicePlaybackWriteHealthTest` covers dead/negative output codes, bounded
zero writes, positive partial write recovery, intentional cancellation and
the exact `stop_audio` versus no-remote-command authority boundary.
