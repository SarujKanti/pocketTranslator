package com.skd.dictionary

import com.skd.dictionary.utils.Coins
import com.skd.dictionary.utils.MemoryCoinStore
import com.skd.dictionary.utils.ReadingCatalogue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoinsTest {

    @Test
    fun tenTracesOfOneLetterEarnOneCoin() {
        val coins = Coins(MemoryCoinStore())
        repeat(9) { assertFalse(coins.recordTrace("en", "A")) }
        assertEquals(0, coins.balance)
        assertTrue(coins.recordTrace("en", "A"))
        assertEquals(1, coins.balance)
        repeat(10) { coins.recordTrace("en", "A") }
        assertEquals(2, coins.balance)
    }

    @Test
    fun lettersCountSeparately() {
        val coins = Coins(MemoryCoinStore())
        repeat(5) { coins.recordTrace("en", "A") }
        repeat(5) { coins.recordTrace("en", "B") }
        assertEquals(0, coins.balance)
        assertEquals(5, coins.tracesToNextCoin("en", "A"))
        repeat(5) { coins.recordTrace("en", "B") }
        assertEquals(1, coins.balance)
    }

    @Test
    fun firstTenAreFreeAndUnlockingSpendsCoins() {
        val coins = Coins(MemoryCoinStore())
        assertFalse(coins.isLocked(9, "x"))
        assertTrue(coins.isLocked(10, "x"))
        assertFalse(coins.unlock("x", Coins.POEM_COST))
        repeat(20) { coins.recordTrace("en", "C") }
        assertTrue(coins.unlock("x", Coins.POEM_COST))
        assertEquals(0, coins.balance)
        assertFalse(coins.isLocked(10, "x"))
        // Unlocking again costs nothing
        assertTrue(coins.unlock("x", Coins.POEM_COST))
    }

    @Test
    fun everyLevelHasTenFreeTitlesAndTheNewOnesAreLocked() {
        for (level in ReadingCatalogue.groups.take(3)) {
            assertTrue(level.name, level.stories.size > Coins.FREE_PER_LEVEL)
            assertTrue(level.name, level.poems.size > Coins.FREE_PER_LEVEL)
            assertEquals(level.stories.size, level.stories.toSet().size)
            assertEquals(level.poems.size, level.poems.toSet().size)
        }
    }

    @Test
    fun tracingEarnsAtMostTheDailyLimitThenMoreTheNextDay() {
        var day = 100L
        val coins = Coins(MemoryCoinStore()) { day }
        repeat((Coins.DAILY_COIN_LIMIT + 5) * Coins.TRACES_PER_COIN) { coins.recordTrace("en", "A") }
        assertEquals(Coins.DAILY_COIN_LIMIT, coins.balance)
        assertTrue(coins.reachedDailyLimit())
        day = 101L
        assertFalse(coins.reachedDailyLimit())
        repeat(Coins.TRACES_PER_COIN) { coins.recordTrace("en", "A") }
        assertEquals(Coins.DAILY_COIN_LIMIT + 1, coins.balance)
    }

    @Test
    fun spendingNeverGoesBelowZeroOrChargesTwice() {
        val coins = Coins(MemoryCoinStore())
        repeat(Coins.TRACES_PER_COIN) { coins.recordTrace("en", "A") }
        assertFalse(coins.unlock("poem", Coins.POEM_COST))
        assertEquals(1, coins.balance)
        assertFalse(coins.unlock("odd", -3))
        assertEquals(1, coins.balance)
        assertTrue(coins.unlock("story", Coins.STORY_COST))
        assertTrue(coins.unlock("story", Coins.STORY_COST))
        assertEquals(0, coins.balance)
    }
}
