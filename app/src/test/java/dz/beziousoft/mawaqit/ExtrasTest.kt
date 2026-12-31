package dz.beziousoft.mawaqit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.LocalDate
import kotlin.math.abs

class ExtrasTest {
    private val year = (0L..364L).map { LocalDate.of(2027, 1, 1).plusDays(it) }

    @Test fun qiblaFromAlgeria() {
        // الجزائر العاصمة نحو 105° من الشمال، وكل القطر بين الشرق والجنوب الشرقي
        val algiers = WILAYAS.first { it.id == 16 }
        assertEquals(105.0, Extras.qibla(algiers.lat, algiers.lon), 1.0)
        for (w in WILAYAS) assertTrue(w.ar, Extras.qibla(w.lat, w.lon) in 60.0..115.0)
        // مدينتان معروفتان: لندن 119° وجاكرتا 295°
        assertEquals(119.0, Extras.qibla(51.5074, -0.1278), 1.0)
        assertEquals(295.2, Extras.qibla(-6.2088, 106.8456), 1.0)
    }

    @Test fun sunMatchesTimes() {
        for (w in WILAYAS) for (d in year.filter { it.dayOfMonth == 21 }) {
            val t = PrayerCalculator.compute(d, w)
            fun at(m: Int) = d.atStartOfDay(ALGIERS).toInstant().toEpochMilli() + m * 60_000L
            val (_, rise) = Extras.sun(at(t[Prayer.SUNRISE]), w.lat, w.lon)
            assertEquals("${w.ar} $d", -0.833, rise, 0.35)
            val (morning, _) = Extras.sun(at(t[Prayer.SUNRISE] + 60), w.lat, w.lon)
            assertTrue(morning in 45.0..135.0)
            val (evening, _) = Extras.sun(at(t.maghrib - 60), w.lat, w.lon)
            assertTrue(evening in 225.0..315.0)
        }
        // تعامد الشمس على الكعبة 28 ماي 09:18 بالتوقيت العالمي: القبلة هي جهة الشمس
        val a = WILAYAS.first { it.id == 16 }
        val (azimuth, _) = Extras.sun(Instant.parse("2027-05-28T09:18:00Z").toEpochMilli(), a.lat, a.lon)
        assertTrue(abs(Extras.turn(azimuth, Extras.qibla(a.lat, a.lon))) < 1.0)
    }

    @Test fun silenceNeverReachesNextPrayer() {
        for (w in WILAYAS) for (d in year) {
            val t = PrayerCalculator.compute(d, w)
            for (iqama in listOf(5, 20, 45)) Extras.FIVE.forEachIndexed { i, p ->
                val (start, end) = Extras.silence(t, p, iqama)
                assertTrue("${w.ar} $d $p", start > t[p] && end > start)
                assertTrue(end - start <= 60)
                if (i < 4) assertTrue(end < t[Extras.FIVE[i + 1]])
            }
        }
    }

    @Test fun iqamaAndNight() {
        val w = WILAYAS.first { it.id == 44 }
        val d = LocalDate.of(2026, 12, 24) // خميس
        val t = PrayerCalculator.compute(d, w)
        val dhuhr = t[Prayer.DHUHR] * 60L
        assertEquals(Prayer.DHUHR, Extras.waitingIqama(t, dhuhr) { 15 })
        assertEquals(Prayer.DHUHR, Extras.waitingIqama(t, dhuhr + 15 * 60 - 1) { 15 })
        assertNull(Extras.waitingIqama(t, dhuhr + 15 * 60) { 15 })
        val friday = PrayerCalculator.compute(d.plusDays(1), w)
        assertNull(Extras.waitingIqama(friday, friday[Prayer.DHUHR] * 60L) { 15 })
        val third = Extras.lastThird(t, friday)
        val fajr = friday[Prayer.FAJR] + 1440
        assertTrue(abs((fajr - third) * 3 - (fajr - t.maghrib)) <= 3)
        assertEquals(-90.0, Extras.turn(0.0, 270.0), 1e-9)
        assertEquals(20.0, Extras.turn(350.0, 10.0), 1e-9)
    }

    @Test fun adhkarFile() {
        val list = File("src/main/res/raw/adhkar.txt").useLines { Dhikr.parse(it) }
        assertEquals(setOf("M", "E", "P"), list.map { it.section }.toSet())
        for (x in list) {
            assertTrue(x.count in 1..100)
            assertTrue(x.source.isNotEmpty() && x.text.length > 5)
        }
        assertTrue(list.filter { it.section == "E" }.none { "أَصْبَحْنَا وَأَصْبَحَ" in it.text })
    }

    @Test fun eids() {
        // المنتظر: الفطر 10 مارس 2027، والأضحى 16 ماي 2027
        assertEquals(Eid(Eid.Kind.FITR, LocalDate.of(2027, 3, 10)), Eid.next(LocalDate.of(2026, 12, 25), 0, 30))
        assertEquals(Eid(Eid.Kind.FITR, LocalDate.of(2027, 3, 10)), Eid.next(LocalDate.of(2027, 3, 12), 0, 30))
        assertEquals(Eid.Kind.ADHA, Eid.next(LocalDate.of(2027, 3, 13), 0, 30).kind)
        for (d in year) for (shift in -1..1) {
            val e = Eid.next(d, shift, 30)
            assertTrue("$d", e.date >= d.minusDays(2) && e.date < d.plusDays(300))
        }
    }

    @Test fun languages() {
        val d = LocalDate.of(2027, 2, 10)
        try {
            Lang.current = "fr"
            assertEquals("mercredi 10 février 2027", d.longText())
            assertEquals("mer 10 fév", d.widgetText())
            assertEquals("3 Ramadan 1448", Hijri.format(d, 0))
            assertEquals("Maghreb", Prayer.MAGHRIB.label)
            Lang.current = "en"
            assertEquals("Wed 10 Feb", d.widgetText())
        } finally {
            Lang.current = "ar"
        }
        assertEquals("الأربعاء 10 فيفري 2027", d.longText())
    }

    @Test fun guideInThreeLanguages() {
        val all = listOf("ar", "fr", "en").map { l -> File("src/main/res/raw/guide.txt").useLines { Guide.parse(it, l) } }
        assertEquals(7, all[0].size)
        for (g in all) assertEquals(all[0].map { it.second.size }, g.map { it.second.size })
    }
}
