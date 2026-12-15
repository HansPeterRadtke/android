# KontextTastatur — local adaptive German Android IME

## Current version 0.63.0 — learned symbols and editor receipt scheduling (December 15, 2026)

- Filter valid learned punctuation before applying the candidate limit, so high-frequency lexical transitions cannot hide a genuinely observed mark. The separate lexical ranker still owns contextual word and number prediction, and the independent neural row receives only allowed marks. Existing stored counts and model weights are retained.
- Register the editor's extracted-text monitor on a dedicated bounded executor rather than the replaceable prediction queue, and reconcile confirmed input before expensive candidate ranking. The prior intermittent host-paste learning failure and repeated-selection test failure are retained in the evidence; the repaired build passed the complete suite once, not proof that the intermittent failure is permanently eliminated.
- All 278 JVM tests and all eight Android suites passed, including real host paste, numerical counts, four comma contexts, the mark retained despite seven higher-count lexical transitions, 48 independent-six comparisons, and twenty real touchscreen selections. The original emulator packages, default IME, preferences and logical database fingerprint were restored. Signing continuity and the versioned APK in Nitro Explorer were verified. Both physical handsets were absent from G3 ADB and mDNS on the subsequent check; no handset was modified. General personalized prose quality and physical latency remain unresolved.
- Evidence: `/data/var/keyboard-gemma-270m-test/symbol-budget-20261215/receipt-repair-20261215/` (complete build, eight suite results, restore evidence and release hashes).

### December 15 — isolate prose evaluation from learning-test fixtures

- The first 0.63.0 quality rollout ran after the confirmed-input suite, which deliberately learns synthetic sentinel words. Two of those words, `vobitena` and `tramudo`, appeared in that rollout. This is test-fixture contamination, not evidence that the actual handset invented those words or contained them. Keep the original result, but do not use it to assess real personalized prose.
- The corrected emulator order runs non-learning presentation first (which initializes the test IME within instrumentation), then the repeated-selection quality check, then learning/statistics/migration suites. Assert the original logical learning fingerprint before and immediately after the non-learning checks. The first reordered attempt omitted IME setup and failed safely; the original fixture was restored. With zero saved lexical words, the corrected rollout completed all twenty selections with an unchanged fingerprint and no sentinel words. Its prose still repeated the new/old-keyboard phrasing. All eight Android suites passed again and the original QA packages, preferences, default IME and logical database were restored. Median tap-to-observed stable lower-row result was 1,182 ms (range 816–5,330 ms); this is an emulator observation, not a speed improvement or a personalized phone result. Evidence: `/data/var/keyboard-gemma-270m-test/symbol-budget-20261215/isolated-quality-order-20261215/`.
- The separate native copy-after-decode branch-sharing experiment passed all 96 counterbalanced host pairs with identical raw words, scores and order. It reduced decoded branch tokens from 1,396 to 1,324, but median total time changed only from 337.9 to 334.8 ms (median paired improvement 2.23%). The experiment is not promoted: the added recurrent-state copying is not justified by a demonstrated practical speedup. The released APK and model remain unchanged. Evidence: `/data/var/keyboard-gemma-270m-test/shared-first-token-20261215/copy-after-decode/`.

### December 15 — fresh bilingual release verification

- Re-executed all 278 JVM tests (46 test classes; no failures, errors or skips), followed by all eight Android suites and an additional German live-quality rollout on the unchanged signed 0.63.0 APK. Both twenty-selection sequences were evaluated before learning-test fixtures. An independent log audit checked all forty exact editor transitions, increasing revisions, no adjacent repeated words or commas, and the unchanged learning fingerprint after each sequence. The emulator's original packages, preferences, default IME and logical database were restored.
- English tap-to-observed stable lower-center median was 1,090.5 ms (783–3,520); German median was 1,330.5 ms (824–2,962). English repeated the new/old-keyboard phrasing; German repeated the phrase “die richtige Taste” and ended mid-clause. These are clean-fixture emulator observations, not proof of personalized or physical-phone quality and not an established speedup. G3 ADB and mDNS showed neither phone. The existing Explorer release hash is unchanged.
- Evaluated an isolated preparation optimization that reuses the already computed stable-context history when both language detections agree. Across 270 bilingual/opening/prefix/line/numerical requests and 1,314 matching output/evidence lines, prompts, candidates and observed counts were identical. Counterbalanced JVM timings were inconsistent (at 1,749 learned words, baseline medians 285/308 µs versus candidate 400/253 µs). No production source or model change is justified by this result. The three newly acquired broker reservations were verified released.
- Evidence: `/data/var/keyboard-gemma-270m-test/jvm-reverification-20261215-2054/`, `/data/var/keyboard-gemma-270m-test/bilingual-quality-reverification-20261215/` and `/data/var/keyboard-gemma-270m-test/stable-history-preparation-20261215/`.

## Version 0.62.0 — faster personalized prefix and spelling preparation (December 15, 2026)

- Use the existing sorted learned-key index to visit only matching prefixes; compute each contextual spelling score once before sorting. Learning, undo, counts, model identity and independent upper/lower rows are unchanged.
- At 1,749 learned words, median prefix preparation fell from 148.260 to 86.771 microseconds, and spelling preparation from 964.169 to 555.828 microseconds. Across three fixture sizes and learning/undo changes, 972 candidate comparisons matched exactly (plus three fixture-size labels). These are host component benchmarks, not end-to-end physical-phone latency.
- All 276 JVM tests and all eight Android suites passed, including four comma contexts and twenty actual touchscreen selections. The isolated emulator's original packages, preferences, default IME and logical learning fingerprint were restored. The numbered APK passed signing continuity verification against 0.61.0 and is published in Nitro Explorer as `kontexttastatur-0.62.0-debug.apk`. Physical verification is still pending; Blackview remains on 0.59.0 with the keyguard showing, Ulefone is disconnected.
- Evidence: `/data/var/keyboard-gemma-270m-test/prefix-preparation-20261215/` (paired benchmarks and numbered regression results). General personalized prose quality remains unresolved.

### December 15 — isolated repeated-selection timing harness

- Test-only update, unchanged signed 0.62.0 production APK. Added explicit guarded mode for physical handsets: require an interactive, unlocked device, verify the focused isolated non-learning editor, exact text, cursor, revision, visible slot, duplicate and punctuation guards immediately before each actual view click. No screen-wide touch injection on a physical handset. Ordinary emulator touchscreen injection remains supported.
- Both emulator runs completed twenty real candidate insertions and recorded matching traces. The tap-to-first-observed stable lower-center result (polling overhead included) was median 1,683.5 ms, range 1,131–6,516 ms for touchscreen injection; guarded view-click median 1,805.5 ms, range 826–9,381 ms. The two runs produced identical selections with no adjacent repeated tokens. The measured median revision-to-display delays were 1,518 and 1,688 ms respectively. The most expensive median stage was token inference (1,112 and 1,296.5 ms); neither run establishes a speed improvement or physical-phone latency. Both displayed coherent but generic continuation with some repeated wording.
- The four comma/presentation cases passed again. The original fixture's logical database fingerprint was unchanged even before restoration, and the original QA packages, preferences and default IME were restored. Blackview remained on the dozing keyguard; Ulefone remained disconnected. Evidence: `/data/var/keyboard-gemma-270m-test/physical-rollout-timing-20261215/`.

## Version 0.61.0 — contextual word suggestions after a comma (December 15, 2026)

- Global comma-to-word transitions cannot rank as independent lexical continuations. They aggregate unrelated prose, languages and numerical lists; the existing word pair/triple model retains the actual preceding words instead. Contextual numbers remain eligible and stored counts are preserved. Genuine symbol continuations and the independent lower neural row remain supported. The same contextual policy applies before and after the space following a comma.
- Injected high-count unrelated numbers and words into the disposable emulator's in-memory comma history; actual displayed upper rows retained the separately observed English and German continuations in all four cases, without unrelated global candidates. All 274 JVM tests passed, including contextual numerical-list prediction and preservation of the raw comma counts. All eight Android suites passed, including twenty real touchscreen selections, with original emulator data and packages restored. The first seven-suite run failed the test's queued synchronization gate; the new test protects the gate from stale task replacement only until it starts, then restores the normal production executor policy. General language quality remains unresolved; the rollout had a different fixture history than the earlier comparison.
- Published signed upgrade `kontexttastatur-0.61.0-debug.apk` in Nitro Explorer. Evidence: `/data/var/keyboard-gemma-270m-test/comma-context-20261215/gate-protection/`. Blackview remained on 0.59.0 after the 0.60.0 install attempt failed while dozing with keyguard showing; the phone database and model checksums were unchanged. The new version has not yet been physically tested. Ulefone was disconnected.

## Version 0.60.0 — cached personalized topic preparation (December 15, 2026)

- Cache the derived English and German topic lists, invalidating on confirmed learning, undo, restored counts, relevant dictionary changes and diagnostic-profile changes. The underlying counts, ranking, model and independent prediction rows are unchanged.
- All 272 JVM tests and all seven Android instrumentation suites passed; original emulator packages, database, preferences and default IME were restored. The host benchmark at 1,749 learned terms measured median topic computation of 5,637 microseconds versus 1.145 microseconds on a cache hit; this is a component benchmark, not typing-to-display latency. Sixty learning/undo cycles preserved exact results.
- Published signed upgrade `kontexttastatur-0.60.0-debug.apk` in Nitro Explorer; evidence: `/data/var/keyboard-gemma-270m-test/topic-cache-20261215/`. Physical verification of this version is separate. Global comma-transition statistics and repetitive writing remain quality issues.

## Version 0.59.0 — punctuation and independent prediction-row presentation (December 15, 2026)

- Both prediction rows now clear and disable their slots when the editor revision changes. Empty or pending slots never substitute toolbar actions. GIF, emoji, clipboard and cursor controls stay in the dedicated toolbar; URL/email shortcuts retain their dedicated editor policy. The statistical row renders first and is not rewritten when independent neural results arrive.
- Invalid punctuation proposals are filtered before the statistical and neural candidate budgets, checked again when rendered and validated against the actual editor context before insertion. A comma cannot be repeated or expanded to another prose separator immediately after a comma, including after horizontal whitespace. Intentional manually typed punctuation, legitimate exclamation/question/ellipsis runs, closing brackets and technical symbols remain supported. Existing learned counts, schema and model weights are retained.
- Verification: all 270 JVM tests and all seven Android instrumentation suites passed on the isolated API-34 emulator, including four actual pending-row/toolbar/comma contexts and four displayed lower-row insertions, 48 independent-six comparisons, real clipboard and host-paste learning, and legacy database migration. The original QA package, preferences, database and selected IME were restored; the logical database fingerprints match. The first run failed host-paste learning and the second failed the test's neural-worker gate; the latter was corrected to remove queued stale work before installing the test gate. The host-paste failure was not independently isolated and later passed, so intermittent learning timing is not ruled out.
- The signed upgrade APK has been published in Nitro Explorer as `kontexttastatur-0.59.0-debug.apk`. Its signing certificate matches 0.58.0. Physical-device validation is separate: on December 15 the connected Blackview was in a foreground call, so the existing 0.58.0 installation was not interrupted; Ulefone was not connected. General personalized writing quality and phone latency are not established by this regression suite.
- Later physical validation on December 15: the released 0.59.0 APK was installed on the unlocked, idle Blackview XPLORE 1. The existing learning database and model SHA-256 hashes were identical before and after the upgrade and isolated test. Four English/German comma contexts passed actual pending-row/toolbar checks and four lower-row insertions, with measured gate-release-to-lower-row waits of 799, 192, 366 and 238 ms (not end-to-end latency). The test package was removed and the default IME retained. The upper row was still poorly contextualized: global comma-transition counts supplied the same numbers and learned word across all four contexts. No learned counts were changed to hide that defect. Ulefone was disconnected. Evidence: `/data/var/keyboard-gemma-270m-test/punctuation-presentation-20261214/blackview-physical-20261215/`.
- Evidence: `/data/var/keyboard-gemma-270m-test/punctuation-presentation-20261214/gate-repair-20261215/` (build, complete passing regression run, restored fixture fingerprints and APK hashes). Earlier failures remain in the parent directory. A separate restored-fixture run repeated the presentation test and completed twenty consecutive real touchscreen selections in the non-learning editor. All twenty inserted and matched their trace; no adjacent repeated token or comma-after-comma occurred. Four of eighteen lexical selections repeated a word, and the passage still repeated phrases. The 22 completed inference log samples had a median of 1,239 ms and maximum of 4,227 ms on the emulator, not phone or end-to-end latency. Evidence: `/data/var/keyboard-gemma-270m-test/punctuation-presentation-20261214/rollout-20261215/`.

## Version 0.58.0 — non-destructive historical diagnostic topic correction (December 14, 2026)

- The previous version prevents new complete diagnostic pastes from entering learning, but historical aggregate counts can continue to dominate the model's topic header. The new derived in-memory view discounts vocabulary supported by the known report grammar only when five independent manual-source trigram signatures are present. Each inferred contribution is bounded by the matching manual trigram counts and the smallest signature count. Numeric positions are recognized structurally, rather than matching handset values. Unknown-source and selected observations do not establish report evidence. Historical provenance remains an estimate, not an exact reconstruction.
- Bare numbers are no longer independent global lexical topics. Numbers, genuine technical vocabulary, inclusive and selected counts, exact-context statistical predictions, prefix candidates, the model and its independent six-candidate ranking are otherwise retained. No stored counts are edited or deleted. The derived profile is invalidated on relevant observed updates, undo, restoration and reset.
- The controlled replay used three histories (clean, six historical diagnostic pastes, and filtered new pastes) with 48 fixed requests and 18 twenty-choice rollouts. All 16 historically contaminated fixed prompts matched the clean control, all 48 statistical rows matched their respective 0.57.0 history controls, and all six clean rollouts were unchanged. The historically contaminated arm had zero token/tokens selections in 120 choices, versus nine before correction. All 360 selections were valid. The initial candidate was rejected because bare numbers replaced the diagnostic topics; the corrected candidate eliminated that bias. One subsequent unit assertion used an unintended top-four tie; the fixture was corrected without weakening the numeric exclusion or preservation checks.
- All 266 JVM tests and all six Android integration suites passed on the isolated API-34 emulator. Original QA packages, database, preferences and default IME were restored. The actual Blackview database was inspected read-only for report-specific aggregate counts; the handset database was not changed. The new APK has not been tested on the physical handsets, and the controlled test does not establish broadly good personalized writing.
- Evidence: `/data/var/keyboard-gemma-270m-test/historical-diagnostic-profile-20261214/` (failed candidates, corrected attempt3 build, Android tests, prompt replay and summary).

## Version 0.57.0 — prevent diagnostic reports from becoming personal vocabulary (December 14, 2026)

- Reproduced the reported token-definition loop on the existing LFM230 model. With otherwise identical synthetic histories, six pastes of the keyboard's own performance report changed the topic header from normal observed vocabulary to "tokens, typed, symbol, editor". The model continued "I am a token, a typed, symbol, editor. I am currently using tokens to write to a database." In the clean control, neither "token" nor "tokens" was selected in 120 consecutive-choice steps; the contaminated arm selected them nine times. All 16 fixed-context prompts changed.
- Recognize complete generated performance reports by their exact versioned heading, required independent fields and timing-table structure. Exclude only the generated blocks from learning, for both host-editor and keyboard clipboard pastes. Ordinary technical writing, genuine pasted text before and after reports, repeated words and selected suggestions still learn. No fictitious transitions are created across an excluded report. Standalone words and incomplete report-like text are not blacklisted.
- The filtered history restored identical prompts, upper and lower rows in all 16 fixed contexts and identical final text in all six 20-selection rollouts versus the clean control. All 360 selections across the three arms were valid. This is a causal reproduction of one concrete failure mechanism, not proof of generally good personalized writing.
- All 261 JVM tests and all six Android instrumentation suites passed. Actual host-editor paste and persistent keyboard-clipboard paste of a report left word, pair, triple and token-transition totals unchanged. Existing ordinary-paste, selected-word, send/clear, clipboard order, literal context, database migration and independent-six regressions also passed. Original emulator database and packages were restored.
- Existing aggregate statistics cannot reliably identify individual historical diagnostic pastes. This version does not guess which old counts to delete, reset learning, or change the model, native ranking, or three-plus-three row separation. It prevents future contamination but does not guarantee removal of existing bias or solve the broader personalization objective. Physical-phone behavior remains to be verified.
- Evidence: `/data/var/keyboard-gemma-270m-test/diagnostic-learning-20261214/` (build, Android results, counterfactual harness, actual prompt and rollout traces, and summary).

### December 14 — context-grounding variants for historical contamination (not promoted)

Compared the released prompt against three context-only alternatives: the existing stable numerical prompt without the global topic header, a local confirmed-count header, and local counted phrase examples. Tested 128 fixed requests, 48 twenty-selection rollouts (960 valid selections), and 256 requests across 64 newly frozen matched public-corpus positions disjoint from the earlier 192-condition comparison. Statistical upper rows were identical across all arms. All alternatives eliminated the nine token/tokens selections seen in the contaminated baseline, but replaced the specific symptom with other repeated or generic language. The stable numerical variant matched the baseline 3/41 eligible lower-row hits and 26/64 combined hits, with slightly worse mean eligible reference score (-7.090 versus -7.014 nats); clean/contaminated repetition increased from 9.18%/21.65% to 21.15%/26.67%. The local count and counted-phrase alternatives worsened reference scores to -11.045 and -11.079 nats and had no convincing writing-quality improvement. None is promoted. The current APK prevents additional complete diagnostic-report contamination without rewriting existing aggregate counts. No reliable cleanup of historical counts is established. Evidence: `/data/var/keyboard-gemma-270m-test/context-grounding-20261214/`. The experiment's owned reservation was released.

## Version 0.56.0 — editor read consolidation and clipboard refresh (December 13, 2026)

- Android 12 and newer use one coherent surrounding-text query for an editor action when supported. Learning, paused-word reopening, virtual word spacing, selection inspection, deletion and paste share the same observation instead of issuing redundant synchronous queries. Older and unsupported editors retain one compatibility fallback. Literal key actions can reuse an already reconciled, current-revision snapshot; cursor and text updates invalidate it. Suggestion replacement and explicit Send still require a fresh editor observation. A completion whose editor text no longer matches the displayed suggestion is not applied.
- The ordinary numeric debug report now includes input-side editor query attempts, completed queries, cached snapshot hits, and bounded read timings separately from neural inference. It contains no editor contents. The previously reported Blackview prediction-side editor stalls are not yet proven eliminated; this is a targeted input-side read reduction, not a measured physical-phone latency improvement.
- An Android regression exposed an asynchronous clipboard refresh closing an open long-press action menu. Preserve the menu by clip identity across a list refresh, clearing it when the clip disappears, the user closes the menu, a mutation starts, or the panel is left. The regression explicitly refreshes the list while the menu is open and then deletes the intended clip.
- All 257 JVM tests and all six Android instrumentation suites passed on the isolated API-34 QA emulator, including native one-query/legacy fallback checks, repeated typed and selected Send counts, host clear/paste, clipboard refresh/reorder/delete, paused-word replacement, statistical and legacy database integrity, sixteen literal line-context predictions, and forty-eight independent-six comparisons. The first candidate failed the clipboard action test; the repaired candidate passed. Original QA package, test package, learning database, preferences and default IME were restored and verified. Build, failed attempt, corrected tests and restoration evidence: `/data/var/keyboard-gemma-270m-test/editor-latency-20261213/`.
- Version, application ID and signing continuity were checked; the existing model, numerical learning schema and neural ranking/prompt are unchanged. Neither actual Blackview responsiveness nor improved personalized writing has been established on the physical handsets.

## Version 0.55.0 — confirmed uses and clipboard actions (December 13, 2026)

- The top statistical row ranks observed exact two-word continuations by total lifetime uses, with stable ties. A less frequent recent use does not displace a more frequent exact-context word from the middle.
- Typed and accepted suggestions share the inclusive confirmed-use count. Observed pasted text is learned when inserted, including repeated and final words; copying alone does not count. Explicit Send, host clear, editor/view finalization, and reversible paused-word confirmation cover last-word boundaries. Ordinary search and no-suggestions prose fields can learn; sensitive, incognito, and explicitly opted-out editors remain excluded.
- Long-press a clipboard item to reveal Delete (Löschen), Move up (Nach oben), and Move down (Nach unten). The database stores the reordered list, and a still-current deleted clip is not automatically reimported.
- The existing schema-8 database, model identity, and signing key are retained. The model weights are unchanged. The earlier independently ranked six-candidate and literal line-context corrections are included.
- Verification: all 256 JVM tests passed. The numbered 0.55.0 APK passed six Android instrumentation suites, including actual repeated typed sends, host clears, selected-word counts, exact triple counts, stable center rank, paused spelling replacement, clipboard insertion and ordering/deletion, host editor paste, statistical integrity, legacy-source migration, database reopen, sixteen literal line-context predictions and forty-eight independent-six comparisons. Original QA packages, database fingerprint, preferences and default IME were restored. Evidence: `/data/var/keyboard-gemma-270m-test/confirmed-uses-20261213/`.
- Android does not guarantee visibility of every host-side edit. Learning from external insertion is restricted to unambiguous reported editor changes; initial preexisting text is not counted. Previously missing history cannot be reconstructed, and the physical phone has not been tested.

## Version 0.54.0 — model-scored sentence boundaries (December 9, 2026)

The word-only native inference path discarded punctuation even when the
model strongly preferred to end a sentence, forcing continuation with
unlikely words and contributing to repetitive text. This release combines
the previously isolated punctuation work with the verified 0.53 statistical
learning and undo fixes. Punctuation and learned symbol runs now compete
using actual model sequence scores; no punctuation is forced and no bonus
or blacklist is added. The existing six-candidate cap, cross-row duplicate
exclusion and independent three-place statistical and model rows remain.
An active partial word still receives compatible word completions.

The unchanged LFM2.5 230M QAD Q4_0 weights and existing verified local
model are reused. The learning database remains schema 8; no data reset
or historical count rewrite is needed.

In the reproduced sentence-ending failure, actual Android inference gave
the period a score of -0.096581 versus -6.302391 for the best allowed
word-only alternative. The period became the first lower-row suggestion;
the next inference after it supplied new-sentence words. All 243 JVM tests
and eight Android instrumentation checks passed, including statistics,
learning, migration, diagnostic copy, opening continuation, stable context,
cancellation/resumption and sentence boundaries. The original emulator
learning database fingerprint and selected input method were unchanged.
The signed upgrade APK uses the same signing certificate as 0.53.

A paired synthetic-history host experiment ran 32 sequences of 20
first-ranked lower-row selections (640 total), contrasting the existing
personal-context prompt and raw context, each with and without punctuation.
Every step passed candidate-integrity checks. With the personal prompt,
word-only inference had 45 repeated word occurrences in 160 words; mixed
inference had 22 in 141 words, plus 19 punctuation selections. These counts
are the sum of word occurrences beyond the first occurrence within each
sequence, not a general linguistic quality metric. Adjacent identical
words fell from one to zero. Median measured host inference time increased
from 208.5 to 246.0 ms. The raw-context comparison was 37/160 versus 20/142
repeated word occurrences, with 18 punctuation selections; raw context
also produced less appropriate continuations in several examples. The
existing personal-context prompt is retained, not replaced based on this
small experiment. The host JNI compatibility build used the same weights
and an older host llama.cpp API; the actual Android runtime and model
were separately tested with the pinned Android build.

The reproduced forced-continuation defect is corrected, not every writing
quality problem: some later predictions remain generic, repetitive or
awkward. These histories were synthetic, not a copy of the owner's phone
history, and physical handset behavior and personal-style fidelity remain
unverified. Private regression evidence is retained under
/data/var/keyboard-gemma-270m-test/boundary-integration-20261209.

### December 10 — author-style quality gate (no new production release)

The current LFM2.5 230M QAD Q4_0 weights and independent statistical/LLM rows were retained. Two controlled offline experiments each evaluated 54 held-out next-token contexts with matching and opposing author-style profiles, and four prompt modes (432 predictions per experiment). Each mode also completed eight twenty-selection rollouts, for 1,280 selections across both experiments including the repeated baseline. The profiles are synthetic observed histories, not the owner's physical handset data. All scored candidate validity checks passed. The baseline lower row contained the held-out target in 11/54 matching-profile contexts and 10/54 opposing-profile contexts; combined-row matching hits were 26/54. Three plain-text phrase prompts reached 12, 13 and 13 matching lower-row hits, versus 13, 14 and 13 opposing hits. Thus the apparent gain did not establish author-specific personalization. The three role-formatted prompts reached 10, 10 and 9 matching hits, and worsened repetition. Even the oracle supplied with complete authored training examples did not pass. None of these candidates was promoted. The audit comparing prefiltered and independently generated model results found zero differences in the resulting lower row across 108 paired predictions.

The Android instrumentation option `live_quality_only=true` runs a separate, emulator-only end-to-end test of the actual highest-ranked lower-center suggestion. Supply an explicit nonpersonal `live_seed` if desired; the test uses the isolated no-learning editor, observes its rendered current-revision suggestions, waits for a stable render, injects a genuine touchscreen down/up pair, and verifies both the resulting editor text and its matching trace entry before the next selection. A stable-render run completed twenty consecutive selections, including two sentence-ending punctuation marks. A preceding faster run completed eight before a tap did not insert; stable-render acceptance does not establish fast-tap reliability. The final twenty-selection passage still contained repeated words and phrases, so the semantic/style quality gate remains failed. The original emulator learning database fingerprint and default IME were unchanged after each run. The test APK is separate from the unchanged 0.54.0 production APK; no phone data was accessed. Full experiment fixtures, traces and results remain in the private local evidence directories, not Git.

### December 10 — controlled prompt utility and causal history experiment

No production prompt, model, decoder, database schema or release APK was changed. The experiment followed the source-qualified methodological lessons from Panza (local personalized generation), PURPLE (measure utility of history rather than similarity alone), and SEPO (isolated edits with explicit regressions). The private benchmark contains new message-disjoint synthetic English and German histories: 48 development contexts and 72 held-out contexts from 24 messages, under matching and opposing author profiles. The eight predeclared prompt modes were compared using the actual LFM2.5 230M QAD Q4_0 weights and a test-only forced reference-word tokenizer path plus following-boundary probability. The reference word was never supplied to suggestion generation. This score measures one tokenization path, not total probability mass over all equivalent segmentations. An independent scorer audit matched 12 explicit fixed-path decoder scores, and six probe candidate sets/scores were unchanged after reference scoring and cold restart. The host compatibility runtime differs from the pinned Android runtime; its latencies are not phone latency measurements.

