package app.svitlograf

/** Eviction drops our reference only. RemoteViews or another draw may still use the bitmap. */
internal class BitmapCache<K : Any, V : Any>(
    private val maxBytes: Int,
    private val maxEntries: Int,
    private val bytes: (V) -> Int,
) {
    private val entries = LinkedHashMap<K, V>(16, 0.75f, true)
    private var used = 0

    @Synchronized operator fun get(key: K): V? = entries[key]

    @Synchronized operator fun set(key: K, value: V) {
        val size = bytes(value)
        entries.remove(key)?.let { used -= bytes(it) }
        if (size > maxBytes) return
        entries[key] = value
        used += size
        if (used <= maxBytes && entries.size <= maxEntries) return
        val oldest = entries.values.iterator()
        while (used > maxBytes || entries.size > maxEntries) {
            used -= bytes(oldest.next())
            oldest.remove()
        }
    }

    @Synchronized fun getOrPut(key: K, load: () -> V): V =
        entries[key] ?: load().also { this[key] = it }
}

internal const val MIB = 1024 * 1024
