package rw.genzura.app

import java.io.InputStream
import java.net.IDN
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** The four answers Genzura can give. */
enum class Verdict { OFFICIAL, SAFE, CAUTION, SCAM }

/** What the engine found out about one link. */
data class Analysis(val host: String, val risk: Double, val verdict: Verdict, val reasons: List<String>)

/** Official website endings (Public Suffix List), used to tell real websites from ordinary text. */
class Suffixes(lines: Sequence<String>) {
    private val icann = HashSet<String>()
    private val private = HashSet<String>()

    init {
        var target = icann
        for (line in lines) when {
            line == "#private" -> target = private
            line.isNotBlank() -> target.add(line)
        }
    }

    private fun length(parts: List<String>, rules: List<Set<String>>): Int {
        var best = 0
        for (i in parts.indices) {
            val size = parts.size - i
            val name = parts.subList(i, parts.size).joinToString(".")
            if (rules.any { "!$name" in it }) return size - 1
            val wild = if (i + 1 < parts.size) "*." + parts.subList(i + 1, parts.size).joinToString(".") else null
            if (rules.any { name in it || (wild != null && wild in it) }) best = max(best, size)
        }
        return best
    }

    /** True when the name ends with a real website ending and has something in front of it. */
    fun isWebsite(host: String): Boolean {
        val parts = host.split(".")
        val n = length(parts, listOf(icann))
        return n > 0 && parts.size > n
    }

    /** The name someone registered: "momo.mtn.co.rw" gives "mtn.co.rw". */
    fun registered(host: String): String {
        val parts = host.split(".")
        return parts.takeLast(max(1, length(parts, listOf(icann))) + 1).joinToString(".")
    }

    /** True for names on services where anybody can open a page, e.g. "shop.weebly.com". */
    fun isSharedHosting(host: String): Boolean {
        val parts = host.split(".")
        return length(parts, listOf(icann, private)) > max(1, length(parts, listOf(icann)))
    }
}

/** Website-name model: hashed letter pieces (2 to 5 letters) with one weight each. Same maths as training/train_v2.py. */
class NameModel(input: InputStream) {
    private val weights: ByteArray
    private val scale: Float
    private val bias: Float
    private val a: Float
    private val b: Float
    private val longest: Int

    init {
        val buffer = ByteBuffer.wrap(input.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        require(buffer.int == 0x325A4E47) { "not a Genzura model" }
        val size = buffer.int
        longest = buffer.int
        scale = buffer.float; bias = buffer.float; a = buffer.float; b = buffer.float
        weights = ByteArray(size).also { buffer.get(it) }
    }

    /** Raw score, before scaling. */
    fun score(host: String): Double {
        val text = "^$host$"
        val seen = HashSet<Int>()
        for (n in 2..longest) for (i in 0..text.length - n) {
            val h = murmur3(text.substring(i, i + n).toByteArray(Charsets.UTF_8))
            seen.add((abs(h.toLong()) % weights.size).toInt())
        }
        if (seen.isEmpty()) return bias.toDouble()
        var sum = 0.0
        for (i in seen) sum += weights[i] * scale.toDouble()
        return bias + sum / sqrt(seen.size.toDouble())
    }

    /** Risk from 0 to 1, scaled so that 0.60 is the warning level chosen on validation data. */
    fun risk(host: String): Double = 1 / (1 + exp(-(a * score(host) + b)))

    companion object {
        /** MurmurHash3, 32 bits, seed 0 (the hash used by scikit-learn). */
        fun murmur3(data: ByteArray): Int {
            val c1 = -0x3361d2af
            val c2 = 0x1b873593
            var h = 0
            val blocks = data.size / 4
            for (i in 0 until blocks) {
                var k = (data[i * 4].toInt() and 0xff) or ((data[i * 4 + 1].toInt() and 0xff) shl 8) or
                    ((data[i * 4 + 2].toInt() and 0xff) shl 16) or (data[i * 4 + 3].toInt() shl 24)
                k *= c1; k = k.rotateLeft(15); k *= c2
                h = h xor k; h = h.rotateLeft(13); h = h * 5 - 0x19ab949c
            }
            var k = 0
            val tail = blocks * 4
            if (data.size and 3 == 3) k = k xor ((data[tail + 2].toInt() and 0xff) shl 16)
            if (data.size and 3 >= 2) k = k xor ((data[tail + 1].toInt() and 0xff) shl 8)
            if (data.size and 3 >= 1) {
                k = k xor (data[tail].toInt() and 0xff)
                k *= c1; k = k.rotateLeft(15); k *= c2; h = h xor k
            }
            h = h xor data.size
            h = h xor (h ushr 16); h *= -0x7a143595; h = h xor (h ushr 13); h *= -0x3d4d51cb
            return h xor (h ushr 16)
        }
    }
}

/**
 * Genzura's link engine. It runs fully on the phone and has no Android code, so every rule can be unit tested.
 * Order: is it a link at all, is it official, does it copy a known brand, can its real address be seen, what does the model say.
 */
class Engine(
    private val suffixes: Suffixes,
    private val model: NameModel,
    official: Sequence<String>,   // "host<TAB>name"
    known: Sequence<String>       // popular registered names
) {
    private val official: Map<String, String> =
        official.filter { it.contains('\t') }.associate { it.substringBefore('\t') to it.substringAfter('\t').trim() }
    private val known: Set<String> = known.map { it.trim() }.filter { it.isNotEmpty() }.toHashSet()

    // ---------- finding links in text ----------

    /** All real links in a message. File names, e-mail addresses and ordinary words are ignored. */
    fun findLinks(text: String): List<String> {
        val links = LinkedHashSet<String>()
        for (m in LINK.findAll(text)) {
            val before = if (m.range.first > 0) text[m.range.first - 1] else ' '
            if (before == '@' || before.isLetterOrDigit() || before == '.' || before == '/' || before == '_') continue
            val link = m.value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}', '"', '\'', '*', '_', '~', '>', '»', '”', '’')
            val end = m.range.first + link.length
            if (end < text.length && text[end] == '@' ) continue
            if (isLink(link)) links.add(link)
        }
        return links.toList()
    }

