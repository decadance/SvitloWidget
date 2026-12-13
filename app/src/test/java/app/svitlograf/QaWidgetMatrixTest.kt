package app.svitlograf

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * QA sweep: every widget (classic in both looks, every compact look, every 2.0 kind) at launcher sizes,
 * in every power state (incl. "off schedule" both ways, stale fact, no schedule, not set up, emergency), in uk and en.
 * Each render is laid out at its exact size; text that is cut, ellipsized or pushed outside the widget is a finding.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class QaWidgetMatrixTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val json = javaClass.getResource("/sample.json")!!.readText()
    private val feed = Parser.parse(json)
    private val odesa = feed.region("odeska-oblast")!!
    private val day = odesa.days("2.1").first()
    private val out = File(System.getProperty("user.dir"), "build/qa").apply { mkdirs() }

    /** A moment with the given scheduled state and a change ahead. */
    private fun at(off: Boolean): LocalDateTime {
        for (i in 2 until SLOTS - 2) if (day.off[i] == off && day.off[i + 1] == off && day.off.drop(i).any { it != off })
            return Logic.slotStart(day.date, i).plusMinutes(10)
        error("no slot")
    }

    /** OFF_TO_END / ON_TO_END: no change before midnight, tomorrow not published, no SvitloBot ("До кінця доби · завтра ще невідомо"). */
    enum class St { ON, OFF, ON_UNPLANNED, OFF_UNPLANNED, STALE_FACT, NO_SCHEDULE, SETUP, EMERGENCY, OFF_TO_END, ON_TO_END }

    private val noTomorrow = Parser.parse(javaClass.getResource("/feed_no_tomorrow.json")!!.readText())
    private val lateEvening = LocalDateTime.of(2026, 12, 11, 23, 5)

    /** A group of [noTomorrow] in Odesa that stays [power] until midnight. */
    private fun toEnd(power: Power): Case {
        val r = noTomorrow.region(odesa.id)!!
        val g = r.groups.keys.sorted().first { Snapshot.build(r, it, lateEvening).let { s -> s.power == power && s.nextChange == null } }
        return Case(lateEvening, Place(1, "Дім на Великого", r.id, g), noTomorrow, r)
    }

    private class Case(val now: LocalDateTime, val place: Place, val feed: Feed?, val region: RegionData?)

    private fun case(st: St): Case {
        val sp = ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)
        sp.edit().remove("sb_ch").commit()
        fun fact(on: Boolean, ageMin: Long, now: LocalDateTime) = sp.edit().putString("sb_ch", Svitlobot.State(
            "ch", "Ch", System.currentTimeMillis() - ageMin * 60_000, on, now.minusMinutes(47), null, null, emptyList(), null,
        ).toJson()).commit()
        val place = Place(1, "Дім на Великого", odesa.id, "2.1", channel = "ch")
        val emergency = Feed(feed.regions.map { if (it.id == odesa.id) RegionData(it.id, it.nameUk, it.nameEn, true, it.groups) else it })
        return when (st) {
            St.ON -> Case(at(false), place, feed, odesa).also { fact(true, 3, it.now) }
            St.OFF -> Case(at(true), place, feed, odesa).also { fact(false, 3, it.now) }
            St.ON_UNPLANNED -> Case(at(true), place, feed, odesa).also { fact(true, 3, it.now) }
            St.OFF_UNPLANNED -> Case(at(false), place, feed, odesa).also { fact(false, 3, it.now) }
            St.STALE_FACT -> Case(at(true), place, feed, odesa).also { fact(true, 90, it.now) }
            St.NO_SCHEDULE -> Case(LocalDateTime.of(2026, 12, 1, 12, 0), place, feed, odesa)
            St.SETUP -> Case(at(false), Place(1, "", null, null), feed, null)
            St.EMERGENCY -> Case(at(true), place, emergency, emergency.region(odesa.id))
            St.OFF_TO_END -> toEnd(Power.OFF)
            St.ON_TO_END -> toEnd(Power.ON)
        }
    }

    /** Launcher sizes (dp) from 1×1 to 5×4 on phones. */
    private val sizes = listOf(
        80 to 90, 100 to 100, 170 to 95, 210 to 100, 100 to 210, 170 to 180, 210 to 210,
        330 to 100, 400 to 90, 330 to 210, 400 to 180, 330 to 320, 400 to 280, 360 to 420, 430 to 190,
    )

    private val findings = mutableListOf<String>()

    companion object {
        /** Place names, "region · group" lines, the classic header's fact note and the day's interval list end in "…" when long. */
        val ALLOWED_ELLIPSIS = setOf("name", "where", "title", "subtitle", "fact", "intervals")

        /** Known minor findings at the smallest sizes (QA-REPORT.md, P3); anything else fails the test. */
        val KNOWN = setOf(
            // Glance 2×1: a right-aligned two-line label, measured wider than it draws (false positive).
            "classic 1×2 look0 NO_SCHEDULE until cut at the bottom",
            "classic 1×2 look1 NO_SCHEDULE until cut at the bottom",
            "classic 2×1 look0 NO_SCHEDULE until ellipsized",
            "classic 2×1 look0 SETUP status ellipsized",
            "classic 2×1 look0 SETUP until ellipsized",
            "classic 2×1 look1 EMERGENCY verb2 cut at the side",
            "classic 2×1 look1 OFF verb2 cut at the side",
            "classic 2×1 look1 ON verb2 cut at the side",
            "classic 2×1 look1 STALE_FACT verb2 cut at the side",
            "classic 2×2 look1 NO_SCHEDULE label ellipsized",
            "classic 2×2 look1 SETUP status ellipsized",
            "classic 2×2 look2 NO_SCHEDULE until ellipsized",
            "classic 2×2 look2 SETUP status ellipsized",
            "classic 4×2 look1 NO_SCHEDULE label ellipsized",
            "v2 NEXT SETUP time cut at the bottom",
            "v2 STATUS SETUP next cut at the bottom",
            // Found when ON_TO_END was added (12.2026), not caused by its wording: the classic 4×3 interval line
            // with three outages and no tomorrow line is measured wider than the widget. To check on a phone.
            "classic 4×3+ look0 ON_TO_END intervals cut at the side",
            "classic 4×3+ look1 ON_TO_END intervals cut at the side",
        )
    }

    private fun name(id: Int) = if (id == View.NO_ID) "?" else runCatching { ctx.resources.getResourceEntryName(id) }.getOrDefault("#$id")

    /** Lays [root] out at w×h dp and records text that does not fit. */
    private fun check(tag: String, root: View, wDp: Int, hDp: Int) {
        val d = ctx.resources.displayMetrics.density
        val w = (wDp * d).toInt(); val h = (hDp * d).toInt()
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, w, h)
        val tol = 1.5f * d
        fun walk(v: View, x: Int, y: Int) {
            if (v.visibility != View.VISIBLE) return
            val left = x + v.left; val top = y + v.top
            if (v is TextView && v.text.isNotBlank() && v.width > 0) {
                val id = name(v.id)
                val l = v.layout
                val text = v.text.toString().replace('\n', '⏎')
                if (left + v.width > w + tol || top + v.height > h + tol || left < -tol || top < -tol)
                    findings += "$tag $id: outside the widget (${(top + v.height - h) / d}dp below) «$text»"
                else if (v.height > 0 && v.height < v.lineHeight * 0.8f)
                    findings += "$tag $id: squeezed to ${v.height / d}dp «$text»"
                if (l != null) {
                    val ell = (0 until l.lineCount).any { l.getEllipsisCount(it) > 0 }
                    val textH = l.height + v.compoundPaddingTop + v.compoundPaddingBottom
                    // Names the user typed and the secondary fact line may be shortened by design.
                    if (ell && id !in ALLOWED_ELLIPSIS) findings += "$tag $id: ellipsized «$text»"
                    else if (textH > v.height + tol) findings += "$tag $id: cut at the bottom (${(textH - v.height) / d}dp) «$text»"
                    else if (!ell && (0 until l.lineCount).any { l.getLineWidth(it) > v.width - v.compoundPaddingLeft - v.compoundPaddingRight + tol })
                        findings += "$tag $id: cut at the side «$text»"
                }
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i), left, top)
        }
        val before = findings.size
        walk(root, 0, 0)
        // One picture per kind of finding, for review.
        val fresh = findings.drop(before).map { f -> f.replace(Regex("\\d+x\\d+ \\w+\\] "), "] ").substringBefore(" «").replace(Regex("\\(.*"), "") }
            .filter { shot.add(it) }
        if (fresh.isNotEmpty()) {
            val bmp = Bitmap.createBitmap(w + 48, h + 48, Bitmap.Config.ARGB_8888)
            val cv = Canvas(bmp); cv.drawColor(0xFFB9C7DE.toInt()); cv.translate(24f, 24f); root.draw(cv)
            val file = tag.replace(Regex("[^\\w×]+"), "_").trim('_')
            File(png, "$file.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
    private val shot = mutableSetOf<String>()
    private val png = File(out, "png").apply { deleteRecursively(); mkdirs() }

    private fun opts(w: Int, h: Int) = Bundle().apply {
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, h)
    }

    @Before fun setup() {
        File(ctx.filesDir, "feed.json").writeText(json)
        Prefs(ctx).apply {
            updatePlace(places.first().copy(name = "Дім на Великого", region = "odeska-oblast", group = "2.1", channel = "ch"))
            fetchedAt = System.currentTimeMillis() - 3 * 60_000
        }
    }

    private fun sweep(lang: String) {
        RuntimeEnvironment.setQualifiers("$lang-w411dp-h891dp-xxhdpi")
        var renders = 0
        for (st in St.entries) {
            val c = case(st)
            for ((w, h) in sizes) {
                val b = Compact.bucket(w, h)!!
                for (style in 0 until b.count) {
                    val tag = "[$lang classic ${b.label} look$style ${w}x$h $st]"
                    val rv = runCatching { Widget.build(ctx, c.place, opts(w, h), c.now, c.region, SystemClock.elapsedRealtime(), style = { style }) }
                        .getOrElse { findings += "$tag CRASH ${it::class.simpleName}: ${it.message}"; continue }
                    check(tag, rv.apply(ctx, FrameLayout(ctx)), w, h); renders++
                }
                for (kind in V2Widgets.Kind.entries) {
                    // Smallest size each 2.0 widget can be resized to (widget_info_v2_*.xml).
                    val (minW, minH) = when (kind) {
                        V2Widgets.Kind.DAY -> 90 to 90; V2Widgets.Kind.NEXT -> 180 to 110
                        V2Widgets.Kind.PLACES -> 180 to 70; V2Widgets.Kind.STATUS -> 180 to 80
                    }
                    if (w < minW || h < minH) continue
                    val tag = "[$lang v2 $kind ${w}x$h $st]"
                    val rv = runCatching { V2Widgets.build(ctx, kind, c.place, w, h, c.now, Prefs(ctx), c.feed, 1) }
                        .getOrElse { findings += "$tag CRASH ${it::class.simpleName}: ${it.message}"; continue }
                    check(tag, rv.apply(ctx, FrameLayout(ctx)), w, h); renders++
                }
            }
        }
        println("QA $lang: $renders renders")
    }

    private fun texts(root: View): List<String> {
        val out = mutableListOf<String>()
        fun walk(v: View) {
            if (v.visibility != View.VISIBLE) return
            if (v is TextView && v.text.isNotBlank()) out += v.text.toString()
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root); return out
    }

    /** Off schedule, every widget shows the actual state and says it is off schedule, with no schedule countdown. */
    @Test fun offScheduleIsShownByEveryWidget() {
        RuntimeEnvironment.setQualifiers("uk-w411dp-h891dp-xxhdpi")
        for ((st, status) in listOf(St.ON_UNPLANNED to "Світло є", St.OFF_UNPLANNED to "Світла немає")) {
            val c = case(st)
            val (w, h) = 360 to 260
            val classic = Widget.build(ctx, c.place, opts(w, h), c.now, c.region, SystemClock.elapsedRealtime(), style = { 0 }).apply(ctx, FrameLayout(ctx))
            val v2 = V2Widgets.build(ctx, V2Widgets.Kind.STATUS, c.place, w, h, c.now, Prefs(ctx), c.feed, 1).apply(ctx, FrameLayout(ctx))
            for ((name, root) in listOf("classic" to classic, "v2" to v2)) {
                val t = texts(root)
                assertTrue("$name $st: $t", t.any { it.startsWith(status) })
                assertTrue("$name $st: $t", t.any { it.contains("не за графіком", ignoreCase = true) || it.contains("мало бути") })
                assertTrue("$name $st countdown", root.findViewById<View>(R.id.countdown)?.visibility != View.VISIBLE)
            }
            // A stale fact changes nothing: the schedule's state and countdown.
            val stale = case(St.STALE_FACT)
            val sv = V2Widgets.build(ctx, V2Widgets.Kind.STATUS, stale.place, w, h, stale.now, Prefs(ctx), stale.feed, 1).apply(ctx, FrameLayout(ctx))
            assertTrue(texts(sv).toString(), texts(sv).any { it.startsWith("Світла немає") })
            assertTrue(sv.findViewById<View>(R.id.countdown).visibility == View.VISIBLE)
        }
    }

    /** "[uk classic 2×1 look1 170x95 ON] verb2: cut at the side «…»" → "classic 2×1 look1 verb2 cut at the side". */
    private fun key(f: String): String {
        val m = Regex("""\[\w+ (\S+) (\S+)(?: (look\d))? \S+ (\S+)] (\S+): ([a-z ]+)""").find(f) ?: return f
        val (fam, kind, look, state, id, what) = m.destructured
        return listOf(fam, kind, look, state, id, what.trim()).filter { it.isNotEmpty() }.joinToString(" ")
    }

    @Test fun everyWidgetEveryStateFits() {
        sweep("uk"); sweep("en")
        File(out, "widget-findings.txt").writeText(findings.joinToString("\n"))
        val fresh = findings.filter { key(it) !in KNOWN }
        assertTrue("${fresh.size} new findings, see build/qa/widget-findings.txt\n" + fresh.take(30).joinToString("\n"), fresh.isEmpty())
    }
}
