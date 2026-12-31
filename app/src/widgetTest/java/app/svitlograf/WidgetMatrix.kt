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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.LocalDateTime

/**
 * QA sweep: every widget (classic in both looks, every compact look, every 2.0 kind) at launcher sizes,
 * in every power state (incl. "off schedule" both ways, stale fact, no schedule, not set up, emergency), in uk and en.
 * Each render is laid out at its exact size; text that is cut, ellipsized or pushed outside the widget is a finding.
 */
abstract class WidgetMatrix(private val out: File, resource: (String) -> String) {
    protected abstract val ctx: Context
    protected abstract fun configure(qualifiers: String, scale: Float = 1f)

    private val json = resource("sample.json")
    private val feed = Parser.parse(json)
    private val odesa = feed.region("odeska-oblast")!!
    private val day = odesa.days("2.1").first()

    /** A moment with the given scheduled state and a change ahead. */
    private fun at(off: Boolean): LocalDateTime {
        for (i in 2 until SLOTS - 2) if (day.off[i] == off && day.off[i + 1] == off && day.off.drop(i).any { it != off })
            return Logic.slotStart(day.date, i).plusMinutes(10)
        error("no slot")
    }

    /** OFF_TO_END / ON_TO_END: no change before midnight, tomorrow not published, no SvitloBot ("До кінця доби · завтра ще невідомо"). */
    enum class St { ON, OFF, ON_UNPLANNED, OFF_UNPLANNED, STALE_FACT, STALE_OFF_FACT, NO_SCHEDULE, SETUP, EMERGENCY, OFF_TO_END, ON_TO_END }

