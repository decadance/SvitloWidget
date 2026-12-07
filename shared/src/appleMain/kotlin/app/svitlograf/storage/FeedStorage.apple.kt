package app.svitlograf.storage

import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSDate
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.writeToFile

/** The feed in the App Group container, shared by the iOS app and its extensions. */
fun FeedStorage(groupId: String): FeedStorage = FeedStorage(GroupFeedFile(directory(groupId)))

private const val MILLIS_PER_SECOND = 1000

private fun directory(groupId: String): String {
    val container = NSFileManager.defaultManager
        .containerURLForSecurityApplicationGroupIdentifier(groupId)
        ?.path

    if (container != null) return container

    // Without the entitlement there is no container; keep the feed private to this process.
    val fallback = NSSearchPathForDirectoriesInDomains(
        NSApplicationSupportDirectory,
        NSUserDomainMask,
        true,
    ).first() as String

    NSFileManager.defaultManager.createDirectoryAtPath(
        path = fallback,
        withIntermediateDirectories = true,
        attributes = null,
        error = null,
    )

    return fallback
}

private class GroupFeedFile(directoryPath: String) : FeedFile {
    private val path = "$directoryPath/feed.json"

    override fun exists(): Boolean = NSFileManager.defaultManager.fileExistsAtPath(path)

    override fun stamp(): Long {
        val attributes = NSFileManager.defaultManager.attributesOfItemAtPath(path, null)
        val modified = (attributes?.get(NSFileModificationDate) as? NSDate)
            ?.timeIntervalSince1970
            ?.times(MILLIS_PER_SECOND)
            ?.toLong()
            ?: 0L
        val size = (attributes?.get(NSFileSize) as? NSNumber)?.longLongValue ?: 0L

        return modified xor size
    }

    override fun read(): String =
        NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null)
            ?: error("Cannot read $path")

    override fun write(text: String) {
        NSString.create(string = text).writeToFile(
            path = path,
            atomically = true,
            encoding = NSUTF8StringEncoding,
            error = null,
        )
    }
}