    /** True when the text is a web address that a phone would open. */
    fun isLink(link: String): Boolean {
        val text = link.trim()
        if (text.isEmpty() || text.any { it.isWhitespace() }) return false
        val scheme = text.substringBefore("://", "").lowercase()
        if (text.contains("://") && scheme != "http" && scheme != "https") return false
        val host = hostOf(text)
        if (isIp(host)) return scheme.isNotEmpty() || host.split(".").size == 4 && text.contains("/")
        if (host.length > 253 || host.split(".").any { it.isEmpty() || it.length > 63 }) return false
        if (!suffixes.isWebsite(host)) return false
        val bare = scheme.isEmpty() && !text.lowercase().startsWith("www.")
        if (bare) {
            if (text.contains("@") && !text.contains("/")) return false               // e-mail address
            val name = text.substringBefore("/").substringBefore("?")
            val ending = name.substringAfterLast(".")
            if (!text.contains("/") && ending.lowercase() in FILE_ENDINGS) return false   // photos.zip, notes.md
            val first = name.substringBefore(".")
            if (name.count { it == '.' } == 1 && ending.first().isUpperCase() && first != first.uppercase()) return false  // "Yego.Is"
        }
        return true
    }

    /** The website a link really opens, in plain ASCII form. */
    fun hostOf(link: String): String {
        var text = link.trim().replace('\\', '/')
        if (text.contains("://")) text = text.substringAfter("://")
        text = text.takeWhile { it != '/' && it != '?' && it != '#' }.substringAfterLast("@").substringBefore(":").trim('.').lowercase()
        text = text.replace('。', '.').replace('．', '.')
        if (text.any { it.code > 127 }) text = try { IDN.toASCII(text, IDN.ALLOW_UNASSIGNED).lowercase() } catch (e: Exception) { text }
        return text.removePrefix("www.")
    }

    // ---------- judging one link ----------

