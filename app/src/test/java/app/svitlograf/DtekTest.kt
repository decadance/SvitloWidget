package app.svitlograf

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/** DTEK "check your address" answers, as read on 14.12.2026 (Odesa, prosp. Kniazia Volodymyra Velykoho). */
class DtekTest {
    private val answer = JSONObject(
        """
        {"result":true,"updateTimestamp":"17:32 14.12.2026","data":{
          "118":{"sub_type":"Аварійні ремонтні роботи","start_date":"17:14 14.12.2026","end_date":"05:14 15.12.2026","type":"2","sub_type_reason":["GPV2.1","GPV3.1"],"voluntarily":null,"cek":null},
          "120":{"sub_type":"Стабілізаційне відключення (Згідно графіку погодинних відключень)","start_date":"16:40 14.12.2026","end_date":"22:00 14.12.2026","type":"2","sub_type_reason":["GPV5.2"],"voluntarily":null,"cek":null},
          "2":{"sub_type":"","start_date":"","end_date":"","type":"","sub_type_reason":["GPV19.1"],"voluntarily":null,"cek":null}
        }}
        """.trimIndent(),
    )

    @Test fun emergencyIsUnplanned() {
        val h = Dtek.parseHouses(answer).getValue("118")
        assertTrue(h.hasOutage && h.unplanned && h.emergency)
        assertEquals(LocalDateTime.of(2026, 12, 14, 17, 14), h.start)
        assertEquals(LocalDateTime.of(2026, 12, 15, 5, 14), h.end)
        assertEquals(listOf("2.1", "3.1"), h.groups)
    }

    @Test fun scheduledOutageIsNotOverridden() {
        val h = Dtek.parseHouses(answer).getValue("120")
        assertTrue(h.hasOutage)
        assertFalse(h.unplanned)
    }

    @Test fun noOutageStillGivesTheQueue() {
        val h = Dtek.parseHouses(answer).getValue("2")
        assertFalse(h.hasOutage)
        assertNull(h.start)
        assertEquals(listOf("19.1"), h.groups)
    }

    @Test fun houseRoundTrips() {
        val h = Dtek.parseHouses(answer).getValue("118")
        val back = Dtek.House.fromJson(h.toJson())!!
        assertEquals(h.reason, back.reason)
        assertEquals(h.end, back.end)
        assertEquals(h.groups, back.groups)
    }

    @Test fun streetSearchFindsAnyWord() {
        val odesa = listOf("просп. Князя Володимира Великого", "просп. Князя Ярослава Мудрого", "вул. Велика Арнаутська", "вул. Князівська", "пров. Аркадійський")
        assertEquals(listOf("вул. Князівська", "просп. Князя Володимира Великого", "просп. Князя Ярослава Мудрого"), Dtek.search(odesa, "княз"))
        assertEquals(listOf("просп. Князя Володимира Великого", "просп. Князя Ярослава Мудрого"), Dtek.search(odesa, "князя"))
        assertEquals(listOf("просп. Князя Володимира Великого"), Dtek.search(odesa, "кн вол"))
        assertEquals(listOf("просп. Князя Володимира Великого"), Dtek.search(odesa, "просп володимира"))
        assertEquals(listOf("вул. Велика Арнаутська", "просп. Князя Володимира Великого"), Dtek.search(odesa, "вел"))
    }

    @Test fun apostrophesAndGheMatch() {
        assertTrue(Dtek.matches("вул. Мар'їнська", "марїн"))
        assertTrue(Dtek.matches("вул. Мар’їнська", "мар'їн"))
        assertTrue(Dtek.matches("пров. Князя Володимира Ольґердовича", "ольгерд"))
    }

    @Test fun housesInNaturalOrder() {
        assertEquals(listOf("2", "2/1", "2А", "10", "118", "118/1"), Dtek.sortHouses(listOf("118/1", "10", "2А", "118", "2", "2/1")))
    }

    @Test fun streetsFromPage() {
        val html = """<script>DisconSchedule.streets = {"м. Одеса":["просп. Князя Володимира Великого"],"с. Лиманка":["вул. Миру"]};DisconSchedule.x=1</script>"""
        val m = Dtek.parseStreets(html)!!
        assertEquals(listOf("м. Одеса", "с. Лиманка"), m.keys.toList())
        val kyiv = Dtek.parseStreets("""DisconSchedule.streets = ["вул. Хрещатик"];""")!!
        assertEquals(listOf("вул. Хрещатик"), kyiv[""])
    }

    @Test fun formHasNoCityForKyiv() {
        val f = Dtek.form(Dtek.Site.KEM, "м. Київ", "вул. Хрещатик")
        assertTrue(f.startsWith("method=getHomeNum&data[0][name]=street&"))
        assertTrue(Dtek.form(Dtek.Site.OEM, "м. Одеса", "вул. Миру").contains("data[0][name]=city&data[0][value]=%D0%BC.+%D0%9E%D0%B4%D0%B5%D1%81%D0%B0"))
    }

    @Test fun regionsMapToSites() {
        assertEquals(Dtek.Site.OEM, Dtek.Site.of("odeska-oblast"))
        assertEquals(Dtek.Site.KEM, Dtek.Site.of("kyiv"))
        assertEquals(Dtek.Site.DNEM, Dtek.Site.of("dnipro-dnem"))
        assertNull(Dtek.Site.of("lvivska-oblast"))
    }
}
