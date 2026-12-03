# Authenticated, connection-bound voice catalog

Voice Agent 0.6.10 (code 16), shared Android03 transport 1.6.11
(code 18): settings show a chooser for the actual current server's
advertised English voices rather than requiring users to guess IDs.
The authenticated hello must explicitly advertise integer
`voice_catalog_protocol: 1`. Opening settings queries a catalog using
a random 32-lowercase-hex request ID and the current connection generation.
Only a matching response from that still-current authenticated socket,
request and protocol may populate the list. A stale connection, different
endpoint, malformed IDs/default, duplicates, timeout, busy or unavailable
response cannot populate old choices. The app allows at most 64 safe
identifiers and requires the verified default to be in the list. The
three-second UI timeout bounds the checking indication; it is not a
claim about model or audio latency. A busy/failed query permits an
explicit refresh. No query is sent to a legacy server without the
negotiated capability.

An available name or server default populates the editable preference;
only Save changes it, using the existing authenticated selection
negotiation on reconnect. A displayed catalog is capability evidence,
not proof of actual audible speech. The manual voice ID field remains
available for a separately compatible external server. Changing the
endpoint invalidates the displayed choices; no previous endpoint's
catalog is sent to the replacement. Existing manual recording, draft,
auto-send, speaker and action guards are unchanged. No credential,
model, owner recording or phone state is packaged.

The receiver implementation is in DevTests
`voice_agent_live_runtime/cloudflare_ws_voice_server.py`; consult its
paired protocol documentation. Run the new GeneralVoiceCatalogTest
alongside shared Android03 and Voice Agent debug unit/build checks.
This is source and private development-package acceptance only until
the corresponding backend is deployed and physical Android is tested.