The development-only objective selected mode 2 (ordered observed continuation counts). On the independent 72-context validation, the installed prompt had matching-profile reference log score -4.018 nats, versus -4.919 without history and -4.434 with the selected candidate. Matching-minus-opposing contrast was +0.505, zero, and +0.037 respectively. Combined-row target hits were 46/72, 43/72 and 45/72; lower-row hits were 10/36, 7/36 and 9/36 among references outside the upper row. Forty-eight twenty-selection rollouts (960 actual model selections) compared all three modes with and without learning during the rollout. All candidate integrity checks passed; the repeated-word occurrence fractions were 20.15%, 5.63%, and 13.21%. Repetition reduction alone did not establish writing-style improvement. The selected candidate failed three of the five frozen promotion conditions. No production release was justified.

The causal experiment changed only the exact-context preference between two words (12:2 versus 2:12) while keeping global word and preceding-word counts balanced. The first six English cases passed; a faulty German fixture had different preceding words and was rejected by the source-count assertions before German scoring. Six corrected German pairs completed the cohort. Across 24 counterfactual context pairs, the installed prompt was identical under both histories in every pair. The source cause is the relative-support filter followed by the requirement for at least two supported local continuations, leaving only the unchanged global topic header. The ordered-count prompt preferred the more frequent word in 47/48 conditions. A separate crossed order/count ablation showed 47/48 even with counts removed, 1/48 when the no-count list was reversed, and 0/48 when the reversed list included correct counts. Fixed-order counts produced only +0.118 nats mean preference margin and 24/48 correct. Thus the large apparent adaptation is largely positional copying, not reliable understanding of numeric frequencies. It is not a suitable general prompt replacement.

The new diagnostic instrumentation option `prompt_history_causal_only=true` reproduced the central mechanism using the actual installed Android 0.54.0 runtime, with the verified existing model file and in-memory synthetic histories. The original prompt and all six scored predictions remained identical after both English/German history swaps. The first-ranked listed word prevailed in all eight ordered conditions (4/4 correctly ordered, 4/4 deliberately reversed). The real six-candidate cap, independent upper-row exclusion, and lower-row limits were maintained. The English lower row remained identical across both orders, demonstrating why copying a known statistical word is not an adequate personalization improvement. The first instrumentation attempt incorrectly required both reference words to survive the six-candidate limit; the corrected diagnostic compares observed membership/rank without inventing a missing score. This is a known-defect reproduction, not an acceptance test for a future corrected prompt. The emulator's learning database fingerprint and default IME were unchanged, and the published production APK hash was unchanged. No physical-handset history or latency was measured.

Private reproducible source, frozen protocols, outputs and metrics: `/data/var/keyboard-gemma-270m-test/utility-prompt-gate-20261210/`, `causal-history-gate-20261210/`, `causal-history-german-corrected-20261210/`, and `causal-rank-count-ablation-20261210/`. The next candidate must preserve broad context utility while demonstrating genuine improvements to predictions outside the statistical upper row, with fresh validation and explicit rank-bias controls. Do not select or publish a prompt solely for reducing repetition or reproducing known upper-row words.

### December 10 — prompt-history utility, role formatting and order controls

Four completed research tracks used the unchanged LFM2.5 230M QAD Q4_0 weights and six-to-three independent-row policy. All histories were synthetic; prior exposed validation messages became development data explicitly, and new message-disjoint validation sets were frozen before selection. No production prompt or APK was changed. The host compatibility runtime was used; host timings are not handset measurements. Across three rollout tracks, 96 sequences of 20 actual model selections completed (1,920 selections, including repeated baseline controls), with no measured candidate-integrity failures.