    private val noTomorrow = Parser.parse(resource("feed_no_tomorrow.json"))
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
            "ch", "Ch", now.atZone(KYIV).toInstant().toEpochMilli() - ageMin * 60_000, on, now.minusMinutes(maxOf(47, ageMin + 1)), null, null, emptyList(), null,
        ).toJson()).commit()
        val place = Place(1, "Дім на Великого", odesa.id, "2.1", channel = "ch")
        val emergency = Feed(feed.regions.map { if (it.id == odesa.id) RegionData(it.id, it.nameUk, it.nameEn, true, it.groups) else it })
        return when (st) {
            St.ON -> Case(at(false), place, feed, odesa).also { fact(true, 3, it.now) }
            St.OFF -> Case(at(true), place, feed, odesa).also { fact(false, 3, it.now) }
            St.ON_UNPLANNED -> Case(at(true), place, feed, odesa).also { fact(true, 3, it.now) }
            St.OFF_UNPLANNED -> Case(at(false), place, feed, odesa).also { fact(false, 3, it.now) }
            St.STALE_FACT -> Case(at(true), place, feed, odesa).also { fact(true, 90, it.now) }
            St.STALE_OFF_FACT -> Case(at(false), place, feed, odesa).also { fact(false, 90, it.now) }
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
                    if (text.startsWith("⚠") && (ell || l.lineCount == 0 || l.getLineEnd(l.lineCount - 1) < v.text.length))
                        findings += "$tag $id: incomplete warning «$text»"
                    // Names the user typed and the secondary fact line may be shortened by design.
                    if (ell && id !in ALLOWED_ELLIPSIS) findings += "$tag $id: ellipsized «$text»"
                    else if (textH > v.height + tol) findings += "$tag $id: cut at the bottom (${(textH - v.height) / d}dp) «$text»"
                    // Exclude trailing whitespace and line breaks from the visible width.
                    else if (!ell && (0 until l.lineCount).any { l.getLineMax(it) > v.width - v.compoundPaddingLeft - v.compoundPaddingRight + tol })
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
        val example = tag.startsWith("[uk classic ") && (tag.endsWith("100x210 NO_SCHEDULE]") ||
            tag.endsWith("170x95 SETUP]") || tag.endsWith("170x95 ON]") || tag.endsWith("360x420 ON_TO_END]"))
        val emergency = tag.startsWith("[uk emergency ")
        val staleExample = (tag.endsWith(" STALE_FACT]") || tag.endsWith(" STALE_OFF_FACT]")) &&
            (tag.contains("classic 2×1 look0 170x95") || tag.contains("classic 4×1 look2 330x100") ||
                tag.contains("v2 PLACES 210x100"))
        if (staleExample) {
            // A warning must not merely disappear to avoid the clipping assertion.
            val id = if (tag.contains("classic 4×1")) R.id.fact else R.id.until
            val warning = root.findViewById<TextView>(id)
            if (warning == null || warning.visibility != View.VISIBLE || warning.width <= 0 ||
                !warning.text.startsWith("⚠")) findings += "$tag missing visible last-known warning"
            if (tag.contains("classic 2×1") || tag.contains("v2 PLACES")) {
                val timer = root.findViewById<View>(R.id.countdown)
                if (timer == null || timer.visibility != View.VISIBLE || timer.width <= 0 || timer.height <= 0)
                    findings += "$tag missing visible schedule countdown"
            }
        }
        if (fresh.isNotEmpty() || example || emergency || staleExample) {
            val bmp = Bitmap.createBitmap(w + 48, h + 48, Bitmap.Config.ARGB_8888)
            val cv = Canvas(bmp); cv.drawColor(if (emergency) 0xFF101010.toInt() else 0xFFB9C7DE.toInt())
            cv.translate(24f, 24f); root.draw(cv)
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
        val currentDay = java.time.LocalDate.now(KYIV)
        File(ctx.filesDir, "feed.json").writeText(json.replace("2026-11-04", currentDay.toString())
            .replace("2026-11-05", currentDay.plusDays(1).toString()))
        Prefs(ctx).apply {
            updatePlace(places.first().copy(name = "Дім на Великого", region = "odeska-oblast", group = "2.1", channel = "ch"))
            fetchedAt = System.currentTimeMillis() - 3 * 60_000
        }
    }

    private fun sweep(lang: String): Int {
        configure("$lang-w411dp-h891dp-xxhdpi")
        var renders = 0
        for (st in St.entries) {
            val c = case(st)
            for ((w, h) in sizes) {
                val b = Compact.bucket(w, h)!!
                for (style in 0 until b.count) {
                    val tag = "[$lang classic ${b.label} look$style ${w}x$h $st]"
                    val rv = runCatching { Widget.build(ctx, c.place, opts(w, h), c.now, c.region, SystemClock.elapsedRealtime(), style = { style }) }
                        .getOrElse { findings += "$tag CRASH ${it::class.simpleName}: ${it.message}"; continue }
                    val root = rv.apply(ctx, FrameLayout(ctx))
                    check(tag, root, w, h); renders++
                    if ((b == Compact.Bucket.S12 || b == Compact.Bucket.S21) && st in listOf(St.SETUP, St.NO_SCHEDULE)) {
                        val expected = ctx.getString(if (st == St.SETUP) R.string.compact_no_address else R.string.power_unknown)
                        assertTrue("$tag ${texts(root)}", texts(root).count { it == expected } == 1)
                    }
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
        return renders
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

    @Test fun emergencyWithFreshPowerFact() {
        for (lang in listOf("uk", "en")) {
            configure("$lang-w411dp-h891dp-night-420dpi")
            val now = at(false)
            val place = Place(1, "Home", odesa.id, "14.1", channel = "ch")
            val day = DaySlots(now.toLocalDate(), BooleanArray(SLOTS))
            val region = RegionData(odesa.id, odesa.nameUk, odesa.nameEn, true, mapOf("14.1" to listOf(day)))
            val prefs = Prefs(ctx)
            prefs.updatePlace(place)
            val fact = Svitlobot.State("ch", "Ch", now.atZone(KYIV).toInstant().toEpochMilli(), true, now.minusHours(1), null, null, emptyList(), null)
            ctx.getSharedPreferences(Prefs.NAME, 0).edit().putString("sb_ch", fact.toJson()).commit()
            val expected = ctx.getString(R.string.notif_emergency_on)
            fun verify(root: View, name: String, w: Int, h: Int) {
                val tag = "[$lang emergency $name ${w}x$h]"
                check(tag, root, w, h)
                val labels = texts(root)
                assertTrue("$tag $labels", labels.count { expected in it.replace('\n', ' ') } == 1)
                assertTrue("$tag $labels", labels.none { ctx.getString(R.string.no_outages) in it })
                assertTrue("$tag $labels", ctx.getString(R.string.no_more_today) !in labels && ctx.getString(R.string.row_no_more) !in labels)
                assertTrue(tag, root.findViewById<View>(R.id.countdown)?.visibility != View.VISIBLE)
            }
            for (scale in listOf(1f, 1.3f)) {
                configure("$lang-w411dp-h891dp-night-420dpi", scale)
                for (kind in V2Widgets.Kind.entries) {
                    val rv = V2Widgets.build(ctx, kind, place, 296, 202, now, prefs, Feed(listOf(region)), 1)
                    val root = rv.apply(ctx, FrameLayout(ctx))
                    verify(root, "$kind $scale", 296, 202)
                    if (kind == V2Widgets.Kind.DAY) {
                        val label = root.findViewById<TextView>(R.id.until)
                        assertTrue(label.width <= root.height * 0.6f)
                    }
                    if (kind == V2Widgets.Kind.STATUS) {
                        assertTrue(ctx.getString(R.string.power_on) in texts(root))
                        if (scale == 1f) assertTrue(ctx.getString(R.string.v2_fact_on) in texts(root))
                    }
                }
                for ((w, h) in listOf(180 to 80, 180 to 140, 260 to 160)) {
                    val rv = V2Widgets.build(ctx, V2Widgets.Kind.STATUS, place, w, h, now, prefs, Feed(listOf(region)), 1)
                    verify(rv.apply(ctx, FrameLayout(ctx)), "status $scale", w, h)
                }
                for ((w, h) in listOf(210 to 100, 210 to 210, 330 to 100, 330 to 210, 360 to 420)) {
                    val bucket = Compact.bucket(w, h)!!
                    for (style in 0 until bucket.count) {
                        val rv = Widget.build(ctx, place, opts(w, h), now, region, style = { style })
                        verify(rv.apply(ctx, FrameLayout(ctx)), "look$style $scale", w, h)
                    }
                }
            }
            val tiny = Widget.build(ctx, place, opts(90, 90), now, region, style = { 0 }).apply(ctx, FrameLayout(ctx))
            assertTrue(expected in tiny.contentDescription.toString())
            Widget.build(ctx, place, opts(90, 90), now, odesa, style = { 0 }).reapply(ctx, tiny)
            assertTrue(tiny.contentDescription.isNullOrEmpty())
        }
        assertTrue(findings.joinToString("\n"), findings.isEmpty())
    }

    /** Off schedule, every widget shows the actual state and says it is off schedule, with no schedule countdown. */
    @Test fun offScheduleIsShownByEveryWidget() {
        configure("uk-w411dp-h891dp-xxhdpi")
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

    @Test fun smallDayDialKeepsWholeLabelsInsideTheRing() {
        val sizes = listOf(100 to 100, 170 to 95, 210 to 100, 100 to 210, 330 to 100)
        for (lang in listOf("uk", "en")) {
            configure("$lang-w395dp-h880dp-408dpi")
            val states = listOf(St.ON, St.OFF, if (lang == "uk") St.ON_TO_END else St.SETUP)
            for (st in states) {
                val c = case(st)
                val expected = when (st) {
                    St.SETUP -> ctx.getString(R.string.power_setup)
                    St.ON_TO_END -> ctx.getString(R.string.power_on)
                    else -> ctx.getString(R.string.c_until, if (st == St.ON) "03:30" else "10:30")
                }
                for ((w, h) in sizes) {
                    val tag = "[$lang DAY ${w}x$h $st]"
                    val rv = V2Widgets.build(ctx, V2Widgets.Kind.DAY, c.place, w, h, c.now, Prefs(ctx), c.feed, 1)
                    val root = rv.apply(ctx, FrameLayout(ctx))
                    check(tag, root, w, h)
                    val label = root.findViewById<TextView>(R.id.until)
                    assertTrue(tag, label.visibility == View.VISIBLE && label.width > 0 && label.height > 0)
                    assertTrue(tag, label.text.toString().replace('\u00a0', ' ') == expected)
                    assertTrue(tag, label.lineCount == 1 && label.layout.getLineEnd(0) == label.length())
                    assertTrue(tag, label.layout.getEllipsisCount(0) == 0 && label.layout.height <= label.height)
                    if (st == St.ON || st == St.OFF) {
                        val timer = root.findViewById<View>(R.id.countdown)
                        assertTrue(tag, timer.visibility == View.VISIBLE && timer.height > 0)
                        val center = root.findViewById<View>(R.id.center)
                        val diameter = minOf(root.width, root.height) - root.paddingTop - root.paddingBottom
                        assertTrue("$tag center=${center.height} diameter=$diameter", center.height <= diameter * 0.65f)
                    }
                }
            }
        }
        assertTrue(findings.joinToString("\n"), findings.isEmpty())
    }

    @Test fun dayDialResetsTheTimerAndLabelOnResize() {
        for (scale in listOf(1f, 1.3f)) {
            configure("uk-w395dp-h880dp-408dpi", scale)
            fun dial(st: St, size: Int) = case(st).let { c ->
                V2Widgets.build(ctx, V2Widgets.Kind.DAY, c.place, size, size, c.now, Prefs(ctx), c.feed, 1)
            }
            val root = dial(St.STALE_OFF_FACT, 100).apply(ctx, FrameLayout(ctx))
            val label = root.findViewById<TextView>(R.id.until)
            val timer = root.findViewById<TextView>(R.id.countdown)
            check("stale $scale", root, 100, 100)
            assertTrue(label.text.startsWith("⚠") && label.contentDescription == ctx.getString(R.string.fact_last_off))
            val smallHeight = timer.height
            dial(St.ON, 210).reapply(ctx, root)
            check("large $scale", root, 210, 210)
            assertTrue("timer did not grow at $scale", timer.height > smallHeight)
            assertTrue("stale description at $scale", label.contentDescription.isNullOrEmpty())
            dial(St.OFF, 100).reapply(ctx, root)
            check("small $scale", root, 100, 100)
            assertTrue(timer.height == smallHeight && timer.height > 0)
            assertTrue(label.visibility == View.VISIBLE && label.lineCount == 1)
            assertTrue(label.text.toString().replace('\u00a0', ' ') == ctx.getString(R.string.c_until, "10:30"))
        }
        assertTrue(findings.joinToString("\n"), findings.isEmpty())
    }

    @Test fun everyWidgetEveryStateFits() {
        val uk = sweep("uk")
        val en = sweep("en")
        File(out, "renders.txt").writeText("uk=$uk\nen=$en\n")
        assertTrue("Incomplete widget matrix: $uk/$en", uk == en && uk >= 902)
        File(out, "widget-findings.txt").writeText(findings.joinToString("\n"))
        assertTrue(findings.take(30).joinToString("\n"), findings.isEmpty())
    }
}
