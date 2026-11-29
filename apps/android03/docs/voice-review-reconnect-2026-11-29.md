# Voice draft review and reconnect boundaries

Android03 and the general Voice Agent compile the same Activity. Their current
automatic-send policy does not recognize a trusted server-side owner speaker.
Do not treat restored history, media acknowledgements or preferences as
fresh authority to send. A server speaker uncertainty or missing semantic
turn decision now displays a visible review explanation. A restored draft
remains editable and its retained audio can be replayed by the same turn ID.

An explicit typed Send persists its exact text and request identity before
connecting. Reconnect may retry only that same typed request, with matching
text and no pending speech turn; it cannot allocate a fresh request ID or
route the typed retry into the speech-submit path. Speech Send interrupted
by disconnection stays reviewable rather than retrying through that typed
path. An uncertain send is not described as definitely unsent. This is
deliberately conservative until the corresponding server and physical-device
acceptance are complete.

The history callback checks its connection generation again on the UI thread.
Only the last conversational row may be restored as a draft, matching the
server. The actual server emits history, a restored final-ASR event and a
restored_draft state; both later events preserve the review explanation.
The review status displays its actionable detail instead of hiding it.
The shared source-backed and pure Java unit tests cover the new boundaries
for both app modules. The APK versions distinguish this candidate from the
older packages. No phone installation, live agent operation, speaker
authentication or deployment follows merely from compilation.
