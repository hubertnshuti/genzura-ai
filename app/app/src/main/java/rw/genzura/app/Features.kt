package rw.genzura.app

import kotlin.math.ln
import kotlin.math.max

/**
 * Kotlin copy of extract_features() from notebooks/01_data_preparation.ipynb (also in model/features.py).
 * It must produce exactly the same 17 numbers, in the same order, as the Python version.
 */
object Features {

    val SUSPICIOUS_WORDS = listOf(
        "login", "signin", "verify", "secure", "account", "update",
        "bank", "confirm", "password", "wallet", "free", "bonus",
        "gift", "prize", "reward", "claim", "promo", "support",
        "billing", "recover"
    )

    val FREE_HOSTS = listOf(
        "firebaseapp.com", "web.app", "repl.co", "surge.sh", "workers.dev",
        "pages.dev", "godaddysites.com", "weebly.com", "wixsite.com",
        "000webhostapp.com", "glitch.me", "netlify.app", "vercel.app",
        "github.io", "blogspot.com", "herokuapp.com", "webflow.io",
        "ipfs.io", "cloudflare-ipfs.com", "infura-ipfs.io", "dweb.link"
    )

    val RISKY_TLDS = listOf(
        "tk", "ml", "ga", "cf", "gq", "top", "xyz", "site", "online", "link",
        "club", "icu", "buzz", "live", "shop", "info", "work", "click",
        "rest", "cfd", "sbs", "cyou", "fun", "monster"
    )

    val TRUSTED_ENDINGS = listOf("gov", "edu", "mil", "ac")

    val FEATURE_NAMES = listOf(
        "host_length", "num_dots", "num_hyphens", "num_digits",
        "digit_ratio", "letter_ratio", "vowel_ratio", "num_subdomains",
        "tld_length", "longest_label", "max_consonant_run", "entropy",
        "is_ip", "suspicious_words", "is_free_hosting", "risky_tld",
        "trusted_tld"
    )

    /** Return the host name of a link, for example "mtn.co.rw". */
    fun getHost(url: String): String {
        var text = url.trim().lowercase()
        if (text.contains("://")) {
            text = text.substringAfter("://")
        }
        // the host ends at the first '/', '?' or '#'
        var end = text.length
        for (sign in listOf("/", "?", "#")) {
            val position = text.indexOf(sign)
            if (position != -1 && position < end) {
                end = position
            }
        }
        var host = text.substring(0, end)
        host = host.substringAfterLast("@")      // 'real.com@fake.com' really goes to fake.com
        host = host.substringBefore(":")         // remove a port number like ':8080'
        host = host.trim('.')
        if (host.startsWith("www.")) {
            host = host.substring(4)
        }
        return host
    }

    /** Turn one link into the 17 numbers the model expects. */
    fun extract(url: String): DoubleArray {
        val host = getHost(url)
        val length = max(host.length, 1).toDouble()
        val parts = host.split(".")
        val tld = if (parts.size > 1) parts.last() else ""

        val letters = host.count { it in 'a'..'z' }
        val digits = host.count { it in '0'..'9' }
        val vowels = host.count { it in "aeiou" }

        var mainParts = 2
        if (parts.size >= 3 && tld.length == 2 &&
            parts[parts.size - 2] in listOf("co", "com", "org", "net", "gov", "ac", "edu")
        ) {
            mainParts = 3
        }
        val numSubdomains = max(0, parts.size - mainParts)

        var maxRun = 0
        var run = 0
        for (c in host) {
            if (c in 'a'..'z' && c !in "aeiou") {
                run += 1
                maxRun = max(maxRun, run)
            } else {
                run = 0
            }
        }

        var entropy = 0.0
        for (c in host.toSet().sorted()) {
            val p = host.count { it == c } / length
            entropy -= p * (ln(p) / ln(2.0))
        }

        val isIp = if (parts.size == 4 && parts.all { p -> p.isNotEmpty() && p.all { it in '0'..'9' } }) 1 else 0
        val suspicious = SUSPICIOUS_WORDS.count { host.contains(it) }
        val isFreeHosting = if (FREE_HOSTS.any { host == it || host.endsWith(".$it") }) 1 else 0
        val riskyTld = if (tld in RISKY_TLDS) 1 else 0
        val trustedTld = if (tld in TRUSTED_ENDINGS || (parts.size >= 3 && parts[parts.size - 2] in TRUSTED_ENDINGS)) 1 else 0

        return doubleArrayOf(
            host.length.toDouble(), host.count { it == '.' }.toDouble(), host.count { it == '-' }.toDouble(),
            digits.toDouble(), digits / length, letters / length, vowels / length, numSubdomains.toDouble(),
            tld.length.toDouble(), parts.maxOf { it.length }.toDouble(), maxRun.toDouble(), entropy,
            isIp.toDouble(), suspicious.toDouble(), isFreeHosting.toDouble(), riskyTld.toDouble(),
            trustedTld.toDouble()
        )
    }
}
