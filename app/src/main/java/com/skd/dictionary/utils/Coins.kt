package com.skd.dictionary.utils

import android.content.Context

/**
 * The child's coins. Every [TRACES_PER_COIN] times one letter is finished in Play earns a coin, and
 * coins unlock the stories and rhymes after the first [FREE_PER_LEVEL] of each level.
 *
 * Always kept on the phone first. The phone has one [CoinStore] for when nobody is signed in and one
 * for each Gmail account that has signed in here, so what an account bought stays bought after
 * signing out and in again. [Account] also copies an account's coins to Firebase when it can.
 */
class Coins(
    private var store: CoinStore,
    /** Today as a number, so the coins earned in one day can be counted. */
    private val today: () -> Long = { System.currentTimeMillis() / DAY_MS },
) {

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
        // Scribbling over letters all day can't empty the stories: only so many coins a day.
        if (earnedToday() >= DAILY_COIN_LIMIT) return false
        store.saveEarned(store.balance + 1, today(), earnedToday() + 1)
        changed()
        return true
    }

    /** Coins earned from tracing today. */
    fun earnedToday(): Int = if (store.earnedDay == today()) store.earnedThatDay else 0

    /** True when today's coins are all earned, so tracing still counts but gives no coin. */
    fun reachedDailyLimit(): Boolean = earnedToday() >= DAILY_COIN_LIMIT

    /** True when the title at [position] (from 0) of its level's list must be unlocked first. */
    fun isLocked(position: Int, slug: String): Boolean =
        position >= FREE_PER_LEVEL && slug !in store.unlocked

    /** Spends [cost] coins to unlock [slug]. False, and nothing spent, when there are too few. */
    fun unlock(slug: String, cost: Int): Boolean {
        if (slug in store.unlocked) return true
        if (cost < 0 || store.balance < cost) return false
        // Both saved together, so coins are never taken without the title opening.
        store.saveSpend(store.balance - cost, store.unlocked + slug)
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

    /** Changes to another store's coins: the signed-in account's, or the phone's own. */
    fun use(next: CoinStore) {
        store = next
        changed()
    }

    /**
     * Moves the coins and opened titles of [from] into the store in use, leaving [from] with none,
     * so they are counted once. With [isNew] the account has not heard of these coins yet.
     */
    fun adopt(from: CoinStore, isNew: Boolean = true) {
        if (from === store) return
        store.balance += from.balance
        if (isNew) store.unsynced += from.balance
        store.unlocked = store.unlocked + from.unlocked
        keepHighest(store, from.allTraces())
        // The day's limit goes with them, so signing out and in can't earn a second day's coins
        if (from.earnedDay > store.earnedDay ||
            (from.earnedDay == store.earnedDay && from.earnedThatDay > store.earnedThatDay)
        ) {
            store.saveEarned(store.balance, from.earnedDay, from.earnedThatDay)
        }
        from.clearCoins()
        changed()
    }

    /**
     * Takes what the account holds in the cloud into [account]. Coins earned or spent on this phone
     * that the cloud has not heard of yet stay counted, and nothing opened is ever closed again.
     */
    fun takeCloud(account: CoinStore, cloud: CloudCoins) {
        val balance = (cloud.balance + account.unsynced).coerceAtLeast(0)
        val unlocked = account.unlocked + cloud.unlocked
        val news = balance != account.balance || unlocked != account.unlocked
        account.balance = balance
        account.unlocked = unlocked
        keepHighest(account, cloud.traces)
        if (news && account === store) changed()
    }

    /** The cloud now holds [written], which included [sent] of [account]'s own changes. */
    fun uploaded(account: CoinStore, written: CloudCoins, sent: Int) {
        account.unsynced -= sent
        takeCloud(account, written)
    }

    private fun keepHighest(into: CoinStore, traces: Map<String, Int>) =
        traces.forEach { (key, count) -> if (count > into.traces(key)) into.setTraces(key, count) }

    fun allTraces(): Map<String, Int> = store.allTraces()

    /** Starts this phone again from no coins, after the grown-up signs out. */
    fun reset() = replaceWith(0, emptySet(), store.allTraces().mapValues { 0 })

    companion object {
        const val TRACES_PER_COIN = 10
        /** Set to true to lock titles past the free ones again. Off for now so every title can be heard. */
        const val LOCKS_ON = true
        const val FREE_PER_LEVEL = 10
        const val STORY_COST = 1
        const val POEM_COST = 2
        /** Most coins tracing can earn in one day. */
        const val DAILY_COIN_LIMIT = 20
        private const val DAY_MS = 24L * 60 * 60 * 1000

        private fun key(alphabet: String, letter: String) = "$alphabet:$letter"

        /** The phone's one set of coins. */
        @Volatile
        private var shared: Coins? = null

        fun get(context: Context): Coins = shared ?: synchronized(this) {
            shared ?: Coins(PrefsCoinStore(context)).also { shared = it }
        }
    }
}

