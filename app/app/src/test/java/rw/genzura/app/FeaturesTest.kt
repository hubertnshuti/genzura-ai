package rw.genzura.app

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Checks that the Kotlin feature function gives the same numbers as the Python one.
 * test_vectors.json is a copy of model/test_vectors.json, written by notebook 2.
 */
class FeaturesTest {

    private val json = JsonParser.parseString(
        javaClass.classLoader!!.getResource("test_vectors.json")!!.readText()
    ).asJsonObject

    @Test
    fun featureNamesMatchPython() {
        val pythonNames = json.getAsJsonArray("feature_names").map { it.asString }
        assertEquals(pythonNames, Features.FEATURE_NAMES)
    }

    @Test
    fun featuresMatchPython() {
        val vectors = json.getAsJsonArray("vectors")
        assert(vectors.size() >= 15)
        for (item in vectors) {
            val v = item.asJsonObject
            val url = v.get("url").asString
            assertEquals("host of $url", v.get("host").asString, Features.getHost(url))
            val expected = v.getAsJsonArray("features").map { it.asDouble }
            val actual = Features.extract(url)
            assertEquals("number of features for $url", expected.size, actual.size)
            for (i in expected.indices) {
                assertEquals("${Features.FEATURE_NAMES[i]} of $url", expected[i], actual[i], 1e-9)
            }
        }
    }
}