    fun analyse(link: String): Analysis {
        val host = hostOf(link)
        val lower = link.trim().lowercase()
        val afterHost = lower.substringAfter("://").dropWhile { it != '/' && it != '?' && it != '#' }
        val reasons = mutableListOf<String>()

        if (isIp(host)) {
            if (isPrivateIp(host)) return Analysis(host, 0.3, Verdict.CAUTION, listOf(t("This address belongs to a local network, not to a public website.", "Iyi aderesi ni iyo mu rusobe rw'imbere, si urubuga rusange.")))
            return Analysis(host, 0.95, Verdict.SCAM, listOf(t("Uses a number (IP address) instead of a website name. Real services use names.", "Ikoresha imibare (aderesi ya IP) aho gukoresha izina ry'urubuga. Serivisi nyakuri zikoresha amazina.")))
        }

        val officialName = officialName(host)
        if (officialName != null) return Analysis(host, 0.01, Verdict.OFFICIAL, listOf(t("Official website: $officialName.", "Urubuga nyakuri rwa: $officialName.")))
        if (RESTRICTED.any { host == it || host.endsWith(".$it") })
            return Analysis(host, 0.04, Verdict.SAFE, host.split(".").takeLast(2).joinToString(".").let { listOf(t("Its ending (.$it) is reserved for Rwandan public or academic institutions.", "Impera yayo (.$it) yagenewe inzego za Leta n'amashuri makuru byo mu Rwanda.")) })

        val registered = suffixes.registered(host)
        val service = SERVICES.any { host == it || host.endsWith(".$it") }
        val platform = service || suffixes.isSharedHosting(host) || FREE_SITES.any { host.endsWith(".$it") }
        val short = registered in SHORT_LINKS || host in SHORT_LINKS
        var risk = model.risk(host)
        val modelSaysScam = risk >= SCAM_AT

        // 1. Copies of known brands
        val shown = if (host.contains("xn--")) IDN.toUnicode(host) else host
        val folded = fold(shown)
        // Well-known names such as microsoftonline.com belong to the brand itself or to a trusted company.
        val brand = if (short || (registered in known && !platform)) null else copiedBrand(folded, registered)
        val brandInPath = if (brand == null && platform) copiedBrand(fold(afterHost).replace('/', '-'), registered) else null
        val lure = BAIT.any { it in tokens(folded) || (it.length >= 5 && it in folded) }
        when {
            brand != null -> { risk = max(risk, 0.92); reasons.add(t("Uses the name $brand, but it is not an official $brand website.", "Ikoresha izina $brand, ariko si urubuga nyakuri rwa $brand.")) }
            brandInPath != null -> { risk = max(risk, 0.85); reasons.add(t("A page about $brandInPath on a free service where anybody can publish.", "Ni urupapuro ruvuga kuri $brandInPath ruri kuri serivisi y'ubuntu buri wese ashobora gukoresha.")) }
        }

        // 2. Tricks that hide the real website
        if (shown != host && shown.any { it.code > 127 } && mixesAlphabets(shown)) {
            risk = max(risk, 0.9); reasons.add(t("Mixes letters from different alphabets to look like another website.", "Ivanga inyuguti zo mu ndimi zitandukanye kugira ngo isa n'urundi rubuga."))
        }
        val authority = lower.substringAfter("://").takeWhile { it != '/' && it != '?' && it != '#' }
        if (authority.contains("@")) { risk = max(risk, 0.9); reasons.add(t("Shows one name first but really opens $host.", "Ibanza kwerekana irindi zina, ariko mu by'ukuri ifungura $host.")) }

        // 3. Popular websites are not judged by the shape of their name
        val popular = registered in known && !platform && !short
        if (popular && reasons.isEmpty()) return Analysis(host, min(risk, 0.05), Verdict.SAFE, listOf(t("A well-known website.", "Ni urubuga ruzwi cyane.")))

        if (afterHost.substringBefore('?').endsWith(".apk")) {
            risk = max(risk, 0.8); reasons.add(t("Downloads an app from outside the Play Store.", "Imanura porogaramu itavuye muri Play Store."))
        }

        // 4. Plain-language clues that support a warning
        if (platform) reasons.add(t("Hosted on a free service where anybody can publish a page.", "Iri kuri serivisi y'ubuntu aho buri wese ashobora gushyira urupapuro."))
        if (lure && (risk >= SCAM_AT || platform)) reasons.add(t("Contains words scammers like, such as login, verify, bonus or gift.", "Irimo amagambo abatekamutwe bakunda gukoresha, nka login, verify, bonus cyangwa gift."))
        if (platform && lure) risk = max(risk, 0.75)
        if (host.count { it == '-' } >= 3 && risk >= SCAM_AT) reasons.add(t("Has many hyphens in the name.", "Izina ryayo ririmo uturongo twinshi."))

        if (short && risk < 0.9 || short && brand == null)
            return Analysis(host, 0.4, Verdict.CAUTION, listOf(t("This is a short link. It hides the real website, so Genzura cannot see where it leads.", "Iyi ni linki ngufi. Ihisha urubuga nyakuri, ku buryo Genzura itabona aho ijya.")))
        if (service && reasons.size == 1)
            return Analysis(host, 0.3, Verdict.CAUTION, listOf(t("A genuine service, but anybody can publish a page or a form on it. Check who sent it.", "Ni serivisi nyakuri, ariko buri wese ashobora kuyishyiraho urupapuro cyangwa ifishi. Banza umenye uwayohereje.")))

        if (risk >= SCAM_AT) {
            if (modelSaysScam) reasons.add(t("The name looks like names used by known scam websites.", "Izina ryayo risa n'ay'imbuga zizwi z'abatekamutwe."))
            return Analysis(host, risk, Verdict.SCAM, reasons.distinct())
        }
        if (platform || risk >= CAUTION_AT) {
            if (reasons.isEmpty()) reasons.add(t("The name has some similarities with scam websites.", "Izina ryayo rifite ibyo rihuriyeho n'imbuga z'abatekamutwe."))
            return Analysis(host, risk, Verdict.CAUTION, reasons.distinct())
        }
        return Analysis(host, risk, Verdict.SAFE, listOf(t("Nothing suspicious was found in this website name.", "Nta kintu giteye amakenga cyabonetse mu izina ry'uru rubuga.")))
    }

