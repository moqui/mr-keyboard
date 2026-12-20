package telemetry;

import android.content.Context;
import android.view.inputmethod.EditorInfo;
import fake.Device;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import journeys.Fields;
import journeys.ModelFixture;
import org.futo.inputmethod.latin.LastComposedWord;
import org.futo.inputmethod.latin.inputlogic.InputLogicSlice;
import org.futo.inputmethod.latin.settings.SettingsValues;
import org.moqui.models.AttemptEmitter;
import org.moqui.models.ModelJob;

/**
 * Host JVM unit and replay tests for Keyboard story attempt emitters (Phase P10a).
 * Includes the mandatory voice-download stall replay (0% completion, reason=network.unmetered),
 * all 5 goal tasks, level gating, bounded queue, and privacy canary checks.
 */
public final class AttemptEmitterTest {
    private static int passed = 0;
    private static int failed = 0;

    private static void check(String name, Runnable test) {
        AttemptEmitter.reset();
        try {
            test.run();
            passed++;
            System.out.println("ok " + name);
        } catch (Throwable t) {
            failed++;
            System.out.println("not ok " + name + ": " + t.getMessage());
            t.printStackTrace(System.out);
        } finally {
            AttemptEmitter.reset();
        }
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    private static void assertEq(Object expected, Object actual, String msg) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(msg + " (expected=" + expected + ", actual=" + actual + ")");
        }
    }

    private static void assertNoCanary(List<AttemptEmitter.Record> records, String... canaries) {
        for (AttemptEmitter.Record r : records) {
            StringBuilder flat = new StringBuilder();
            flat.append(r.kind).append('|').append(r.name).append('|');
            for (Map.Entry<String, Object> e : r.attributes.entrySet()) {
                flat.append(e.getKey()).append('=').append(e.getValue()).append(';');
            }
            String text = flat.toString();
            for (String canary : canaries) {
                assertTrue(!text.contains(canary), "Privacy leak: found canary [" + canary + "] in " + text);
            }
        }
    }

    private static void resetModelJobState() throws Exception {
        for (String name : new String[] { "store", "installed", "diagnostic" }) {
            java.lang.reflect.Field f = ModelJob.class.getDeclaredField(name);
            f.setAccessible(true);
            f.set(null, null);
        }
        java.lang.reflect.Field rec = ModelJob.class.getDeclaredField("recovered");
        rec.setAccessible(true);
        rec.setBoolean(null, false);
        java.lang.reflect.Field ao = ModelJob.class.getDeclaredField("allowOnce");
        ao.setAccessible(true);
        ao.setBoolean(null, false);
        java.lang.reflect.Field msg = ModelJob.class.getDeclaredField("message");
        msg.setAccessible(true);
        msg.set(null, "Checking saved files");
    }

    private static void setConnectionText(InputLogicSlice slice, String text) {
        slice.mConnection.text.setLength(0);
        slice.mConnection.text.append(text);
        slice.mConnection.selectionStart = -1;
        slice.mConnection.selectionEnd = -1;
    }

    public static void main(String[] args) throws Exception {
        String srcDir = System.getProperty("telemetry.src", "android");

        // 1. Default off means off
        check("off_means_off_emits_nothing", () -> {
            assertEq(AttemptEmitter.Level.OFF, AttemptEmitter.getLevel(), "default level must be OFF");
            AttemptEmitter.start(AttemptEmitter.TASK_TYPE_WORD);
            AttemptEmitter.key(AttemptEmitter.TASK_TYPE_WORD);
            AttemptEmitter.end(AttemptEmitter.TASK_TYPE_WORD, AttemptEmitter.OUTCOME_OK);
            AttemptEmitter.start(AttemptEmitter.TASK_GET_VOICE_MODEL);
            AttemptEmitter.end(AttemptEmitter.TASK_GET_VOICE_MODEL, AttemptEmitter.OUTCOME_FAILED, "network.unmetered");
            AttemptEmitter.undo(AttemptEmitter.UNDO_AUTOCORRECT);
            AttemptEmitter.search(AttemptEmitter.SEARCH_SCOPE_EMOJI, 0, false);
            assertEq(0, AttemptEmitter.snapshot().size(), "OFF must emit zero records");
        });

        // 2. Mandatory Exit Test: Replay voice-download stall on mobile data -> 0% completion, failed, network.unmetered
        check("exit_test_voice_download_stall_network_unmetered", () -> {
            try {
                resetModelJobState();
                AtomicLong now = new AtomicLong(1_750_000_000_000L);
                AttemptEmitter.setClock(() -> now.addAndGet(50));
                AttemptEmitter.setLevel(AttemptEmitter.Level.INTERACTION);

                int replays = 5;
                try (ModelFixture fix = new ModelFixture()) {
                    fix.device.unmetered = false;
                    fix.device.validated = true;
                    fix.device.unlocked = true;
                    Context ctx = new Context(fix.device);
                    for (int i = 0; i < replays; i++) {
                        ModelJob.request(ctx);
                        ModelFixture.drain(ModelJob.class);
                    }
                }

                List<AttemptEmitter.Record> records = AttemptEmitter.snapshot();
                List<AttemptEmitter.Record> downloadSpans = records.stream()
                        .filter(r -> AttemptEmitter.SPAN_ATTEMPT.equals(r.name)
                                && AttemptEmitter.TASK_GET_VOICE_MODEL.equals(r.attributes.get("moqui.attempt.task")))
                        .collect(Collectors.toList());
                assertEq(replays, downloadSpans.size(), "expected one attempt span per stalled replay");
                long completed = downloadSpans.stream()
                        .filter(r -> AttemptEmitter.OUTCOME_OK.equals(r.attributes.get("moqui.attempt.outcome")))
                        .count();
                assertEq(0L, completed, "completion must be 0% when stalled on metered network");
                for (AttemptEmitter.Record span : downloadSpans) {
                    assertEq(AttemptEmitter.OUTCOME_FAILED, span.attributes.get("moqui.attempt.outcome"),
                            "outcome must be failed");
                    assertEq("network.unmetered", span.attributes.get("moqui.attempt.reason"),
                            "reason must be network.unmetered");
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        // 3. ModelJob unmetered Wi-Fi completion and failure reasons (verify, no_network, invalid_response, interrupted)
        check("model_job_success_and_failure_reasons", () -> {
            try {
                // 3a: success on unmetered Wi-Fi
                resetModelJobState();
                AtomicLong now = new AtomicLong(1_750_000_100_000L);
                AttemptEmitter.setClock(() -> now.addAndGet(25));
                AttemptEmitter.setLevel(AttemptEmitter.Level.INTERACTION);
                try (ModelFixture fix = new ModelFixture()) {
                    fix.device.unmetered = true;
                    fix.device.validated = true;
                    ModelJob.request(new Context(fix.device));
                    ModelFixture.drain(ModelJob.class);
                }
                List<AttemptEmitter.Record> okRecs = AttemptEmitter.drain();
                assertEq(1, okRecs.size(), "expected 1 download attempt span");
                assertEq(AttemptEmitter.OUTCOME_OK, okRecs.get(0).attributes.get("moqui.attempt.outcome"), "ok outcome");
                assertTrue(((Long) okRecs.get(0).attributes.get("moqui.attempt.steps")) >= 1L, "steps >= 1");
                assertTrue(((Long) okRecs.get(0).attributes.get("moqui.wait.ms")) > 0L, "wait_ms > 0");
                assertTrue(!okRecs.get(0).attributes.containsKey("moqui.attempt.reason"), "ok should have no reason");

                // 3b: no_network (permission denied)
                resetModelJobState();
                try (ModelFixture fix = new ModelFixture()) {
                    fix.device.internet = false;
                    ModelJob.request(new Context(fix.device));
                    ModelFixture.drain(ModelJob.class);
                }
                List<AttemptEmitter.Record> noNet = AttemptEmitter.drain();
                assertEq(1, noNet.size(), "expected 1 no_network span");
                assertEq(AttemptEmitter.OUTCOME_FAILED, noNet.get(0).attributes.get("moqui.attempt.outcome"), "failed");
                assertEq("no_network", noNet.get(0).attributes.get("moqui.attempt.reason"), "no_network reason");

                // 3c: checksum verification failure -> reason = verify
                resetModelJobState();
                try (ModelFixture fix = new ModelFixture()) {
                    fix.device.unmetered = true;
                    fix.device.validated = true;
                    fix.next.put("voice/encoder.int8.onnx", "corrupt");
                    ModelJob.request(new Context(fix.device));
                    ModelFixture.drain(ModelJob.class);
                }
                List<AttemptEmitter.Record> verifyFail = AttemptEmitter.drain();
                assertEq(1, verifyFail.size(), "expected 1 verify span");
                assertEq(AttemptEmitter.OUTCOME_FAILED, verifyFail.get(0).attributes.get("moqui.attempt.outcome"), "failed");
                assertEq("verify", verifyFail.get(0).attributes.get("moqui.attempt.reason"), "verify reason");

                // 3d: status 500 -> reason = invalid_response
                resetModelJobState();
                try (ModelFixture fix = new ModelFixture()) {
                    fix.device.unmetered = true;
                    fix.device.validated = true;
                    fix.next.put("voice/encoder.int8.onnx", "status:500");
                    ModelJob.request(new Context(fix.device));
                    ModelFixture.drain(ModelJob.class);
                }
                List<AttemptEmitter.Record> badResp = AttemptEmitter.drain();
                assertEq(1, badResp.size(), "expected 1 invalid_response span");
                assertEq("invalid_response", badResp.get(0).attributes.get("moqui.attempt.reason"), "invalid_response");

                // 3e: cut connection mid-stream -> reason = interrupted
                resetModelJobState();
                try (ModelFixture fix = new ModelFixture()) {
                    fix.device.unmetered = true;
                    fix.device.validated = true;
                    fix.next.put("voice/encoder.int8.onnx", "cut:64");
                    ModelJob.request(new Context(fix.device));
                    ModelFixture.drain(ModelJob.class);
                }
                List<AttemptEmitter.Record> cutRec = AttemptEmitter.drain();
                assertEq(1, cutRec.size(), "expected 1 interrupted span");
                assertEq("interrupted", cutRec.get(0).attributes.get("moqui.attempt.reason"), "interrupted reason");
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        // 4. InputLogic revertCommit emits moqui.undo on normal fields, NEVER on password/email/URL/no-learning, and ZERO typed words
        check("type_word_undo_and_sensitive_field_privacy_canary", () -> {
            try {
                Device device = Fields.phone();
                Context ctx = new Context(device);
                InputLogicSlice slice = new InputLogicSlice(ctx);
                AttemptEmitter.setLevel(AttemptEmitter.Level.INTERACTION);

                // Normal text field: revertCommit emits moqui.undo with zero typed/committed words
                SettingsValues normal = Fields.settings(Fields.field(Fields.TEXT));
                setConnectionText(slice, "supersecretword ");
                slice.mLastComposedWord = new LastComposedWord("tehsecret", "supersecretword", " ");
                slice.backspaceUndo(Fields.transaction(normal));
                List<AttemptEmitter.Record> recs = AttemptEmitter.drain();
                assertEq(1, recs.size(), "expected 1 undo event on normal text field");
                assertEq(AttemptEmitter.EVENT_UNDO, recs.get(0).name, "event name must be moqui.undo");
                assertEq(AttemptEmitter.UNDO_AUTOCORRECT, recs.get(0).attributes.get("moqui.undo.of"), "undo.of");
                assertNoCanary(recs, "supersecretword", "tehsecret");

                // Password field: must emit ZERO records
                SettingsValues password = Fields.settings(Fields.field(Fields.PASSWORD));
                setConnectionText(slice, "hunter2pass ");
                slice.mLastComposedWord = new LastComposedWord("hunter2", "hunter2pass", " ");
                slice.backspaceUndo(Fields.transaction(password));
                assertEq(0, AttemptEmitter.snapshot().size(), "password field must emit 0 records");

                // Email field: must emit ZERO records
                SettingsValues email = Fields.settings(Fields.field(Fields.EMAIL));
                setConnectionText(slice, "alice@example.com ");
                slice.mLastComposedWord = new LastComposedWord("alic", "alice@example.com", " ");
                slice.backspaceUndo(Fields.transaction(email));
                assertEq(0, AttemptEmitter.snapshot().size(), "email field must emit 0 records");

                // URL field: must emit ZERO records
                SettingsValues uri = Fields.settings(Fields.field(Fields.URL));
                setConnectionText(slice, "https://secret.invalid ");
                slice.mLastComposedWord = new LastComposedWord("http", "https://secret.invalid", " ");
                slice.backspaceUndo(Fields.transaction(uri));
                assertEq(0, AttemptEmitter.snapshot().size(), "URL field must emit 0 records");

                // No-personalized-learning field: must emit ZERO records
                SettingsValues incognito = Fields.settings(Fields.field(Fields.TEXT, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING));
                setConnectionText(slice, "incognitoword ");
                slice.mLastComposedWord = new LastComposedWord("incog", "incognitoword", " ");
                slice.backspaceUndo(Fields.transaction(incognito));
                assertEq(0, AttemptEmitter.snapshot().size(), "no-learning field must emit 0 records");
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        // 5. Typing + Swipe + Dictate + Emoji goal tasks
        check("swipe_dictate_emoji_attempts_and_events", () -> {
            AtomicLong now = new AtomicLong(1_750_000_200_000L);
            AttemptEmitter.setClock(() -> now.addAndGet(100));
            AttemptEmitter.setLevel(AttemptEmitter.Level.INTERACTION);

            // Swipe word ok + immediate backspace undo
            AttemptEmitter.start(AttemptEmitter.TASK_SWIPE_WORD);
            AttemptEmitter.pointer(AttemptEmitter.TASK_SWIPE_WORD);
            AttemptEmitter.step(AttemptEmitter.TASK_SWIPE_WORD);
            AttemptEmitter.waitStart(AttemptEmitter.TASK_SWIPE_WORD);
            AttemptEmitter.waitEnd(AttemptEmitter.TASK_SWIPE_WORD);
            AttemptEmitter.end(AttemptEmitter.TASK_SWIPE_WORD, AttemptEmitter.OUTCOME_OK);
            AttemptEmitter.undo(AttemptEmitter.UNDO_SWIPE);

            // Dictate: ok, cancel, permission_error, model_error
            AttemptEmitter.onDictateStart(true);
            AttemptEmitter.onDictateRecordingStarted();
            AttemptEmitter.onDictateStopTapped();
            AttemptEmitter.onDictateFinished(true);

            AttemptEmitter.onDictateStart(false); // model_error
            AttemptEmitter.onDictateStart(true);
            AttemptEmitter.onDictatePermissionError();
            AttemptEmitter.onDictateStart(true);
            AttemptEmitter.onDictateCancelled();

            // Emoji search: zero results -> moqui.search bucket "0", then hit -> pick -> ok
            AttemptEmitter.onEmojiSearchStart();
            AttemptEmitter.onEmojiSearchResults(0);
            AttemptEmitter.onEmojiSearchResults(4);
            AttemptEmitter.onEmojiPicked(true);

            List<AttemptEmitter.Record> recs = AttemptEmitter.snapshot();
            assertTrue(recs.stream().anyMatch(r -> AttemptEmitter.TASK_SWIPE_WORD.equals(r.attributes.get("moqui.attempt.task"))
                    && AttemptEmitter.OUTCOME_OK.equals(r.attributes.get("moqui.attempt.outcome"))
                    && Long.valueOf(1L).equals(r.attributes.get("moqui.input.pointer"))), "swipe ok");
            assertTrue(recs.stream().anyMatch(r -> AttemptEmitter.EVENT_UNDO.equals(r.name)
                    && AttemptEmitter.UNDO_SWIPE.equals(r.attributes.get("moqui.undo.of"))), "swipe undo");
            assertTrue(recs.stream().anyMatch(r -> AttemptEmitter.TASK_DICTATE.equals(r.attributes.get("moqui.attempt.task"))
                    && AttemptEmitter.OUTCOME_OK.equals(r.attributes.get("moqui.attempt.outcome"))), "dictate ok");
            assertTrue(recs.stream().anyMatch(r -> AttemptEmitter.TASK_DICTATE.equals(r.attributes.get("moqui.attempt.task"))
                    && "model_error".equals(r.attributes.get("moqui.attempt.reason"))), "dictate model_error");
            assertTrue(recs.stream().anyMatch(r -> AttemptEmitter.TASK_DICTATE.equals(r.attributes.get("moqui.attempt.task"))
                    && "permission_error".equals(r.attributes.get("moqui.attempt.reason"))), "dictate permission_error");
            assertTrue(recs.stream().anyMatch(r -> AttemptEmitter.TASK_DICTATE.equals(r.attributes.get("moqui.attempt.task"))
                    && "cancel".equals(r.attributes.get("moqui.attempt.reason"))), "dictate cancel");
            assertTrue(recs.stream().anyMatch(r -> AttemptEmitter.EVENT_SEARCH.equals(r.name)
                    && "emoji".equals(r.attributes.get("moqui.search.scope"))
                    && "0".equals(r.attributes.get("moqui.search.results"))), "emoji search zero bucket");
            assertTrue(recs.stream().anyMatch(r -> AttemptEmitter.EVENT_SEARCH.equals(r.name)
                    && "emoji".equals(r.attributes.get("moqui.search.scope"))
                    && "2-10".equals(r.attributes.get("moqui.search.results"))), "emoji search 2-10 bucket");
            assertTrue(recs.stream().anyMatch(r -> AttemptEmitter.TASK_FIND_EMOJI.equals(r.attributes.get("moqui.attempt.task"))
                    && AttemptEmitter.OUTCOME_OK.equals(r.attributes.get("moqui.attempt.outcome"))), "emoji pick ok");
        });

        // 6. Level gating (ERROR admits failed, drops ok/undo/search) + bounded queue <= 512 + safeCode privacy guard
        check("level_gating_bounded_queue_and_privacy_guard", () -> {
            AttemptEmitter.setLevel(AttemptEmitter.Level.ERROR);
            AttemptEmitter.start(AttemptEmitter.TASK_GET_VOICE_MODEL);
            AttemptEmitter.end(AttemptEmitter.TASK_GET_VOICE_MODEL, AttemptEmitter.OUTCOME_FAILED, "timeout");
            AttemptEmitter.start(AttemptEmitter.TASK_TYPE_WORD);
            AttemptEmitter.end(AttemptEmitter.TASK_TYPE_WORD, AttemptEmitter.OUTCOME_OK);
            AttemptEmitter.undo(AttemptEmitter.UNDO_AUTOCORRECT);
            AttemptEmitter.search("emoji", 0, false);
            List<AttemptEmitter.Record> errorOnly = AttemptEmitter.drain();
            assertEq(1, errorOnly.size(), "ERROR level must emit only failed attempt");
            assertEq("timeout", errorOnly.get(0).attributes.get("moqui.attempt.reason"), "timeout reason");

            // Bounded queue <= 512
            AttemptEmitter.setLevel(AttemptEmitter.Level.INTERACTION);
            for (int i = 0; i < 650; i++) {
                AttemptEmitter.undo(AttemptEmitter.UNDO_AUTOCORRECT);
            }
            assertEq(AttemptEmitter.MAX_QUEUE, AttemptEmitter.snapshot().size(), "queue must be bounded at 512");

            // Turning OFF clears queue
            AttemptEmitter.setLevel(AttemptEmitter.Level.OFF);
            assertEq(0, AttemptEmitter.snapshot().size(), "switching to OFF must clear queue");

            // safeCode rejects PII / free text
            assertEq(null, AttemptEmitter.safeCode("typed two words"), "spaces rejected");
            assertEq(null, AttemptEmitter.safeCode("alice@example.com"), "email rejected");
            assertEq(null, AttemptEmitter.safeCode("5551234567"), "phone digits rejected");
            assertEq(null, AttemptEmitter.safeCode("a".repeat(65)), ">64 chars rejected");
            assertEq("network.unmetered", AttemptEmitter.safeCode("network.unmetered"), "valid code accepted");
        });

        // 7. Source wiring check across all 4 production source files
        check("production_source_hooks_present", () -> {
            try {
                String inputLogic = Files.readString(Path.of(srcDir, "java/src/org/futo/inputmethod/latin/inputlogic/InputLogic.java"));
                String recognizer = Files.readString(Path.of(srcDir, "voiceinput-shared/src/main/java/org/futo/voiceinput/shared/RecognizerView.kt"));
                String modelJob = Files.readString(Path.of(srcDir, "voiceinput-shared/src/main/java/org/moqui/models/ModelJob.java"));
                String emoji = Files.readString(Path.of(srcDir, "java/src/org/futo/inputmethod/latin/uix/actions/EmojiAction.kt"));
                assertTrue(inputLogic.contains("AttemptEmitter.TASK_TYPE_WORD"), "InputLogic type word hook");
                assertTrue(inputLogic.contains("AttemptEmitter.TASK_SWIPE_WORD"), "InputLogic swipe hook");
                assertTrue(inputLogic.contains("AttemptEmitter.UNDO_AUTOCORRECT"), "InputLogic autocorrect undo hook");
                assertTrue(inputLogic.contains("AttemptEmitter.UNDO_SWIPE"), "InputLogic swipe undo hook");
                assertTrue(recognizer.contains("AttemptEmitter.onDictateStart"), "RecognizerView start hook");
                assertTrue(recognizer.contains("AttemptEmitter.onDictatePermissionError"), "RecognizerView permission_error hook");
                assertTrue(recognizer.contains("AttemptEmitter.onDictateModelError"), "RecognizerView model_error hook");
                assertTrue(recognizer.contains("AttemptEmitter.onDictateCancelled"), "RecognizerView cancel hook");
                assertTrue(modelJob.contains("network.unmetered"), "ModelJob network.unmetered hook");
                assertTrue(emoji.contains("AttemptEmitter.onEmojiSearchResults"), "EmojiAction search hook");
                assertTrue(emoji.contains("AttemptEmitter.onEmojiPicked"), "EmojiAction pick hook");
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        });

        System.out.println("# telemetry: " + passed + " passed, " + failed + " failed");
        System.exit(failed > 0 ? 1 : 0);
    }
}
