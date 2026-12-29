package com.nuvio.tv.islamic

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.charset.StandardCharsets
import kotlin.random.Random

class IslamicQuestionBankTest {
    private fun loadSoalanJson(): String {
        val candidates = listOf(
            File("src/main/assets/soalan.json"),
            File("app/src/main/assets/soalan.json")
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("soalan.json not found in ${candidates.map { it.path }}")
        return file.readText(StandardCharsets.UTF_8)
    }

    @Test
    fun allAgeBandsBuildFiveUniqueSubjectQuestionsWithValidOptions() {
        val raw = loadSoalanJson()
        val expectedSubjects = setOf("bm", "arab", "math", "sains", "pi")
        for (band in listOf("a", "b", "c", "d", "e")) {
            val bank = IslamicQuestionBank(raw, band, Random(42))
            val quiz = bank.buildQuiz(5)
            assertEquals("Band $band should return 5 questions", 5, quiz.size)
            assertEquals("Band $band should cover all 5 subjects", expectedSubjects, quiz.map { it.subject }.toSet())
            quiz.forEach { q ->
                assertTrue("Empty question in band $band", q.text.isNotBlank())
                assertEquals("Expected 4 options in band $band (${q.subject})", 4, q.options.size)
                assertTrue("Answer index out of range in band $band", q.answerIndex in 0..3)
                assertTrue("Blank option in band $band", q.options.all { it.isNotBlank() })
            }
        }
    }

    @Test
    fun bandAHasAtLeastFiftyUniqueQuestionsPerStaticSubject() {
        val root = JSONObject(loadSoalanJson())
        val bandA = root.getJSONObject("a")
        for (subj in listOf("bm", "arab", "sains", "pi")) {
            val arr = bandA.getJSONArray(subj)
            assertTrue("Expected >= 50 questions in band a/$subj, got ${arr.length()}", arr.length() >= 50)
        }
    }

    @Test
    fun allStaticQuestionsAreUniqueWithFourDistinctOptions() {
        val root = JSONObject(loadSoalanJson())
        for (band in listOf("a", "b", "c", "d", "e")) {
            val bandObj = root.getJSONObject(band)
            for (subj in listOf("bm", "arab", "sains", "pi")) {
                val arr = bandObj.getJSONArray(subj)
                val seen = HashSet<String>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val q = o.getString("q").trim()
                    assertTrue("Blank question at $band/$subj[$i]", q.isNotEmpty())
                    assertTrue("Duplicate question at $band/$subj: $q", seen.add(q.lowercase()))
                    val opts = o.getJSONArray("o")
                    assertEquals("Expected 4 options at $band/$subj[$i]", 4, opts.length())
                    val optList = (0 until 4).map { opts.getString(it).trim() }
                    assertTrue("Blank option at $band/$subj[$i]", optList.all { it.isNotEmpty() })
                    assertEquals("Duplicate option at $band/$subj[$i]: $q", 4, optList.toSet().size)
                    assertTrue("Invalid answer index at $band/$subj[$i]", o.getInt("a") in 0..3)
                }
            }
        }
    }

    @Test
    fun bandAMathGeneratesHundredValidQuestions() {
        val bank = IslamicQuestionBank(loadSoalanJson(), "a", Random(7))
        val quiz = bank.buildQuiz(500).filter { it.subject == "math" }
        assertEquals(100, quiz.size)
        quiz.forEach { q ->
            assertTrue("Blank math question", q.text.isNotBlank())
            assertEquals(4, q.options.size)
            assertEquals("Math options must be distinct: ${q.text} -> ${q.options}", 4, q.options.toSet().size)
            assertTrue(q.answerIndex in 0..3)
        }
    }

    @Test
    fun tenQuestionQuizContainsValidItems() {
        val bank = IslamicQuestionBank(loadSoalanJson(), "c", Random(99))
        val quiz = bank.buildQuiz(10)
        assertEquals(10, quiz.size)
        quiz.forEach { q ->
            assertEquals(4, q.options.size)
            assertTrue(q.answerIndex in 0..3)
        }
    }
}
