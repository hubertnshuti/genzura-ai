package rw.genzura.app

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.util.Patterns
import java.nio.FloatBuffer

/** The answer for one link. */
data class CheckResult(
    val url: String,
    val host: String,
    val risk: Double,          // 0.0 to 1.0, probability of phishing
    val reasons: List<String>,
    val time: Long = System.currentTimeMillis(),
    val source: String = "Manual"
) {
    val isScam: Boolean get() = risk >= LinkChecker.THRESHOLD
    val riskPercent: Int get() = Math.round(risk * 100).toInt()
}

/** Runs the trained model (assets/genzura_model.onnx) fully on the phone. */
object LinkChecker {
    /** Decision threshold chosen in notebook 2 (model/model_info.json): 35% risk or more = likely scam. */
    const val THRESHOLD = 0.35

    private var session: OrtSession? = null
    private val env: OrtEnvironment by lazy { OrtEnvironment.getEnvironment() }

    private fun session(context: Context): OrtSession {
        session?.let { return it }
        val bytes = context.applicationContext.assets.open("genzura_model.onnx").use { it.readBytes() }
        return env.createSession(bytes).also { session = it }
    }

    @Synchronized
    fun check(context: Context, url: String, source: String = "Manual"): CheckResult {
        val features = Features.extract(url)
        val input = FloatArray(features.size) { features[it].toFloat() }
        val tensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(input), longArrayOf(1, input.size.toLong()))
        val risk = tensor.use {
            session(context).run(mapOf("features" to it)).use { output ->
                @Suppress("UNCHECKED_CAST")
                val probabilities = output.get(1).value as Array<FloatArray>
                probabilities[0][1].toDouble()
            }
        }
        return CheckResult(url.trim(), Features.getHost(url), risk, reasons(features), source = source)
    }

    /** Short, plain-language clues taken from the feature values, shown under the result. */
    fun reasons(f: DoubleArray): List<String> {
        val list = mutableListOf<String>()
        if (f[12] == 1.0) list.add("Uses a number (IP address) instead of a website name.")
        if (f[14] == 1.0) list.add("Hosted on a free website builder, which scammers often use.")
        if (f[15] == 1.0) list.add("Its ending is often reported for abuse.")
        if (f[13] > 0) list.add("Contains words scammers like, such as login, verify, bonus or free.")
        if (f[7] >= 2) list.add("Has many parts in front of the main name.")
        if (f[2] >= 2) list.add("Has many hyphens in the name.")
        if (f[3] >= 4) list.add("Has many digits in the name.")
        if (f[0] >= 30) list.add("The website name is unusually long.")
        if (f[16] == 1.0) list.add("Official ending (gov, edu or ac) that only institutions can register.")
        return list
    }

    /** Find web links inside any text, e.g. a WhatsApp message. */
    fun findLinks(text: String): List<String> {
        val links = mutableListOf<String>()
        val matcher = Patterns.WEB_URL.matcher(text)
        while (matcher.find()) {
            val link = matcher.group()
            // skip plain e-mail addresses and very short matches
            val start = matcher.start()
            if (start > 0 && text[start - 1] == '@') continue
            if (link.contains(".") && link.length >= 4) links.add(link)
        }
        return links.distinct()
    }
}
