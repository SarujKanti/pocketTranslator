package com.skd.dictionary.utils

import android.content.Context

/**
 * The child's coins. Every [TRACES_PER_COIN] times one letter is finished in Play earns a coin, and
 * coins unlock the stories and rhymes after the first [FREE_PER_LEVEL] of each level.
 *
 * Kept on the phone in [CoinStore]. Once a grown-up signs in with Gmail, [Account] copies them to
 * the account and keeps the two the same, so they follow the child to another phone.
 */
class Coins(private val store: CoinStore) {

    private val listeners = java.util.concurrent.CopyOnWriteArrayList<(Int) -> Unit>()

    /** [listener] is called with the new balance whenever the coins change. */
    fun addListener(listener: (Int) -> Unit) { listeners.add(listener) }

    fun removeListener(listener: (Int) -> Unit) { listeners.remove(listener) }

    private fun changed() = listeners.forEach { it(store.balance) }

    val balance: Int get() = store.balance

    val unlocked: Set<String> get() = store.unlocked

    /** How many times [letter] of [alphabet] has been finished. */
    fun traces(alphabet: String, letter: String): Int = store.traces(key(alphabet, letter))

    /** How many more times [letter] must be finished for the next coin. */
    fun tracesToNextCoin(alphabet: String, letter: String): Int =
        TRACES_PER_COIN - traces(alphabet, letter) % TRACES_PER_COIN

    /** Counts a finished letter. Returns true when it earned a coin. */
    fun recordTrace(alphabet: String, letter: String): Boolean {
        val key = key(alphabet, letter)
        val count = store.traces(key) + 1
        store.setTraces(key, count)
        if (count % TRACES_PER_COIN != 0) return false
        store.balance = store.balance + 1
        changed()
        return true
    }

    /** True when the title at [position] (from 0) of its level's list must be unlocked first. */
    fun isLocked(position: Int, slug: String): Boolean =
        position >= FREE_PER_LEVEL && slug !in store.unlocked

    /** Spends [cost] coins to unlock [slug]. False, and nothing spent, when there are too few. */
    fun unlock(slug: String, cost: Int): Boolean {
        if (slug in store.unlocked) return true
        if (store.balance < cost) return false
        store.balance = store.balance - cost
        store.unlocked = store.unlocked + slug
        changed()
        return true
    }

    /** Takes the account's copy after a sign-in or a change on another phone. */
    fun replaceWith(balance: Int, unlocked: Set<String>, traces: Map<String, Int>) {
        store.balance = balance.coerceAtLeast(0)
        store.unlocked = unlocked
        traces.forEach { (key, count) -> store.setTraces(key, count) }
        changed()
    }

    fun allTraces(): Map<String, Int> = store.allTraces()

    /** Starts this phone again from no coins, after the grown-up signs out. */
    fun reset() = replaceWith(0, emptySet(), store.allTraces().mapValues { 0 })

    companion object {
        const val TRACES_PER_COIN = 10
        /** Set to true to lock titles past the free ones again. Off for now so every title can be heard. */
        const val LOCKS_ON = false
        const val FREE_PER_LEVEL = 10
        const val STORY_COST = 1
        const val POEM_COST = 2

        private fun key(alphabet: String, letter: String) = "$alphabet:$letter"

        /** The phone's one set of coins. */
        @Volatile
        private var shared: Coins? = null

        fun get(context: Context): Coins = shared ?: synchronized(this) {
            shared ?: Coins(PrefsCoinStore(context)).also { shared = it }
        }
    }
}

/** Where coins are kept. */
interface CoinStore {
    var balance: Int
    var unlocked: Set<String>
    fun traces(key: String): Int
    fun setTraces(key: String, count: Int)
    fun allTraces(): Map<String, Int>
}

class PrefsCoinStore(context: Context) : CoinStore {
    private val prefs = context.applicationContext.getSharedPreferences("coins", Context.MODE_PRIVATE)

    override var balance: Int
        get() = prefs.getInt("balance", 0)
        set(value) = prefs.edit().putInt("balance", value).apply()

    override var unlocked: Set<String>
        get() = prefs.getStringSet("unlocked", emptySet()).orEmpty().toSet()
        // Always a new set: changes to the one read back are not saved.
        set(value) = prefs.edit().putStringSet("unlocked", HashSet(value)).apply()

    override fun traces(key: String): Int = prefs.getInt(TRACE + key, 0)

    override fun setTraces(key: String, count: Int) = prefs.edit().putInt(TRACE + key, count).apply()

    override fun allTraces(): Map<String, Int> = prefs.all
        .filterKeys { it.startsWith(TRACE) }
        .mapNotNull { (k, v) -> (v as? Int)?.let { k.removePrefix(TRACE) to it } }
        .toMap()

    private companion object {
        const val TRACE = "trace:"
    }
}

/** Keeps coins in memory, for tests. */
class MemoryCoinStore : CoinStore {
    override var balance = 0
    override var unlocked: Set<String> = emptySet()
    private val traces = mutableMapOf<String, Int>()
    override fun traces(key: String) = traces[key] ?: 0
    override fun setTraces(key: String, count: Int) { traces[key] = count }
    override fun allTraces(): Map<String, Int> = traces.toMap()
}
