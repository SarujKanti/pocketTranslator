package com.skd.dictionary

import com.skd.dictionary.utils.Coins
import com.skd.dictionary.utils.MemoryCoinStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What an account bought must stay bought, and every coin must be counted once. */
class AccountCoinsTest {

    private val phone = MemoryCoinStore()
    private val account = MemoryCoinStore()
    private val coins = Coins(phone)

    private fun signIn() {
        coins.use(account)
        coins.adopt(phone)
    }

    private fun signOut() = coins.use(phone)

    private fun earn(count: Int) = repeat(count * Coins.TRACES_PER_COIN) { coins.recordTrace("en", "A") }

    @Test
    fun aBoughtTitleStaysBoughtAfterSigningOutAndInWithNoNetwork() {
        signIn()
        earn(3)
        assertTrue(coins.unlock("poem", Coins.POEM_COST))
        signOut()
        assertTrue(coins.isLocked(10, "poem"))
        signIn()
        assertFalse(coins.isLocked(10, "poem"))
        assertEquals(1, coins.balance)
        // Opening it again costs nothing
        assertTrue(coins.unlock("poem", Coins.POEM_COST))
        assertEquals(1, coins.balance)
    }

    @Test
    fun coinsEarnedBeforeSigningInAreAddedOnce() {
        earn(2)
        signIn()
        signOut()
        signIn()
        assertEquals(2, coins.balance)
        assertEquals(0, phone.balance)
        assertEquals(2, account.unsynced)
    }

    @Test
    fun signingOutDoesNotGiveASecondDaysCoins() {
        signIn()
        earn(Coins.DAILY_COIN_LIMIT)
        phone.saveEarned(phone.balance, account.earnedDay, account.earnedThatDay)
        signOut()
        earn(1)
        assertEquals(0, coins.balance)
    }
}
