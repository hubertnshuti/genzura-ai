package rw.genzura.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EngineTest {
    private val assets = File("src/main/assets")
    private fun lines(name: String) = File(assets, name).readLines().asSequence()
    private val suffixes = Suffixes(lines("suffixes.txt"))
    private val model = File(assets, "name_model.bin").inputStream().use { NameModel(it) }
    private val engine = Engine(suffixes, model, lines("official.tsv"), lines("known.txt"))

    private fun expect(verdicts: Set<Verdict>, vararg links: String) {
        val wrong = links.map { it to engine.analyse(it) }.filter { it.second.verdict !in verdicts }
        assertTrue(wrong.joinToString("\n") { "${it.first} -> ${it.second}" }, wrong.isEmpty())
    }

    @Test fun modelMatchesPython() {
        val rows = javaClass.classLoader!!.getResource("model_vectors.tsv")!!.readText().lines().filter { it.isNotBlank() }
        assertEquals(200, rows.size)
        for (r in rows) { val (h, s) = r.split("\t"); assertEquals(h, s.toDouble(), model.score(h), 1e-5) }
    }

    @Test fun textThatIsNotALink() {
        for (t in listOf("document.pdf", "report.docx", "photo.jpg", "song.mp3", "photos.zip", "notes.md", "script.py", "video.mov", "hello", "v2.0.1",
            "3.14", "12.50", "Muraho.Amakuru", "Yego.Is", "e.g.", "a.m.", "name@gmail.com", "info@bk.rw", "10.000", "24.12.2026", "ok...", "file:///sdcard/a.html"))
            assertEquals(t, emptyList<String>(), engine.findLinks("Reba $t murakoze"))
    }

    @Test fun linksInsideMessages() {
        assertEquals(listOf("https://irembo.gov.rw/home"), engine.findLinks("Sura https://irembo.gov.rw/home."))
        assertEquals(listOf("bk.rw", "www.mtn.co.rw"), engine.findLinks("bk.rw, (www.mtn.co.rw) na document.pdf"))
        assertEquals(listOf("http://41.186.77.12/bk/login"), engine.findLinks("kanda http://41.186.77.12/bk/login"))
        assertEquals(listOf("https://drive.google.com/file/report.pdf"), engine.findLinks("https://drive.google.com/file/report.pdf"))
        assertEquals(listOf("http://real.com@fake-site.com/x"), engine.findLinks("http://real.com@fake-site.com/x"))
    }

    @Test fun officialWebsites() = expect(setOf(Verdict.OFFICIAL),
        "bk.rw", "https://www.bk.rw/personal", "https://irembo.gov.rw/home/citizen/all_services", "https://www.mtn.co.rw", "momo.mtn.co.rw", "https://ur.ac.rw",
        "elearning.ur.ac.rw", "https://www.rra.gov.rw", "https://www.newtimes.co.rw/news", "igihe.com", "airtel.co.rw", "bpr.rw", "ebanking.bk.rw")

    @Test fun genuineWebsites() = expect(setOf(Verdict.SAFE, Verdict.OFFICIAL),
        "https://www.google.com", "https://accounts.google.com/signin", "https://www.youtube.com/watch?v=abc123", "https://facebook.com", "https://www.whatsapp.com",
        "https://faq.whatsapp.com", "https://en.wikipedia.org/wiki/Rwanda", "https://github.com", "https://www.amazon.com", "https://mail.google.com", "https://www.paypal.com/login",
        "https://web.whatsapp.com", "https://outlook.office.com", "https://www.bbc.co.uk", "https://support.apple.com", "https://login.microsoftonline.com", "gisagara.gov.rw")

    @Test fun cannotBeConfirmed() = expect(setOf(Verdict.CAUTION),
        "https://bit.ly/3xYz", "https://tinyurl.com/abc", "https://docs.google.com/forms/d/e/1/viewform", "https://drive.google.com/file/d/1", "https://chat.whatsapp.com/AbC", "https://wa.me/250788000000", "http://192.168.1.1")

    @Test fun scams() = expect(setOf(Verdict.SCAM),
        "http://mtn-momo-bonus.weebly.com/claim", "https://momo-rwanda-reward.xyz/login", "http://free-data-bundle-mtn.site", "https://bk-rwanda-secure-login.com/verify",
        "http://airtel-rw-gift.000webhostapp.com", "http://41.186.77.12/bk/login", "https://irembo-gov-rw-payment.online/pay", "https://whatsapp-gold-update.top/download",
        "http://secure-account-verify.equity-bank-rw.com", "https://irembo.gov.rw.verify-account.xyz", "irembo.xyz", "https://irembo.gov.rw@fake-site.com/login",
        "http://1rembo.com", "http://m0mo-bonus.com", "https://irembо.com", "bankofkigali-online.com", "faceb00k-login.com", "paypa1-verify.com", "http://mtn-impano.top",
        "https://whatsapp-login.web.app", "https://example-shop.top/whatsapp.apk")

    @Test fun kinyarwandaChangesOnlyTheWords() {
        val links = listOf("bk.rw", "gisagara.gov.rw", "https://bit.ly/3xYz", "https://wa.me/1", "http://41.186.77.12/bk", "http://192.168.1.1", "github.com",
            "http://mtn-momo-bonus.weebly.com/claim", "https://irembo.gov.rw@fake-site.com/login", "https://irembо.com", "https://example-shop.top/whatsapp.apk",
            "https://sites.google.com/view/mtn-momo-bonus")
        val english = links.map { engine.analyse(it) }
        try {
            Lang.use("rw")
            links.zip(english).forEach { (link, en) ->
                val rw = engine.analyse(link)
                assertEquals(link, en.verdict, rw.verdict)
                assertEquals(link, en.risk, rw.risk, 0.0)
                assertEquals(link, en.reasons.size, rw.reasons.size)
                assertTrue(link, en.reasons.none { it in rw.reasons })
            }
        } finally { Lang.use("en") }
    }

    /** Prints how the whole engine does on websites it has never seen. Runs only when GENZURA_TEST_SETS points to a folder of .tsv files. */
    @Test fun report() {
        val folder = System.getenv("GENZURA_TEST_SETS") ?: return
        val out = StringBuilder()
        val each = StringBuilder("file\thost\tlabel\tsource\tverdict\trisk\n")
        for (f in File(folder).listFiles { x -> x.name.endsWith(".tsv") }!!.sorted()) {
            val rows = f.readLines().drop(1).map { it.split("\t") }
            for ((key, group) in rows.groupBy { it[1] + " " + it[2] }.toSortedMap()) {
                val v = group.map { r -> engine.analyse(r[0]).also { each.append("${f.name}\t${r[0]}\t${r[1]}\t${r[2]}\t${it.verdict}\t${it.risk}\n") }.verdict }
                out.append("%-16s %-22s n=%6d  %s\n".format(f.name, key, v.size, Verdict.entries.joinToString("  ") { k -> "$k %.1f%%".format(100.0 * v.count { it == k } / v.size) }))
            }
        }
        val times = File(folder, "heldout.tsv").readLines().drop(1).take(20000).map { val h = it.substringBefore('\t'); val t = System.nanoTime(); engine.analyse(h); (System.nanoTime() - t) / 1e6 }.drop(5000).sorted()
        out.append("ms per link on this computer: median %.4f  p95 %.4f\n".format(times[times.size / 2], times[times.size * 95 / 100]))
        File(folder, "verdicts.txt").writeText(each.toString())
        File(folder, "report.txt").writeText(out.toString())
    }
}
