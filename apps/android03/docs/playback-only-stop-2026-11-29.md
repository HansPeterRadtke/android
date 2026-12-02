# Playback-only stop, November 29

The phone's playback Stop button, speaker-output failure and playback-buffer
limit must not send the general command/capture cancellation. The player
captures the immutable current media identity before an output callback.
An old callback cannot clear or stop a newer stream.

The paired receiver announces integer playback_stop_protocol 1. The client
advertises this capability in client_state and sends stop_audio with the
exact turn, stream, output generation and authenticated connection generation.
The receiver returns a correlated playback_stop_ack; this receipt does not
stop a different stream. A live reply's stop is retained durably; manually
replaying history does not modify its original playback completion.

If an older receiver does not negotiate the capability, Stop remains local;
the user is notified that remote stop is not confirmed. There is no fallback
to a general cancel command. A physical phone and paired deployed receiver
still require acceptance; source/build tests are not deployment.

Historical replay requests require the current authenticated conversation
hello and matching socket. A failed enqueue is shown as a recording-request
notice, not a global outage; it is not automatically retried after reconnect.
A replay starts only when its server start event arrives. Replay-specific
errors (including a busy reply or replay) preserve the current player,
foreground state and editable draft. These changes apply to both Android03
and the thin Voice Agent through their shared sources. They do not prove
that the older deployed receiver supports safe concurrent replay requests.
