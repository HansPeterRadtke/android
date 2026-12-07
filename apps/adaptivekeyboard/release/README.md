# Release artifacts

Version 0.40.0: the signed upgrade APK is stored on Nitro in
/data/var/keyboard-gemma-270m-test/releases/kontexttastatur-0.40.0-debug.apk.
The sibling SHA256SUMS identifies the exact tested package. The GGUF is NOT
an APK asset. It is acquired and verified by the app. Historical release
binaries are preserved in their original Android keyboard worktree and
history; historical checksums are retained separately, not presented as
available files in this canonical source checkout. Do not commit additional
large APKs or model weights into source control.
