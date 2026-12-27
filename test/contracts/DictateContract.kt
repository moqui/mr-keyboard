// Contract cdv0b (story Dictate, activities avspk and avstp): the released streaming recognizer, transcribe() of
// StreamingVoice.kt with the pinned voice files, on the fixed corpus test/contracts/voice.
//
// Audio goes in 100 ms frames of 1600 samples, as AudioRecognizer reads the microphone. A frame counter gives each
// draft its audio position, so latency is in milliseconds of audio, not wall-clock time. Compute time on a phone is a
// phone measure (see the scenario).
//
// Baseline: release 1.0.18 (android.patch at upstream.rev), sherpa-onnx 2.0.4, host linux-x64, measured on 2026-12-19:
//   word error rate 0.0244 (2 errors in 82 words: v06 "frame" for "phrase", v09 "end" for "send") · first draft at
//   most 1288 ms of audio after speech starts (v09) · deleted words 0 · inserted words 0 · words that show only after
//   Stop: at most 3 (v09, which ends at its last word; 0 in the others)
// Two runs gave the same numbers. Limits = baseline plus the stated tolerance (lower is better for each measure).
// The scenario target "first draft within 1 second of speech" is not met in audio time by the release: it runs as
// an expected failure (the model's lookahead, not the phone's speed, sets this lag).
package contracts

import android.content.Context
import fake.Device
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import kotlin.system.exitProcess
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.futo.voiceinput.shared.transcribe
import org.moqui.models.ModelJob

object Limits {
    const val WER = 0.0244 + 0.03              // tolerance: 3 points of word error rate
    const val FIRST_DRAFT_MS = 1288 + 300      // tolerance: 300 ms (3 frames)
    const val SCENARIO_FIRST_DRAFT_MS = 1000   // the scenario target, an expected failure in release 1.0.18
    const val DELETED = 0                      // no tolerance: no word may be lost
    const val INSERTED = 0                     // no tolerance: no word may be written twice
    const val AFTER_STOP = 3 + 1               // tolerance: 1 word
}

class Recording(val file: String, val words: List<String>)

class Result(val text: String, val firstDraftMs: Int, val afterStop: Int, val sub: Int, val del: Int, val ins: Int)

fun words(text: String) = text.lowercase().replace(Regex("[^a-z0-9' ]"), " ").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }

fun pcm(file: File): ShortArray {
    val bytes = Files.readAllBytes(file.toPath())
    // Plain 44-byte PCM header from make-corpus.sh: 16 kHz, mono, 16-bit.
    val data = ByteBuffer.wrap(bytes, 44, bytes.size - 44).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
    return ShortArray(data.remaining()).also { data.get(it) }
}

/** Substitutions, deletions and insertions of the hypothesis against the reference (Levenshtein on words). */
fun align(ref: List<String>, hyp: List<String>): Triple<Int, Int, Int> {
    data class Cell(val cost: Int, val sub: Int, val del: Int, val ins: Int)
    val d = Array(ref.size + 1) { i -> Array(hyp.size + 1) { j -> Cell(i + j, 0, i, j) } }
    for (i in 1..ref.size) for (j in 1..hyp.size) {
        val same = ref[i - 1] == hyp[j - 1]
        val options = listOf(
            d[i - 1][j - 1].let { if (same) it else Cell(it.cost + 1, it.sub + 1, it.del, it.ins) },
            d[i - 1][j].let { Cell(it.cost + 1, it.sub, it.del + 1, it.ins) },
            d[i][j - 1].let { Cell(it.cost + 1, it.sub, it.del, it.ins + 1) })
        d[i][j] = options.minByOrNull { it.cost }!!
    }
    val c = d[ref.size][hyp.size]
    return Triple(c.sub, c.del, c.ins)
}

