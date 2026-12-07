package app.svitlograf

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.svitlograf.schedule.FeedParser
import app.svitlograf.storage.FeedStorage
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FeedStorageTest {
    @Test fun saveThenLoadReturnsTheCachedFeed() {
        val feed = FeedParser.parse(sample)

        FeedStorage(ctx).save(sample, feed)

        assertSame(feed, FeedStorage(ctx).load())
    }

    @Test fun rewritingTheFileChangesWhatLoadReturns() {
        FeedStorage(ctx).save(sample, FeedParser.parse(sample))
        val shortBody = """{"regions":[{"cpu":"one"}]}"""

        File(ctx.filesDir, "feed.json").writeText(shortBody)

        val regions = FeedStorage(ctx).load()!!.regions
        assertEquals(listOf("one"), regions.map { it.id })
    }

    @Test fun missingFileLoadsNothing() {
        assertNull(FeedStorage(ctx).load())
        assertFalse(FeedStorage(ctx).exists())
    }

    @Test fun garbageFileLoadsNothing() {
        File(ctx.filesDir, "feed.json").writeText("not json at all, but a bit longer")

        assertNull(FeedStorage(ctx).load())
    }

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    private val sample = javaClass.getResource("/sample.json")!!.readText()
}
