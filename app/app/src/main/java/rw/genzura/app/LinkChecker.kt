package rw.genzura.app

import android.content.Context

/** The answer for one link. */
data class CheckResult(
    val url: String,
    val host: String,
    val risk: Double,          // 0.0 to 1.0
    val verdict: Verdict,
    val reasons: List<String>,
    val time: Long = System.currentTimeMillis(),
    val source: String = "Manual"
) {
    val isScam: Boolean get() = verdict == Verdict.SCAM
    val riskPercent: Int get() = Math.round(risk * 100).toInt().coerceIn(1, 99)
}

/** Loads the engine from the app's files once and runs it fully on the phone. */
object LinkChecker {
    @Volatile private var engine: Engine? = null

    private fun engine(context: Context): Engine = engine ?: synchronized(this) {
        engine ?: context.applicationContext.also { Lang.load(it) }.assets.let { files ->
            fun lines(name: String) = files.open(name).bufferedReader().use { it.readLines() }.asSequence()
            Engine(Suffixes(lines("suffixes.txt")), files.open("name_model.bin").use { NameModel(it) }, lines("official.tsv"), lines("known.txt"))
        }.also { engine = it }
    }

    /** Null when the text is not a web link, for example "document.pdf". */
    fun check(context: Context, text: String, source: String = "Manual"): CheckResult? {
        val e = engine(context)
        val link = text.trim().takeIf { e.isLink(it) } ?: e.findLinks(text).firstOrNull() ?: return null
        val a = e.analyse(link)
        return CheckResult(link, a.host, a.risk, a.verdict, a.reasons, source = source)
    }

    fun findLinks(context: Context, text: String): List<String> = engine(context).findLinks(text)
}
