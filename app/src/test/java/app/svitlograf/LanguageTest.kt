package app.svitlograf

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList
import androidx.test.core.app.ApplicationProvider
import app.svitlograf.localization.LanguageManager
import app.svitlograf.localization.localized
import app.svitlograf.model.Place
import app.svitlograf.model.Region
import app.svitlograf.model.WidgetLooks
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.schedule.FeedParser
import app.svitlograf.storage.PreferenceStorage
import app.svitlograf.widget.WidgetData
import app.svitlograf.widget.WidgetState
import app.svitlograf.widget.look.LookState
import kotlinx.datetime.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * System in English, app set to Ukrainian: the widget built from a background context must stay
 * Ukrainian.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class LanguageTest {
    @Test @Config(sdk = [34]) fun widgetFollowsAppLanguageOnAndroid13Plus() {
        assertEquals("Power is off", status())

        ctx.getSystemService(LocaleManager::class.java).applicationLocales =
            LocaleList.forLanguageTags("uk")

        assertEquals("Світла немає", status())
        assertEquals("Світла немає", ctx.localized().getString(R.string.power_off))
    }

    @Test @Config(sdk = [30]) fun widgetFollowsAppLanguageBeforeAndroid13() {
        saveLanguage("uk")

        assertEquals("Світла немає", status())

        saveLanguage("")

        assertEquals("Power is off", status())
    }

    /** Headers written in layout XML would come out in the system language; they must not. */
    @Test @Config(sdk = [34]) fun widgetHeadersFollowAppLanguage() {
        ctx.getSystemService(LocaleManager::class.java).applicationLocales =
            LocaleList.forLanguageTags("uk")

        val emergency = data(emergency = true)
        val classic = WidgetState.create(ctx, emergency, widthDp = 340, heightDp = 460)

        assertEquals("Наступні відключення", classic.upcoming!!.title)
        assertEquals(ctx.localized().getString(R.string.emergency_banner), classic.emergencyBanner)

        val twoDays = WidgetLooks().with(WidgetSizeClass.S22, index = 2)
        val look = LookState.create(ctx, data(looks = twoDays), widthDp = 210, heightDp = 210)!!

        assertEquals("Сьогодні", look.texts.today)
        assertEquals("Завтра", look.texts.tomorrow)
    }

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val region = FeedParser.parse(javaClass.getResource("/sample.json")!!.readText())
        .region("odeska-oblast")!!

    private fun status(): String =
        WidgetState.create(ctx, data(), widthDp = 340, heightDp = 260).header.status

    private fun data(emergency: Boolean = false, looks: WidgetLooks = WidgetLooks()): WidgetData {
        val now = LocalDateTime(2026, 11, 4, 15, 0)
        val place = Place(id = 1, name = "", region = region.id, group = "2.1")
        val shown = if (emergency) {
            Region(
                id = region.id,
                nameUk = region.nameUk,
                nameEn = region.nameEn,
                emergency = true,
                groups = region.groups,
            )
        } else {
            region
        }

        return WidgetData.from(
            PreferenceStorage(ctx),
            place,
            shown,
            LanguageManager.selected(ctx),
            now,
            looks,
        )
    }

    private fun saveLanguage(tag: String) {
        ctx.getSharedPreferences(PreferenceStorage.NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("language", tag)
            .commit()
    }
}