fun run(context: Context, samples: ShortArray, ref: List<String>): Result = runBlocking {
    val frames = Channel<FloatArray>()
    var received = 0
    val drafts = mutableListOf<Pair<Int, String>>()
    val total = (samples.size + 1599) / 1600
    launch {
        for (start in samples.indices step 1600) {
            val count = minOf(1600, samples.size - start)
            frames.send(FloatArray(count) { samples[start + it].toFloat() / Short.MAX_VALUE })
            received++
        }
        frames.close()
    }
    val text = transcribe(context, frames) { draft -> drafts += received to draft }
    val onset = samples.indexOfFirst { Math.abs(it.toInt()) > 300 }
    val first = drafts.firstOrNull()?.first ?: Int.MAX_VALUE
    // Words still missing from the last draft shown before the last frame: they show only at Stop.
    val shownBeforeStop = drafts.lastOrNull { it.first < total }?.let { words(it.second).size } ?: 0
    val (sub, del, ins) = align(ref, words(text))
    Result(text, if (first == Int.MAX_VALUE) Int.MAX_VALUE else first * 100 - onset / 16,
        words(text).size - shownBeforeStop, sub, del, ins)
}

fun main(args: Array<String>) {
    val corpus = File(args[0])
    val models = File(args[1])
    val tokens = File(args[2])
    val modelsTxt = File(args[3])
    // A phone with the three voice files saved, as ModelJob leaves them.
    val device = Device(Files.createTempDirectory("voice-phone").toFile())
    for (name in listOf("encoder.int8.onnx", "decoder.int8.onnx", "joiner.int8.onnx")) {
        val target = File(device.noBackup, "models-v1/voice/$name")
        target.parentFile.mkdirs()
        Files.createSymbolicLink(target.toPath(), File(models, "voice/$name").absoluteFile.toPath())
    }
    device.assets["models.txt"] = modelsTxt.readBytes()
    device.assets["voice/tokens.txt"] = tokens.readBytes()
    val context = Context(device)
    ModelJob.schedule(context)
    val io = ModelJob::class.java.getDeclaredField("IO").apply { isAccessible = true }.get(null) as java.util.concurrent.ExecutorService
    io.submit {}.get()
    check(ModelJob.ready("voice/")) { "voice files not found in $models" }

    val recordings = File(corpus, "corpus.txt").readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map {
        val (file, _, text) = it.split("|").map(String::trim)
        Recording(file, words(text.replace("/", " ")))
    }
    var refWords = 0; var errors = 0; var maxFirst = 0; var deleted = 0; var inserted = 0; var maxAfterStop = 0
    for (r in recordings) {
        val result = run(context, pcm(File(corpus, r.file)), r.words)
        refWords += r.words.size
        errors += result.sub + result.del + result.ins
        deleted += result.del; inserted += result.ins
        maxFirst = maxOf(maxFirst, result.firstDraftMs)
        maxAfterStop = maxOf(maxAfterStop, result.afterStop)
        println("    ${r.file}: \"${result.text}\" first draft ${result.firstDraftMs} ms, after Stop ${result.afterStop} words, " +
            "sub ${result.sub} del ${result.del} ins ${result.ins}")
    }
    val wer = errors.toDouble() / refWords
    println("    measured: word error rate %.4f (%d errors in %d words), first draft at most %d ms, deleted %d, inserted %d, after Stop at most %d words"
        .format(wer, errors, refWords, maxFirst, deleted, inserted, maxAfterStop))
    var failed = 0
    fun step(title: String, ok: Boolean) { println((if (ok) "ok" else "not ok") + " DictateContract $title"); if (!ok) failed++ }
    step("cdv0b word error rate %.4f is at most %.4f".format(wer, Limits.WER), wer <= Limits.WER)
    step("cdv0b first draft at most $maxFirst ms after speech starts (limit ${Limits.FIRST_DRAFT_MS} ms)", maxFirst <= Limits.FIRST_DRAFT_MS)
    val knownLag = maxFirst > Limits.SCENARIO_FIRST_DRAFT_MS
    if (knownLag) println("    expected failure cdv0b (first draft later than 1 s of speech in release 1.0.18): $maxFirst ms")
    step("cdv0b first draft within ${Limits.SCENARIO_FIRST_DRAFT_MS} ms of speech is still an expected failure" +
        if (knownLag) "" else " (now passes: the known lag is fixed; remove the expected failure)", knownLag)
    step("cdv0b no word lost: $deleted deleted (limit ${Limits.DELETED})", deleted <= Limits.DELETED)
    step("cdv0b no word written twice: $inserted inserted (limit ${Limits.INSERTED})", inserted <= Limits.INSERTED)
    step("cdv0b at most $maxAfterStop words show only after Stop (limit ${Limits.AFTER_STOP})", maxAfterStop <= Limits.AFTER_STOP)
    exitProcess(if (failed == 0) 0 else 1)
}
