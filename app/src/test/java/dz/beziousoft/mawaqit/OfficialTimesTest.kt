package dz.beziousoft.mawaqit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.math.abs

/** مقارنة بمواقيت أول رمضان 1447 (19 فيفري 2026) المنشورة في الصحافة نقلًا عن وزارة الشؤون الدينية. */
class OfficialTimesTest {
    private val official = listOf(
        "1 06:07 18:59",
        "2 06:02 18:43",
        "3 05:56 18:40",
        "4 05:39 18:20",
        "5 05:43 18:25",
        "6 05:47 18:28",
        "7 05:45 18:27",
        "8 06:16 19:03",
        "9 05:56 18:37",
        "11 05:42 18:40",
        "12 05:35 18:17",
        "13 06:13 18:55",
        "14 06:02 18:44",
        "15 05:51 18:32",
        "16 05:56 18:36",
        "17 05:55 18:37",
        "18 05:45 18:25",
        "19 05:46 18:27",
        "20 06:07 18:50",
        "21 05:40 18:20",
        "22 06:10 18:52",
        "23 05:37 18:17",
        "24 05:38 18:19",
        "25 05:41 18:22",
        "26 05:57 18:37",
        "27 06:07 18:49",
        "28 05:49 18:31",
        "29 06:07 18:49",
        "30 05:46 18:32",
        "31 06:10 18:52",
        "32 06:03 18:47",
        "34 05:49 18:30",
        "36 05:34 18:15",
        "37 06:39 19:30",
        "38 06:00 18:42",
        "39 05:40 18:24",
        "40 05:39 18:21",
        "41 05:36 18:17",
        "42 05:58 18:38",
        "43 05:43 18:23",
        "44 06:00 18:41",
        "46 06:12 18:54",
        "47 05:52 18:38",
        "48 06:05 18:47",
        "50 06:00 19:00",
        "52 06:15 19:04",
        "53 05:56 18:48",
        "55 05:43 18:28",
        "56 05:27 18:23",
        "58 05:55 18:43",
    )

    @Test
    fun imsakAndIftarWithinOneMinute() {
        for (row in official) {
            val (id, imsak, iftar) = row.split(" ")
            val w = WILAYAS.first { it.id == id.toInt() }
            val d = PrayerCalculator.compute(LocalDate.of(2026, 2, 19), w)
            val a = d.imsak - minutes(imsak)
            val b = d.maghrib - minutes(iftar)
            if (a != 0 || b != 0) println("${w.fr}: imsak $a, iftar $b")
            assertTrue("${w.fr}: imsak $a, iftar $b", abs(a) <= 1 && abs(b) <= 1)
        }
    }

    @Test
    fun ramadan1448() {
        assertEquals(LocalDate.of(2027, 2, 8), Hijri.nextRamadan(LocalDate.of(2026, 12, 24), 0).start)
        assertEquals(LocalDate.of(2027, 2, 9), Hijri.nextRamadan(LocalDate.of(2026, 12, 24), 1).start)
        assertEquals(LocalDate.of(2027, 2, 9), Hijri.nextRamadan(LocalDate.of(2027, 3, 1), 1).start)
        // رمضان 1448: حسابيًا 29 يومًا، ويُعرض 30 حتى تثبت الرؤية
        assertEquals("30 رمضان 1448", Hijri.format(LocalDate.of(2027, 3, 9), 0, 30))
        assertEquals("1 شوال 1448", Hijri.format(LocalDate.of(2027, 3, 10), 0, 30))
        assertEquals("1 شوال 1448", Hijri.format(LocalDate.of(2027, 3, 9), 0, 29))
        assertEquals("29 رمضان 1448", Hijri.format(LocalDate.of(2027, 3, 8), 0, 29))
        assertEquals("16 رجب 1448", Hijri.format(LocalDate.of(2026, 12, 25), 0, 30))
        assertEquals(69, WILAYAS.map { it.id }.toSet().size)
    }

    @Test
    fun communesFile() {
        val all = Communes.parse(java.io.File("src/main/res/raw/communes.csv").readText())
        assertEquals(1541, all.size)
        assertEquals(1541, all.map { it.code }.toSet().size)
        for (w in WILAYAS) {
            val seat = all.single { it.wilayaId == w.id && it.isSeat }
            assertTrue(w.fr, abs(seat.lat - w.lat) < 0.001 && abs(seat.lon - w.lon) < 0.001)
        }
    }

    @Test
    fun tripIftar() {
        val all = Communes.parse(java.io.File("src/main/res/raw/communes.csv").readText())
        val algiers = all.first { it.wilayaId == 16 && it.isSeat }
        val oran = all.first { it.wilayaId == 31 && it.isSeat }
        val date = LocalDate.of(2027, 2, 20)
        fun go(depart: Int, duration: Int) = Trip.iftar(algiers, oran, date, depart, duration, all)
        val a = go(20 * 60, 300)
        val b = go(10 * 60, 300)
        val r = go(16 * 60, 300)
        assertEquals(Trip.Where.AT_START, a.where)
        assertEquals(Trip.Where.AT_END, b.where)
        assertEquals(Trip.Where.ON_ROAD, r.where)
        assertTrue(r.minute in a.minute..b.minute && a.minute < b.minute)
    }

    private fun minutes(s: String) = s.substring(0, 2).toInt() * 60 + s.substring(3).toInt()
}