/** An account's coins as the cloud holds them. */
data class CloudCoins(val balance: Int, val unlocked: Set<String>, val traces: Map<String, Int>)

/**
 * What the cloud should hold after this phone's copy, [local], is added to it. [unsynced] is what
 * the balance changed by here since the cloud last heard; with no [cloud] copy yet, [local] is it.
 */
fun mergeForCloud(local: CloudCoins, unsynced: Int, cloud: CloudCoins?): CloudCoins {
    if (cloud == null) return local
    return CloudCoins(
        balance = (cloud.balance + unsynced).coerceAtLeast(0),
        unlocked = cloud.unlocked + local.unlocked,
        traces = (cloud.traces.keys + local.traces.keys)
            .associateWith { maxOf(cloud.traces[it] ?: 0, local.traces[it] ?: 0) },
    )
}

/** Where coins are kept. */
interface CoinStore {
    var balance: Int
    var unlocked: Set<String>
    fun traces(key: String): Int
    fun setTraces(key: String, count: Int)
    fun allTraces(): Map<String, Int>
    /** The day of the last coin earned by tracing, and how many were earned that day. */
    val earnedDay: Long
    val earnedThatDay: Int
    /** Saves a new balance and today's count at once. */
    fun saveEarned(balance: Int, day: Long, count: Int)
    /** Saves the balance and the opened titles at once. */
    fun saveSpend(balance: Int, unlocked: Set<String>)
    /**
     * How much the balance changed on this phone since the cloud last heard. [saveEarned] and
     * [saveSpend] add to it themselves, so a coin can't be saved without being remembered here.
     */
    var unsynced: Int
    /** Forgets the coins, titles and counts, keeping only how many were earned today. */
    fun clearCoins()
}

class PrefsCoinStore(context: Context, name: String = GUEST) : CoinStore {
    private val prefs = context.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE)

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

    override val earnedDay: Long get() = prefs.getLong("earned_day", -1)
    override val earnedThatDay: Int get() = prefs.getInt("earned_count", 0)

    override fun saveEarned(balance: Int, day: Long, count: Int) {
        prefs.edit().putInt("balance", balance).putLong("earned_day", day).putInt("earned_count", count)
            .putInt("unsynced", unsynced + balance - this.balance).commit()
    }

    override fun saveSpend(balance: Int, unlocked: Set<String>) {
        prefs.edit().putInt("balance", balance).putStringSet("unlocked", HashSet(unlocked))
            .putInt("unsynced", unsynced + balance - this.balance).commit()
    }

    override var unsynced: Int
        get() = prefs.getInt("unsynced", 0)
        set(value) = prefs.edit().putInt("unsynced", value).apply()

    override fun clearCoins() {
        val edit = prefs.edit().remove("balance").remove("unlocked").remove("unsynced")
        prefs.all.keys.filter { it.startsWith(TRACE) }.forEach { edit.remove(it) }
        edit.commit()
    }

    companion object {
        /** The coins of a phone nobody is signed in on. */
        const val GUEST = "coins"
        private const val TRACE = "trace:"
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
    override var earnedDay = -1L
    override var earnedThatDay = 0
    override fun saveEarned(balance: Int, day: Long, count: Int) {
        unsynced += balance - this.balance; this.balance = balance; earnedDay = day; earnedThatDay = count
    }
    override fun saveSpend(balance: Int, unlocked: Set<String>) {
        unsynced += balance - this.balance; this.balance = balance; this.unlocked = unlocked
    }
    override var unsynced = 0
    override fun clearCoins() {
        balance = 0; unlocked = emptySet(); unsynced = 0; traces.clear()
    }
}
