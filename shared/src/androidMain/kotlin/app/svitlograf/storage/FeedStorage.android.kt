package app.svitlograf.storage

import android.content.Context
import java.io.File

/** The feed in the app's files directory. */
fun FeedStorage(ctx: Context): FeedStorage = FeedStorage(FilesDirFeedFile(ctx.filesDir))

private class FilesDirFeedFile(private val directory: File) : FeedFile {
    private val file = File(directory, "feed.json")

    override fun exists(): Boolean = file.exists()

    override fun stamp(): Long = file.lastModified() xor file.length()

    override fun read(): String = file.readText()

    override fun write(text: String) {
        val temporary = File(directory, "feed.json.tmp")

        try {
            temporary.writeText(text)
            if (!temporary.renameTo(file)) temporary.copyTo(file, overwrite = true)
        } finally {
            // After a successful rename there is nothing left to delete.
            temporary.delete()
        }
    }
}
