package app.svitlograf.storage

/** Where [FeedStorage] keeps the raw feed: one file per platform. */
interface FeedFile {
    fun exists(): Boolean

    /** Changes whenever the file is rewritten. */
    fun stamp(): Long

    fun read(): String

    /** Replaces the file atomically. */
    fun write(text: String)
}
