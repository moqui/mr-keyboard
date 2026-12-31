import org.futo.inputmethod.latin.*
import org.futo.inputmethod.latin.uix.settings.isTypedSwearWord
import org.futo.inputmethod.latin.utils.BinaryDictionaryUtils
import org.futo.inputmethod.latin.xlm.*
import org.futo.inputmethod.latin.xlm.TypingCorrection.DictCandidate
import org.futo.inputmethod.latin.xlm.TypingCorrection.DictionaryLookup
import org.futo.inputmethod.latin.xlm.TypingCorrection.LmCandidate
import java.io.File
import kotlin.system.exitProcess

// Cases are tab separated: ok|typo, words before, typed, intended. A dump adds the model and dictionary candidates.
private fun points(s: String) = s.codePoints().toArray()
private const val ITEM = '\u0002'
private const val PART = '\u0001'
private fun items(s: String) = s.split(ITEM).filter { it.isNotEmpty() }.map { it.split(PART) }

private class Dict(val handle: Long) : DictionaryLookup {
    override fun wordFrequency(word: String) = BinaryDictionary.getProbabilityNative(handle, points(word))
    override fun maxExactFrequency(word: String) = BinaryDictionary.getMaxProbabilityOfExactMatchesNative(handle, points(word))
    override fun normalizedScore(typed: String, candidate: String, dictScore: Int) =
        BinaryDictionaryUtils.calcNormalizedScoreNative(points(typed), points(candidate), dictScore)
}

/** Slow: about 8 cases a second. Runs the native engine once for each case. */
private fun dump(raw: String, size: Long, dict: Dict, cases: File, out: File) {
    val session = DicTraverseSession.setDicTraverseSessionNative("en_US", size)
    val lm = LanguageModel()
    val state = lm.openNative("$raw/ml4_q6_k.gguf")
    val keys = Candidates.KeyboardModel()
    out.printWriter().use { o -> cases.forEachLine { line ->
        val (_, before, typed) = line.split('\t')
        val x = keys.coordsX(typed)
        val y = keys.coordsY(typed)
        val fromLm = Candidates.queryLMRaw(lm, state, keys.proximityHandle, before, typed, x, y)
            .joinToString("") { "${it.word}$PART${it.lmProb}$ITEM" }
        val fromDict = Candidates.queryDict(dict.handle, session, keys.proximityHandle, before, typed, x, y)
            .joinToString("") { "${it.word}$PART${it.score}$PART${it.flags}$ITEM" }
        o.println("$line\t$fromLm\t$fromDict")
    } }
}

private fun score(dict: Dict, dump: File) {
    var typos = 0; var fixed = 0; var wrong = 0; var words = 0; var broken = 0
    dump.forEachLine { line ->
        val c = line.split('\t')
        val typed = c[2]
        val model = items(c[4]).map { LmCandidate(it[0], it[1].toFloat()) }
        val found = items(c[5]).filter { it[0] != typed }.map { val kind = it[2].toInt()
            DictCandidate(it[0], it[1].toInt(), kind and 255 == 3, kind and 255 == 7, kind and 0x10000000 != 0) }
        val r = TypingCorrection.fuse(typed, found, model, dict, true)
        val result = if (r.willAutoCorrect) r.ranked[0].word else typed
        System.getenv("ALL")?.let { println("all\t${c[1]}\t$typed\t$result") }
        val changed = !result.equals(typed, true)
        if (c[0] == "ok") { words++; if (changed) { broken++; if (System.getenv("LIST") != null) println("broken\t$typed\t$result\t${c[1]}") } }
        else { typos++; if (result.equals(c[3], true)) fixed++ else { if (changed) wrong++; if (System.getenv("LIST") != null) println("missed\t$typed\t$result\t${c[3]}\t${c[1]}") } }
    }
    val f = 100.0 * fixed / typos.coerceAtLeast(1)
    val b = 100.0 * broken / words.coerceAtLeast(1)
    println("typos %d fixed %.2f%% wrong word %.2f%% | correct words %d broken %.2f%%"
        .format(typos, f, 100.0 * wrong / typos.coerceAtLeast(1), words, b))
    // The unmodified upstream engine on the same test cases. A release must beat it.
    if (System.getenv("GATE") != null && (f <= 51.51 || b >= 0.24)) { println("not ok: worse than upstream"); exitProcess(1) }
}

/** Every option of every case with its evidence, for train.py. The first option keeps the typed word. */
private fun features(dict: Dict, dump: File, out: File) = out.printWriter().use { o -> dump.forEachLine { line ->
    val c = line.split('\t')
    val typed = c[2]
    val lower = typed.lowercase()
    if (typed.length < 2 || isTypedSwearWord(lower) || TypingCorrection.unambiguousContraction(typed) != null) return@forEachLine
    val lm = LinkedHashMap<String, Pair<String, Float>>()
    for ((w, p) in items(c[4])) {
        if ('-' in w && '-' !in typed && dict.wordFrequency(w) <= 0) continue
        val k = w.lowercase()
        lm[k] = (lm[k]?.first ?: w) to ((lm[k]?.second ?: 0f) + p.toFloat())
    }
    val found = items(c[5]).filter { it[2].toInt() and 255 != 7 && !(' ' in it[0] && it[1].toInt() < 0) }
        .sortedByDescending { it[1].toInt() }.distinctBy { it[0].lowercase() }.associateBy { it[0].lowercase() }
    val split = TypingCorrection.findTwoWordSplit(typed, dict)
    fun row(k: String, word: String) {
        val d = found[k]
        val list = d != null && d[2].toInt() and 255 == 3
        val norm = if (d == null || list || d[1].toInt() <= 0) 0f else minOf(1f, dict.normalizedScore(typed, d[0], d[1].toInt()))
        // A split is as common as its rarer half.
        val freq = (if (k == split?.lowercase()) word.split(' ') else listOf(word)).minOf {
            maxOf(dict.wordFrequency(it), dict.wordFrequency(it.lowercase()), dict.maxExactFrequency(it)) }
        o.println(listOf(k, lm[k]?.second ?: 0f, TypingCorrection.keyboardEditDistance(typed, word), freq, norm,
            if (list) 1 else 0, if (k == split?.lowercase()) 1 else 0).joinToString("\t"))
    }
    o.println("#\t${c[0]}\t$typed\t${c[3]}")
    row(lower, typed)
    for (k in (lm.keys + found.keys + listOfNotNull(split?.lowercase())) - lower) row(k, lm[k]?.first ?: found[k]?.get(0) ?: split!!)
} }

fun main(args: Array<String>) {
    System.load(args[0])
    val raw = args[1]
    val file = File("$raw/main_en.dict")
    val dict = Dict(BinaryDictionary.openNative(file.path, 0, file.length(), false))
    when (args[2]) {
        "dump" -> dump(raw, file.length(), dict, File(args[3]), File(args[4]))
        "score" -> score(dict, File(args[3]))
        "features" -> features(dict, File(args[3]), File(args[4]))
    }
}
