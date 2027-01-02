package com.skd.dictionary

import com.skd.dictionary.utils.GrownUp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GrownUpTest {

    @Test
    fun theSumIsTooHardToGuessByCounting() {
        val random = Random(7)
        repeat(200) {
            val q = GrownUp.question(random)
            assertTrue(q.first in 6..9 && q.second in 6..9)
        }
    }

    @Test
    fun onlyTheRightAnswerPasses() {
        val q = GrownUp.Question(7, 8)
        assertTrue(q.isRight("56"))
        assertTrue(q.isRight(" 56 "))
        assertFalse(q.isRight("15"))
        assertFalse(q.isRight(""))
        assertFalse(q.isRight("fifty six"))
    }
}
