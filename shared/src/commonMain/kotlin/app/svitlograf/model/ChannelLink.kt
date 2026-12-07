package app.svitlograf.model

/** Telegram channel links as users paste or share them. */
object ChannelLink {
    /**
     * "https://t.me/s/name", "t.me/name/123", "@name" or "name" give "name"; null if the input
     * isn't a channel link.
     */
    fun name(input: String): String? {
        val address = input
            .trim()
            .substringBefore('?')
            .substringBefore('#')
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
        val onTelegram = TELEGRAM_HOSTS.any { host -> address.startsWith("$host/") }
        val path = if (onTelegram) channelPath(address) else address

        return path.removePrefix("@").takeIf(NAME::matches)
    }

    /** The channel in shared text ("Look at this channel https://t.me/x"), or in the whole text. */
    fun find(text: String): String? = LINK.find(text)?.value?.let(::name) ?: name(text)

    /** What the link field shows. */
    fun short(name: String): String = "t.me/$name"

    private val NAME = Regex("^[A-Za-z][A-Za-z0-9_]{3,31}$")
    private val LINK = Regex("""(?:https?://)?(?:t|telegram)\.me/(?:s/)?[A-Za-z0-9_]+""")
    private val TELEGRAM_HOSTS = listOf("t.me", "telegram.me")

    /** "t.me/s/name/12" gives "name": the path's first segment, or the one after "s". */
    private fun channelPath(address: String): String {
        val segments = address.substringAfter('/').split('/').filter { it.isNotEmpty() }
        val name = if (segments.firstOrNull() == "s") {
            segments.getOrNull(1)
        } else {
            segments.firstOrNull()
        }

        return name.orEmpty()
    }
}