1. Context-specific routing compared six variants on the former 72-context validation set, now used for development only. It isolated the singleton-support repair, removal of the relative-frequency cutoff, and addition/replacement of the global topic header by actually observed, manually supported non-tail triples. The frozen per-context selection rule retained baseline in every bucket. The five eligible opening cases were below the ten-case minimum; neither of the other buckets met the predeclared lower-row hit and likelihood requirements. Fresh validation had 6/59 lower-row target hits outside the statistical row, 19/72 combined hits. The routed arm is identical baseline, not an improved candidate. Repeated baseline rollouts are reproducibility controls.
2. Twelve fresh English/German frequency-swap fixture pairs crossed both presentation orders for each actual 12:2/2:12 history, yielding 96 conditions per representation (672 in total). Seven representations included bare context, unordered list, explicit counts, natural-language count statements, frequent/rare labels, comparative wording, and complete observed trigram-plus-count descriptions. For the best comparative wording, the preferred word won only 51/96 conditions, including 46/48 when first and 5/48 when second; both presentation orders were correct in only 5/48 history/context pairs. Correct numerical counts and comparative wording did not reliably overcome positional copying.
3. The [official model card](https://huggingface.co/LiquidAI/LFM2.5-230M) documents an instruction-tuned model with ChatML roles. Unlike earlier author-message prefills and unrestricted ranked-list generation, this experiment used proper roles and a direct single-word answer slot, so the existing native decoder produced six alternatives at that slot. Compared five formats on development: baseline, direct task, observed histories/counts, generic task demonstrations, and additional observed phrase demonstrations. The selected role-based challenger had 1/49 lower-row hits on fresh validation versus baseline 9/49, and 24/72 combined hits versus 32/72. Outside-upper reference log score fell by 3.939 nats, repeated-word fraction rose from 9.36% to 78.13%, and median host rollout inference rose from 155 to 1,016 ms. The unchanged baseline had exact prompt, upper/lower rows, raw scores and reference scores in all 72 parity checks between ordinary and role-parsing test runtimes. Role markup parsing was restricted to trusted synthetic fixtures, not a production-ready literal-data tokenizer. An initial linker option typo was corrected before inference; the final run completed.
4. A lightweight utility-calibrated history selector, inspired by PURPLE (ACL 2026), used 13 frozen features and ridge regression over 744 observed-trigram perturbations from 124 exposed calibration contexts. It selected at most one actual observed phrase above a fixed predicted gain threshold, without changing model weights or scores. New validation had 5/35 lower-row hits and 18/48 combined hits for both baseline and candidate. Mean paired outside-upper gain was only +0.0106 nats (descriptive message-cluster bootstrap interval -0.0522 to +0.0655), far below the predeclared +0.1 threshold. Repetition improved slightly (9.36% to 8.78%) but no conditional hit improvement was established. This lightweight approximation is not a replication of PURPLE's trained policy. On calibration the hindsight best candidate improved average reference score by 0.824 nats, but the selector cannot know the future target at inference; that oracle is not a deployable result.

As a separate search-quality diagnostic, the 79 missed eligible reference targets across the two previous 72-context baselines all had a measured single-path reference score below the lowest displayed lower-row candidate; widening the decoder alone is not supported as a repair for those misses. This does not prove complete vocabulary-search optimality or cover all tokenization paths.

Private frozen protocols, synthetic fixtures, code, complete outputs and metrics are under `/data/var/keyboard-gemma-270m-test/`: `targeted-history-utility-20261210/`, `order-independent-history-20261210/`, `instruction-word-gate-20261210/`, and `learned-history-utility-20261210/`. The retained `summarize.py` computes paired validation and rollout metrics. No candidate passed the predeclared promotion gate, so no new production release or Android promotion test was attempted. The existing 0.54.0 APK and model/learning schema remain unchanged. The actual physical handset writing history is still unavailable; no claim that these synthetic profiles faithfully represent its owner is warranted.

### December 10 — authentic owner-message proxy and longer observed history

The original Keyboard App conversation, already captured through the authenticated read-only interface, supplied 48 distinct, verbatim owner-authored project messages (1,079 whitespace-separated words), excluding diagnostic logs and model-generated passages. This is an authentic project-chat proxy, not the physical handset learning history. It is mostly English and includes a substantial chronological style shift; the results cannot establish general bilingual personalization. The private corpus and generated outputs remain in owner-private Nitro evidence directories, not Git or the release APK.

Each preceding source message was learned exactly once, with the production context/tokenizer and learning methods. Three independent source audits verified the exact pair and triple totals at the chronological training cutoffs and verified all 1,350 candidate short excerpts against actual observed normalized word sequences. The count-proven spans may omit intervening punctuation and case; they are not represented as verbatim complete historical messages. The first experiment compared eight prompt configurations on 65 development contexts, then froze the best deployable candidate for 163 later contexts. The installed model, six-candidate budget, upper-row exclusions and lower-row scoring were unchanged. On the 121 references absent from the statistical upper row, both baseline and the selected short-span-plus-baseline prompt had 26 hits; both had 68/163 combined hits. The candidate improved mean reference log score by only 0.022 nats, worsened early-window and opening hits, and failed the frozen promotion gate. It reduced repeated-word fraction from 16.54% to 13.98%. A separate diagnostic oracle using actual previous complete source messages improved lower hits to 28/121 and combined hits to 70/163, with a paired mean gain of 0.359 nats (descriptive message-cluster interval +0.035 to +0.779). This modest positive result does not establish a deployable improvement: the existing aggregate handset database cannot supply those exact prior messages, and no new raw-text retention is authorized or introduced by this experiment.

The follow-up examined longer count-proven observed spans, using positive intersection bounds for both backward and forward extension and any appended terminal mark. The audit verified the reconstructed normalized sequences against the preceding original messages at every chronological cutoff; the maximum observed span length in the development snapshots was 15 words. Three variants were compared with baseline on 76 previously exposed development contexts. The frozen challenger was then evaluated on all 112 eligible lexical target positions in 12 previously withheld, independently source-verified owner-comment excerpts, never used to train. It produced 14/94 conditional lower hits versus baseline 17/94, 32/112 combined hits versus 35/112, and +0.068 nats mean paired reference gain. Repetition improved, but the prediction and likelihood promotion requirements failed. Both experiments together completed 80 twenty-selection sequences (1,600 selections including repeated baseline controls), with no measured candidate-integrity failures. Host compatibility-runtime timing is not physical-phone latency.

The evidence supports testing genuinely observed sequential history rather than repeatedly inventing numeric-list or reconstructed-history formats. It does not prove that prompt-only personalization is impossible. No candidate met the release gate, no production prompt or model was changed, and no new APK or raw-message storage was introduced. Private reproducible source, corpus provenance, frozen selection rules, audits, outputs and metrics: `/data/var/keyboard-gemma-270m-test/authentic-author-proxy-20261210/` and `authentic-long-history-20261210/`. The physical handset history and writing quality remain unverified.

### December 10 — restore exact transition provenance for prompt research

The schema-eight database already retained independently typed and explicitly selected counts for each pair and triple, but the in-memory model restore discarded those fields. This prevented a history-conditioned prompt from distinguishing actual source-specific observations from selected guesses and legacy unknown-source observations. Restore the existing source counters into the model, update them with the same learn/replay/undo operations as the inclusive counts, and expose them in the existing evidence records. Unknown older counts remain unknown; inconsistent source fields are not treated as independently authored evidence. No database rows, schema, privacy policy, statistical ranking, current rendered prompt, model weights, native scoring or six-to-three rule changed. A separate bounded exact-context history accessor can retrieve up to twelve observed continuations independently of the six statistical candidates, without misrepresenting other contexts' bigrams as exact trigrams.

All 247 JVM tests passed, including four new history-provenance tests. A separately built QA APK reused the previously verified byte-identical four packaged native libraries. Five Android emulator checks passed: statistical integrity, legacy source migration, learning, stable prefix context and the existing causal prompt diagnostic. The original published APK was reinstalled on the QA emulator; the original learning database fingerprint and default IME remained unchanged. This establishes source availability and preservation, not improved model-generated writing. The new source-conditioned prompt experiment was prepared under `/data/var/keyboard-gemma-270m-test/history-provenance-20261210/`; the resource broker initially refused inference admission under the host thermal safety hold (CPU observed above 90°C). After the owner stopped the game, Nitro returned to normal and the frozen experiment completed with the unchanged code, model and fixtures. Five development prompt modes were compared on 72 contexts; the selected challenger used all observed exact-context transitions independently of the six statistical candidates. Fresh validation had 15/42 conditional lower hits and 45/72 combined hits, compared with 16/42 and 46/72 for baseline. The mean paired reference-path score fell by 0.169 nats, and the matching/opposing history contrast worsened. All 32 twenty-selection sequences completed (640 selections), with no measured candidate-integrity failures; repetition did not improve. The 144 paired validation conditions preserved identical statistical rows and source records with internally consistent typed, selected and unknown totals. The challenger failed the predeclared promotion gate and was not published. The test histories deliberately included selected baseline-generated passages and were synthetic, not actual handset data. The existing public 0.54.0 artifact is unchanged.

### December 10 — prefix-self-validated prompt selection (not promoted)

A separate frozen experiment selected among the current prompt and three source-aware alternatives using only the already-typed prefix, requiring nonnegative score gains on both preceding words and a combined gain of at least 0.30 nats. The future reference was not used for prompt selection. The fresh synthetic validation set was message-disjoint from development; matching and opposing histories retained identical source records and statistical rows across all 144 conditions. The policy changed 30 matching-profile prompts and selected an alternative for three of sixteen rollout seeds. Rollout selection was frozen on the manually provided seed, rather than reinforced by generated text. The existing model, candidate limit, duplicate exclusion, statistical ranking and storage were unchanged.

On 72 validation contexts, the policy produced 8/33 conditional lower hits and 47/72 combined hits, versus 9/33 and 48/72 for the current prompt. Mean reference-path score fell by 0.042 nats; matching/opposing contrast fell from 0.176 to 0.010 nats. All 32 twenty-selection sequences completed without measured candidate-integrity failures; repetition fell from 46/280 to 42/279 word occurrences, but this did not compensate for the accuracy and personalization regressions. Median host selection overhead was 847 ms and selection-plus-prediction was 1,063 ms. These are host measurements, not handset timings. The policy failed the predeclared promotion gate and is not published. The complete private protocol, source, fixtures, raw results and metrics are retained under `/data/var/keyboard-gemma-270m-test/self-validated-history-20261210/`. Both resumed experiments are complete. No physical-handset history was accessed; meaningful writing-style improvement remains unverified. The current public 0.54.0 APK is retained.

### December 10 — literal line-context correction (source verified, no new public release)

The completed-context builder formerly removed explicit trailing newlines together with ordinary spaces. This changed the model input at a paragraph boundary, while the statistical ranker had already recognized the new sentence. Retain the actual trailing line separator and indentation within the existing context bound, recognize CR and CRLF as sentence separators, and score native word-start paths without a fictional additional space when the model input already ends in ASCII whitespace. Ordinary word separators retain their existing behavior. The six-candidate budget, independent upper and lower rows, model weights, database schema, privacy policy and statistical history remain unchanged except for consistent CR sentence classification. No history is invented or newly collected.

The fixed host comparison completed 32 bilingual formatted contexts and 32 space-only controls per arm. Every ordinary control had byte-identical prompt, statistical row, raw candidate scores and lower row; all candidates passed the measured structural checks. Twenty-six formatted prompts changed, and all 32 retained identical upper rows. Combined exact reference hits increased from 17/32 to 18/32, but the paired mean single-path reference score decreased by 0.420 nats; this is a literal context-fidelity correction, not evidence of improved writing style. All 252 JVM tests passed, including five new focused context tests. All three native Android variants were rebuilt against the pinned source. Nine Android checks passed, including 16 actual bilingual line-context predictions, statistical/source persistence, opening, stable context, dominant punctuation, prefill cancellation and twenty actual touchscreen selections in the isolated editor. The first touchscreen selection was verified against its exact model-input trace and inserted directly after the preserved paragraph break. The initial test harness omitted the required explicit boundary fixture; the corrected run executed that existing fixture and the outstanding tests successfully. The original 0.54.0 release and test package were restored on the QA emulator; the original learning database fingerprint and default IME were unchanged. Private evidence is under `/data/var/keyboard-gemma-270m-test/line-context-20261210/`. The public 0.54.0 APK is unchanged; the broader personalization objective remains unresolved. No physical-phone quality or latency claim is made.

### December 10 — profile-specific utility calibration (not promoted)

Rather than repeatedly choosing a globally fixed frequency template, a separate frozen experiment selected up to two genuinely observed trigrams per synthetic author profile by measured reference-path likelihood gain on previously exposed development messages. Source-specific manually typed, selected and unknown counts remained intact; the same model, statistical row, native scoring and six-to-three selection policy were used. Eight profiles supplied 48 calibration probes and 134 header trials; six profiles retained a nonempty header. All selected headers were frozen before the fresh message-disjoint validation, with no future target passed into generation. Median host offline calibration time was 14.6 seconds per profile (not phone timing).

Across 94 new contexts, 60 target words were absent from the statistical upper row. Conditional lower hits rose from 11/60 to 13/60 and combined hits from 45/94 to 47/94. All 32 twenty-selection rollouts completed without measured structural errors, with repeated-word occurrences falling from 46/280 to 41/274. Nevertheless the paired single-path reference score decreased by 0.182 nats (descriptive message-cluster interval -0.369 to -0.012), and the matching/opposing history contrast was marginally lower (0.2425 to 0.2411). The candidate failed the frozen promotion gate despite the small exact-hit improvement. No production prompt was changed or APK published on this evidence. Private reproducible experiment source, synthetic corpus, frozen headers and results are in `/data/var/keyboard-gemma-270m-test/profile-calibrated-history-20261210/`. The experiment has finished and its broker reservation has been released. The physical phone history remains unavailable.

### December 10 — mixed-topic style validation and complete-word search correction

A new controlled history test addressed the narrow single-topic histories of previous experiments. Two synthetic styles each covered four topics, including English and German, and included accepted passages generated by the actual model. Six prompt formats separated observed grammatical constructions from locally connected observed topical vocabulary. The selected connected-topic/exact-context format was frozen on previously exposed development data before validation. Its 80 fresh contexts were evaluated with known transition provenance and with the same inclusive counts but legacy unknown provenance. All upper rows were identical across prompt arms and provenance conditions. Conditional lower hits declined from 19/57 to 13/57 (known source) and 14/57 (unknown source); combined hits declined from 42/80 to 36/80 and 37/80. Both matching-versus-opposing reference contrasts remained negative. The descriptive function-word grammar score improved, but repetition rose substantially in both provenance conditions. All 72 twenty-selection sequences completed (1,440 selections) without measured structural errors. No prompt candidate was promoted. The first independent style-count exporter omitted its host classpath dependency; adding the existing benchmark classes corrected that export without rerunning or changing any inference. Evidence: `/data/var/keyboard-gemma-270m-test/mixed-topic-style-20261210/`.

A separate native search audit identified a mechanical problem independent of prompt quality: the greedy decision to continue a subtoken path can discard a valid intermediate complete word, even if its measured boundary-inclusive probability exceeds that of a later result. The initial expanded-path experiment retained every legal ending and extended the highest compatible token until the bound pruned it. On 64 paired bilingual/partial-word conditions, 66 sorted raw score positions improved and none worsened; all reference-path scores and statistical rows were unchanged. However, the actual Android comparison had one small same-word score decrease (Anzeige, 0.006758 nats), with unchanged word rank, so it failed the strict numerical nonregression check. That expanded-path implementation was not accepted.

The corrected conservative implementation records valid intermediate endings separately while preserving the original greedy path decisions, branch pruning and batch schedule. Only after the original search finishes are the additional model-scored endings merged and sorted under the existing six-candidate cap. It does not claim exhaustive vocabulary search. The former single-completion open-path cache is replaced by a bounded exact-request result cache, keyed by prompt, fragment, ordered supplied candidates, limit, symbol mode, symbol prefix and marks. Fixed lexical score caching and reusable prompt context remain. No statistical score bonus or synthetic candidate is introduced. On the same 64 host conditions, 20 sorted raw score positions improved, 363 were unchanged and none worsened; all reference-path scores and upper rows were identical. Exact target hits remained 34/64 combined and 7/37 outside upper; the 16 twenty-selection host sequences (320 selections, including retained original baseline control) had identical repetition and no structural failures. Host timings are not phone timings.

The actual pinned Android runtime comparison against the preserved line-context baseline improved five sorted score positions and worsened none across eight fixed cases. Eight cache-control cases verified identical repeated results and cold/warm parity after candidate-list, fragment and punctuation-mode changes. Ten candidate Android checks passed, including that search/cache test, line-context, statistical integrity, source migration, learning, opening, stable context, prefill cancellation, dominant punctuation and twenty consecutive actual touchscreen selections. The existing 252 JVM tests passed, with unchanged unit-test tasks reused where Gradle reported them up-to-date. All three native variants were rebuilt. The public 0.54.0 release and its original test package were restored on the emulator, and the original learning database fingerprint and default IME remained unchanged. This corrects a bounded model-scoring search defect but does not establish improved personalization. No new public APK was released. Evidence includes both rejected expanded-path and accepted conservative-path test runs, under `/data/var/keyboard-gemma-270m-test/complete-word-path-audit-20261210/` and `complete-word-conservative-20261210/`. The physical handset remains unavailable; no claim of its actual writing quality or speed is made.

### December 11 — earlier editor-context experiment (not promoted)

Compared actual three-sentence editor context with longer windows while holding the existing personal-history header, prefix, statistical row and conservative decoder fixed. The 48 paired development conditions all had equivalent five-, eight- and unrestricted-sentence prompts; consequently they did not discriminate among these longer limits. The frozen shortest tied option retained five sentences. Its causal preference improved from 24/48 to 45/48 in development but only from 32/64 to 36/64 on new longer-context swaps. Combined and lower exact hits stayed at 12/64 and 4/64. Ordinary long-context combined hits rose from 17/32 to 19/32; all 40 short-control prompts and predictions were identical. Sixteen twenty-selection rollouts completed without structural failures, but repetition increased from 17/133 to 21/135 word occurrences. The candidate failed the frozen promotion gate (causal exact-hit improvement and repetition). Do not treat the development preference as a general writing-style improvement or proof that five sentences is optimal. No production prompt or APK changed. Private experiment source and complete evidence: `/data/var/keyboard-gemma-270m-test/earlier-editor-context-20261211/`.

### December 11 — relevant sequential history and complete-message diagnostic (not promoted)

The completed experiment retrieved positive-count-supported observed sequences (4–18 words) by overlap with current editor text. Three deployable history formats were compared on 62 exposed development conditions; all had lower development utility than baseline. The strongest challenger was frozen for 64 new bilingual target contexts under matching and opposing mixed-topic synthetic histories. Outside the statistical row, correct predictions fell from 17/36 to 11/36; combined hits fell from 45/64 to 39/64. Mean paired reference-path score decreased by 1.140 nats and matching/opposing contrast became negative. A separate complete-message diagnostic with repeated message labels also produced 11/36 conditional hits, with mean reference-path score falling by 2.349 nats. This is a result for these specific retrieval and rendering methods, not proof that complete historical messages are inherently unhelpful. All thirty twenty-selection sequences completed (600 selections including baseline controls); repetition increased in both challenger arms. No measured structural errors, unchanged statistical rows, failed promotion gate. Source-supported sequences were checked against actual synthetic training text; no physical handset data was accessed or new persistent text storage introduced. The model, production prompt and published APK remain unchanged. Private evidence: `/data/var/keyboard-gemma-270m-test/sequential-history-retrieval-20261211/`. The inference job finished and no continuation is running for this experiment.

### December 11 — relevance-selected sequential history (not promoted)

Compared locally retrieved, count-proven normalized observed spans (4–18 words) against the current prompt, and a diagnostic complete-message oracle using synthetic authored messages. The test reconstructed no unsupported spans; the source-sequence audit preceded inference. Three candidate formats were screened on 62 exposed development conditions. The best challenger remained below baseline even on development and was frozen before fresh validation. Both profiles received identical reference positions; the statistical rows and model remained unchanged. In 64 fresh contexts, baseline achieved 17/36 conditional lower hits and 45/64 combined hits; both the sequential-span challenger and the full-message diagnostic achieved 11/36 and 39/64. Paired mean reference-path score decreased by 1.140 nats with spans and 2.349 nats with complete-message examples. The matching/opposing contrast fell from 0.277 to -0.381 and 0.008 respectively. All thirty twenty-selection sequences completed (600 selections) without measured structural errors. Repetition increased from 17/173 lexical occurrences to 32/183 and 24/177 respectively. These synthetic tests do not establish that actual complete phone history is unusable, and mode 4 is diagnostic only. The existing aggregate history cannot supply the actual complete messages. No raw-text collection, model change, production prompt change or public APK publication was introduced. Private evidence, source, fixtures, frozen selection and complete metrics: `/data/var/keyboard-gemma-270m-test/sequential-history-retrieval-20261211/`. The experiment has finished and failed the predeclared promotion gate.

### December 11 — small-model, chronological history, contrastive decoding and activation-steering research

The renewed research searched the 17,855-document Knowledge Library catalogue, with a separate partial business full-text index of 2,163 documents, and examined relevant sections of papers on personalization, prompt selection, variable-order context learning, grammar-constrained decoding and activation steering. Public predictive-typing research motivated chronological message priming and probability interpolation rather than another numeric-list template. Findings from larger models are not assumed to generalize to this keyboard.

Six small models (LFM2.5 230M QAD, LFM2.5 350M QAD, LFM2.5 350M base, Gemma3 270M base, Qwen3 0.6B base and Granite 350M) were screened under four prompt formats on 24 development contexts, with identical statistical rows. The newly downloaded official 350M base was converted locally after resolving tokenizer metadata and quantizer linkage incompatibilities; original tokenizer IDs were checked on 20 controls. Hanse2 100M was downloaded but not evaluated because its BPE pre-tokenizer was not supported by the pinned converter. The frozen latency-screened challengers were chronological priming within 256 characters on the existing model, and LFM 350M with the existing prompt; a literal-text control was also evaluated on LFM 350M. On 64 fresh reference positions under matching and opposing mixed-topic synthetic histories, 40 matching references were absent from the statistical row. Conditional lower hits were 15/40 for the baseline, 11/40 for chronological priming, 10/40 for the 350M challenger, and 3/40 for the 350M literal-text control. Combined hits were 39, 35, 34 and 27 out of 64 respectively. All 48 twenty-selection sequences completed, but repetition increased in all challengers. No model or prompt was promoted. Model screening and held-out comparisons are distinct; models excluded by the screening latency criterion were not independently validated.

A separate two-context word-level contrastive decoding experiment tested a union of two actual model candidate sets followed by batched canonical-path rescoring, mixtures and bounded contrastive scores. This is a research-only alternative distribution, not the existing unmodified model probability or single six-candidate proposal pass. Nine path comparisons agreed with independent reference scores to within 0.000001 nat. The frozen contrastive challenger produced 14/40 lower hits versus 15/40 baseline, with matching-history hit advantage changing from -1 to +1 across 39 jointly eligible cases. Median cold host inference increased from 405 to 1,310 ms under concurrent load. Two challenger rollouts ended early after empty lower rows: 145 selections instead of 160; eight baseline sequences completed all 160. The extra computation and reduced accuracy/availability reject promotion.

An independent training-free residual control-vector experiment captured differences between 16 paired synthetic training messages of two styles and injected a scaled direction into the same LFM230 model. The selected amplitude was 0.25, frozen on development. On a new 64-context set (52 matching targets outside the statistical row), the mean reference-path matching-versus-opposing style contrast rose from +0.164 to +1.012 nats, but conditional lower hits fell from 22/52 to 17/52 and combined hits from 34/64 to 29/64. All 16 twenty-selection sequences completed. Repetition increased from 11/131 to 17/131 selected word occurrences. Thus steering can affect style-related probabilities in this particular host experiment but has not improved useful keyboard predictions. The host runtime supports the LFM2 residual control-vector hook; the pinned Android runtime lacks it. No model weights, database, production prompt, application version or public APK changed. Host timings are not handset measurements. The physical phone history remains unavailable, and none of these experiments establishes reliable personalized writing on the phone.

Reproducible private evidence: `/data/var/keyboard-gemma-270m-test/research-models-20261211/`, `contrastive-word-decoding-20261211/` and `style-activation-steering-20261211/`. The final artifacts record both failed conversions and rejected candidates, frozen selections, per-case outputs and measured results. All three inference experiments have ended. The existing public 0.54.0 APK is retained.

### December 11 — dedicated keyboard networks, neural memory, and cache-aware base-model comparisons

Additional public research investigated [word-level neural cache adaptation](https://arxiv.org/abs/1612.04426), [larger external neural caches](https://proceedings.neurips.cc/paper_files/paper/2017/hash/f44ee263952e65b3610b8ba51229d1f9-Abstract.html), and [chronological predictive typing personalization](https://aclanthology.org/2026.winlp-main.11/). A focused search of the 17,855-document Knowledge Library catalogue identified 21 title matches across personalization and related model adaptation; not all were relevant, and this is not a claim of exhaustive full-text review. FUTO's purpose-trained transformer architecture and community German model were identified as separate research candidates, not tested here.

The published [English](https://huggingface.co/youcoded/next-word-english) and [German](https://huggingface.co/youcoded/next-word-german) Swipe Keyboard word-level LSTMs were downloaded at pinned revisions and verified against their published SHA-256 digests (4,657,632 and 4,718,096 bytes). The reference loader reproduced the published English sanity prediction. The frozen weights support 23,775 and 23,987 lexical words, respectively. Test-only adaptations fitted 128-parameter residual and 256-parameter diagonal output transformations using full-vocabulary regularized likelihood; an inclusive variant included accepted synthetic selections at a lower weight. Two continuous-cache interpolation variants used cosine similarity of observed hidden states and next-word labels. No model or phone data was modified. The source-aware synthetic training history and actual statistical upper row were unchanged. On 128 development conditions, the selected challenger was the 10% neural-cache mixture. On 97 new target positions under matching and opposing histories (194 conditions), the current LFM achieved 24/69 conditional lower hits and 52/97 combined hits, compared with 16/69 and 44/97 for both the frozen specialized model and adapted challenger. All 36 twenty-selection sequences completed (720 selections). Median host prediction round trip was 246.17 ms for LFM and 4.08/4.29 ms for the specialist variants, including research-service overhead; not phone measurements. Repetition increased from 23/194 LFM words to 40/240 and 44/240. The specialist does not predict punctuation or arbitrary out-of-vocabulary words; the existing language detector selected German in twelve empty-editor English fixtures, where language was not yet identifiable from the text. No specialist candidate was promoted.

The cache-aware follow-up retested the two long-history base-model configurations that had led earlier development screening but were excluded by cold latency, alongside an eight-bit LFM230 artifact and the existing QAD four-bit baseline. Both long-history configurations were chosen before the specialist fixture set was created. That set was already exposed by the specialist comparison, so the results are comparative diagnostics rather than wholly blind validation. The same 97 positions under both histories were evaluated in typing order with preserved prompt caches; identical upper rows, no target-aware generation. All four arms completed eight twenty-selection sequences each (640 selections). Conditional lower hits: 24/69 for existing LFM QAD, 26/69 for LFM Q8, 26/69 for Gemma3 270M base with chronological priming within 1024 characters, and 26/69 for Qwen3 0.6B base with the same priming. Matched-minus-opposed hits on jointly eligible targets: -4, -2, +3, +4 respectively. Median host inference: 151, 157, 256, 446 ms; median opening inference: 121, 140, 966, 3078 ms. Repeated-word fractions: 8.40%, 6.15%, 15.83%, 9.09%. Long-history Gemma and Qwen improved history discrimination on this sample, not consistently continuous-writing quality, and require sequential messages the production database cannot currently provide. Model and prompt change together in these comparisons, so the effects cannot be assigned solely to priming. The Q8 artifact has distinct finetune metadata from the QAD artifact, not a pure quantization ablation.

The Q8 apparent improvement was then checked on the established chronological authentic project-chat proxy, with the original 48 source messages and the two existing cutoffs. The 163 previously exposed reference positions were independent of the Q8 selection corpus. Both artifacts used the same current history prompt, identical statistical rows and model decoder. Of 121 targets not present in the statistical row, QAD predicted 26 and Q8 predicted 20 (one gain, seven losses); both chronological windows worsened. Combined hits were 68/163 versus 62/163. No new private text collection, weight fitting, or data export occurred. This rejects the proposed Q8 replacement. Neither proxy nor synthetic tests establish physical-phone writing quality.

All three experiments finished, with 1,360 completed twenty-selection rollout steps and unchanged public APK. Private evidence: `/data/var/keyboard-gemma-270m-test/specialized-neural-keyboard-20261211/`, `cached-long-priming-20261211/`, and `authentic-q8-diagnostic-20261211/`. Model provenance, protocols, source, results and aggregate metrics are preserved. No production prompt, model, database or release version was changed. The promising distinction to investigate further is useful sequential history with a purpose-trained or base neural predictor and efficient cached inference, not another numerical topic-list template.

### December 11 — mandatory input audit and independent six-candidate correction

The owner's explicit task requirements are the acceptance contract, not optional benchmark features. The previous topic-list prompt did not consistently include numeric personal word counts. Two isolated replacements supplied actual ordered statistical candidates and inclusive/selected counts, observed contextual frequencies and independently typed phrase evidence, preserving the current three-sentence editor context. The first audit verified 487 requests and 6,841 individual observed-count entries, plus four unit tests. On 77 withheld synthetic positions, lower-row hits fell from 15/45 to 6/45; all 480 rollout selections completed, but repeated-word fraction increased from 9.05% to 38.89%. The readable natural-language and role-framed follow-up used new bilingual histories including actual simulated Moni/GIF messages and independently verified 388 candidate requests and 4,410 counts. The frozen readable candidate fell from 7/36 to 5/36 lower-row hits on 62 withheld positions; combined hits fell from 33/62 to 31/62. All 400 rollout selections completed. No improvement in overall writing quality or speed was established. Both replacement prompts are rejected and remain outside production source; actual phone history is unavailable. The isolated test code, literal prompts, native model outputs, failed attempts, and metrics remain under `/data/var/keyboard-gemma-270m-test/required-input-contract-20261211/` and `readable-context-contract-20261211/`.

A separate requirement violation was found in the Java inference wrapper: it removed already-displayed statistical words and marks from the supplied model candidate paths *before* neural scoring. Although earlier narrower tests had not reproduced a final-row difference, 48 new fixed-request cases with three counterfactual upper-row choices reproduced six changes to the raw alternatives/order across 144 comparisons, and three changes to the actual resulting lower row. The correction passes the complete supplied candidate and punctuation sets to native inference, independently of the displayed upper row; existing post-ranking eligibility and duplicate filtering still applies. All 144 corrected comparisons had identical raw alternatives and scores to the empty-upper-row control; across both implementations the 48 empty-upper controls matched exactly. No underfilled actual lower rows were observed in that host sample. On the existing API 34 x86_64 QA emulator, the new instrumentation verified 48 more comparisons, both optimization modes, cold/cache parity and post-ranking cross-row exclusion. The other five Android checks (line boundaries, statistics, source migration, learning and stable context) and all 252 JVM tests passed. The native source and build script were byte-identical to the earlier tested baseline; the test build reused the verified native libraries. The original installed app and instrumentation package were restored and learning-database fingerprints and default IME verified unchanged. No physical handset was modified. The unchanged public APK SHA-256 is `df222455ca2a478acc28ff39214343d558d15c717731c77f2842f506f0fa9d82`. This is a source-level six-candidate independence fix, not a claim that personalization is solved. Evidence: `/data/var/keyboard-gemma-270m-test/independent-six-contract-20261211/`.

### December 11 — learned numerical conditioning and native continuation gate

A balanced count-swap experiment crossed both presentation orders for each of eight English/German observed 12:2/2:12 trigram-history pairs, keeping total and preceding-word counts equal. Neither the existing LFM230 nor Qwen2.5 0.5B Instruct reliably interpreted the quantities across the three tested representations. An initially invalid German context fixture was corrected after the independent count audit rejected it. The corrected frozen experiment completed all 192 model/representation/condition comparisons.

An isolated rank-8, alpha-16 adapter was then fitted to the existing Qwen2.5 0.5B Q4_0 artifact, with original weights frozen. Training used 80 updates on 192 controlled count examples and 70 previously exposed, audited synthetic writing examples. All effective held-out prompts, including opposing histories, were reserved before training. On the count-mechanism probe, the preferred word won 32/32 after training versus 16/32 without the adapter, with both orders correct in all 16 profile/context pairs. Disabling the adapter restored identical reference scores. This teacher-forced objective included an explicit period following every target word, rather than the native decoder's boundary probability mass. The matched-writing likelihood improved, but matching/opposing contrast did not. No actual phone history was used.

All 96 LoRA tensor pairs (192 float32 matrices, 1,081,344 parameters) were mapped into GGUF and verified against original shapes and byte-exact readback. The subsequent native experiment retained the corrected independent six-candidate wrapper and actual statistical rows. The CPU LFM control and all 96 unadapted Qwen validation conditions completed. Qwen's median cold CPU inference was 4,474 ms under concurrent load. The lengthy CPU rollout was deliberately shortened after three Qwen sequences, releasing only the owned research lease. Both Qwen arms then completed the identical fixtures and eight twenty-selection rollouts on the available CUDA llama.cpp runtime. This older runtime differs from the CPU revision: 72/96 unadapted Qwen lower rows matched exactly. Do not interpret cross-backend differences or GPU times as handset latency. The CUDA dependency-path failure was corrected before inference; the final adapter load verified all 192 tensors. With the actual complete-word and boundary scoring, unadapted Qwen again preferred the high-frequency word in 16/32 cases, and the adapter in 32/32, including every swapped history and order. The native count-mechanism result therefore survives conversion and integration.

That genuine numerical-conditioning result did **not** solve writing quality. On 44 independent matching-profile reference positions after removing four overlapping effective inputs, the unchanged statistical row supplied 17 targets, leaving 27 eligible lower-row targets. LFM, unadapted Qwen and adapted Qwen achieved 2/27, 5/27 and 5/27 lower hits, respectively (19/44, 22/44 and 22/44 combined). Across 26 jointly eligible references, matching-minus-opposing hit advantage was 0, +2 and 0. Reference-path style contrast was +0.480, -0.018 and +0.261 nats. The adapter failed to improve hits over its same-backend control. All 24 sequences of twenty consecutive choices completed with valid candidates. Punctuation selections were 20/160, 34/160 and 99/160; repetition among lexical choices was 13/140, 34/126 and 19/61. Adapted Moni continuations repeatedly emitted a twelve-period run, then short sentence fragments. The explicit-period training target is a concrete objective mismatch with the native boundary-mass decoder, motivating a correction; its causal role has not yet been isolated by a successful retraining experiment. Both Qwen configurations remain rejected for production. The native CUDA comparison and original CPU evidence are preserved separately.

The corrective training implementation replaces forced-period supervision with the canonical complete-word path and summed probability of the actual native boundary tokens, and adds a modest paired-author-history preference objective. The native boundary-vocabulary exporter, training script and GGUF conversion script were prepared. A data-only split audit verified 99 writing examples, 192 controlled count examples, 34 history pairs, and zero reuse of 126 reserved effective inputs in either training profile. Python and shell syntax checks passed. Nitro's enforced hardware safety hold denied the new training reservation, so this correction has not been trained or evaluated. The prior research leases were released. No production prompt, model weights, database, APK version or handset changed. The 0.54.0 public APK remains byte-identical.

Private evidence: `/data/var/keyboard-gemma-270m-test/count-reading-capability-20261211/`, `learned-count-conditioning-20261211/`, `native-learned-conditioning-20261211/`, `native-learned-conditioning-gpu-20261211/` and `boundary-conditioned-adapter-20261211/`. The corrected adapter must pass a new blind corpus, genuine sequential-writing quality, and actual Android acceptance before promotion.

### December 11 — boundary-mass correction and independent fresh writing test

After Nitro's enforced thermal hold cleared, the corrected rank-8 adapter was trained on the same frozen Qwen2.5 0.5B Q4_0 weights with 120 fixed updates, 192 audited numerical-conditioning examples, 99 writing examples and 34 matched/opposing history pairs. Three earlier attempted admissions were refused (thermal or capacity); the successful broker allocation used one CPU core and 5 GiB system memory. The actual native vocabulary exported 66,616 eligible boundary tokens. Training optimized the canonical next-word path followed by their summed probability, rather than a forced period. No original model weights were modified. On the existing count-mechanism probe, the corrected adapter preferred the higher observed frequency in 30/32 conditions (unadapted 16/32), both orders correct in 14/16 profile/context pairs, and both swapped profiles correct in 6/8 fixtures. Disabling the adapter restored identical reference scores. All 96 LoRA tensor pairs converted to GGUF with exact shape and readback verification. The same 30/32 mechanism result survived native CUDA inference.

The earlier native writing regression completed all 160 selections with the corrected adapter. Punctuation fell from 99/160 in the forced-period adapter to 13/160; no long repeated symbol runs remained. Repeated lexical occurrences fell from 19/61 to 25/147 (31.15% to 17.01%). The unadapted Qwen and corrected adapter each achieved 5/27 eligible lower-row hits and 22/44 combined hits. The punctuation correction is real; it is not sufficient writing-quality improvement.

A separate frozen fresh test added distinct manually observed messages to both synthetic histories and used sixteen independent new bilingual reference messages. Seventy-one positions (including partially typed words) were tested under each history; one position was conservatively excluded from every arm because its effective prompt coincided with a previously trained input. On the remaining 70 positions, the statistical row supplied 28 references. Eligible lower-row hits for unadapted Qwen, prior forced-period adapter, corrected boundary adapter and LFM were 7/42, 9/42, 6/42 and 11/42 respectively; combined hits were 35/70, 37/70, 34/70 and 39/70. The three Qwen arms used identical actual count/history prompts and the same CUDA backend. LFM used the existing topic-history prompt and newer CPU runtime, so this is not an isolated architecture or latency comparison. All 40 sequences of 20 consecutive selections completed without measured structural errors (800 selections). Punctuation selections were 38, 119, 14 and 19 out of 200 per arm; repeated lexical occurrences were 35/162, 25/81, 26/186 and 41/181 respectively. The corrected adapter improved reference-path matching-versus-opposing contrast (+0.675 nats, versus +0.064 unadapted), but the actual eligible lower-row hit advantage was negative (-1). Its outputs remained awkward and sometimes switched language. This rejects production promotion despite correcting the repeated-period collapse. The three candidate arms independently audited 1,026 requests and 12,104 observed-count entries; the LFM control deliberately retained its original input. The test corpus is synthetic, not the physical handset history.

Private frozen protocols, adapters, complete inference traces, source-count audits, held-out exclusions and metrics: `/data/var/keyboard-gemma-270m-test/boundary-conditioned-adapter-20261211/` and `boundary-adapter-native-eval-20261211/`. Both owned resource reservations were released. The public 0.54.0 APK remains byte-identical. Subsequent research should address the limited writing-supervision coverage and actual history discrimination, rather than repeatedly changing notation or forcing punctuation.

### December 13 — mixed count-conditioning and conversational adaptation (not promoted)

The previously interrupted LFM230 experiment had a missing compiled-fixture classpath. Repair and rerun in a separate evidence directory, retaining the original failure. The completed data stage independently checked 18,169 actual synthetic-history count entries in 1,302 conversational requests across 80 previously exposed synthetic messages; 384 balanced count-swap inputs were generated from genuine learning events. The fresh count holdout contains 32 conditions spanning eight new bilingual context pairs, both swapped histories and both presentation orders, at a new 15:4 ratio. No effective prompt overlaps either training input set or replayed public training examples. The earlier reserved public corpus and chronological authentic proxy were not used for training.

The existing 230M QAD base weights remained frozen. The previous real-corpus rank-eight adapter was initialized and trained for 192 fixed updates using balanced count pairs, previously exposed synthetic conversation pairs, and public-corpus replay. The dequantized reference implementation matched 24 native controls with mean absolute error 0.0663 nats and maximum 0.2677. All 40 LoRA tensor pairs converted and round-tripped exactly. Disabling the adapter restored identical reference scores. No production prompt or native ranking policy was changed.

On the fresh numeric mechanism probes the candidate preferred the higher actual count in 15/32 dequantized and 16/32 native conditions, compared with 16/32 native for both the original and prior adapter. The candidate passed both orders for only 5/16 profile/context groups, and neither adapter passed both swaps and orders for any full fixture. This is not reliable numerical conditioning. On the chronological proxy (163 positions, 121 eligible lower-row references), original, numeric-only, prior adapter and new candidate produced respectively 24, 20, 18 and 24 eligible lower hits. The candidate matched the original combined count (66/163) and improved mean eligible reference score from -7.104 to -6.214 nats. On 96 matched public-corpus positions (63 eligible), lower hits were 9, 7, 17 and 12; combined hits were 42, 40, 50 and 45. Candidate reference-path history contrast was +0.359 nats versus +0.285 for the previous adapter. The new candidate completed all twenty consecutive-choice rollouts (400 choices) with valid candidates and no long punctuation runs. Lexical repetition was 18/145 on the chronological proxy versus 15/131 for the original, and 31/217 on the public-corpus cohort versus 37/214 for the original. These are comparative diagnostics, not untouched author-specific tests or physical-phone acceptance.

The candidate is rejected: improving some reference scores or recovering previous losses does not satisfy the explicit count-input and writing-quality requirements. No model replacement or new APK results from this experiment. Private evidence, source, data audits, unsuccessful admissions, environment correction, exact model artifacts, native traces and summary are under `/data/var/keyboard-gemma-270m-test/lfm-count-conversation-adaptation-20261213/`. The resource reservations owned by this work were released. The separate 0.56.0 editor/clipboard repair is published and retains the original model and prediction policy.

## Version 0.53.0 — statistical learning integrity (December 9, 2026)

The owner reported that the statistical suggestions were also wrong.
Independent tests reproduced an exact-context ranking error: ten
observations of "go to work" and nine of "go to town" originally ranked
work first, but eighty unrelated "drive to town" observations reversed
the order. The repaired statistical predictor uses the lifetime counts
and bounded recent window for the actual two-word context, with the
existing one-word-context calculation as fallback. Older exact-context
records without a corresponding recent window use their known lifetime
counts until new recent observations exist. The existing next_recent
table can store distinct two-word-context keys; schema 8 and all
existing records remain intact. The conflicting historical test has been
updated to expect recency from the matching context rather than an
unrelated context.

A legacy record with five selections and a zero inclusive typed count
previously reported only one confirmed use after a new manual entry.
Inclusive counts now start at the known lower bound, max(typed,
selected); one manual entry correctly raises the total to six while
keeping all five selections. No missing historical counts are invented,
and no existing database rows are rewritten merely by upgrading.

Actual authored drafts now confirm only completed words, including
numbers. A digit no longer acts as a delimiter. A word and its token
transition are both recorded when a final typed draft is closed, and
both are retracted when the tracked learning event is undone. Snapshot
replay preserves confirmation timestamps and the actual in-memory
evictions. The disk update separately preserves its actual recent-window
evictions and prior word timestamp for undo. The existing opt-in test
trace includes observed candidate counts and contextual recent shares.

The exact original failure and its repair were demonstrated in a host
oracle. All 239 JVM tests passed, including six added integrity tests.
Seven Android checks passed: statistical persistence and undo, learning,
schema migration, diagnostic copy, opening continuation, stable context,
and cancellation/resumption. Actual touches on the ordinary Android IME
in a separate synthetic test database typed 123, corrected zqz to zqx,
and closed the final asd draft. The persisted word counts were exactly
123=1, zqx=1, asd=1, with no intermediate numeric prefixes or surviving
zqz count. The corresponding token transitions were correct. The
original emulator database was restored and independently fingerprinted;
all table contents and schema were identical before and after the
upgrade and tests.

The LFM model, model store, native libraries and six-to-three
model-score/duplicate-filter rule remain unchanged. No model download
is necessary if the existing verified model is present. This corrects
reproduced statistical defects; it does not establish that every
statistical prediction is appropriate, or that the LLM matches the
owner's writing style. No physical handset database has been accessed.
The separate unpublished 0.52 punctuation candidate remains in its
original worktree and is not included in this release. Evidence:
 /data/var/keyboard-gemma-270m-test/statistical-integrity-20261209.

## Version 0.51.0 — improved personal-context prompt (December 9, 2026)

This is a tested incremental personalization improvement, not a claim that
continuous writing quality is fully solved. The LFM2.5 230M QAD Q4_0
model file, URL, expected digest, model store, native decoder, original
six-word ranking and cross-row exclusion, statistical row, and learning
database schema are unchanged. The four packaged native libraries are
byte-identical to 0.50. A previously verified LFM file is reused; there
is no additional model download.

PersonalContextPrompt supplies a compact vocabulary header based on
independently typed words and strongly supported observed pairs/triples
as ordinary text, followed by the actual message context. Confirmed
selected words continue to be learned and remain eligible as actual
model-scored candidates; strong selected-word transitions can also
appear in the prompt. No model-score bonus or new word blacklist is
introduced. Weak or absent contextual evidence falls back to the
historical request. The established message-opening correction is kept.

The exact candidate source was evaluated on Nitro with the unchanged
LFM weights. Across 227 historical word-prediction cases, both policies
had 169 combined-row hits and 92 lower-row hits; no previously correct
case was lost. Across 73 opening cases, both had 68 combined hits and
43 lower-row hits, again with no lost case. On 24 controlled histories
with eight competing continuations and the three statistical words
excluded, the preferred eligible word was ranked first in 14 cases
rather than 1, and appeared in the lower three in 18 rather than 6.
On paired synthetic-history rollouts (eight sequences of twenty
middle-ranked selections per policy), profile-specific vocabulary
increased from 4 to 31 words, competing-profile vocabulary decreased
from 9 to 5, adjacent identical words decreased from 2 to 0, and
context-token reuse increased from 51.5% to 88.4%. Host median measured
prediction time was 279.3 ms before and 265.9 ms after, under the same
broker-limited test conditions. The synthetic profiles deliberately
contain competing topics and previously selected poor text. These
metrics do not establish satisfactory grammar or personal style:
some German outputs remain awkward and generic.

All 233 JVM unit tests passed. The Android emulator upgraded in place
from 0.50 using the existing verified model. Learning and source
migration, diagnostics, five ten-word openings, seven cached-prefix
edits, and cancellation/resumption checks passed. The actual isolated
IME test captured eleven consecutive middle-row selections and twelve
successive contexts, producing "Der Autor ist ein deutscher Autor mit
einer langen Tradition in". Every selected word matched the subsequent
editor context and no Q/Text opening artifact appeared. The original
test assertion expected ten taps; it recorded an additional initial
"Der" selection and failed only the count assertion. The retained
recording was subsequently verified for all eleven insertions.
All existing emulator database tables and schema were unchanged
across installation and tests. The original input method was restored.
No physical handset database has been retrieved. Actual handset writing
quality and latency remain unverified. Evidence and full rollouts:
 /data/var/keyboard-gemma-270m-test/prompt-release-candidate-20261209.

## Version 0.50.0 — restore the verified 0.39 opening prompt and 0.40 runtime (December 9, 2026)

The owner reported the same Q/T/Text loop after the 0.49 restoration.
Review of the historical feedback identifies the 0.38 opening regression
at December 7, 19:25 CET, its correction in 0.39, and the later coherent
0.39 continuous-selection example. The 0.36 rollback had incorrectly
removed this established fix. Version 0.50 restores the exact historical
0.39/0.40 GemmaPrompt source, the corresponding service request call,
and the exact four native binaries and Java engine from verified 0.40.
The LFM2.5 230M QAD Q4_0 weights, directory, URL, size and digest are
unchanged. No additional model download is necessary if the previously
verified weight file remains present. ARM DotProd and the earlier
32-token prefill cancellation are restored. No new personalization or
cross-row ranking method is introduced. Database schema 8, provenance
counters, selected-only indexing and duplicate-confirmation protection,
numeric diagnostics and the isolated opt-in trace remain compatible.

The paired Nitro host comparison completed 73 opening contexts with
three prompt arms on the old decoder and the restored historical arm
on the newer host decoder. The old policy reproduced the opening
loop even without learned history. The historical policy increased
combined target hits from 66 to 68 and lower-row hits from 40 to 43.
Across 128 eighteen-selection rollouts, including four synthetic
history profiles with deliberately accepted erroneous words, the
old policy produced 41 single-letter artifacts in 20 ordinary
message sequences (360 selections); the historical correction
produced none on either tested native host implementation. Sequences
already containing Q/Text garbage could still continue incoherently.
Some ordinary continuations were generic or awkward; these checks
verify the specific opening regression, not unrestricted writing
quality or a match to the owner's private history.

All 228 unit tests passed. Android emulator upgrade from 0.49 reused
the original model and passed learning, source migration, diagnostic
copy, five ten-word opening rollouts, seven successive cached-prefix
edits, and cancellation/resumption checks. The actual IME was also
tested by ten consecutive taps of the middle lower-row suggestion
from an empty isolated editor. The resulting text was "Der Autor
ist ein deutscher Autor mit einer langen Tradition"; the recorded
model policy and all ten taps matched, without Q/Text artifacts.
Every logical table of the existing emulator database and its schema
version was identical before and after the upgrade and all tests.
The original emulator input method was restored. Physical handset
quality and latency still require verification. Evidence:
 /data/var/keyboard-gemma-270m-test/opening-regression-20261209.

## Version 0.49.0 — restore the owner-confirmed 0.36 predictor (December 9, 2026)

The owner explicitly required restoration of the last positively confirmed
version, not another speculative model or prompt experiment. Conversation
history on December 7 records positive feedback at 17:32 CET for 0.35
("the predictions are quite good") and at 18:35 CET for 0.36
("Predictions are ok, but not perfect yet"). Version 0.37 changed
diagnostics, not the prediction implementation. The first explicit
negative opening-quality report was at 19:25 CET on 0.38 ("It writes
bullshit when I try it from the beginning"). This identifies the last
confirmed recovery point; it does not by itself establish the sole cause
of all later quality failures.

The release restores the original 0.36 LFM2.5 230M QAD Q4_0 model
identity, model downloader, prompt construction, model-scored word
ranking, statistical ranking, and row selection. Both native library
files are taken byte-for-byte from the verified archived 0.36 release.
The later prompt, personal-example, broad-score, cross-row-overlap and
neural-symbol policies are no longer active. The original upper
statistical row still predicts observed punctuation; the original lower
row predicts words only. The original generic native runtime does not
include the later ARM DotProd or interruptible-prefill changes.

The new version code allows an ordinary in-place update with the current
schema-8 database. The database, all source counters and existing model
files remain intact. The compatibility changes retain the selected-only
legacy indexing fix, duplicate-confirmation protection, editor epoch
check, numeric diagnostics, and isolated opt-in test trace; these do
not introduce new prompt or scoring rules. Source provenance stays
durable on disk while the restored predictor consumes inclusive counts.

All 224 unit tests passed. The Android emulator upgraded in place
from 0.48, reused the exact original LFM weights, and passed durable
learning, schema migration and diagnostic-copy checks. The logical
content of every existing emulator database table and its schema version
matched before and after the upgrade and tests. The historical native
smoke test found five of seven exact target words, verified 67/67
optimization parity, cache consistency and branch cancellation.
These are restoration and compatibility checks, not a new claim of
improved writing quality. Physical handset quality and latency remain
unverified; old opening artifacts and the slower generic runtime are
known limitations of the restored policy. Later sources and releases
remain available in Git and the existing archive. Evidence:
 /data/var/keyboard-gemma-270m-test/confirmed-036-restore-20261209.

## Version 0.48.0 — isolate actual text context and capture reproducible quality tests (December 9, 2026)

The owner's 0.47.0 handset still produced repetitive generated passages
and reported 833 ms median latency. Changing the model again would
not isolate the remaining problem. The original verified Gemma 3 270M
base Q8 weights and current native runtime remain unchanged.

The new default direct-context policy supplies actual completed text
without explanatory word-frequency metadata or historical phrase examples.
A short genre label is used only for the empty opening. Personal history
and spelling candidates remain available as genuinely model-scored paths,
and the upper statistical row continues to use all existing observations.
The strongest lower-row candidate may agree with the upper row, rather
than being excluded solely because the statistics predicted the same
word. Other lower-row slots remain diverse. In untyped next-word mode,
repeated sequences are penalized or excluded and candidates more than
five log-probability units below the best eligible score are omitted.
Explicit typed prefixes are exempt from these repetition restrictions.
The previous Gemma policies remain selectable. There is no database
migration or rewriting of learned observations.

A controlled comparison using the same model, synthetic mixed-source
history and 70 intended-word contexts improved the first lower-row
target score from 24 to 30 and the lower-row top-three score from 36 to
40. Combined target coverage decreased from 45 to 43 (two losses, no
gains). Ten 24-selection rollouts per arm reused 35.4% versus 92.6%
of model-context tokens; median host rollout time was 209.3 versus
193.3 ms. Repeated bigrams fell from 12 to 10 and repeated trigrams
from one to zero, with different generated word counts. Generic and
sometimes awkward continuations remain. The extra personal score-bonus
variant was not selected because it reduced combined target coverage
further. The new default addresses the demonstrated metadata/caching and
forced-exclusion mechanisms; these tests do not establish satisfactory
writing quality on the actual handset.

A separate, visibly labelled isolated test field does not learn from
its input or selected suggestions. Recording is explicit, in memory,
bounded to 24 samples, and restricted to that app-owned field. It
records the actual and previous-policy inputs, relevant candidate words,
raw model scores, both displayed rows and taps. A tap is not proof of
successful insertion. The report may contain private learned candidate
words and is previewed before explicit copying; its clipboard item is
marked sensitive to avoid keyboard clipboard-history storage. Normal
numeric diagnostics do not contain raw text. Recording is never active
in ordinary editors, and no data are automatically exported. Normal
typed words and selected suggestions continue to be learned.

All 262 unit tests passed. Android upgrade, original verified model
reuse, durable learning, schema compatibility, punctuation and ordinary
debug-copy tests passed. The emulator's actual isolated editor produced
direct-context predictions, accepted two real lower-row selections and
displayed a trace with the model scores and both taps. An initial
accessibility-based test could not see the keyboard's suggestion nodes;
the follow-up used the visible keyboard and verified the trace. The
initial test preserved aggregate learning counts. The original emulator
IME was restored. Physical handset quality, speed and detailed trace
remain unverified. Evidence:
 /data/var/keyboard-gemma-270m-test/context-isolation-20261209.

## Version 0.47.0 — restore the original 0.34 Gemma prediction policy (December 8, 2026)

The owner rejected the 0.46 rollback as still incoherent and slow. The
historical conversation identifies 0.34 as the last explicitly confirmed
correct LLM word selection, before switching to LFM in 0.35. This is
stronger evidence for a recovery point than the later latency reports,
but does not establish that all earlier generated sentences were good.

The exact 0.40 and current original word-only policies gave identical
results on all 88 paired host replay cases. The native old/current LFM
word scores also agreed in all 107 tested paths, with a maximum
independent serial difference below 0.000001. The same-model rollback
therefore did not identify a changed word-score implementation.

This recovery restores the original Gemma 3 270M base Q8_0 artifact,
291543968 bytes, SHA-256
3ddca8deeb2336bfc70ce19c78b8b159e707edd94b7f32e108bf3caad7abc278,
and the exact 0.34 request construction and word-ranking policy.
The already downloaded original gemma-model-v1 file is reused after
verification. LFM files are preserved, not deleted. The default retains
the newer genuinely model-scored punctuation paths. Original 0.34
word-only mode omits those paths and restores the earlier token-history
selection policy. Later phrase examples, extra personal scoring bonuses,
and frozen personal headers are no longer active. Existing learning
schema 8 and all saved observations remain compatible.

The historical 0.34 and current native implementations, using the same
host runtime and Gemma weights, returned identical scores and ranked
lists for all 431 word paths across 44 contexts; independent serial
scores matched exactly. Android emulator upgrade succeeded and reused
the verified original model. All 255 unit tests passed, including
the recovered artifact identity and ranking. Native smoke tests hit
7/7 targets, verified 67/67 optimization parity and cancellation,
and retained nine exact model-scored punctuation paths with visible
punctuation in six contexts. Durable learning, schema migration and
debug clipboard checks passed. The retained optimization reduced the
emulator median from 552.0 to 411.7 ms in that synthetic latency suite.
No private handset history was read or altered. This release verifies
restoration of the earlier implementation, not guaranteed long-form
coherence or physical-phone latency. Evidence:
 /data/var/keyboard-gemma-270m-test/exact-regression-20261208.

## Version 0.46.0 — reversible recovery of the earlier prediction policy (December 8, 2026)

The owner's 0.45.0 reports show seriously incoherent English and German
continuations despite a median displayed-prediction latency of 289 ms.
The broader synthetic single-word benchmarks did not adequately measure
continuous writing quality. This is a recovery release, not a claim that
the small language model's coherence has been fixed.

The default Classic policy restores the compact 0.40 context conditioning
and model-score ranking without the later recalled phrase examples,
global style examples, strong personal score bonuses or six-word header
stabilization. The current model-scored punctuation capability is retained.
An Original 0.40 word-only option also omits neural punctuation; the
upper statistical row still offers learned punctuation. The complete 0.45
extended policy remains explicitly selectable for comparison. The original
option restores the earlier neural request/ranking policy, not the entire
historical APK; the current statistical row, native runtime and database
remain. Settings changes clear obsolete neural contexts and the timing
sample window without altering learned records. The copied debug report
identifies the active policy.

The 117 earlier synthetic continuous selections did not identify a
consistently better model or policy. The further 27 rollback sequences
compared old word-only scoring, old scoring with symbols, and the
pre-expansion natural phrase policy. All still showed occasional severe
incoherence on the synthetic history containing repeatedly accepted
generic and broken text. Therefore the rollback is offered as a reversible
recovery based on the owner's earlier handset experience, not a proven
quality improvement on the current learning database. The separate raw
greedy diagnostic was blocked by resource admission and was not retried.
The user's private handset history was not read, altered, or reset.

All 254 JVM tests passed, including default and explicit recovery mode
selection and preservation of classic request evidence. Android emulator
installation, model checksum/reuse, durable learning, punctuation and
diagnostic clipboard tests passed. The mode-switch UI and real handset
coherence still require actual user verification. The existing model,
schema 8 and all saved word, transition and punctuation records remain
compatible; no model download is needed. Evidence:
 /data/var/keyboard-gemma-270m-test/continuous-quality-20261208.

## Version 0.45.0 — broader personal vocabulary and observed style examples (December 8, 2026)

The owner's 0.44.0 handset reported 229 ms median latency. Generic
model-generated prose remained a quality problem. The existing learning
statistics reported 1991 manually typed uses and 3844 selected uses;
only one new pair target and no new triple targets were independently typed.

The new policy builds a bounded numeric vocabulary prior from all known
independently typed word counts, not only exact matching transitions.
It retrieves related learned vocabulary through existing pairs in both
directions and existing triples, with relevance to the recent context.
Up to three recorded short sequences provide style examples, selected
using independent lexical evidence and available source counters. These
are observed triples, not reconstructed historical messages or proof
that each entire legacy sequence was manually authored.

A broader-history shortlist may replace one fixed model-scored candidate
in addition to the prior authored candidate policy. All lower-row words
remain genuinely model-scored. The broader prior is capped and applies
only within a seven-log-probability gap from the strongest eligible
model word. Explicit prefixes remain constrained. Punctuation, upper-row
statistics, stored selected words, schema 8 and the model are preserved.
The context-session metadata distinguishes general style examples from
genuine topical retrieval, retaining the existing six-word cache policy.

Synthetic comparisons: 54 broader legacy-history cases improved from
32 to 45 combined target hits, with 14 gains and one loss; 32 source
conflict cases improved from 19 to 32; 46 prior personalized cases from
39 to 42; 227 original cases retained 169 hits; 73 opening cases retained
68 hits. No established regression target was lost. Host cold inference
median on the 54 broader cases rose from 154.9 to 202.8 ms, so the added
examples may cost more context computation. These synthetic fixtures
do not establish the owner's actual style accuracy.

All 251 JVM tests passed. Android emulator instrumentation verified
seven selected difficult cases (0/7 to 7/7 neural target hits), durable
learning, database migration, punctuation and diagnostic clipboard.
The seven cases were selected from the benchmark, not an independent
holdout sample. Diagnostic output now includes the numbers of distinct
independently typed and selected-only words. Actual handset quality and
latency for this release are not yet measured. Evidence:
 /data/var/keyboard-gemma-270m-test/broad-personal-statistics-20261208.

## Version 0.44.0 — distinguish authored and selected continuations (December 8, 2026)

The owner's 0.43.0 handset reported 256 ms median latency. Generic
model-generated prose remained a quality problem. The existing learning
statistics reported 1986 independently typed uses and 3609 selected
uses. Word-level source counters were already available, but individual
pair/triple observations did not distinguish the source of the target word.

The new additive SQLite schema 8 stores typed and selected target-word
counts alongside the existing inclusive pair/triple counts. Old totals
remain untouched and are reported as unknown source. The migration does
not reconstruct past typing sources or classify entire phrases as
independently authored. New observations and undo operations update
source and total counts in the same transaction. The new debug report
shows typed, selected and older unknown transition-use totals.

A bounded contextual prior favors a manually typed target word in a
matching learned context. Legacy transitions receive only weak lexical
evidence from existing per-word counters. The selected strength is 1.4.
Up to two relevant observed candidates are offered within the existing
fixed-path decoding budget, and actual model-scored supplied candidates
remain available to final ranking. The neural row does not display
unscored statistical words. Explicitly typed prefixes retain the old
policy. The upper statistical row, punctuation support, model, ARM
acceleration, cache policy and stored learning records are preserved.

The synthetic source-conflict comparison improved intended-word hits
from 6/32 to 19/32; top neural hits improved from 3/32 to 12/32.
All 346 established regression cases retained their combined hits
(39/46 personalized, 169/227 original, 68/73 opening). The conflict
fixtures deliberately compare rare typed continuations with repeatedly
accepted generic suggestions; these are not measurements of the
owner's real writing accuracy. Source-aware quality and latency on the
physical handset remain unverified.

All 244 JVM tests passed. Android API 34 x86_64 instrumentation verified
an additive schema 7-to-8 migration of a separate legacy SQLite fixture,
preservation of existing word/transition/symbol totals, new source
counts, undo and close/reopen persistence. Model checksum, neural
punctuation, durable learning and diagnostic clipboard tests also passed.
The initial authored-inference fixture failed because it omitted the
normal language dictionaries; the corrected test reproduces benchmark
case C6 using the actual bundled dictionaries and corpora. Its English
neural row included the independently typed target "again", without
duplicating the upper row. No model download or phone data access was
needed. Evidence:
 /data/var/keyboard-gemma-270m-test/authored-style-20261207.

## Version 0.43.0 — literal punctuation and natural personal context (December 7, 2026)

The owner's 0.42.0 handset report showed 253 ms median displayed-prediction
latency, with context reuse in 19/20 samples. The generated examples still
contained generic prose about word frequencies. Saved observations included
1969 manually typed uses and 3529 selected uses, according to the existing
inclusive-use and selected-subset counters.

The natural-context policy removes the explanatory frequency preamble from
neural conditioning, retaining genuinely observed related phrases as compact
examples and the actual completed message as continuation text. Live personal
word statistics, prefix constraints, candidate scoring, statistical ranking,
the six-word refresh policy and repetition scoring remain. A small preference
for independently typed content vocabulary helps order recalled phrases.
Older pair/triple records do not distinguish the source of each transition;
the preference is based on per-word counters, not a reconstruction of who
authored the whole phrase. All confirmed selections remain stored and usable.

The four-way prompt-format comparison (before adding mixed-token decoding
and the source preference) improved combined target hits from 35/46 to
40/46 on synthetic personalized cases, and 168/227 to 169/227 on frozen
original cases, with no lost combined target hits. The selected format had
the best personalized median among the equally accurate variants
(182.9 vs 213.6 ms on the host). Free-running rollouts still produced
awkward wording; they did not reproduce frequency-label echo, so its
cause is not proven. The integrated version is not asserted to reproduce
the owner's exact personal style.

The native LLM now evaluates up to three punctuation/symbol paths in
addition to the existing word decoder budget, when the active word is
complete. These are scored model token paths, including exact learned
multi-token runs, not unscored fallback predictions. Newly generated
compound symbols are limited to natural punctuation runs, while stored
literal runs can be retrieved. During an active punctuation run, the
lower row can predict following words and longer compatible marks.
The statistical row retrieves punctuation separately from word counts;
a typed punctuation prefix can retrieve previously confirmed matching
runs across predecessors. Identical current runs are omitted as no-ops.
Literal punctuation bypasses word casing and is inserted using the
existing symbol/spacing logic.

The delimiter-learning path now snapshots whether the current word
was already confirmed before Space or Enter clears its virtual boundary.
This prevents that particular duplicate typed-word count. Historical
counts are not rewritten because previous duplicates cannot be identified
reliably. Diagnostics include saved distinct symbol runs, symbol
transitions and confirmed symbol uses, without exporting their content.
No database migration, model replacement or model download is needed.

All 240 JVM tests passed. Android API 34 x86_64 instrumentation upgraded
in place and verified the model checksum, nine exact neural symbol paths
(including mixed runs), punctuation visible in four of nine tested
contexts, durable word and symbol observations in a separate SQLite
fixture, prefix retrieval after reopen, and diagnostic clipboard export.
The actual phone's performance, style and delimiter selection flow have
not yet been verified for 0.43.0. Additional symbol paths can add inference
work; a handset latency improvement is not asserted. Evidence:
 /data/var/keyboard-gemma-270m-test/style-punctuation-20261207.

## Version 0.42.0 — continuous context reuse and repetition scoring (December 7, 2026)

The owner's 0.41.0 handset reported 658.5 ms median displayed-prediction
latency, with context processing accounting for 50% of average time.
Only one of twenty samples reused any context tokens. The learning report
confirmed 1324 saved distinct words, 1964 manually typed uses, and 3377
selected uses. Existing model, ARM64 acceleration and learning schema
remain unchanged.

The selected policy stabilizes the personal-history header across up to
six appended words. Current actual text, fragment, personal evidence and
candidate lists are still refreshed. New sentences, edits, a different
editor/model, or first available relevant phrases refresh the header.
The ephemeral session is cleared on editor/privacy/reset transitions.
A soft repetition penalty reranks model-scored untyped next-word proposals.
Explicit prefix completion is exempt, ordinary function-word recurrence
is protected, and recorded contextual evidence reduces the penalty.

On Nitro, 174 continued steps across 26 fixed streams improved token reuse
from 24.2% to 64.7%, and median inference from 137.5 to 107.4 ms.
All 300 existing regression cases retained 236 combined hits; the chosen
penalty also retained all 15/26 final-stream hits and 9/20 personalized
next-word hits. In an additional sweep of eight 20-word selection sequences
per variant, the chosen strength 1.0 reduced repeated content occurrences
from eight to six, with zero adjacent repeats and zero repeated triples.
Reuse rose from 49.8% to 80.5%; median inference was 99.0 vs 81.9 ms.
A stronger 1.4 penalty reduced content repetition to five but was not used,
because the 1.0 setting had the broader fixed-target regression evidence.
These synthetic rollouts do not establish perfect prose; awkward wording
remains. Handset speed and real personalization quality are unverified.

All 236 JVM tests passed after correcting one test fixture that accidentally
repeated a trigram when testing ordinary function-word recurrence. Android
API 34 x86_64 instrumentation verified three consecutive complete-word
appends reusing 18/19, 19/20, and 20/21 context tokens, editor isolation,
durable typed/selected learning, native personal phrase retrieval, model
checksum/reuse, and the diagnostic clipboard. Physical handset and its
learning records were not modified. Evidence:
 /data/var/keyboard-gemma-270m-test/continuous-personalization-20261207.

## Version 0.41.0 — personal phrase retrieval and verified learning (December 7, 2026)

The owner's ARM64 DotProd handset reported a median of 259 ms across 20
displayed predictions in version 0.40.0. No queue delay exceeded 17 ms in
that sample. The current model and ARM acceleration are retained.

The existing learning database already counts manually confirmed words and
accepted suggestions from both rows, including their pair/triple transitions.
The historical typed counter is the inclusive confirmed-use count, with
selected as a subset. This release additionally indexes selected-only legacy
records and shows aggregate unique-word, confirmed-use, manual-use, selected-use,
pair and triple counts in the local copyable diagnostic report.

The model receives relevant, genuinely observed earlier two/three-word
phrases retrieved through content words in the completed context. Retrieval
requires repeated observations, uses at most four phrases and a compact
bounded preamble, excludes unrelated context, and leaves the active fragment
and existing candidate rules unchanged. The phrase cache is ephemeral,
invalidated on learning, undo, restoration and clearing, and cleared on
editor and privacy transitions. No complete historical messages are stored,
no text is exported in diagnostics, and no model weights are retrained.
The existing opening policy, independent statistical row, context caching
and model identity are unchanged. Existing history is reused without migration.

A 46-case synthetic personalized-history comparison improved either-row
target hits from 28 to 35 with the phrase policy. The 20 next-word cases
improved from 2 to 9, with no lost combined hits. The 227 frozen original
cases retained 168 hits, and the 73 opening cases retained 68 hits. The
release keeps the previous empty-editor prompt instead of the experimental
opening-frequency preamble. The phrase-retrieval policy adds context when
relevant, so cold-context inference can cost more: the experimental host
median for the personalized suite was 174.2 versus 219.2 ms. Real personal
typing quality and latency still require verification on the owner's phone.

All 231 JVM tests passed after correcting one new test expectation: a
repeated pair is valid even when each associated triple occurred only once.
Android API 34 x86_64 emulator upgraded in place and reused the verified
model. An isolated SQLite fixture verified 4 manually typed and 2 selected
uses, plus pairs and triples, after closing and reopening the database.
Selected-only legacy restoration also passed. Native inference recovered a
previously selected topical word (Jupiter) and reused all 25 context tokens
on three successive prefix edits. Debug copy instrumentation passed.
Physical-phone data was not read or modified. Evidence:
 /data/var/keyboard-gemma-270m-test/personalization-20261207.

## Version 0.40.0 — interruptible context calculation and ARM acceleration (December 7, 2026)

The owner's 0.39.0 report contained coherent generated text, and 20 timing
samples with median 767.5 ms. Seven cold-context samples had median 940 ms
end-to-end and mean context processing 623 ms. Five incrementally extended
contexts had median 688 ms end-to-end. Fully cached requests without a
queue delay of at least 100 ms had median 297 ms. Two queue stalls exceeded
700 ms. Different typing sessions are not controlled speed comparisons.

The native prefill now checks for an obsolete request between chunks of
32 tokens, rather than processing up to 128 tokens before checking.
It retains each successfully calculated exact prefix and corresponding
last-token logits, resumes only when the token prefix really matches,
and discards incompatible recurrent state before using a new context.
Obsolete requests do not proceed to candidate generation. The original
model, prompt policy, candidate scoring, stored history and independent
rows remain unchanged.

On Nitro, paired comparisons of the 128- and 32-token chunk modes on the
existing 227 frozen inputs and 235 long personalized typing steps retained
all target hits (168/227 and 151/235 respectively). Displayed lists were
identical for 227/227 short cases and 231/235 long steps; floating-point
differences from different batch shapes changed four long-step lists.
Raw word lists also differed in some longer cases. No invalid output
occurred. Median long-step calculation was 149.63 vs 150.23 ms; mean
cold context processing was 181.46 vs 192.58 ms. Smaller chunks trade a
modest prefill overhead for earlier cancellation. The 16-token candidate
was also tested but had greater average cold-context overhead.
The 52-token cancellation probe returned after 138.1 ms for 128,
76.7 ms for 32, and 40.8 ms for 16 on Nitro.

An optional ARM64 dot-product runtime is now compiled separately with
armv8-a+dotprod. A small generic library reads Linux AT_HWCAP ASIMDDP;
only supported devices load the optimized library. The generic ARM64
and x86_64 kernels remain packaged. Unsupported hardware and optimized
library-load failures use the generic runtime. The ARM detector and
generic binary contain no SDOT/UDOT instructions; the optimized binary
contains 485 such instructions. CPU kernel and configured chunk size
are included in the debug report. The optional ARM path has been
cross-compiled and statically checked, not executed on a physical
ARM phone. No measured handset speedup is asserted.

All 226 JVM tests passed. Android API 34 x86_64 emulator upgraded in
place, reused the verified model, and passed focused cancellation,
partial-context resume, divergent-context isolation, opening and debug
copy instrumentation. For the 52-token synthetic prompt, cancel after
the first completed chunk took 625.7 ms (128), 391.7 ms (32), and
198.9 ms (16); correct results were recovered after resuming or
changing context. Five ten-word opening rollouts retained their earlier
quality safeguards. Evidence:
 /data/var/keyboard-gemma-270m-test/prefill-optimization-20261207.

## Version 0.39.0 — natural message openings (December 7, 2026)

The owner's second 0.38.0 handset report showed a median of 472 ms over
20 displayed predictions, versus 1387.5 ms in the earlier 0.37.0 report.
Fifteen of the 20 samples reused all context tokens. Two fully cached
requests took about 80 ms. These sessions are not controlled identical
workloads. The remaining context-recalculation cost and handset ARM
performance are not solved by this opening-quality release.

The owner also reported unnatural opening sequences such as "Q Q Text".
A local probe reproduced the raw LFM start-of-sequence top prediction
"Q", followed by further question/answer artifacts. Model-only selection
from empty context reproduced ten consecutive Qs. Five opening-prompt
policies were compared on 73 synthetic bilingual opening and short-context
cases, plus 25 unforced ten-selection rollouts. The selected language-aware
conversational frame increased acceptable neural top-one predictions from
26/73 to 35/73, neural top-three hits from 40/73 to 43/73, and either-row
hits from 66/73 to 68/73. The reference targets are prespecified plausible
alternatives, not an objective unique correct first word. The seven original
short-context cases retained five combined target hits under this frame.

The production policy adds a short English or German conversational frame
only until three completed words of actual context exist. The language
decision uses the existing detector and observed opening-word evidence;
typed prefixes and supplied candidates retain their existing constraints.
The frame is not inserted into the editor or personal learning history.
Longer contexts retain the previous prompt policy. One German rollout
also exposed repetition later in a sentence. A narrowly scoped safeguard
prevents an untyped third consecutive identical neural suggestion unless
a matching repetition was actually learned in that context; deliberate
typed prefixes and independent upper-row statistics are not suppressed.
The model, native runtime, context-caching implementation, user history,
and download identity are unchanged. No promise of perfect language or
prediction quality is made.

All 226 JVM tests passed. Android API 34 x86_64 emulator upgraded in place
to 0.39.0, reused and verified the existing model, then passed five
ten-selection opening rollouts, from empty text and English/German
first-word seeds, without the Q/Text opening artifact or unsupported triple
repetition. Debug copy and selectable-text instrumentation passed again.
Physical handset behavior with this update remains to be verified.
Evidence:
 /data/var/keyboard-gemma-270m-test/opening-quality-20261207.

## Version 0.38.0 — stable context across unfinished-word edits (December 7, 2026)

The user's real Android API 31 handset reported 20 displayed-prediction
samples: mean 1336.4 ms, median 1387.5 ms, with mean context processing
881.7 ms (66% of total), alternative-path model inference 235.45 ms,
and selection/ranking 24.25 ms. The previous prefix-dependent frequency
preamble could change before the completed sentence on each keystroke.
LFM's recurrent state cannot generally rewind an earlier partial sequence,
so this can invalidate all context reuse.

The selected compact stable-context variant keeps the completed text and
its context-specific learned frequency preamble independent of the unfinished
word. The full prefix-dependent personal history and dictionary candidates
are still recalculated and passed to the existing constrained word decoder;
upper-row statistical ranking, model file, model storage, database and native
runtime are unchanged. The completed-context frequency preamble is shorter
and no longer repeats an explicit instruction. Individual lower-row
predictions can change because the model sees a different frequency list.
The debug report additionally includes prompt token count and reused context
token count for each retained sample. No new private data is exported.

Selection benchmark on Nitro: all three methods achieved 168/227 intended
word hits in either row on the original frozen examples. On 30 synthetic
long-context personal-history streams (235 steps), the original achieved
150/235 hits, stable full preamble 147/235 and compact stable preamble
151/235. On 175 within-word steps, exact context reuse increased from
115/175 to 175/175; mean context processing dropped from 45.63 ms to
0.16 ms, and median total model calculation from 104.6 to 83.0 ms.
Within-word target hits were 146/175 before and 147/175 after; three lost
and four gained hits, so identical prediction lists are not claimed.
No invalid results occurred. These are synthetic host measurements,
not a new physical-phone speed measurement.

All 224 JVM tests passed. Android API 34 x86_64 emulator upgraded in place
to 0.38.0, reused and verified the existing model, then reused all 61
context tokens on seven consecutive edits in a synthetic personalized
typing sequence. Those seven native calculations took 1–281 ms after
1149 ms for the initial cold calculation. Diagnostic copy and selection
instrumentation also passed. Both native ABIs are unchanged and packaged;
the actual phone remains unverified. Timing samples are process-local and
will start empty again after the update. Evidence:
 /data/var/keyboard-gemma-270m-test/stable-context-20261207.

## Version 0.37.0 — copyable performance diagnostics (December 7, 2026)

Settings now offer a "Debug-Bericht kopieren" button immediately above the
LLM timing summary. It copies a complete snapshot of the latest 20 retained
displayed-prediction timing samples, stage-by-stage durations and native
batch, token, reused-path and pruned-path counts to the Android clipboard.
The report includes application version, Android API level, supported CPU
ABIs, available logical processors, configured inference thread count,
model identity and model/runtime status. It contains no entered words,
personal statistics, editor identifiers or authentication settings.
The existing summary text can also be selected. Live polling does not
replace selected text or an unchanged summary. Copying always captures
the latest measurements, even if a text selection temporarily freezes
the displayed summary. The underlying model, inference behavior and
download identity are unchanged; upgrading from 0.36.0 retains the model
and learning history. Timing samples are process-local as before.

Verification: 222 JVM tests passed, including complete bounded report export
and empty-report behavior. Android API 34 x86_64 emulator upgraded in place
to 0.37.0 with the existing LFM file retained. Focused instrumentation
verified selectable diagnostics, selection preservation across live polling,
and the actual Android clipboard receiving the complete latest report
after the copy button was activated. The original emulator clipboard was
restored. Both supported native ABIs remain unchanged and packaged.
No physical handset verification has yet been performed. Evidence:
 /data/var/keyboard-gemma-270m-test/debug-copy-release-037.

## Version 0.36.0 — prediction latency optimization (December 7, 2026)

The same LFM2.5 230M QAD Q4 model, statistical upper row, prompt, dictionary,
word constraints and model file identity are retained. The native decoder now
abandons open candidate paths once their nonincreasing probability bound
cannot pass the original result limit or quality floor. Dictionary candidates
and open paths that could match them are protected. A bounded, prompt-local
in-memory cache reuses completed paths when the exact context is unchanged
and a stricter prefix still matches the cached word. No new history is stored
and editor epoch changes invalidate cached context. Obsolete inference checks
the active editor revision between native batches and removes abandoned
branch sequences. The extra 25 ms post-statistical scheduling delay is removed.

Settings show the median of the latest 20 displayed LLM predictions and a
stage breakdown of the most recent prediction from scheduling through display.
The diagnostic records only numeric durations and counts, not typed text.
No new model download is needed when upgrading from 0.35.0.

Verification: all 220 JVM tests passed, including diagnostic timing and
bounded sample retention. On Nitro, all 227 frozen benchmark inputs and 202
synthetic sequential typing steps produced identical displayed and raw
candidate word lists before and after the optimization. Cold-context median
was 211.39 -> 158.65 ms; typing-stream median was 134.21 -> 94.21 ms; the 142
unchanged-prompt steps were 145.26 -> 91.92 ms. The host benchmark uses the
same LFM weights and decoder with the previously used compatible CPU runtime,
not a physical phone.

Android API 34 x86_64 emulator upgraded in place, verified and reused the
existing model, passed 67/67 paired typing-step output comparisons and
successfully cancelled stale inference after one alternative batch, then
reproduced cold output. Median latency 583.4 -> 418.0 ms; same-prompt median
640.6 -> 421.8 ms. Baseline mean alternative-path inference was 601.81 of
664.34 ms total. Ordinary IME typing also showed the new timing readout,
including reused and pruned paths. The emulator fixture database, preferences
and default IME were restored. Both ARM64 and x86_64 native libraries were
compiled, but the actual ARM handset speed is not measured. The generic
ARM CPU target is unchanged. Evidence:
 /data/var/keyboard-gemma-270m-test/latency-optimization-20261207.

## Version 0.35.0 — LFM2.5 230M QAD Q4 (December 7, 2026)

The selected local model is now Liquid AI LFM2.5 230M QAD Q4_0, acquired
from the publisher's immutable GGUF repository revision
03502067c64ce32ac4fe87b0cec0310a1a13d3e9. The file is exactly 149,081,056 bytes,
SHA-256 e75f83268de11b2a1bcfab5f3b5c5c0c97569ddbbc0990aad88437e45b8ba292.
The model is downloaded separately into the private no-backup directory
lfm-model-v1. The existing Gemma directory is deliberately preserved, but its
weights are no longer used. The existing application identity, signing
certificate, settings, personal-history database schema, uppercase handling,
spacing, privacy and two-row separation are unchanged. During the initial
download, the upper statistical row continues working; unused lower slots
remain the existing functional controls. The new download pause preference
is separate from the previous Gemma download. The publisher license is
included and linked from settings. No model weights or private history
are committed to the repository.

Keep the proven natural-completion prompt and single-word prefix-constrained
decoder. Relevant personal statistics remain in the prompt. The model
still supports the same bounded one-edit dictionary spelling correction.
Multiple-error correction is not solved by this change. Internal GemmaEngine,
GemmaPrompt and JNI names remain stable for the existing reproducible
benchmark harness; these classes are generic model inference mechanisms.

Selection evidence: the same 227 synthetic German/English cases and six
prediction variants were evaluated for each of five alternative checkpoints.
LFM 230M QAD Q4 achieved 168/227 target hits in either row (74.01%),
compared with 170/227 (74.89%) for Gemma 270M base Q8. On the Nitro CPU
benchmark, the median was 213.1 ms versus 360.5 ms; the model selection
uses this quality/storage/latency tradeoff, not a claim of superior accuracy.
These are selection-set scores, not an independent real-typing holdout.
Complete comparison evidence remains under
/data/var/keyboard-gemma-270m-test/same-size-model-search-20261207.

Release verification: all 218 JVM tests passed. Android API 34 x86_64
emulator installed in place over version 0.34.0, downloaded the exact
LFM file, paused/resumed from 5,189,477 bytes, verified SHA-256, loaded
the pinned Android native runtime, and reused the model on the next
process. Seven deterministic hybrid-state cache checks (same context,
changed prefix, appended context, earlier edit, language change and
sentence opening) produced identical candidate words with warm and cold
state. Native smoke test matched five of seven exact reference targets:
the German screwdriver case produced the synonymous Schraubenzieher
instead of Schraubendreher; the Blüten case produced related alternatives.
All seven produced valid constrained words. The real IME showed three
statistical and three distinct LFM suggestions; tapping the lower-center
word inserted it without an unwanted trailing space. Emulator fixture
database and original default IME were restored. The previous downloaded
Gemma file was retained. Warm real IME inference in this emulator example
was 563–856 ms, not a verified 41% handset speed improvement. Both ABIs
are packaged; no physical handset has yet been updated or benchmarked.

## Version 0.34.0 — independent statistical and LLM rows (December 6, 2026)

The owner's explicit row-separation requirement supersedes the combined ranking
described in the version 0.33 history below. The upper three slots use the
existing statistical engine only, with confirmed personal usage prioritized.
The lower three slots use only Gemma-scored candidates, conditioned on the
existing compact statistical context. They are ranked by model score with the
existing typo penalty, and exclude words already shown above. A completed
asynchronous inference updates only the lower row, never the upper buttons.
Even six available personal candidates cannot suppress the LLM row. If Gemma
is unavailable, disabled, or cannot find enough credible candidates, unfilled
slots remain existing functional controls rather than statistical words or
outputs from the previous small neural models. Punctuation handling,
capitalization, spacing, privacy, the database schema and the model download
identity are unchanged. The strongest candidate in each row remains centered.

Acceptance: all 217 JVM tests passed, including source separation, missing
candidates, duplicate prevention and independent ranking. Android API 34
emulator upgraded in place and reused the checksum-verified model. Native
bilingual inference found all seven expected targets among the top three
model-scored words. Synthetic project abbreviation history retained its upper
positions. The actual IME displayed three statistical words above three
distinct Gemma words; tapping the lower-center word inserted it correctly.
The emulator fixture and original default IME were restored. The initial
UI-dump automation did not capture the keyboard; direct screen verification
and a real tap succeeded. Physical handset latency is not yet verified.

## Version 0.33.0 — Gemma on-device prediction (December 6, 2026)

This section supersedes earlier prediction/runtime descriptions in the retained
development history. The keyboard still provides six independent single-word or
learned-symbol slots in two rows, with ranks one and four in the middle.
The user's confirmed context-specific history remains authoritative. Version
0.32 spacing, capitalization, punctuation sequences, clipboard, GIFs, cursor
movement and the existing SQLite schema remain intact.

**Model:** Google Gemma 3 270M base, Q8_0, immutable public GGUF from
gguf-org/gemma-3-270m-gguf, revision
a00e873da73d7eaf9e31c5465f5ded90e3d6e903. The file is exactly 291,543,968 bytes.
SHA-256: 3ddca8deeb2336bfc70ce19c78b8b159e707edd94b7f32e108bf3caad7abc278.
The APK contains the MIT-licensed llama.cpp runtime for ARM64 and x86_64,
not the weights. The app downloads only this pinned file in a private
no-backup directory when neural prediction is enabled. HTTPS redirects are
restricted to Hugging Face-controlled domains; Range responses, total length
and final SHA-256 are checked. Partial downloads are resumed across app
restarts. The Settings screen shows progress and offers pause/retry. A
verified existing file is reused rather than downloaded again. Failed,
paused, disabled or unsupported-model states retain the previous local
prediction engines. No typed text, candidate statistics or private history
is transmitted by the downloader. See THIRD_PARTY_DATA.md and Google's
Gemma terms: https://ai.google.dev/gemma/terms.

**Prediction:** The service requests up to 4096 characters of preceding editor
context, limited by Android's editor support. It separates the unfinished
word, keeps up to the last three sentences (at most 1600 characters), and
prepends at most eight relevant real personal candidate/count records to the
completed text. The unfinished word is separately enforced during decoding
rather than repeatedly rewriting the prompt. Explicitly observed contextual
choices keep their existing priority. Prefix-matching personal vocabulary and
bounded dictionary typo candidates supplement open LLM generation; one-edit
corrections require an explicit tap, and no displayed suggestion becomes a
learning observation. The language model can generate unfamiliar words rather
than being limited to the old fixed vocabularies. Model scores are
token-path log probabilities including a word-boundary probability, not
calibrated whole-word probabilities. Confirmed history remains independently
ranked; no model guess can displace an observed contextual choice. A bounded
batch of candidate branches shares a single cached context. Low-probability
generated strings are excluded; fewer credible candidates are supplemented
by existing evidence-backed fallbacks or functional controls. The native
runtime uses a 1536-token shared context with a 1024-token prompt budget
and a small branching reserve, not the full trained 32768-token context.
The main thread continues committing input without waiting for inference;
stale results are rejected, and editor changes/private fields clear the
context. Existing learning data and schema version seven are unchanged.

**Build:** use the canonical Android repository's Gradle wrapper with Android
SDK 34, NDK 25.2.9519653, CMake 3.22+ and Ninja. The
scripts/build_gemma_native.sh task retrieves the exact pinned llama.cpp
revision 254098a279691615438f1a1bbe87f372199e13ea if necessary; a verified
archive prepared from that revision may be supplied as LLAMA_CPP_SOURCE.
It statically links the CPU runtime into libkontextgemma.so for ARM64 and
x86_64, strips it and places the generated libraries under app/build.
The previous language assets remain for offline fallback.
Build and run JVM tests with :apps:adaptivekeyboard:assembleDebug and
:apps:adaptivekeyboard:testDebugUnitTest. The separate
:apps:adaptivekeyboard:assembleDebugAndroidTest package supplies the
GemmaSmokeInstrumentation runner. It checks the real model download,
resume, checksum, actual native prediction and history priority using
synthetic inputs, and does not need the owner's data.

**Verified acceptance:** the full 211-test JVM suite passed. Both native ABIs
and the signed APK built. Android API 34 x86_64 emulator upgraded from
0.32 in place. The app's first real HTTPS transfer paused at 5,077,162
bytes, resumed, downloaded all 291,543,968 bytes and verified SHA-256.
A subsequent process reused the verified file without re-downloading.
Native bilingual tests found all seven expected targets (water, screwdriver,
Schraubendreher, Blüten, two typo corrections, umbrella), and preserved
synthetic NXQ/NXR confirmed order. The final batched decoder reduced measured
warm emulator calls to 530–1350 ms; the first call including runtime loading
took 1785 ms in that test. The actual IME displayed six alternatives with
water centered, and selecting it inserted the word without trailing space.
The emulator's pretest fixture database and original default IME were
restored afterward. The APK contains no GGUF. Exact release hash is in
release/SHA256SUMS. The Ulefone and Blackview have not been accessible for
physical-device testing. Their actual ARM latency, memory and battery
behavior remain unverified; the emulator is not proof of sub-100-ms phone
performance. The native runtime is generic ARM64 for compatibility, not yet
a phone-specific optimized build.


A standalone Android InputMethodService for German QWERTZ typing, focused on user-confirmed contextual predictions. This project is developed in a separate Android repository worktree to avoid disturbing the existing Android clients.

## Implementation and privacy contract

- Three independent suggestions, in rank order **second, first, third**, so the most probable appears in the center. No forced autocorrection or automatic acceptance.
- Predictions are based on mixed German and English lexical frequency and user-confirmed word frequency, previous-word and previous-two-word context, and exact user-selected prefix/word combinations. Word forms are keyed with `Locale.GERMAN` case folding; user-confirmed spelling and canonical German noun casing are preserved.
- The German and English neural models keep the current sentence across ellipses, abbreviations, decimals and dots inside a domain. German neural suggestions and their contextual casing data become available together on startup. A full stop after an ordinary word such as `Teams.` starts a new sentence and enables automatic capitalization in prose fields.
- The UI calls `predict` after a text insertion; a visible or discarded suggestion does **not** increase any count. A delimiter or explicit suggestion confirms a word. A final word typed with the IME also counts when the app clears the editor or the user leaves the field. The latter replaces the typed prefix, inserts a space and records the exact selection separately. Immediate deletion of a delimiter attempts to undo the most recent learning event.
- Personalization is locally persisted in `learned.db` (SQLite) in the keyboard app's private data directory, without raw typed sentences, text-field dumps or cloud syncing. Database writes are serialized on a worker thread. Android backup is disabled. Only local context words and count statistics are retained, including a prefix when the user explicitly selects a completion. Other apps can access keyboard output only through the normal Android input method API.
- Passwords, sensitive text variations, URL/email fields, `NO_SUGGESTIONS`, `IME_FLAG_NO_PERSONALIZED_LEARNING`, and non-text fields disable learning and suggestions. Manual private mode disables both learning and suggestions globally. Users can explicitly reset learned data; the bundled lexicon remains.
- German and English completion, user-typed capitalization (lowercase, uppercase or all caps), contractions, learned rejection of suggestions contradicted by further typing, German umlauts, sharp S, uppercase ẞ, symbols, alternate accented letters via long press, emoji categories, cursor movement and one-tap pasting from the twenty most recently copied text entries are supported.
- The GIF toolbar button opens a search field above the normal keyboard. Type, edit, or select a suggested word, then press Enter or the search button. Choose another provider from the menu beside the field. ReactionGIFs.com works without registration. An empty search shows recent posts. Results appear inside the keyboard. A selected GIF goes to a compatible editor or Android’s image-sharing screen. GIPHY remains available with a personal key, alongside optional web and Wikimedia searches. Ordinary typing stays on the device.

## Build and install

From the Android repository root:

```sh
ANDROID_HOME=/data/install/android-sdk ./gradlew :apps:adaptivekeyboard:assembleDebug
ANDROID_HOME=/data/install/android-sdk ./gradlew :apps:adaptivekeyboard:testDebugUnitTest
adb install -r apps/adaptivekeyboard/app/build/outputs/apk/debug/adaptivekeyboard-debug.apk
```

Open the launcher activity and enable/select `KontextTastatur` using the two system controls. Do not switch the owner's real-phone default keyboard without approval. Emulator testing uses API thirty-four and does not change any physical device.

## Required further acceptance

Test on the actual target phone, touch keyboard sizing, layout/rotation, selection replacement in other apps, IME field variations, private-learning guarantees, copy/paste permission behavior, persistent restore after process death, corrupted database handling, negative suggestion and latency benchmarks, and real GIPHY API and rich-content interoperability. A built APK and passing JUnit tests are **not** evidence of those unperformed tests. GIPHY integration requires a valid provider key and respect for the vendor's terms.

## Reference research

- Android `InputMethodService`, `InputConnection`, `EditorInfo`, `InputContentInfo`, `commitContent`, and clipboard access from developer.android.com. Code uses the Android API thirty-four SDK installed on Nitro.
- HeliBoard, FlorisBoard and FUTO Keyboard were reviewed as alternative IME architectures; all are significantly larger codebases than the tested standalone word-learning engine. None was imported, forked or claimed to pass its test suite.
- Raspi KnowMoreDiRT FileDB semantic search was queried for Android keyboard prediction and mobile touch design; no directly applicable keyboard source was returned. The complete original index is preserved. The owner's Infra Android GUI rules were used for immediate tap feedback and conservative feedback semantics.
- See `THIRD_PARTY_DATA.md` for the generated German lexicon's CC BY-SA/CC0 source licensing and offline generation recipe. Do not redistribute input archives or paid/uncleared research papers.

## November 6 emulator acceptance

The Android API 34 emulator (Nitro) was used for actual `InputMethodService` registration, IME selection, keyboard rendering in `SettingsActivity`, touch entry, completed-word SQLite persistence, and a separately verified tap on the middle suggestion. With `haus` in the editor, tapping the center suggestion inserted `Haus ` and the app SQLite recorded `token=haus`, `selected=1` and the exact `prefix=haus`. `PRAGMA integrity_check` returned `ok`. Twelve+ JVM tests cover contextual ranking, rejected predictions, explicit selections, German word boundaries, typo fallbacks, retrievable saved state, and undo. The Android emulator was not a physical phone. No provider credential was configured, so real GIPHY search and MIME interoperability were not verified. No user data was imported or reset.

Caveats: This is a tested first keyboard release, **not** feature parity with Gboard. Gesture typing, multilingual switching, a verified cloud GIF provider integration, and real handset touch-size benchmarks are not implemented/verified. The clipboard retains at most twenty user-pinned items and requires explicit pinning. The ranker is count-based and not a trained transformer; quality still needs measured long-term usage evidence.

## Prebuilt emulator-tested Android package

The signed debug APK is checked in under `release/kontexttastatur-0.25.0-debug.apk`, alongside its SHA-256. It is deliberately a development/test build, not a production Play Store release. It can be sideloaded after allowing installs from the chosen file source; choose the keyboard in Android system input method settings. It never changes the default IME automatically.

## November 6 owner feedback correction (version 0.3.0)

The owner reported incorrect lowercase handling, German-only suggestions and inadequate prediction quality, and challenged the need for a GIPHY API key. Corrections: the English `wordfreq` lexicon is bundled alongside the German lexicon; short English contractions are tokenized; mixed-language ranking uses nearby lexical-language evidence and real personalized bigram/trigram counts; suggestions now match the exact uppercase/lowercase/all-caps form of the typed prefix; explicit selection at a long prefix is learned for every shorter prefix as well; continuing to type a contradictory character adds a *negative* rather than a positive candidate observation. Existing SQLite learning history is preserved by an additive schema migration (v1 to v2), including the personal word sequences. The default GIF panel searches Openverse/Wikimedia without authentication; GIPHY remains optional when the user provides a key. Openverse's results are mostly openly licensed educational/creative animated GIFs, not a substitute for GIPHY's reaction/media catalog. Search queries are sent only after the explicit GIF search button, never during ordinary typing. Anonymous Openverse requests are rate limited and depend on that service. A repository-based regression suite verifies these particular failures; on-device acceptance is recorded separately.

## Version 0.3.0 observed acceptance

The latest release adds timestamp-based choice recency to user-confirmed prefix decisions. Selection counts alone did not distinguish the most recent candidate when old selections conflicted. The SQLite migration to schema version three adds `last_used_ms` to word rows and `last_selected_ms` to choice rows without dropping any previous user tables or rows. Android emulator upgrade from schema version two to three verified preservation of all existing word, pair, triple, choice, rejection and clipboard row counts and `PRAGMA integrity_check=ok`. Upgrades directly from schema version one are supported by the same additive migration path but not separately retested in the latest subrelease.

The original Android API thirty-four emulator was used to screenshot the actual prediction bar, select `hello` after typing `hell`, verify that it inserted `hello `, and confirm that `hello` became the central prediction after typing the same prefix again. After force-stopping and restarting the keyboard, `hello` remained the central prediction, proving that the latest selected-prefix timestamp persisted and restored. Tests also confirmed lowercase output and bilingual suggestions in actual UI. The earlier test mistakenly tapped an alternative suggestion to `hell` and thus taught it repeatedly; on-device rank inspection identified that and validated the repaired selection preference.

The new anonymous GIF panel was exercised in the emulator: searching for `happy` returned Openverse/Wikimedia results without entering any API key. Some Openverse thumbnail URLs returned an HTTP 424 despite the original Wikimedia GIF being accessible; a bounded original-GIF fallback and visible generic icon for unavailable previews were added. The user's phone and a third-party target with rich GIF support were not tested. GIF licensing/attribution varies by result, and the openly licensed catalogue is not as rich as GIPHY.

Ranking still needs objective evaluation on real non-sensitive personal typing sessions; an offline count-based model should not be presented as proven equivalent to production Gboard prediction quality. The user can continue typing without autocorrection. Personal learning is confined to the app SQLite database; GIF requests only transmit the user's explicitly submitted search term.

## November 7: GIF sharing correction, version 0.4.0

Owner reproduced the broken GIF behavior by posting two Wikimedia Commons description-page links, page IDs 7419763 and 7399044, in a conversation. The original fallback in `AdaptiveKeyboardService.sendGif()` inserted `gif.link` via `InputConnection.commitText()` when the receiving text field did not advertise support for `image/gif`. That was a fundamental format error: a landing-page URL is not an animated attachment. Both reported pages are real GIFs: `Scratch-Lissajous-nevit-01.gif` and `Scratch_Rainbow_nevit.gif`.

The corrected behavior is as follows. On tapping a result, the keyboard downloads and validates the original GIF bytes into its private cache. If the receiving editor advertises image support, it attempts `InputConnection.commitContent` with a read-only temporary URI grant. Otherwise, or when the editor rejects the request, it launches the Android binary image sharesheet with `ACTION_SEND`, MIME `image/gif`, `EXTRA_STREAM` as a `content://` URI, `ClipData`, and `FLAG_GRANT_READ_URI_PERMISSION`. **It never silently inserts the Wikimedia landing-page address.** A long-press on a result also offers **share GIF as a file** and **copy GIF to clipboard as image data**. The custom content provider reports filename and size via `OpenableColumns`, enforces read-only access and only exposes matching cached `.gif` items. The app and user must still choose a destination in Android's sharesheet: the keyboard cannot force rich insertion into apps which do not implement Android image-keyboard integration. Sharing to a destination app may start a new conversation instead of adding the GIF to the existing text field. The keyboard does not claim otherwise.

**Verified emulator acceptance:** Android API 34, user-initiated `scratch` GIF search through Openverse; first result resolved to the user's *Scratch Rainbow nevit* GIF and was cached as a 13,877-byte GIF image, 180 by 661 pixels, matching Wikimedia's original metadata. Tapping that result from the plain-text Settings test input launched the system `ChooserActivity` with an `image/gif` ClipData payload, temporary read permission, and `ACTION_SEND` image attachment. Android's sharesheet displayed **Sharing image** and a proper visual preview of the GIF, not text or a Wikimedia link. `GifDeliveryPolicyTest` verifies that plain-text/unsupported editors route to binary sharing and that compatible MIME types take the direct path. Together with the unchanged prediction tests there are 25 passing JVM tests.

**Still not claimed:** attaching into the current ChatGPT input field, or end-to-end delivery to WhatsApp or another real messaging recipient, was not verified because this depends on the target app's support and user selection. It is not possible for an IME to make a plain-text-only editor accept binary GIF data just by sending more text. No real user messages were sent in testing.

## November 7: GIF preview-loading repair (v0.5.0)

Owner reported that GIFs still did not load. Analysis of the shipped code found a systematic failure: anonymous Openverse search returns `api.openverse.org` preview proxy addresses, which sometimes return HTTP 424, and the fallback rejected original GIFs above 1.8 MB. There was also one shared three-thread executor for search, previews and user-selected shares; a tap could wait behind up to eighteen thumbnail requests. Errors were silently presented as empty tiles.

The corrected version constructs Wikimedia's canonical `120px-*.gif` thumbnail URL when the original URL is a legitimate `upload.wikimedia.org` GIF, with a strict origin/path check and preservation of raw URL encoding. If Openverse search is unavailable or gives unusable results, its independent Wikimedia Commons image-information search provides a fallback. Thumbnail requests have shorter bounded timeouts and a small in-memory LRU; previews are downsampled for UI memory and `AnimatedImageDrawable.start()` enables animation on Android versions supporting it. Ten results are fetched initially, each tile always displays its name, and the toolbar reports real completed/success/failed thumbnail counts. Search, preview and user-selected GIF transfers now have separate workers, so an image-sharing tap does not queue behind background thumbnail downloads. A named User-Agent is sent to Wikimedia for proper API identification. Normal keyboard typing remains completely offline.

Verified on the Android 34 emulator: the search `happy` displayed `Vorschau 10/10` with ten loaded GIF thumbnails and no app errors; tapping the first tile opened the Android `ChooserActivity` with the actual downloaded animated GIF attachment, and the cached file was 869 KiB. The phone SSH endpoint was unreachable from Nitro, and only the emulator—not the real Ulefone—has passed this acceptance. The Openverse catalog remains small and quite unlike GIPHY's general reaction GIF library. Further handset testing and real-world network quality validation are needed before claiming full production reliability.

## November 7: reaction GIF discovery and provider UX (v0.6.0)

The owner found the Wikimedia/Openverse results unsuitable despite successful GIF file delivery. The content source was the actual defect: Openverse's GIF corpus heavily features educational/archival Commons animations, not relevant reaction memes, and adding more of the same results does not repair semantic search quality. Research verified that the public Tenor third-party programming API was terminated on June 30, 2026, although Tenor's official website still supports individual browser searches. GIPHY and KLIPY both offer curated, multilingual, contemporary reaction libraries; the GIPHY official developer portal issues free rate-limited API keys (about 100 calls/hour for beta), and the KLIPY developer portal issues keys but requires prior approval for custom integrations. The free Imgflip `/get_memes?type=gif` endpoint returned 100 popular templates but their media URLs were MP4 rather than GIF; full database search requires Premium. None of these offers a documented unrestricted, high-quality, anonymous general reaction-GIF API to embed in an unapproved third-party keyboard. Do not mislead the user by claiming Openverse is equivalent.

The keyboard's main GIF screen now explicitly separates the working sources. When the user configures their own GIPHY key, the keyboard uses GIPHY rather than Wikimedia by default. GIPHY searches omit the former hardcoded German-only language restriction, use the user's selected content rating with `r` as the default, retrieve 24 relevant results per page, offer further pages and trending without a query, and select a mobile-sized `fixed_width` GIF for sending instead of a potentially enormous original. The picker displays the required `Powered By GIPHY` attribution. The owner can select G, PG, PG-13 or R from the settings, and can enter/remove their key without touching the learning database. The settings contain an explicit action to open the official GIPHY developer portal. No provider key is included in the repository or APK; live GIPHY calls remain unverified until a valid user-owned key is configured.

Without a key, the picker openly labels the narrow Wikimedia-only source and also offers a `Tenor-Web` button that opens the official Tenor search website in the user's browser with the current search phrase. This is deliberately an **external website**, not a non-existent Tenor API and not integrated keyboard GIF transfer. The emulator resolved the browser intent to `https://tenor.com/search/happy-gifs`; its minimal WebView shell displayed a blank page, so successful webpage use with a real mobile browser has not been verified. Use normal Android browser tools to share/save the media if choosing this fallback. No scraping/unauthorized Google image API or someone else's API key was added.

The old one-line horizontal gallery was replaced with three columns and a vertically scrolling grid. Searching or browsing results hides the typing keys to make room for media; tapping `Tastatur` or the query field restores them for editing. The source switch immediately clears stale results, the clear-search action resets its request, and GIPHY has an explicit `Mehr GIFs` page action; Wikimedia cannot silently pretend it has more pages. Already verified: no-key Wikimedia query `happy` rendered in three columns on the Android 34 emulator without crashes, and the `Tenor-Web` action opened the exact official search path. The GIF-sharing fallback and private word statistics are unchanged. GIPHY URL construction and its official response schema are covered by synthetic tests; these do not constitute a real live provider test.

Documentation: https://developers.giphy.com/docs/api/ ; https://developers.giphy.com/docs/optional-settings/rating/ ; https://support.google.com/tenor/answer/10455265 ; https://docs.klipy.com/ ; https://imgflip.com/api ; https://tenor.com/search/ . Query providers' current terms before distributing a commercial or public keyboard.

## November 7: long-press spacebar cursor tracking, editable caret, and next-word suggestions (v0.7)

Owner reported three concrete usability failures: the spacebar could not move the caret with a hold-and-horizontal-slide gesture; tapping into a joined word could trigger the host app's text-selection toolbar and hide the insertion caret; and the keyboard displayed no predictions before typing a letter unless the same word sequence had been learned already.

* Short spacebar taps insert one normal space. A hold of about a third of a second activates a horizontal cursor slider with haptic feedback. Swipes left or right move the insertion position in discrete grapheme-aware character increments using `InputConnection.getSurroundingText()` and `setSelection()`; old-editor fallback uses extracted text and DPAD key events. The gesture **never** inserts extra spaces when swiping. Cursor positions are clamped at text edges and avoid splitting surrogate pairs or attached combining accents. The separate left/right toolbar buttons use the same cursor-safe logic.
* A small local caret preview (`…left│right…`) appears whenever the editor contains text, including when the insertion position is at the beginning or end. When text is selected, it instead shows the selection length and can be tapped to collapse the selection to a visible insertion point. The keyboard asks compatible editors not to hide the caret via `setImeConsumesInput(false)`. The Android host app controls its own text-selection popup and caret rendering; an input method **cannot guarantee** that every unrelated app keeps its caret visible while the native popup is active. The supplemental caret marker remains under IME control and the spacebar gesture can reposition the host selection without changing text. Suggestions are suppressed when replacing a selection or editing inside a word, preventing accidental destructive completions while inserting missing spaces.
* German and English next-word suggestions now have a compact offline, context-dependent bigram/trigram baseline generated from Tatoeba sentence exports. The keyboard uses this as a fallback when the personal history has not observed the current context. As soon as the user confirms or selects words, the personal learned counts (with recency and explicit selection history) take priority. The same top three, most likely centered, are available even when the current word prefix is empty. Punctuation at sentence boundaries resets prior-context guesses to possible sentence starts. Everything is offline; no network usage occurs for typing or predictions.

**Build and acceptance:** test both the pure-Java cursor movement, boundary conditions, codepoint/combining handling, swipe accumulator, baseline ngram scoring, and pre-letter suggestions through JUnit; additionally perform real touches and Android `EditText` cursor-position checks in the API 34 emulator, verify no inserted extra spaces during swiping, successful space repair in a joined word, caret indicator during host text selection, and no service ANRs while loading the larger generic dictionary. Android normally auto-decompresses `.gz` assets, so the precompressed `.ngram` extension must remain unchanged. The app includes a cursor-position readout in its Settings test field to make these tests observable. The target physical phone has not been checked yet.

## November 7: priority German keys, English neural predictions and casing (v0.8.0)

Owner-requested priority layout: the QWERTZ letter keyboard now always displays an independent numerical row with 1 through 0. This row remains available in the text and symbol layouts, so switching to `?123` is not necessary for ordinary digits. A, O, U and S now respond to a short normal tap with the base letter and to an extended hold with the highest-priority German character: Ä, Ö, Ü and ß, respectively (shift/caps handled). Releasing a hold after two seconds inserts the preferred character directly with no popup, duplicate key event or extra click. To obtain a less common accent, hold the letter and slide **upwards**. This opens a submenu in the initial native popup, leaving rare accented forms out of the common interaction path. A dedicated pure-Java priority test covers all shift states, rare alternatives and the two-second hold threshold. The permanent number row and the umlaut long-hold behavior were verified using the actual Android 34 emulator and `adb` touch events; a scripted sequence produced the expected `Öüß`, while the original short A press/long A press produced an uppercase Ä when shift was active. The special-character submenu was also opened by a real upward slide without typing anything or crashing. The dedicated number row adds one key row above the normal QWERTZ layout; assess the resulting occupied screen height on the user’s device.

Neural predictions: Chime-SMS-2M by Luke Steuber, an Apache-2.0 reference implementation and CC BY-SA 4.0 quantized fixed-weight English word predictor, is now bundled inside the APK (`chime_en.ltc`, approximately 2.2 MB). A dependency-free Java CIFG-LSTM forward pass reimplements the published model for Android. The published checksum is verified at file acquisition; an internal LTCF CRC is verified before model use. The open-source inference produces the same reference predictions for `see you `, `I am ` and `hello wor`. Its output is ranked as an optional boost to the local German/English word counts, but **personal learning and explicit selections remain authoritative**, and neither the model nor its output changes text unless the user taps a suggestion. An on-device test verified the prompt `I am `, with `not` ranked in the middle. All inference runs in a dedicated, bounded background worker; no keystroke waits for it. The model can be disabled in the app settings.

Capitalization: fixed prefix casing now preserves every case pattern already typed, not merely whether the first letter is uppercase. German lexicon casing remains separate from last-used surface form; explicit prefixes override suggestions (e.g. `hau` becomes `haus`, `Hau` becomes `Haus`, `HAU` becomes `HAUS`). Automatic shift is recomputed after sentence punctuation and cursor edits, respecting explicit shift/caps. Language routing now considers recent nearby words, including those in the previous sentence: German `hallo. ` keeps German results, while `I am ` routes to Chime English. The baseline German/English corpus results are also filtered by that context language. A regression suite checks case fidelity, sentence boundaries, bilingual routing, known Chime predictions, corrupt checkpoint rejection, and personalized preference strength. The German-language case handling cannot be guaranteed in every third-party editor (some control their own capitalization), but the keyboard does not alter user-typed letters without an explicit selection.

Caution: Chime supports only English. German is still ranked with the local corpus ngram model and personal usage. Nothing claims this is equal to or better than production Gboard; further natural-typing evaluation, battery observations, keyboard-user trials and actual handset tests are warranted. The English model's trained language distribution contains conversational sources and may show biases.


## November 7: actual German 20-word neural context, v0.9.0

The previous v0.8 keyboard used an English-only neural model, plus a German Tatoeba-based two/three-gram baseline. This was insufficient to track the meaning of longer German sentences. The v0.9 release now uses the published `youcoded/next-word-german` quantized one-layer LSTM checkpoint (`german_next_word.nwp`, 4,718,096 bytes, 23,990 vocabulary IDs, 128-dimensional embedding, 1,024 hidden units). It reads at most the last twenty complete German words in the current sentence. The predictor is fully on-device with a pure Java integer-quantized inference implementation verified against the published NumPy reference. It uses a dedicated background inference worker; keyboard touches remain independent of slow predictions. A CRC-like FNV-1a checkpoint verification rejects corrupt or unexpectedly formatted models. When the neural model fails, German n-grams and personal learning remain usable.

The model is combined with existing n-gram, word-frequency, and confirmed-user selection history. The German neural top-15 candidates are weighted by rank (initial score 60 dropping by 3.2 each rank) and the combined ranker returns the usual three words with the best centered. Personal choices remain a separate, strong positive signal; chosen words are never silently inserted or autocorrected. English continues to use the previously integrated Chime-SMS-2M model. The language route adapts to preceding German/English words. The existing personal SQLite database has not been reset or migrated for this change. Case and number/umlaut keyboard controls are unchanged. ASCII approximations such as `wuerde`, `moechte`, `fuer` are mapped to real German vocabulary forms only when the model knows that form, avoiding wholesale alteration of the user's typed text.

### Measured evidence and limitations

The model author reports improved top-three next-word predictions when blended with the author's own n-gram corpus, on held-out Common Voice and web tests; those scores do not apply directly to this app. A separate current app benchmark on 400 randomly selected Tatoeba German contexts (sampled from sentence IDs ending in zero, excluded from this app's initial even-line n-gram subset) measured baseline top-three recall of **74/400 = 18.5%** and neural-fused recall of **114/400 = 28.5%** at weight 45, or **117/400 = 29.25%** at weight 65. The tested blended weight for this release is a nearby value 60, not exactly either measured point. The baseline initially had a duplicate candidate bug, discovered and fixed before benchmarking. Because the publisher may have trained on other nearby Tatoeba sentences and some near-duplicates can occur, these are *not* guaranteed independent test cases or everyday texting scores. Do not claim near-Gboard accuracy or predictiveness for every kind of message. The neural inference itself was tested on the exact `ich habe` -> `mich`, `mir`, `die` and `ich würde gerne` -> `wissen`, `mal`, `eine` top results reported by the model's independent NumPy reference.

Emulator integration verified that the model loads successfully alongside Chime English and the local German/English n-gram baseline, with no crash. Actual on-screen German text `ich habe ` showed `mich` centered. The app's memory use and inference time on an actual Ulefone have not been measured; desktop standalone Java tests initially showed around 20–100 ms for common context inference after startup and about 0.4 seconds on the cold `ich bin` context, with cached results much faster. Neural inference always runs outside the UI thread and stale requests are dropped; it should not delay character entry. The desktop benchmark is **not** a measured phone latency bound.

Source: https://huggingface.co/youcoded/next-word-german . License and metadata in `third_party/german-neural/` and `THIRD_PARTY_DATA.md`.

### Contextual German capitalization validation (v0.9.0)

A late emulator acceptance check revealed that the old German lexicon, which includes canonical noun forms such as `Wissen`, caused the next-word suggestion `Wissen` after `ich wuerde gerne`, where the user requires the lowercase verb `wissen`. The fix adds a **corpus-derived, context-specific German case ranker** (`de_word_case.gcase`, about 0.84 MB), using only aggregate uppercase/lowercase token and word-pair counts from the already attributed public Tatoeba German sentence corpus (about 785,673 sentences). These contextual statistics are distinct from personal learning and are loaded on the existing background worker. The ranker preserves all explicitly typed prefix letters, capitalizes sentence starts, and uses previous-word capitalization counts when sufficiently supported, falling back to the token's overall case distribution. As examples, the corpus contained 102 lowercase and no uppercase `wissen` after `gerne`; `Haus` was uppercase in 4,913 of 4,917 non-sentence-initial appearances; `Morgen` is uppercased after `guten`, lowercased after `bis`; `Essen` is more often capitalized after `das` but lowercase after `gerne`. The current emulator verified that `ich wuerde gerne ` now displays lowercase `wissen` as the central suggestion. Tests include these cases, mixed explicit-capitalization patterns, and unchanged personal word DB integrity. No model claims perfect part-of-speech disambiguation; German morphology is broader than this approach.


## November 7: fast typing and asynchronous predictions (v0.10.0)

The owner reported that the v0.9 release's key entry was slow and that suggestions did not feel connected to previous typing. Code inspection revealed that each character performed repeated synchronous `InputConnection` calls across Android's process boundary, executed a full personalized prediction on the IME's main thread, sometimes rebuilt the entire keyboard after Shift, and triggered another prediction from every editor selection notification. The previous keyboard also had high allocation pressure when looking for typo matches with long or uncommon prefixes. A synthetic sequence of thirty on-screen `A` taps on the Android emulator measured approximately **sixty-eight milliseconds average UI input time**, with garbage collection pauses reported by Android. That was not a physical-phone latency measurement.

The new input architecture commits a typed letter first, and schedules suggestions after a brief pause. A single `getSurroundingText` request retrieves before-cursor, after-cursor and selection state at once; older Android input connections fall back to individual queries. This snapshot also updates the caret indicator and Shift state without further round trips. The direct UI key callback does **not** perform dictionary lookup or neural inference. A dedicated personal-ranking worker computes quick suggestions and a separate, bounded background neural worker refines them once the user pauses; older results are rejected using a request revision. The neural task is prioritized shortly after word boundaries, not after every keystroke while the user is typing fast. The keyboard's rows are never reconstructed just because Shift changes; the existing letter labels are changed in place. The caret indicator always reserves the same vertical space, so key positions do not jump after the first letter. Selection callbacks coalesce into the same delayed update. Suggestions cannot be accepted from an obsolete input revision.

The personal dictionary now memoizes a bounded, relevance-ranked shortlist for common one-to-three-character prefixes while always admitting words learned in the current conversation context and candidates offered by the neural model. Long nonsensical prefixes no longer trigger a full first-letter-wide typo scan; typo recovery uses a shared-prefix filter and hard work limits. A Nitro standalone benchmark showed cached `ha` predictions below a millisecond and long nonsense prefixes only a fraction of a millisecond; this does not measure phone UI latency. The bundled dictionaries used to take approximately two seconds to load and sort the first prefix index on Nitro. That initialization now happens entirely on a background worker. SQLite learning is restored on its serialized disk executor, with a bounded catch-up journal for confirmed words, selected suggestions and undos that arrive while the restore is being prepared. User learning and the existing database are preserved. Database teardown flushes queued writes before closing, without stopping the IME main thread. All normal typing and prediction remain offline.

`KeyboardPerf` logs contain **only aggregate timing and count metrics** every twenty-five typed characters, not any actual text or sensitive input; this helps compare emulator and phone responsiveness. It is a debug-only evaluation interface, not analytics or telemetry. Private/password fields still skip language suggestions.

**Remaining:** install the signed debug APK in an emulator, measure actual key-commit and UI callback latencies, validate selection/suggestion ordering, check a no-predictions/private-field editor, verify that user learning survives a cold start and model switch, and test the downloaded build on the real phone before claiming satisfactory responsiveness or production reliability.


## November 7: multiword suggestion row and capitalization refinements (v0.11.0)

Owner requested that the permanently displayed `Leertaste halten` instruction be removed and replaced with genuine multiword phrase completions. The keyboard now has two independently updated prediction rows. The original three-word row remains unchanged; a second row of **three two-word phrase choices** occupies the former cursor-instruction space and is rendered by `PhrasePredictor`. This uses the actual preceding input text and the same German/English model selection as the single-word ranker. A quick offline personalized-ngrams fallback supplies phrases while the small neural models are unavailable; after a typing pause, the neural model selects plausible continuations after each high-ranked first word, producing a natural context-sensitive phrase rather than a fixed phrase list. A valid phrase tap inserts both words and a single trailing space, replaces an unfinished typed prefix safely, and learns each explicitly chosen word and its predecessors in the private SQLite DB; selecting a phrase while the cursor is inside another word or while text is selected is prevented. Revision checks prevent inserting stale results after the user continues typing. Computation and file reads stay outside the keyboard input thread.

The caret indicator is now shown **only** while a selection exists or when editing in the middle of a word. It displays a short `left│right` insertion-position preview; it never prints the repeated `Leertaste halten` instructions. The regular suggestion row stays present, and the reserved second-row height prevents the key rows from jumping. Phrase suggestions are hidden when Android marks an editor as private, or when the cursor is within a word so the user can safely insert missing spaces.

Capitalization is now explicitly tested across sentence boundaries, manually typed lowercase or uppercase prefixes, and common abbreviations. Common abbreviations such as `z. B.`, `bzw.`, `Dr.` and English `e.g.` no longer trigger an incorrect capital after their full stop. The canonical German capitalization data and explicit user-typed case remain authoritative; the phrase builder applies case independently to each word using the preceding text. These are rule-based improvements, not a guarantee of perfect German part-of-speech handling.

Caveat: each phrase is currently two words, not full sentence generation. A model that predicts one next word is not a full writing assistant. Selecting a phrase may still produce unnatural combinations, and the predictions require a warm model and a pause after typing. Direct handset performance and quality remain unverified; the emulator and automated tests are the acceptance environments.


## November 7: strict owner-history-first prediction and recent weighted next-word learning (v0.12.0)

Owner found that German words were proposed after the English contraction `let's`, and that neural/corpus guesses overrode combinations the owner had already typed repeatedly. Investigation confirmed the code was adding neural and generic scores to personalized word-transition scores instead of enforcing personal-history priority. The owner specified a strict decision rule: **if a previously confirmed next word exists after the last word, return the most likely personally used continuation instead of generating other suggestions with a generic language model**. When a typed word-prefix contradicts every previously observed continuation, a new word-completion fallback is permitted. A word that has been typed but has never been followed by a confirmed next word is not enough to infer the intended continuation.

The new `PredictionModel.personalNext()` hard-selects only previously confirmed personal next words for the immediately preceding word, including at empty prefixes. Generic ngram and neural scores cannot overrule this rank. A matching two-word history serves only as a minor tie-breaker. If the preceding word has never had an observed next word, or a typed prefix matches none of those observed continuations, the engine uses corpus/neural fallback. Generic fallback filters purely German dictionary words from English predictions and vice versa, while retaining personally typed words and internationally familiar terms. The `LanguageContext` detector recognizes `let's`, `let’s`, `don't`, `we're`, `it's` and other contractions as strong English cues even when the preceding text was German or contained a language-neutral `okay`. The two phrase-completion generators and the neural scheduling path now enforce the same personal-first decision; an already observed continuation never triggers unnecessary neural inference. **Never storing or displaying a generic prediction counts as having typed it; only actual confirmed delimiters and explicit taps create personal history**.

For each preceding word, a new bounded recent-history window records only the latest forty-eight confirmed next-word tokens in the private SQLite database, never full messages. `PersonalNextWords` computes an exponentially weighted recent share of these observed transitions (seventy-five percent retention per older observation), and combines it with lifetime pair frequency. The recent component starts at low weight when only one new transition is known and grows toward seventy percent as additional real observations arrive. Thus long-standing high-frequency usage remains initially favored, while repeatedly choosing a different next word can take over after just several confirmations. This is a moving average across actual *uses*, not elapsed calendar days; it adapts even if the user changes habits within a single conversation. Recent history is updated on confirmation, stored transactionally beside existing pair/trigram counts, and restored on reboot. A precise undo also restores any oldest entry evicted from the full window. The schema migration from earlier versions adds only the `next_recent` table and preserves every existing word, pair, triple, explicit selection, clipboard and historical count. Older SQLite versions never recorded exact observation order, so it is impossible to reconstruct the *past* recency trend from old lifetime counts. Previously learned lifetime counts remain immediately active; new recency evidence starts accumulating after this version is used.

When a personally observed previous-word context has only one valid continuation, only that single candidate appears in the word bar; the other positions remain blank instead of being filled by invented model guesses. The existing middle position still displays the strongest candidate. Multiword suggestions obey the same rules. This deliberate choice prioritizes correctness over always filling three positions with generic words. The user can continue typing a different prefix to obtain new word-completion candidates.

New regression tests verify: `Okay, let's ` triggers English; smart and straight apostrophes share the same learned history; a personally selected `let's → go` cannot be overridden even by an artificially huge German neural score; unlearned contexts fall back to language-appropriate word completion; one new observation does not immediately overwhelm a hundred older confirmations; several new observations do; observation windows round-trip through the serialized format; and the editor's undo leaves older moving-average observations intact. These tests are pure Java and do not require a model server. Full Android emulator acceptance must also verify the schema upgrade from the old release, real typing, no crashes and preservation of personal data before distributing the APK.

### Verified emulator upgrade and startup priority, November 7

The Android API-34 emulator was upgraded in place from keyboard version 0.11.0 with SQLite schema 3 to version 0.12.0 with schema 4. The original ten word records, six bigram records, three trigram records, eighteen explicit selections, and the clipboard/rejection tables were preserved without changing their record counts. `PRAGMA integrity_check` returned `ok`; the newly added `next_recent` table was present. No old personalized data were deleted or reset. The first recorded `Let's -> go` selection produced a `pairs` count of one, a `next_recent` record containing `go`, and a confirmed `selected=1` entry for `go`. When `Let's ` was entered again, `go` was the **only** single-word recommendation in the middle suggestion position; its lower phrase suggestion followed existing personal-first rules. Before any recorded next word, the same English `Let's ` context showed ordinary English suggestions `see`, `go`, `do`, with no German words.

The staged early-owner-history startup test then force-stopped the keyboard, relaunched it, and confirmed that the owner's actual personal history was restored **before** the large neural models and generic ngrams were ready. `Let's ` immediately recovered `go` in the central position even while those generic models continued loading. This demonstrates the critical personal-priority requirement not only after warmup but also during initialization. The model prep remains asynchronous; typing is not blocked by the large word lists. This is the Android emulator, not an actual physical handset or external messaging app. Backend usage summaries and learned tokens never leave app-private storage.

The latest design intentionally shows fewer than three recommendations when fewer than three personal continuations have actually been observed after the last word, rather than inventing filler from a generic language model. Model fallbacks are still used when the prior word has no confirmed continuation, or when the user types a prefix that none of those observed continuations match. The recent-history window only begins accumulating actual ordering evidence with this release; legacy counts remain valid, but the previous releases did not retain historical event order and cannot be backfilled accurately. The user may change habits by repeatedly confirming a different next word; the exponentially weighted moving average adapts on **uses**, independently of the calendar date. No network, LLM API call, or server-side data storage is involved in ordinary text prediction.

### November 7: robust bidirectional spacebar trackpad (v0.12.0)

The owner reported that holding and sliding the spacebar moved the cursor left, but not right in the real Android app. A complete source-level pass through the keyboard modules identified cursor gesture fragility in `AdaptiveKeyboardService.spaceTouch()`, `SpaceSwipe` and `CursorNavigator`: the previous implementation ran `getSurroundingText(3000,3000,0)` or a second extracted-text query **for every nonzero movement event**, issued an additional `setImeConsumesInput(false)` on every successful motion, reset its movement origin to the latest touch position after the long-press delay, and assumed `SurroundingText.getOffset()` was always a valid non-negative absolute index. Android explicitly permits `getOffset() == -1`, and individual editor calls may take an IPC round-trip or time out. These assumptions were wrong in nonstandard text editors and could lose rightward motion when input events arrived slowly.

The new cursor implementation captures a single, validated, small surrounding-text snapshot at the beginning of each continuous spacebar gesture, then computes left **and right** positions locally and issues only `InputConnection.setSelection()` for movement. It handles text boundaries and Unicode supplementary characters, refuses to create invalid absolute positions when Android reports an unknown offset, and falls back to properly paired DPAD key-down/up events for editors that lack reliable selection APIs. Holding-space gesture activation always uses the original finger-down position, not the finger's position after the 330 ms delay. Android's parent view is told not to intercept touch gestures; the original touch pointer is tracked safely, and gesture movement no longer triggers a redundant suggestion refresh on every selection callback. A single refresh follows release. Changing editors, closing the IME or switching keyboard layouts cancels any active gesture so a stale snapshot cannot reposition another editor's cursor.

**Measured emulator integration (Android API 34, November 7):** In the keyboard's own `SettingsActivity` editor containing 24 characters, moving the finger left changed cursor position `24 → 18`, then moving right changed `18 → 24`; a second pair produced `24 → 20 → 24`. A *single held gesture* containing left then right motion produced a diagnostic with both `left=5` and `right=6`, ending at cursor position 24. In the independent Android Messaging composer (without sending any message), left then right produced `24 → 16 → 24`; reversal within the same gesture produced `24 → 20 → 24`. The draft remained identical to its original 24 characters. Real gesture snapshots in the Messaging editor took approximately 1–4 ms and movement operations averaged approximately 0.25–1.05 ms, with no crashes. Pure-Java regression tests cover ten cases, including reverse movement, selecting text, unknown editor offsets, emoji surrogate pairs, combining accents and out-of-bounds clamping. These are emulator measurements, **not** physical-phone measurements. Nitro could not reach the phone's SSH endpoint, so the reported phone-specific issue is not yet independently verified on that device. If the phone's editor does not support either direct selection or DPAD cursor events, the keyboard cannot force that external editor to comply.

Debug `KeyboardCursor` logs contain direction counts, numeric cursor offsets and timings only; **they do not contain user text**. The second prediction row retains the phrase suggestions from v0.11. This cursor work is included in the pending v0.12.0 package together with the tested personal-frequency/recency-first ranking and English contraction fixes. The personal history database migration is additive and preserves all earlier learned counts.

**Final v0.12 Android rebuild and independent-editor check (November 7, 20:07 CET):** All **93** JVM regression tests passed with zero failures. After the final input-lifecycle cleanup, installing over the prior app preserved SQLite schema version four, all twelve previously learned word records in the test emulator and the existing `let's → go` confirmed transition (the count was one); `PRAGMA integrity_check` returned `ok`. In the Settings text editor, after typing a 24-character test string, an independent left swipe moved the caret from offset 24 to 16 and a right swipe returned to 24. A single held left-then-right gesture also produced `24 → 19 → 24`. In the independent Android Messaging editor, the same test produced `24 → 17 → 24` without altering the 24-character draft or sending any message. Per-operation times varied, including a slower outlier on one leftward movement; no crash was recorded. The device under test was the Android API 34 emulator only. The owner's phone was unreachable through its existing SSH endpoint, and the actual ChatGPT text editor has not been tested. Correct two-way movement on the phone remains to be confirmed by the owner.


## November 7: verified-personal-only suggestions at an empty field (v0.13.0)

The owner found that immediately upon opening a blank input field, the keyboard displayed generic first words and generated two-word phrases that the owner had never typed. This was confirmed in source and by Android screenshots: the `BaselineNgrams` corpus includes generic English/German sentence-start counts, `PredictionModel.predict("", "", "")` previously fed those generic start candidates to the UI, and the phrase generator combined them with model guesses. This fundamentally misrepresented corpus suggestions as personal typing history.

**New strict contract:** Before a single character has been entered in the field (or at a new sentence boundary), only actual confirmed prior sentence starts may appear. The keyboard now records each first word at a sentence boundary as a confirmed transition from a private, non-word `<bos>` sentinel. It is stored in the existing private pair counts and 48-observation recency window; its case and recent-vs-lifetime preferences are preserved. When there are no confirmed personal sentence starts, **all three word suggestions and all three phrase suggestions are blank**. Neither generic dictionaries, Tatoeba sentence starts nor the German/English neural models may invent an opening in that state. The same restriction holds even with an extremely high synthetic neural score. When there are confirmed starts, the top row offers only those starts. A phrase is offered only when the first word *and its next word* are both already confirmed in the personal history, never by completing a known first word with an unobserved model guess. When the user begins typing a new prefix that matches no previously confirmed opening, ordinary language-aware word-completion fallback can still be used. Existing mid-sentence personal-history-first next-word predictions remain unchanged.

No schema migration is necessary for v0.13: the synthetic start context fits safely in the v0.12 `pairs` and `next_recent` tables, so existing lifetime counts, recent transitions, personal selection history and clipboard entries remain untouched. **Previously installed versions did not store which words began a sentence.** This exact historical information cannot be reconstructed from individual word counts without inventing evidence, so the personal opening suggestions will initially be blank until the user types and confirms their own first words with a space or other word delimiter. This preserves truthfulness over three filled-but-fabricated predictions. New personal opening history persists across app restarts. Editing inside a sentence is not treated as an opening because the preceding-word context is available, and new suggestions never flash leftovers from a previous editor when focus changes. The direct cursor trackpad, umlauts, permanent number row, emoji, clipboard and GIF features remain supported.

Regression tests demonstrate that an empty editor remains blank despite arbitrary 999,999-count generic and neural starting guesses, that a first word appears only after the user confirms it, that repeat starts change the ranked order using actual frequency and recency, that no two-word phrase is suggested unless the exact continuation was observed, that restoring start data uses existing SQLite-compatible keys, and that undoing an observed start removes that candidate. Check the UI in an Android emulator as well as the model tests; do not claim the old release's history can be retroactively restored.

**Opening-phrase language edge case:** A real personally confirmed English opening such as `I am` remains eligible even when the otherwise-empty editor would default to German language detection. The phrase builder skips its usual generic German single-letter filter at true sentence starts, but still requires that both `I` and `am` were actually confirmed in the personal history. A regression test checks this exact behavior; no generic opening is introduced by this exception.

**Verified Android emulator acceptance, November 7, 20:29 CET:** The version 0.13 APK upgraded in place over the existing app with its SQLite v4 database intact; the test database initially contained *zero* `'<bos>'` transitions. With the test text field empty, both prediction rows were visually blank, even though the bundled models were present. After entering `Hallo` and confirming it with the keyboard spacebar, SQLite contained exactly `('<bos>', 'hallo', 1)` and the single-word row showed only `Hallo` in the center; the two-word row remained blank. After entering the actually observed continuation `Hallo Welt` and confirming the last word, SQLite contained the additional pair `('hallo', 'welt', 1)` and recent-history observations for both contexts; the blank field then displayed `Hallo` in the top row and `Hallo Welt` in the phrase row, with no other invented phrases. Force-stopping and reopening the entire keyboard reproduced those exact two suggestions. `PRAGMA integrity_check` was `ok`. The final JVM suite passed **99 tests with zero failures**. This proves the requested empty-field behavior in an Android 34 emulator, not in the owner's currently unreachable physical Ulefone/ChatGPT editor.


## November 7: restore existing personal suggestions in empty fields (v0.14.0)

Owner reported that after v0.13 the keyboard showed nothing when starting to type. A real emulator test of the release confirmed that normal A/S/D/space key taps still commit text, but the suggestion bar was intentionally blank on a fresh field if there were no recorded sentence-start (`<bos>`) transitions. The problem is that pre-v0.13 versions never stored a distinct start-of-sentence marker. The owner's existing **real** `words`, `pairs`, `triples` and `choices` data remained in SQLite but was ignored by the empty-field prediction branch. This was an incorrect interpretation of the owner's request to show only personally typed sentences/phrases rather than fabricated corpus text.

The corrected `PredictionModel.personalOpeningBackfill` now retrieves previously confirmed personal words (typed or explicitly selected) and the *first* word of previously recorded adjacent word pairs, sorting them by an evidence-only combination of lifetime frequency, actual pair frequency and recent personal word usage. A small cache avoids rebuilding that ranking after every cursor event and is invalidated whenever personal usage is learned, undone or restored. The top row prioritizes observed sentence beginnings when that information exists, then fills remaining slots with historically confirmed words rather than leaving them empty. The second row offers only adjacent words that have actually appeared in a recorded personal word pair. No generated/baseline/Tatoeba/German/English LLM-only suggestions appear in an untouched editor, regardless of the number of generic model candidates. If absolutely no real personal words or pairs exist in the database, the row stays empty rather than inventing them. The previous user's capitalization is shown unchanged in this opening suggestion state. The existing personal-context-first rules elsewhere in a sentence and all keyboard editing/clipboard/GIF controls remain available.

New regression tests construct a **legacy database in memory without any `<bos>` transition** and verify that stored `Let's → go` and `Hello → world` pairs produce exactly those actual phrase suggestions; corpus guesses with arbitrarily large weights are excluded. They also verify that words previously confirmed without a pair are eligible, base-dictionary-only words are excluded, and explicitly observed start markers rank before legacy pairs. The v0.13 persistence schema remains unchanged (v4) so upgrading the APK preserves the owner's stored words and existing recent/lifetime statistics. Android emulator testing uses the current private learning database and is not a substitute for checking the owner's actual phone, which remains inaccessible through Nitro.

**Final emulator acceptance for v0.14 (Android API 34, November 7):** The emulator retained its existing v0.13 SQLite database (14 learned words, 10 confirmed word pairs, 3 triples, and 3 recent-history records) while installing the v0.14 APK. Opening the empty Settings test field immediately displayed the saved personal words `Hallo`, `Asd`, and `hello` in the three word slots, plus exactly the previously observed `Hallo Welt` and `Hello help` word pairs in the second row. Neither of these example phrases came from a generic sentence-start corpus. The intentionally typed dummy test word `Asd` in the emulator confirms that this UI is derived from that emulator's real SQLite history, not canned greeting text. Tapping A, S, D and space with Android touch injection also inserted `Asd ` into the actual editor (no blank typing), and the database remained intact: 14/10/3/3 words/pairs/triples/recent records, `PRAGMA integrity_check=ok`, schema 4, and the previously learned `hallo → welt` continuation still present. The full Gradle suite passed **102 JVM tests with zero failures**. The user's real Ulefone and ChatGPT input field are still not accessible for direct verification; no claim is made that the exact device-specific behavior is verified.


## November 7: context-correct capitalization of learned words (v0.15.0)

The owner observed `Now` incorrectly capitalized in the middle of an English sentence. The defect was confirmed in two places: `PredictionModel.personalNext()` returned `Word.surface`, the *last actually typed spelling*, without accounting for why it had been capitalized, and `AdaptiveKeyboardService.updateSuggestionButtons()` intentionally skipped casing for personally observed next words. For example, the owner might have typed `Now` at the start of a message and later receive that same capitalized surface in an unrelated mid-sentence context. This was a formatting bug, not a problem with frequency/recency selection or the neural models.

The fix separates **word identity** and **context-specific spelling**. Known words have a canonical `englishSurface` or `germanSurface` drawn from the appropriate bundled language lexicon, while last-confirmed `surface` remains preserved for actual personal history and unknown proper nouns. Personally observed words still win the rank selection, but the display layer now applies current sentence capitalization instead of bypassing it. At a blank or sentence-start editor `now` becomes `Now`; after an ordinary English word it remains `now`. The exact prefix the owner typed, e.g. `No` or `NOW`, overrides automatic formatting. English words known to the English lexicon use English casing even if they appear in German too; German words such as `Haus` retain canonical noun casing through the contextual German case model. Unknown personally typed proper nouns such as `Alice` retain their capitalization. The selected word's frequency, recent moving average, and offline prediction rules are otherwise unchanged; the user database schema is unchanged.

Regression tests explicitly cover `Now` vs `now`, manual `NOW` and `No`, German `Haus` after learned lowercase input, bilingual `Die`/`die`, and unknown names, plus the existing test suite. This fixes the specific sentence case error while preserving the strongest user history as the next-word prediction source. The change must be tested in the Android emulator and subsequently the actual Ulefone; no claim is made that all English proper names can be distinguished perfectly by a small lexicon.

### Cold-start casing correction for v0.15

An additional Android integration test revealed a second aspect of the capital `Now` problem: the keyboard loads the personal learning database before the large generic dictionaries, so a newly or previously learned `Now` could still appear with initial capital in the middle of an English sentence until the English lexicon had loaded. To fix this without slowing the input path, the app includes `EnglishCommonCase.java`, a tiny static list derived from the first 1,000 most frequent English lexicon entries, excluding ambiguous month names, nationalities and obvious proper nouns. It is used *only* for casing, not word ranking, phrase generation or personal-history learning, and it requires no network or large model initialization. Common words such as `Now` and `Okay` are lowercase within an English sentence even during cold startup, but capitalize after a full stop. Proper names such as `Alice`, ambiguous month `May`, acronym `NASA`, and internal-capital name `iPhone` retain their case. Explicit user-typed prefixes `No`, `NOW`, and `hau` always override this heuristic. The personal user data is not modified and no database migration is required. Pure Java tests verify both warm-model and cold-start cases. Android emulator acceptance must verify the actual suggestion bar before release.

**v0.15 emulator acceptance (November 7):** The Android API 34 emulator's SQLite database contained `now` with the previously confirmed surface `Now`, proving the reported condition existed. After installing the updated keyboard, force-stopping it, reopening its editor and typing `I am `, the central suggestion was **lowercase `now`** while the personal database still contained capital `Now` and passed `PRAGMA integrity_check=ok`. This succeeded before the large model startup finished. Typing the explicit uppercase prefix `No` changed the central suggestion back to **`Now`**, also visually verified. No input-field text was silently replaced and no app crash was recorded. The 106 Java unit tests passed. This verifies the casing rule in the emulator, not necessarily every third-party Android app; the real Ulefone cannot currently be reached for direct testing.


## November 7: editor-aware typing and punctuation-token predictions (v0.16.0)

Owner asked for correct Android text-field recognition (notably browser URL bars), punctuation-aware capitalization (dots in URLs, hyphens, decimals, abbreviation periods and ellipses), and the ability to learn and predict **character strings**, not just whitespace-delimited words. They also clarified that an empty suggestion bar is not desirable: locally generated neural completions can fill an otherwise unobserved context, provided their source is not treated as personal history.

Research: [Android InputType](https://developer.android.com/reference/android/text/InputType), [EditorInfo](https://developer.android.com/reference/android/view/inputmethod/EditorInfo) and [InputConnection](https://developer.android.com/reference/android/view/inputmethod/InputConnection). Standard Android editors advertise a content class and variation: a URI input is `TYPE_CLASS_TEXT | TYPE_TEXT_VARIATION_URI`; `TYPE_TEXT_VARIATION_WEB_EDIT_TEXT` merely denotes an ordinary website form and must **not** be mistaken for a browser address bar. `IME_ACTION_SEARCH` indicates a search input. Password fields and `IME_FLAG_NO_PERSONALIZED_LEARNING` remain private. Browser address, email and search fields suppress automatic sentence capitalization; URL and email fields show a second-row set of clearly labeled character shortcuts instead of inappropriate conversational phrases (`.com`, `.de`, `/` for URL; `@`, `.com`, `.de` for email). Neither URL nor email text is added to personal word/token learning, avoiding accidental storage of potentially sensitive addresses or access codes. A standard chat/text field keeps normal learned and neural word predictions. This is driven by Android editor metadata, not by guessing from the foreground app's package name.

`GrammarTokens` now tokenizes actual words, numbers, contractions, punctuation symbols and dot runs separately, treating `...` as a single meaningful token, while hyphen is an ordinary punctuation token rather than a sentence terminator. `TextContext.fromBeforeCursor` now uses realistic sentence boundaries: decimal `3.14`, domains `example.com`, abbreviations `Dr.`/`z. B.`, hyphens and ellipses do not reset context or trigger an unwanted uppercase first letter. A sentence-ending `Hello. ` does. Special tokens are learned from the owner's **actually confirmed** text, including punctuation entered with the keyboard or a two-word phrase explicitly selected; dictionary and neural guesses never count as observed text. An additive SQLite v5 migration adds `token_pairs` and `token_recent` without altering older personal words, pair/triple history, prior recency windows or clipboard. Punctuation transitions have bounded recency tracking and lifetime frequency, and can occupy a normal suggestion slot, with the actual punctuation string inserted when tapped. The observer records an ellipsis only when the sequence is complete, never as three unrelated periods mid-entry. The current word models still handle German/English natural-language continuations; token suggestions supplement them and take priority only when that actual token transition was observed.

When the owner has no personal candidate in a fresh/previously unseen context, the existing on-device Chime (English, about 2M parameters) and GermanNextWord (about 4M parameters) models may supply a next-word fallback; there is no network inference. This explicitly revises v0.13's overly strict blank-field rule in response to the owner's new direction. The specialized models are **word-level predictors**, not fully generative Llama-like character-token LLMs; all-token general generation would require evaluating a different model and its actual speed/memory use on the phone. SmolLM2, for example, starts at 135M parameters, which is a separate resource tier. Do not misrepresent a few-million-parameter word LSTM as a complete text-generation transformer. Normal character input remains asynchronous and independent of predictions.

Tests cover URL, email, web-form, search, private/number editor metadata, punctuation tokenization, `...` vs `.`, normal sentence endings, contractions, numeric decimals, URL dots, hyphen continuity, bounded personal punctuation history and explicit-model fallback. Test and validate Android APK behavior, database migration, URL shortcuts and correct casing in the emulator before release. Actual phone and the ChatGPT editor remain untested until access is available.

**Startup adjustment:** The small English and German neural checkpoints now initialize on the existing background language worker before the much larger lexicon and ngram indexes, and their handles are published as soon as ready. This reduces the interval in which a fresh text field with no personal history has no fallback at all. No UI key-commit or cursor operation waits for model initialization, and no text goes online. Actual first-prediction latency on the physical phone is not yet measured.

**Final Android emulator acceptance, November 7, v0.16:** The official `EditorInfo` class/variation is exercised using dedicated URI and email `EditText` fields in the keyboard's own settings activity. In the URI field the actual keyboard showed `.com`, `.de`, and `/` as its three character shortcuts, rather than conversational predictions or automatic capitalization. A real tap on `.com` produced `example.com`. In the email field the keyboard showed `@`, `.com`, and `.de`, and tapping the `@` shortcut entered `user@`. Neither exercise added any records to `words`, `pairs`, `token_pairs`, or `token_recent`; the SQLite `integrity_check` remained `ok`. A real prose-field sequence of physical emulator touches (`A`, three periods, space) inserted `A... ` and persisted **exactly two** token transitions, `<start> → a` and `a → ...` (not three separate period tokens). After clearing the test text and entering `A `, the keyboard's middle suggestion showed `...`; tapping it inserted the exact `...` punctuation, creating no fake word record, and raised the `a → ...` observation count to two. After force-stopping and reopening the keyboard, the token pair and recent window were still in SQLite, and the same `...` suggestion reappeared. The owner’s existing schema-v4 database was migrated in place to schema v5. The original **16 word records, 12 word pairs, 4 triples, 18 explicit selections, 5 previous recency contexts and all clipboard entries** were preserved, and the upgraded schema reported `PRAGMA integrity_check=ok`. The Gradle test suite passed **117 automated tests, zero failures**. These measurements are from the Android API 34 emulator, not the physical Ulefone; no phone-specific performance or compatibility claim is made.


## November 8: eliminate empty suggestion slots without overriding personal learning (v0.17.0)

The owner still reported many empty prediction fields in the v0.16 keyboard. Root-cause inspection confirmed that `PredictionModel.predict()` returned as soon as it encountered a single personally confirmed continuation, `AdaptiveKeyboardService.calculateSuggestions()` skipped neural inference if **any** personal continuation existed, `tokenHistory.predict()` completely replaced the word candidates even with a single punctuation suggestion, and `PhrasePredictor.complete()` generated at most one phrase per initial candidate. The UI then rendered missing entries as blank, disabled buttons. This behavior directly contradicted the owner's request for three useful options and the personal-first fallbacks agreed earlier.

Version 0.17 separates candidate priority from slot occupancy. `PredictionModel.predictPersonal()` returns the exact personally confirmed list, ranked by lifetime and recency, without any model guesses. `PredictionModel.predict()` preserves those observations first, and uses the language-aware offline n-gram/neural results for remaining positions. A small static, language-specific, high-frequency unigram fallback fills slots while heavy model indexes are still warming up. Generic results are **never** recorded as observed personal history until actually selected or typed. `SuggestionMixer` deduplicates candidate spellings including apostrophe variants and retains one-edit typo completions. Personally observed punctuation candidates also retain precedence but no longer replace the entire word bar when only one punctuation token was observed. The German/English neural workers now run when there are **fewer than three** confirmed candidates or fewer than three available phrases, rather than shutting down on the first personal observation. Because inference is asynchronous and stale results are discarded, character typing remains independent of neural calculation.

The two-word phrase generator now takes multiple possible second words for each first word, performs round-robin selection for diversity, and can produce three distinct phrases even from a single personal first-word continuation. Early phrases based on actually observed pairs retain priority; neural-generated alternates are used only as supplemental candidates. When the model cannot produce a valid phrase at all, the empty phrase slots contain working, visibly distinct clipboard, emoji and GIF controls instead of false text suggestions. Rare prefixes with no credible word completion show functioning left/right cursor and clipboard controls in the word row instead of disabled blank surfaces. Those controls **are actions, not claimed word predictions**. Placeholder prediction rows are hidden entirely when switching to clipboard, emoji, symbols, numeric, GIF, or privacy-sensitive keyboard modes, so they no longer occupy an empty strip above those panels. All previous special-character, cursor, clipboard and GIF functions remain accessible.

Regression coverage includes three word slots filled after one personally observed continuation, strict personal ordering above much larger neural weights, apostrophe/case deduplication, one-edit typo handling, empty-context cold fallback before neural loading, three distinct phrase variations from one first word, no automatic learning of fallback-only candidates and no unauthenticated network typing. The previous DB schema v5 is unchanged. On the Android API 34 emulator with previously saved personal history, an actual `Let's ` test displayed `see | go | do` in left/center/right positions (personal `go` centered) and `go with | see if | do the` in the phrase row; no blanks or app crash. An intentionally unrecognized `xyzqzzzz` prefix displayed the meaningful fallback cursor-left, clipboard and cursor-right actions, with clipboard, emoji and GIF actions beneath; tapping cursor-left moved the editor cursor from position eight to seven and tapping the clipboard action opened its real pane. The emulator is not the owner's Ulefone; no physical-device performance claim is made.

**Stale results and editor navigation refinement:** During final emulator testing the second row briefly showed a phrase from a preceding empty-field context (for example `I am`) after the user had already typed `Let's `. This occurred while the fast ranking and heavy on-device neural model were still processing. The input callback now invalidates stale, clickable results after a short grace period (about one tenth of a second), replacing them with actual cursor/clipboard/emoji/GIF controls until the correct generation is available. Results from older revisions cannot overwrite a newer context; normal fast typing is not delayed by the replacement. On switching between a URI/email field and a normal prose field, phrase buttons also restore their actual click handlers immediately, preventing a stale URL shortcut from inserting a domain suffix in the new field. In non-text keyboard modes the prediction strips are hidden entirely rather than showing empty disabled buttons.

**Final phrase-context regression:** A late on-device screenshot after `Let's ` showed an early `I am` phrase. This was not a stale callback but an incorrectly assembled quick phrase: a generic single-word filler `I` from the first row was used to find an unrelated personal `I → am` continuation, producing a phrase that did not follow the `let's` context. Immediate two-word phrase suggestions now start **only** with the user's actually observed next-word candidates for the current context; generic fallback words never become quick phrase starters. Missing phrase slots show the functional controls until genuine neural context-specific phrases arrive. A new regression deliberately combines personal `let's → go` and unrelated `I → am` history, confirms three word choices remain possible, and proves the quick phrase engine does not invent `I am` after `Let's`. Model-based multiword completions continue asynchronously when there are fewer than three personal phrases.

**Final API-34 emulator acceptance, November 8 (version 0.17):** All **129** JVM tests passed with zero failures. The signed package was installed over the existing app. SQLite v5 remained valid (`PRAGMA integrity_check=ok`), retaining all pre-update counts: 17 learned words, 14 word pairs, four triples, three punctuation-token pairs and five personal recency contexts before any test input. In the actual editor after `Let's `, the user's confirmed `go` stayed in the center; the single-word row had three entries and the phrase row displayed contextual results once the neural model was warm. During its approximately 38-second emulator model initialization, **no stale `I am` phrase** remained after `Let's `; the lower row showed functioning clipboard/emoji/GIF controls until updated results arrived. Once ready, the three phrase suggestions read `go with`, `see if`, `do the`. With an intentionally unrecognized `xyzqzzzz` prefix, the keyboard displayed functional left/clipboard/right controls above clipboard/emoji/GIF controls instead of a grid of six disabled blanks; the left arrow moved the cursor from position eight to seven, and tapping the clipboard button opened the real clipboard pane. In non-text clipboard mode, both suggestion rows disappeared entirely instead of remaining as blank bars. No AndroidRuntime exceptions occurred. These are emulator results, NOT actual Ulefone/ChatGPT-field measurements; the physical phone's real-time performance remains unverified.


## November 8: conventional Shift/Caps Lock and useful GIF search defaults (v0.18.0)

**Root causes.** The owner reported that manually pressing Shift did not capitalize any of the three word suggestions, and that GIPHY-less GIF search still presented mostly irrelevant animations. The code confirmed both issues: suggestion rendering called `WordCase.display` or `GermanCaseModel.apply` with automatic sentence casing but never applied manual Shift; the phrase row behaved the same way, `chooseSuggestion` ignored the Shift state when accepting a word, and the Shift key had no proper locked/on/off visual indication. Separately, entering the GIF panel without a personal GIPHY API key defaulted to `commons` (Openverse/Wikimedia), a public-domain image archive dominated by archival animations and not reaction-GIF memes. These are product behavior defects, not failures of personal word learning.

**Shift rules.** A new pure-Java `ShiftController` implements lowercase, automatic sentence capitalization, explicit manual lowercase override, one-time Shift and Caps Lock as separate modes. Manual Shift in ordinary text immediately capitalizes the first letter of every visible suggestion; the phrase row capitalizes the first letter of each word. Double-tap within 420 ms activates Caps Lock: letters and all suggested words become fully uppercase and remain uppercase after a character or suggestion is entered. Tapping Shift again disables Caps Lock. A single manually activated Shift is consumed by a letter or selected word/phrase. The key changes color while active and displays `⇪` during Caps Lock. Pressing Shift when automatic sentence capitalization is already active allows the conventional manual lowercase override; a quick second tap can lock uppercase. Automatic sentence capitalization remains independent of manual capitalization, and Android's `TYPE_TEXT_FLAG_CAP_WORDS` and `TYPE_TEXT_FLAG_CAP_CHARACTERS` are now honored in prose fields. Explicitly typed text is not replaced until the user selects a suggestion. Existing prediction ranking and personal history are unchanged. Crucially, Shift case changes update existing displayed word and phrase suggestions immediately and consistently, rather than waiting for an unrelated asynchronous neural prediction. Regression tests cover both rows, double tap, editor resets, manual lowercase override and automatic state transitions. Android official documentation on editor-requested capitalization: https://developer.android.com/reference/android/text/InputType and https://developer.android.com/reference/android/view/inputmethod/InputConnection .

**GIF provider truthfulness.** A no-key user now sees `Tenor-Web` as the default instead of the inaccurate Wikimedia GIF archive. The visible choices are integrated `GIPHY` (requires user-owned key, displayed as Powered By GIPHY), direct `Tenor-Web`, direct `GIPHY-Web`, and explicitly labelled `Archiv` (Wikimedia). For no-key search, the keyboard opens the exact search term at the official Tenor website in an Android browser; another tap can open the official GIPHY website. It does *not* claim that these browser pages are in-keyboard GIF results or that browsing through them automatically shares a GIF from the keyboard. Integrated GIPHY search remains available if a user-owned key is entered, using GIPHY's official API and the user's configured content rating. No undocumented Tenor API, scraping, borrowed third-party developer key, or remote sending of normal typed text was introduced. Tenor discontinued its third-party API on June 30, 2026, though tenor.com and Gboard remain supported: https://support.google.com/tenor/answer/10455265 . GIPHY's API requires an individual developer key, with up to 100 beta calls per hour: https://developers.giphy.com/docs/api/ . Wikimedia is retained only for archive/educational GIFs chosen explicitly by the user, not as the default for reaction content.

**Acceptance criteria:** Gradle assemble and complete JVM tests; verify Shift updates every word candidate and each phrase word before and after explicit Shift presses, double-tap Caps Lock survives a typed letter, and a tap turns it off; confirm actual input is not silently altered. In Android emulator, enter GIF panel with no GIPHY key and confirm the default source is Tenor-Web and that searching opens the official reaction-search website (not Wikimedia results). Confirm preserving all previous local SQLite data, no crashes, and remote APK upload. Physical Ulefone UI, GIF provider quality in its browser and ChatGPT editor remain unverified until accessible.

**Additional capitalization hardening (v0.18):** Emulator Shift/Caps Lock checks exposed a surviving cold-start issue: a previous all-uppercase word spelling could occasionally remain all-uppercase after Caps Lock was turned off, because an asynchronous predictor supplied the old surface before the full German case model was ready. A small `CommonLexiconCase` lookup derived from the already-bundled German and English frequency lexicons now canonicalizes common words before contextual/manual casing. For example, German `SO` becomes `so` and `HAUS` becomes noun `Haus`, while uncommon acronyms such as `NASA` keep their spelling. Manual one-time Shift still gives `So` / `Haus`, and Caps Lock still produces `SO` / `HAUS`. The lookup contains no personal text, and does not affect word rankings or learning statistics. Dedicated regression tests cover German and English examples and proper-name preservation.

**Verified in the real app on Android emulator before the final lexicon hardening:** With the custom IME explicitly selected (Android had otherwise reverted to its default LatinIME after force-stopping the app), single Shift capitalized all three visible single-word suggestions and each word of the multiword row (example `Ein`, `Nicht`, `Mir` and `Nicht Mehr`, `Ein Sehr`, `Mir Sicher`). Double Shift produced `EIN`, `NICHT`, `MIR` and fully uppercase phrase suggestions; selecting `NICHT` inserted that word into the test editor, and Caps Lock remained active until Shift was tapped again. The unkeyed GIF panel showed `Tenor-Web` highlighted by default and labelled the alternatives as `GIPHY`, `GIPHY-Web`, `Archiv`. Pressing `Im Browser suchen` opened an `ACTION_VIEW` intent for `https://tenor.com/search/reaction-gifs`; the actual browser in this emulator was a minimal WebView shell, so native browser GIF sharing cannot be claimed verified. Tenor's official web URL independently returned HTTP 200. The GIPHY public web URL returned HTTP 403 to this machine's curl client, so actual public-browser access may depend on provider security settings; it is not an integrated API without a key. No GIPHY test key was present in this Android emulator, and no claim is made about the owner's real phone's configuration.

**Final v0.18 rebuild and on-screen checks (2026-11-08):** With the `com.hans.android.adaptivekeyboard/.AdaptiveKeyboardService` IME explicitly selected (not the Android emulator's LatinIME), the Settings test editor contained `ich bin `. A single real tap on the Shift key immediately displayed `Ich`, `Nicht` and `Das` in capitalized form and updated all keyboard letter legends to uppercase. A previously measured same-session Caps Lock test showed the `⇪` key mode, all-uppercase `EIN`, `NICHT`, `MIR` and uppercase multiword phrases; tapping the middle `NICHT` suggestion inserted the complete uppercase word and Caps Lock remained active until another Shift press. This final rebuild also includes a top-1250-common-word canonical spelling lookup per language, verified by dedicated tests, avoiding accidental all-caps learned surfaces such as `SO` outside Caps Lock. The final full Gradle suite passed **140 unit tests with zero failures**. The APK installed over the emulator's previous version without clearing its private learning history, reported SQLite schema v5 and `PRAGMA integrity_check=ok`, and produced no AndroidRuntime errors in the manual Shift test. Without an API key the GIF picker displayed `Tenor-Web` by default (with GIPHY, GIPHY-Web and Archiv as alternatives); tapping `Im Browser suchen` launched an Android browser intent for `https://tenor.com/search/reaction-gifs`, without showing archival Wikimedia content. These are emulator checks only; the owner's physical Ulefone and its ChatGPT field remain untested.

## Version 0.20.0 — contextual predictions and account-free reaction GIFs

The first suggestion uses the center key. The ranker uses lexical evidence when its short language-marker list cannot distinguish English from German. Observed two-word contexts outrank a single common predecessor, and the punctuation model no longer shadows word-context ranking. Existing personal statistics are restored from the same SQLite schema. A dictionary's sentence starters are available at a new sentence. Mid-sentence options need contextual evidence or a matching typed prefix. Model-based phrase expansions at an empty opening require an observed continuation.

A paired diagnostic used 300 English and 300 German Tatoeba excerpts with an empty personal history. The sampled lines were excluded by the sampling strides of the bundled n-gram generator. Each input ended at a word boundary, and a hit meant the actual next word appeared among three suggestions. Version 0.18 scored 100/300 English and 81/300 German. Version 0.20 scored 122/300 English and 86/300 German. Language routing identified 595/600 correctly, up from 536/600. The frozen neural models' training sets may overlap Tatoeba. These are corpus diagnostics. A separate Android 34 emulator check showed “to” in the middle after “happy birthday” and “Grüßen” in the middle after “mit freundlichen”.

ReactionGIFs.com supplies a public RSS feed with original animated files. Its archive is mostly in English. In the emulator, searching for “bullshit” loaded seven previews. Selecting “Calling Bullshit” opened Android’s image-sharing screen, and the retrieved file decoded to 22 frames. The settings editor used in this check accepts plain text. The signed APK passed 147 unit tests, an in-place emulator upgrade and a SQLite integrity check. The physical Ulefone remains untested.

## Version 0.21.0

GIF search uses a single editable field above the usual keyboard. The field receives character keys, physical keyboard input, suggestions, phrase completions, cursor navigation, symbols, backspace and clipboard pastes. The app's message field remains the destination for the selected GIF. Search results appear above the keys. Provider selection is in a compact menu.

The clipboard shows recent text from Android with the newest entry first. Recopying moves an existing entry to the top. Tapping a row inserts the complete original text. The twenty-entry history shares the existing private database with older pinned entries. Android exposes the current primary clip and subsequent copy events to the selected IME. Clips marked sensitive are excluded from the saved history.

Android 34 emulator acceptance used a separate editor app. Tapping the “Happy” suggestion completed the GIF query, physical keys extended it, switching providers preserved it, and searching left the app's draft intact. Clipboard tests checked order, deduplication, exclusion of a marked-sensitive item, pasting into the GIF field, and exact one-tap insertion into the editor of multiline text with surrounding spaces and a 4,404-character entry. All 147 existing JVM tests passed. The physical Ulefone remains untested.

## Version 0.22.0

The Android editor can restart its input connection while the user is still editing the same field. Version 0.21 reset the keyboard on every such notification. The IME now preserves the active GIF query, GIF results, clipboard panel and Shift state across same-field restarts. Opening a different editor starts a fresh session. URL and email shortcuts have their own visible row in address fields.

One press of Shift requests initial capitals, including at an automatically capitalized sentence start. A rapid second press locks capitals. A slower second press selects lowercase. The displayed keys, suggested words and inserted letters use the same setting.

GIF search reads the usual predictions while its typed words, accepted suggestions and accepted phrases stay out of message learning. Earlier versions recorded search and message observations together, so the update preserves those records. The startup predictor now uses the bundled common German and English vocabulary while the larger dictionaries are loading.

The keyboard was exercised on an Android 34 emulator using a separate editor app with a real input-connection restart, clipboard copy actions and a message draft. The previous public APK was downloaded, verified and installed in a clean Android user profile before testing the upgrade. No physical handset participated in this test.

In the emulator, “happy birthday ” produced “to”, “dear” and “you” after reopening the editor while the full dictionary was still loading. The updated APK passed 149 JVM tests.

## Version 0.23.0

In ordinary message fields, the IME tracks its current typed word locally. A space, punctuation, an app clearing its editor after Send, hiding the keyboard, or leaving the field can finish the word. Repeated finish callbacks count one observation. If the user returns to the same unfinished draft and extends that word, the corrected spelling replaces the earlier observation. Android editors can also clear their field without sending a message. An external full-field clear is treated as the same editing boundary. Private fields, explicit private mode, and GIF searches remain excluded. Previously saved vocabulary keeps its SQLite schema and data.

For a prefix of at least two characters, a custom spelling the user previously typed can occupy an alternative slot in a new sentence. A known continuation for the specific context still takes priority. Settings under **Lernverhalten** shows the number of distinct words with stored usage. Tap **Gespeicherte Wörter** to refresh it.

Android 34 emulator acceptance used real keyboard taps and a separate message editor. In the published 0.22 APK, a synthetic word followed by Space was stored, while words followed by the app's Submit button or by hiding the keyboard were missing. In 0.23, repeated submissions of the same word incremented its count once per submission. Hide and reopen followed by Space counted once. Extending a word after reopening replaced the earlier spelling. After stopping and restarting the keyboard process, the original next-word context and the custom prefix completion were both available. For example, “der sch” showed the previously learned “Schraubfink” from another context. The settings count agreed with the number of distinct words in SQLite. The physical Ulefone was unavailable for testing.

## Version 0.24.0

The phrase row suggests two words that have occurred together after the preceding words. Its bilingual tables use up to three words of history and distinguish sentence openings from embedded clauses. A typed prefix constrains the first word of the suggestion. For a personal continuation in the middle of a sentence, the last context word and both suggested words must have been observed in that order. A separately observed “we are” and “are you” can no longer create “we are you”. A directly learned sequence remains available. The word row retains its personalized and neural ranking.

In a paired test of 500 English and 500 German Tatoeba excerpts, the exact next two words appeared among the three phrase suggestions in 52 English and 37 German cases. The prior release got 36 and 22. The updated phrase row offered at least one phrase in 937 of the 1,000 cases, compared with 1,000 in v0.23. Excerpts were sampled from lines skipped by the bundled corpus generators, using a fixed seed and no personal history. The frozen models may share training material with Tatoeba. Exact matches measure agreement with the recorded next words. Other continuations may also fit.

Android 34 emulator regression checks use both “Ok, we ” and “Ok , we ” after separately teaching the keyboard “we are” and “are you”. The update also recognizes “we” as an English word in an otherwise ambiguous field before a space is entered.

## Version 0.25.0

Punctuation ends the current word. The keyboard learns the word once and keeps standalone punctuation, blank strings and strings containing spaces out of the word row. Apostrophes inside contractions, accented letters and alphanumeric words remain eligible. The database upgrade removes legacy punctuation transitions from lifetime counts and recent token history while preserving word counts, phrase history, prefix choices and clipboard entries.

The symbol keys and the long-press punctuation menu use the same spacing rules in English and German prose. After a completed word, repeated exclamation marks attach directly to the text. A single-word or phrase suggestion respects an existing mark or space at the caret. A suggestion tapped immediately after an exclamation mark starts the next word with one space.

Android emulator acceptance reproduced a standalone “!” in the center word slot in version 0.24 and “Hallo !” from its long-press menu. An in-place upgrade kept every row of the seven existing word, phrase, choice and clipboard tables. Real taps in version 0.25 produced “hello!”, “We love it!” and a new word followed by three exclamation marks and a question mark. The word count increased once. No punctuation entries appeared in the token tables. All 163 JVM tests passed.

## Version 0.26.0 — repeated spaces and owner-history ordering

Ordinary taps on the spacebar now commit a space even if the character directly before the caret is already a space. This reverts the earlier overly broad duplicate-space suppression, which wrongly prevented intentional indentation and repeated blanks. Only the deliberate cursor-hold/drag gesture suppresses a space insertion. Suggestion acceptance still uses its separate completion-spacing policy.

The visible predictions now preserve confirmed personal next-word order before the token-history fallback, including after the asynchronous neural results arrive. Earlier the token-history list could occupy all three slots and mask personalized next words despite the ranking rules inside the core model. The same personal-first ordering applies when populating phrase candidates. No learned database is reset or migrated.

The API 34 emulator accepted three successive actual taps on the spacebar as three spaces in the Settings test field. The regression test checks that two personalized candidates cannot be displaced by token-history or neural fallback candidates. This does not establish actual predictive accuracy on the owner's private usage data; a real-phone acceptance test remains outstanding.

## Version 0.27.0 — literal input, prefix-safe casing and evidence-only suggestions

Owner audit identified several independent ways an IME could contradict a key press. Manual punctuation formerly deleted preceding user-typed spaces; that deletion is removed. A short tap inserts one space. Holding beyond the cursor-activation threshold, even without moving, does not type; a deliberate horizontal slide moves the caret. Every new gesture resets its cursor movement state, preventing a previous drag from swallowing the next tap. A small finger jitter does not activate caret movement; a canceled or multi-pointer-abandoned gesture does not accidentally emit a space. The ordinary spacebar still supports multiple consecutive spaces.

Word and two-word phrase completions preserve the exact letters and letter case the user already entered. Dictionary all-caps spelling cannot produce an uppercase suffix after a lowercase prefix, and a later Shift/Caps Lock tap cannot retroactively change the existing prefix when a suggestion is accepted. Completing a typed prefix directly after punctuation no longer inserts an unsolicited leading space. Explicitly accepting a suggestion may replace the typed prefix (as the user chose), but ordinary character keys never rewrite preceding text.

The arbitrary hard-coded English/German cold-start word lists have been deleted. Missing prediction slots use actual controls; all word proposals must now come from confirmed local history, a real vocabulary entry, a contextual corpus or the local neural models. Explicit personal observations still rank before corpus/neural candidates. Corpus-generated phrases are restricted to first words supported by the corresponding single-word ranking; unbounded key comparisons in the phrase table are guarded. No learning-history schema or contents are reset.

Regression tests cover case patterns, Shift applied during a partially entered word, phrase-first-word casing, no fabricated startup fillers, contextual phrase consistency, and accepted suggestion spacing. Android emulator unit and build validation passed. A current post-build emulator touch attempt could not establish a stable focused text field and is not counted as acceptance; physical phone verification and genuine manual touch checks remain required. The bundled n-grams and small neural models are imperfect; these repairs prevent specific false behaviors but do not establish general predictive quality or physical-phone performance.

## Version 0.28.0 — correct stationary long-press cursor mode

Correct the accidental change introduced in version 0.27: once a long press has activated cursor mode, lifting the finger must not insert a space even when the finger stayed still. A quick stationary tap inserts exactly one space, including after other spaces. Horizontal cursor drags insert none, canceled gestures insert none, and multi-pointer cancellation does not generate text. `SpaceSwipe.shouldCommitSpaceOnRelease` is independently tested so the touch behavior cannot silently regress when swipe movement state changes. No app data/schema changes.

Version 0.28 Android 34 emulator acceptance: the new APK installed successfully with the custom IME explicitly selected. The Settings test editor was focused. Three genuine short touchscreen taps on the spacebar produced three spaces in the editor; a stationary six-hundred-millisecond touch on that same spacebar left the text unchanged at exactly three spaces. This establishes the long-hold/no-insert and multi-space behavior on this emulator. The owner's real handset and left/right drag in this build remain unverified. All 169 JVM unit tests passed with no failures.

## Version 0.29.0 — contextual English sentences and persistent clipboard/symbol workflows

The clipboard panel now **remains open after every paste**. Paste as many saved items as desired; leave only with the visible Back action. Clipboard insertions are literal and do not create fake typed-word learning events.

The punctuation/number-symbol layout keeps both prediction rows visible, refreshes the same editor context, and offers the same predictions as the alphabetic layout. A normally tapped space in the symbol layout inserts exactly one space, then returns to letters. Punctuation and mathematical/currency symbols entered with the keyboard can now form genuine observed local token transitions without entering the word dictionary. A selected punctuation token is inserted literally **without a trailing space**; an explicitly selected normal word retains the standard word-completion space. Spaces typed by the user are never suppressed or normalized. Password, private, URL and email protections remain in effect.

English next-word ranking now incorporates distant content words in the current sentence, not just the last two words. A new optional offline, deterministic association table was computed from the attributed Tatoeba English sentence corpus, without storing any full sentences or personal data. The corpus-backed multiword phrase table admits otherwise overlooked next-word candidates, and an earlier content word can corroborate a candidate through corpus co-occurrence. No hardcoded verbal exceptions or canned completion lists were added. Personal confirmed history still occupies the first ranking positions. The reported example `I downloaded the new ` previously offered `year`, `iphone`, `one`; the new contextual fusion places `version` among the top three and does not include `iphone`. This is an observed regression result for that sentence, not a guarantee of semantic correctness for every sentence. The compact LSTM models remain imperfect.

Bundled English association data is loaded asynchronously and all inference remains on-device without network calls or recording the user's sentences. The original corpus export used for generation stays outside Git. Reproduction: `scripts/make_sentence_associations.py` with the official English Tatoeba export named in `THIRD_PARTY_DATA.md`. Unit tests cover multiple realistic sentence contexts, persistence-safe token validation, symbol layout, and literal typing behavior. Physical-phone acceptance and general held-out corpus quality should still be measured before claiming production equivalence with leading commercial keyboards.

**Version 0.29 emulator acceptance (Android API 34):** The built APK was installed and the selected KontextTastatur service displayed the two prediction rows while using the `?123` symbol page. An `@` key tap inserted exactly that symbol without an added space. Space from the symbol page inserted one space and returned to the alphabetic page. After adding two distinct nonpersonal test entries to the emulator-only clipboard database, tapping them consecutively inserted `TestBetaTestAlpha` and kept the clipboard panel open after both, with its explicit Back control. The emulator editor was then set to `I downloaded the new `: the running keyboard showed `software | video | version` across its ranked word row, without `iphone`. Both the release's Gradle build and all 175 automated JVM tests passed without failures. The emulator-only clipboard fixtures are not user phone data. Actual physical-handset acceptance and an independent semantic benchmark are still outstanding.

## Version 0.30.0 — punctuation as first-class personalized tokens

Each contiguous punctuation/symbol run is a complete observed token, rather than a series of unrelated single-character observations. A comma can be learned after a word and suggested alongside other next words. Repeated punctuation such as `!!!!`, `??` and `?!?` is a single reusable candidate and is persisted in the existing private `token_pairs` and `token_recent` SQLite tables. During normal typing, extending an unfinished run retracts the previous shorter observation and saves its replacement; pressing Backspace retracts or shortens the run rather than artificially increasing its frequency. Existing personal word, phrase, clipboard and older token histories are preserved without a database migration.

Punctuation is available in the word suggestion row in both alphabetic and symbol layouts even if there are multiple learned lexical choices. A suggested longer symbol token replaces its currently typed symbol prefix rather than appending more symbols. Symbols never add a trailing space, whereas accepted word completions retain their existing trailing-space rule. Spacebar presses themselves remain literal and the existing hold-to-move-caret interaction remains unchanged. Immediately after punctuation, the suggestions may include both a longer punctuation sequence and personally observed next words, even before Space is pressed. After a complete symbol token and a space, next-word predictions likewise use that entire punctuation token as context (for example, a learned continuation after `!!!!`). Emoji and ordinary currency/mathematical symbols share the same nonword learning path where valid.

Regression tests cover real token grouping, punctuation prefix contexts, repeated-run learning without intermediate count inflation, selected punctuation completion, backspace revisions, private word-dictionary separation and ranking against multiple personalized words. The actual Android emulator acceptance and field compatibility are recorded separately; this does not establish semantic prediction quality on the physical handset.

**Version 0.30 Android 34 emulator acceptance (November 19, 2026):** The release candidate passed all 184 JVM tests and built. Four actual touch taps on the `!` key inserted `!!!!` into the Settings test editor. The SQLite token counts for the preceding test word were precisely `! = 0`, `!! = 0`, `!!! = 0`, `!!!! = 1`, and the recent-token history contained `!!!!` once. Two actual Backspace taps revised the editor to `!!` and changed the sole positive count to `!! = 1`. Retyping the remaining marks restored `!!!!` once. After finalizing that run with Space, typing the same word followed by `!!` offered `!!!!` as a selectable suggestion; tapping it replaced `!!` with `!!!!`, without inserting a trailing space. SQLite then showed the final `!!!!` count incremented and `!! = 0`. Actual typed `!!!!` also served as the predecessor of a newly learned next word.

A separately learned comma and following word survived IME process death and application restart. With the editor at `again `, the word row displayed the comma among personalized predictions. After `again,` without a separating space, the next-word suggestion `there` appeared; choosing it inserted `again, there ` with normal word spacing. SQLite preserved the comma-token transitions, and `PRAGMA integrity_check` returned `ok`. The tests did not reset user data: the emulator's saved pre-test learning database was restored and the default emulator keyboard reset to LatinIME. The owner's physical phone and its actual typing history were not changed. These tests demonstrate punctuation token behavior, not overall sentence prediction quality.

## Version 0.31.0 — six single-token suggestions and deferred, observed spacing

OWNER CHANGE, November 19, 2026: The former second row of two-word phrase suggestions has been replaced by three more **single-token** predictions. Both rows use the same ranked personal, corpus and neural candidate stream, yielding six unique words or learned punctuation tokens. Top and bottom row each put their best candidate in the middle. The old phrase-generation routine no longer runs in the IME; the phrase-pair *corpus* remains as candidate evidence for the single-word engine. Both rows remain accessible on the punctuation keyboard, while URI/email fields preserve their explicit shortcut buttons. The separate caret-preview overlay was removed from the second row to keep all six slots available for suggestions.

Accepted word suggestions no longer insert trailing spaces. An accepted word becomes a virtual completed word for next-word prediction; if another word suggestion is selected immediately afterward, the keyboard inserts **one** separator at the start of the next choice, never before a punctuation mark. For example, selecting `Hello`, then `world` yields `Hello world` with no trailing whitespace. Tapping `,` afterward yields `Hello world,`, and then selecting `again` yields `Hello world, again`. Selecting a normal word after closing punctuation also inserts the separator **after** that punctuation if one is not already present. Directly typed spaces are always literal and never collapsed; manual input, backspace, cursor movement, field switching and clipboard paste discard any stale virtual boundary. Non-separating punctuation such as `@`, `/` or hyphen is left attached without inserting a space, preserving URLs and compounds. A typed partial word is replaced by an accepted completion without deleting adjacent editor text. The obsolete always-trailing-space helper was removed.

**Private adaptive spacing observations:** An additive SQLite schema-seven migration introduces `spacing_habits`, retaining all existing words, punctuation counts, recency windows, choices and clipboard. This table stores only aggregate counts for when the owner **manually** inserts spaces before or after punctuation (by symbol token), and when selected suggestions were joined with or without a space. It never stores sentences or private field content. The currently requested separator behavior is deterministic and remains literal-first; these observations provide accurate history for further personalized spacing adjustments without silently overriding the owner's explicit behavior. Private, password, URL and email fields are excluded from learning as before. The original installed database is not reset.

Tests cover six unique suggestions, single-word slot order, consecutive suggestion spacing, punctuation adjacency, explicit repeated spaces, symbol connectors and URI-like text, prefix replacement, and cancellation after arbitrary editing. The source continues to use local English/German contextual models; six slots do not imply all six words must be generated when contextual evidence is absent (empty slots use honest functional controls). Emulator tests and real-phone limitations are recorded below when verified.

**Version 0.31 emulator integration (Android 34, November 19):** Gradle assembled the release candidate and the complete JVM suite passed. The Android Settings test editor showed six different single-word choices in two rows after `I downloaded the new `: the first row contained `video | version | software`, and the second `phone | App | game`; there were no two-word phrase buttons. Tapping the first-row `version` inserted `I downloaded the new version` with no final space, and the next single-word `and` inserted one separator, giving `I downloaded the new version and` without a final space. Tapping the physical comma key appended the comma directly (`... version and,`). Tapping the next word `the` then inserted `... version and, the`, putting the new space **after**, not before, the mark. SQLite's private `spacing_habits` table recorded the actual symbol-before-word and suggestion-to-suggestion spacing decisions; token history also recorded the next word under its comma predecessor. These are mechanical sequence tests, not a claim that this particular sentence continuation is semantically natural.

A direct upgrade over the previously installed emulator database changed schema version six to version seven, preserving the previous `words`, `pairs`, `triples`, `clipboard`, `token_pairs` and `next_recent` row counts, and SQLite `PRAGMA integrity_check` returned `ok`. The new table initially existed empty and increased only for subsequent real input observations. On the stable fully focused IME, three consecutive physical Space taps produced precisely three spaces, retaining the two prior spaces before an inserted comma as the user entered them, and the subsequent manual `a` key inserted `a` after the comma without a forced space. Counts recorded manual extra spaces and punctuation with/without spaces. The older phrase-table aggregate assets remain solely as single-word candidate evidence and are not used to render multiword suggestions. The real owner's Ulefone phone, other apps' editors and real-world predictive accuracy were not directly verified.

**Emulator fixture cleanup:** After completing the interaction tests, the previously saved pretest database was restored and allowed to migrate cleanly from schema six to seven. Its original word, pair, triple, clipboard and punctuation-transition records were preserved; test-only spacing rows were absent after the restore. SQLite passed integrity check again. The emulator's original LatinIME was restored as the default. No physical phone data was accessed or changed.

## Version 0.32.0 — manual letters and digits after an accepted suggestion

Owner correction on November 19: after explicitly selecting a word recommendation, the keyboard must keep the text *without* a trailing space until the next actual input. If the very next input is another accepted word suggestion, one separating space is added before it, as in version 0.31. **New correction:** If the next input is a manually tapped letter (including German umlauts) or a numeric digit (even on the numbers/symbols row), commit `" " + literal` as one editor transaction, so there is exactly one space between the selected word and the manually typed letter/digit. After that first manual input, the pending boundary is consumed: additional letters or digits continue the new token without inserting more spaces. Manual punctuation, apostrophes, symbols and emoji are exempt and are appended to the word with no inserted space; the existing next-word recommendation after punctuation adds its separator at the later word selection, not the punctuation keypress. A manually tapped Space always inserts precisely the space the owner typed and clears the pending boundary, preventing a duplicate on the next letter/digit. Selecting text, moving the cursor, switching editors, deleting text or a changed editor tail never causes an old pending boundary to fire. No existing personal word, symbol or clipboard records are reset.

Implementation shares `SuggestionSpacing.manualCharacter` between both the letter-key and numeric-key entry paths. One `InputConnection.commitText` inserts the boundary and literal together, so no temporary keyboard-space key event or redundant editor notification is necessary. For normal prose fields the aggregate, private `typed_after_suggestion` spacing observation records these occurrences without saving surrounding text. Dedicated tests cover letters, umlauts, digits, repeated typed characters, punctuation exclusion, explicit manual spaces, replacing selected text, and stale boundary cancellation. Real Android emulator verification and owner-device limitations are noted below when completed.

**Version 0.32 Android API-34 emulator acceptance (November 19, 2026):** The new package installed over version 0.31. Using the actual custom IME with the Settings test editor focused, after `I downloaded the new `, selecting `version` left `I downloaded the new version` with no trailing blank. Tapping a real letter key `a` produced `I downloaded the new version a` with exactly one separator, then tapping `w` produced `I downloaded the new version aw` without a second separator. In a separate reset test, selecting `version`, then tapping numeric keys `1` and `2` produced `I downloaded the new version 12`, with a separator only before the first digit. Tapping a comma directly after `version` produced `I downloaded the new version,` with no separator before the comma. The existing unit tests additionally cover punctuation, apostrophes, Unicode digits, manually typed spaces, selected-text replacement and canceled pending boundaries. The SQLite `typed_after_suggestion` counter was observed incrementing after both typed-letter and typed-number continuations and `PRAGMA integrity_check` returned `ok`. Regular manual typing was optimized to avoid an InputConnection read unless a word-suggestion boundary is pending. The editor and all tests do not establish handset behavior in other apps.
