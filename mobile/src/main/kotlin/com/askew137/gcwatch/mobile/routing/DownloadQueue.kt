package com.askew137.gcwatch.mobile.routing

/** Tiles waiting for [SegmentDownloadService], oldest first, each at most once. Not thread safe. */
internal class DownloadQueue {

    /** [allowMetered]: the user agreed to fetch this tile over mobile data. */
    data class Item(val tile: String, val allowMetered: Boolean)

    private val items = ArrayDeque<Item>()

    /** The tile handed out by [next] and still being downloaded. */
    var current: String? = null
        private set

    val waiting: List<String> get() = items.map { it.tile }

    /** A repeated request does not queue twice, but can add the consent for mobile data. */
    fun add(tile: String, allowMetered: Boolean) {
        if (tile == current) return
        val index = items.indexOfFirst { it.tile == tile }
        if (index < 0) items.addLast(Item(tile, allowMetered))
        else if (allowMetered) items[index] = Item(tile, true)
    }

    fun next(): Item? = items.removeFirstOrNull().also { current = it?.tile }

    /** Drops what is waiting (after a failure the rest would most likely fail too). */
    fun clear() = items.clear()
}
