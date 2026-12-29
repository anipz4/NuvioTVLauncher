package com.nuvio.tv.islamic

import android.content.Context
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import kotlin.random.Random

/**
 * 5-subject Malay quiz bank (Bahasa Melayu, Bahasa Arab, Matematik, Sains, Pendidikan Islam)
 * across age bands "a".."e" from assets/soalan.json plus generated math questions.
 */
class IslamicQuestionBank(rawJson: String, band: String, private val rng: Random = Random.Default) {
    data class Question(
        val subject: String,
        val text: String,
        val options: List<String>,
        val answerIndex: Int
    )

    private val effectiveBand = band.ifBlank { "b" }
    private val bank = HashMap<String, List<Question>>()

    init {
        val root = JSONObject(rawJson)
        val bandObj = root.optJSONObject(effectiveBand) ?: root.optJSONObject("b")
        if (bandObj != null) {
            for (subj in listOf("bm", "arab", "sains", "pi")) {
                val arr = bandObj.optJSONArray(subj)
                val list = ArrayList<Question>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val q = o.optString("q")
                        val opts = o.optJSONArray("o") ?: continue
                        if (q.isEmpty() || opts.length() < 4) continue
                        val arrOpts = (0 until 4).map { opts.optString(it) }
                        val ans = o.optInt("a", 0)
                        list.add(shuffled(subj, q, arrOpts, ans))
                    }
                }
                list.shuffle(rng)
                bank[subj] = list
            }
        }
    }

    fun buildQuiz(count: Int): List<Question> {
        val out = ArrayList<Question>(count)
        val cursor = HashMap<String, Int>()
        val start = rng.nextInt(SUBJECTS.size)
        for (i in 0 until count) {
            val subj = SUBJECTS[(start + i) % SUBJECTS.size]
            if (subj == "math") {
                out.add(generateMath())
            } else {
                val list = bank[subj]
                if (list.isNullOrEmpty()) {
                    out.add(generateMath())
                } else {
                    val pos = cursor[subj] ?: 0
                    out.add(list[pos % list.size])
                    cursor[subj] = pos + 1
                }
            }
        }
        return out
    }

    private fun shuffled(subj: String, q: String, opts: List<String>, correctIdx: Int): Question {
        val correct = opts[correctIdx.coerceIn(0, 3)]
        val list = opts.toMutableList().apply { shuffle(rng) }
        val newAns = list.indexOf(correct).coerceAtLeast(0)
        return Question(subj, q, list, newAns)
    }

    private fun generateMath(): Question = when (effectiveBand) {
        "a" -> when (rng.nextInt(4)) {
            0 -> {
                val a = 1 + rng.nextInt(9)
                val b = 1 + rng.nextInt(9)
                numeric("$a + $b = ?", a + b)
            }
            1 -> {
                val a = 1 + rng.nextInt(10)
                val b = 1 + rng.nextInt(10)
                numeric("${maxOf(a, b)} - ${minOf(a, b)} = ?", maxOf(a, b) - minOf(a, b))
            }
            2 -> if (rng.nextBoolean()) {
                val n = 1 + rng.nextInt(19)
                numeric("Nombor selepas $n ialah?", n + 1)
            } else {
                val n = 2 + rng.nextInt(19)
                numeric("Nombor sebelum $n ialah?", n - 1)
            }
            else -> {
                val picked = ArrayList<Int>(4)
                while (picked.size < 4) {
                    val v = 1 + rng.nextInt(20)
                    if (v !in picked) picked.add(v)
                }
                if (rng.nextBoolean()) {
                    val ans = picked.max()
                    val opts = listOf(ans) + picked.filter { it != ans }
                    shuffled("math", "Nombor manakah paling besar?", opts.map(Int::toString), 0)
                } else {
                    val ans = picked.min()
                    val opts = listOf(ans) + picked.filter { it != ans }
                    shuffled("math", "Nombor manakah paling kecil?", opts.map(Int::toString), 0)
                }
            }
        }
        "b" -> when (rng.nextInt(3)) {
            0 -> {
                val a = 10 + rng.nextInt(40)
                val b = 5 + rng.nextInt(25)
                numeric("$a + $b = ?", a + b)
            }
            1 -> {
                val a = 2 + rng.nextInt(8)
                val b = 2 + rng.nextInt(8)
                numeric("$a \u00D7 $b = ?", a * b)
            }
            else -> {
                val b = 2 + rng.nextInt(6)
                val ans = 2 + rng.nextInt(8)
                numeric("${b * ans} \u00F7 $b = ?", ans)
            }
        }
        "c" -> when (rng.nextInt(3)) {
            0 -> {
                val a = 11 + rng.nextInt(15)
                val b = 3 + rng.nextInt(9)
                numeric("$a \u00D7 $b = ?", a * b)
            }
            1 -> {
                val pcts = intArrayOf(10, 20, 25, 50)
                val p = pcts[rng.nextInt(pcts.size)]
                val base = (1 + rng.nextInt(8)) * 20
                numeric("$p% daripada $base = ?", (p * base) / 100)
            }
            else -> {
                val b = 3 + rng.nextInt(9)
                val ans = 10 + rng.nextInt(15)
                numeric("${b * ans} \u00F7 $b = ?", ans)
            }
        }
        "d" -> {
            val x = 2 + rng.nextInt(9)
            val a = 2 + rng.nextInt(5)
            val b = 1 + rng.nextInt(15)
            numeric("Jika ${a}x + $b = ${a * x + b}, berapakah x?", x)
        }
        else -> if (rng.nextInt(2) == 0) {
            val r = 2 + rng.nextInt(8)
            val opts = listOf("x = \u00B1$r", "x = $r sahaja", "x = \u00B1${r + 1}", "x = ${r * r}")
            shuffled("math", "Selesaikan x\u00B2 \u2212 ${r * r} = 0", opts, 0)
        } else {
            val a = 2 + rng.nextInt(7)
            val b = 1 + rng.nextInt(9)
            numeric("Jika y = ${a}x + $b, dy/dx = ?", a)
        }
    }

    private fun numeric(q: String, ans: Int): Question {
        val vals = ArrayList<Int>(4).apply { add(ans) }
        var tries = 0
        while (vals.size < 4 && tries < 40) {
            tries++
            val cand = ans + (rng.nextInt(7) - 3)
            if (cand >= 0 && cand !in vals) vals.add(cand)
        }
        while (vals.size < 4) vals.add(ans + vals.size + 1)
        return shuffled("math", q, vals.map(Int::toString), 0)
    }

    companion object {
        val SUBJECTS = arrayOf("bm", "arab", "math", "sains", "pi")
        private val LABELS = arrayOf("Bahasa Melayu", "Bahasa Arab", "Matematik", "Sains", "Pendidikan Islam")

        fun fromAssets(ctx: Context, band: String): IslamicQuestionBank {
            val raw = ctx.assets.open("soalan.json").use { String(it.readBytes(), StandardCharsets.UTF_8) }
            return IslamicQuestionBank(raw, band)
        }

        fun subjectLabel(subj: String): String {
            val idx = SUBJECTS.indexOf(subj)
            return if (idx >= 0) LABELS[idx] else subj
        }
    }
}
