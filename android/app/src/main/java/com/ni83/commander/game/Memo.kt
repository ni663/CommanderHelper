package com.ni83.commander.game

/** A small least-recently-used cache, safe across threads, for card text the game parses over and over. */
class Memo<K, V>(private val capacity: Int) {
    private val map = object : LinkedHashMap<K, V>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean = size > capacity
    }

    fun get(key: K, make: (K) -> V): V {
        synchronized(map) { map[key]?.let { return it } }
        val value = make(key)
        synchronized(map) { map[key] = value }
        return value
    }
}