    private fun officialName(host: String): String? {
        var name = host
        while (true) {
            official[name]?.let { return it }
            if (!name.contains('.')) return null
            name = name.substringAfter('.')
        }
    }

    /** The brand a name pretends to be, or null. */
    private fun copiedBrand(folded: String, registered: String): String? {
        val words = tokens(folded)
        val joined = folded.filter { it.isLetterOrDigit() }
        val lure = words.any { it in LURES } || LURES.any { it.length >= 5 && it in joined }
        val local = words.any { it in LOCAL } || "rwanda" in joined || "kigali" in joined
        for (b in BRANDS) {
            if (registered in known && registered.substringBefore('.') in b.domains) continue   // e.g. airtel.in; irembo.xyz is not known
            val strong = b.strong.any { it in joined }
            val weak = b.weak.any { it in words }
            if (strong || (weak && lure) || (b.weak.any { w -> w.length >= 4 && words.any { it != w && (it.startsWith(w) || it.endsWith(w)) } } && lure && (local || b.global))) return b.name
        }
        return null
    }

    private fun tokens(text: String) = text.split('.', '-', '_', '/', '?', '=', '&', '+', '%').filter { it.isNotEmpty() }

    companion object {
        /** Chosen on validation data so that few genuine websites are flagged (see training/README.md). */
        const val SCAM_AT = 0.60
        const val CAUTION_AT = 0.35

        private val LINK = Regex("(?:[a-zA-Z][a-zA-Z0-9+.-]{1,9}://)?(?:[\\p{L}\\p{N}._%+-]{1,64}(?::[^\\s@/]{0,40})?@)?[\\p{L}\\p{N}_](?:[\\p{L}\\p{N}_-]*[\\p{L}\\p{N}_])?(?:\\.[\\p{L}\\p{N}_](?:[\\p{L}\\p{N}_-]*[\\p{L}\\p{N}_])?)+\\.?(?::\\d{1,5})?(?:[/?#][^\\s<>\"]*)?")

        /** File endings that are also real website endings. pdf, docx, jpg and so on are not website endings at all. */
        private val FILE_ENDINGS = setOf("zip", "mov", "md", "py", "sh", "ps", "so", "rs", "pl", "cab", "bz", "cc", "mk", "ms", "pub", "app")

        /** Only Rwandan public and academic institutions can register these. */
        private val RESTRICTED = listOf("gov.rw", "ac.rw", "mil.rw")

        /** Genuine services on which anybody can publish a page, a form, a file or a group. */
        private val SERVICES = listOf(
            "docs.google.com", "drive.google.com", "sites.google.com", "forms.gle", "forms.office.com", "script.google.com",
            "chat.whatsapp.com", "wa.me", "t.me", "telegram.me", "dropbox.com", "mediafire.com", "mega.nz", "1drv.ms",
            "sharepoint.com", "typeform.com", "jotform.com", "linktr.ee", "wetransfer.com", "we.tl"
        )

        /** Free website builders: every customer gets a name of their own in front. */
        private val FREE_SITES = listOf(
            "canva.site", "notion.site", "ipfs.io", "surge.sh", "glitch.me", "webflow.io", "godaddysites.com", "weebly.com", "wixsite.com", "000webhostapp.com",
            "blogspot.com", "wordpress.com", "ngrok.io", "trycloudflare.com"
        )

        private val SHORT_LINKS = setOf(
            "bit.ly", "bitly.com", "tinyurl.com", "t.co", "goo.gl", "ow.ly", "is.gd", "v.gd", "cutt.ly", "rb.gy", "rebrand.ly", "shorturl.at",
            "t.ly", "tiny.cc", "buff.ly", "s.id", "short.gy", "shorturl.asia", "bl.ink", "lnkd.in", "soo.gd", "qr.ae", "adf.ly", "ouo.io",
            "urlz.fr", "clck.ru", "vk.cc", "u.to", "n9.cl", "acortar.link", "l.ead.me", "qrco.de", "me-qr.com", "tinyurl.is", "x.gd", "dub.sh", "2u.pw", "shrtco.de"
        )

        private val LOCAL = setOf("rw", "rwanda", "rwandan", "rwandais", "kigali", "kinyarwanda")

        private val LURES = setOf(
            "login", "signin", "logon", "verify", "verification", "secure", "security", "account", "update", "confirm", "password", "wallet",
            "free", "bonus", "gift", "prize", "reward", "rewards", "claim", "promo", "promotion", "support", "billing", "recover", "unlock", "win",
            "winner", "offer", "giveaway", "lottery", "loan", "loans", "airtime", "bundle", "bundles", "cash", "pay", "payment", "pin", "otp",
            "refund", "gold", "download", "apk", "online", "service", "services", "help", "bank", "money", "momo", "data", "token", "job", "jobs", "apply",
            "registration", "register", "grant", "subsidy", "impano", "igihembo", "tsindira", "watsindiye", "kwinjira", "injira",
            "emeza", "konti", "ijambobanga", "inguzanyo", "amafaranga", "akazi", "kwiyandikisha"
        )

        /** The clearest scam words: enough for a warning on a free website builder. */
        private val BAIT = setOf(
            "login", "signin", "logon", "verify", "verification", "secure", "account", "confirm", "password", "wallet", "bonus", "gift", "prize",
            "reward", "claim", "giveaway", "unlock", "recover", "billing", "refund", "airtime", "momo", "igihembo", "watsindiye", "ijambobanga"
        )

        private class Brand(val name: String, val strong: List<String>, val weak: List<String>, val domains: List<String>, val global: Boolean = false)

        /** strong: distinctive on its own. weak: needs a scam word or a Rwandan word next to it. domains: genuine names. */
        private val BRANDS = listOf(
            Brand("MTN MoMo", listOf("mtnmomo", "momomtn", "mtnrwanda", "rwandamtn", "momorwanda", "mtnmobilemoney", "momopay", "mtnrw", "momorw"), listOf("mtn", "momo"), listOf("mtn.com", "mtn", "momo")),
            Brand("Irembo", listOf("irembo"), listOf(), listOf("irembo", "irembopay")),
            Brand("Bank of Kigali", listOf("bankofkigali", "bkrwanda", "bkmobile", "bkquick"), listOf("bk"), listOf("bk", "bkarena", "bktechouse")),
            Brand("Equity Bank", listOf("equitybank", "equityrwanda"), listOf("equity"), listOf("equitybank", "equitybankgroup", "equitygroupholdings", "equitybankgroup")),
            Brand("I&M Bank", listOf("imbankrwanda", "imbankrw"), listOf("imbank"), listOf("imbank", "imbankgroup")),
            Brand("BPR Bank", listOf("bprbank", "bprrwanda", "banquepopulairedurwanda"), listOf("bpr"), listOf("bpr")),
            Brand("Cogebanque", listOf("cogebanque"), listOf(), listOf("cogebanque")),
            Brand("Ecobank", listOf("ecobank"), listOf(), listOf("ecobank")),
            Brand("Access Bank", listOf("accessbankrwanda"), listOf("accessbank"), listOf("accessbankplc")),
            Brand("Umwalimu SACCO", listOf("umwalimusacco"), listOf("umwalimu"), listOf("umwalimusacco")),
            Brand("Zigama CSS", listOf("zigamacss"), listOf("zigama"), listOf("zigamacss")),
            Brand("Airtel", listOf("airtelrwanda", "airtelmoney", "airtelrw"), listOf("airtel"), listOf("airtel", "airtelkenya")),
            Brand("Rwanda Revenue Authority", listOf("rwandarevenue"), listOf("rra"), listOf("rra")),
            Brand("RSSB", listOf("ejoheza"), listOf("rssb"), listOf("rssb")),
            Brand("RwandAir", listOf("rwandair"), listOf(), listOf("rwandair")),
            Brand("NIDA", listOf("nidarwanda", "indangamuntu"), listOf("nida"), listOf("nida")),
            Brand("WhatsApp", listOf("whatsappgold", "whatsapppink", "whatsappplus"), listOf("whatsapp", "watsapp", "whatsap", "vvhatsapp"), listOf("whatsapp"), true),
            Brand("Facebook", listOf(), listOf("facebook", "faceb00k"), listOf("facebook"), true),
            Brand("Instagram", listOf(), listOf("instagram"), listOf("instagram"), true),
            Brand("PayPal", listOf(), listOf("paypal"), listOf("paypal"), true),
            Brand("Google", listOf(), listOf("google", "gmail"), listOf("google"), true),
            Brand("Microsoft", listOf(), listOf("microsoft", "office365", "outlook"), listOf("microsoft", "office", "outlook"), true),
            Brand("Apple", listOf(), listOf("icloud", "appleid"), listOf("apple", "icloud"), true),
            Brand("Netflix", listOf(), listOf("netflix"), listOf("netflix"), true),
            Brand("Amazon", listOf(), listOf("amazon"), listOf("amazon"), true),
            Brand("Binance", listOf(), listOf("binance"), listOf("binance"), true),
            Brand("Telegram", listOf(), listOf("telegram"), listOf("telegram"), true),
            Brand("DHL", listOf(), listOf("dhl"), listOf("dhl"), true)
        )

        private val LOOKALIKE = mapOf(
            '0' to 'o', '1' to 'l', '3' to 'e', '4' to 'a', '5' to 's', '7' to 't', '8' to 'b',
            'а' to 'a', 'е' to 'e', 'о' to 'o', 'р' to 'p', 'с' to 'c', 'у' to 'y', 'х' to 'x', 'і' to 'i', 'ӏ' to 'l', 'к' to 'k', 'м' to 'm',
            'т' to 't', 'в' to 'b', 'н' to 'h', 'ѕ' to 's', 'ԁ' to 'd', 'ο' to 'o', 'α' to 'a', 'ε' to 'e', 'ι' to 'i', 'κ' to 'k', 'ν' to 'v', 'ρ' to 'p', 'τ' to 't',
            'ı' to 'i', 'ł' to 'l', 'ø' to 'o'
        )

        /** Undo look-alike letters: "m0mo", "irembо" (Cyrillic o) and "paypál" become plain text. Real numbers such as 2024 stay. */
        fun fold(text: String): String {
            val plain = java.text.Normalizer.normalize(text.lowercase(), java.text.Normalizer.Form.NFKD).filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
            return buildString {
                plain.forEachIndexed { i, c ->
                    val near = (i > 0 && plain[i - 1].isLetter()) || (i + 1 < plain.length && plain[i + 1].isLetter())
                    append(if (c.isDigit() && !near) c else LOOKALIKE[c] ?: c)
                }
            }
        }

        private fun mixesAlphabets(host: String) = host.split(".").any { part ->
            part.filter { it.isLetter() }.map { Character.UnicodeScript.of(it.code) }.filter { it != Character.UnicodeScript.COMMON }.distinct().size > 1
        }

        fun isIp(host: String): Boolean {
            val p = host.split(".")
            return p.size == 4 && p.all { it.isNotEmpty() && it.length <= 3 && it.all { c -> c in '0'..'9' } && it.toInt() <= 255 }
        }

        private fun isPrivateIp(host: String): Boolean {
            val (a, b) = host.split(".").map { it.toInt() }
            return a == 10 || a == 127 || (a == 192 && b == 168) || (a == 172 && b in 16..31)
        }
    }
}
