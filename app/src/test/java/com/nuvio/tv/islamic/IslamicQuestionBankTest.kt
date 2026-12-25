package com.nuvio.tv.islamic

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
