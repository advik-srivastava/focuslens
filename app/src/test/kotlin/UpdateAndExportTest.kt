package com.crazifiedstudios.focuslens

import com.crazifiedstudios.focuslens.data.AppRow
import com.crazifiedstudios.focuslens.data.Export
import com.crazifiedstudios.focuslens.data.Fmt
import com.crazifiedstudios.focuslens.data.Names
import com.crazifiedstudios.focuslens.domain.*
import com.crazifiedstudios.focuslens.system.SHORTS
import com.crazifiedstudios.focuslens.system.Updates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class UpdateAndExportTest {
    private val hash = "a".repeat(64)
    private val names = listOf("FocusLens-1.2.0.apk", "FocusLens-with-Shorts-1.2.0.apk")
    private val mine = names[if (SHORTS) 1 else 0]
    private val other = names[if (SHORTS) 0 else 1]
    private fun release(url: String, digest: String) =
        """{"tag_name":"v1.2.0","body":"Notes","assets":[{"name":"notes.txt"},{"name":"$other"},{"name":"$mine","browser_download_url":"$url","digest":"$digest","size":5}]}"""

    private val good = "https://github.com/${BuildConfig.UPDATE_REPO}/releases/download/v1.2.0/FocusLens.apk"

    @Test fun onlyTrustsThisRepositoryAndNeedsAChecksum() {
        assertEquals("1.2.0", Updates.parse(release(good, "sha256:$hash"))!!.version)
        assertNull(Updates.parse(release("https://example.com/FocusLens.apk", "sha256:$hash")))
        assertNull(Updates.parse(release(good, "")))
        assertNull(Updates.parse("""{"tag_name":"v1.2.0","assets":[]}"""))
    }

    @Test fun offersOnlyItsOwnEdition() {
        assertNull(Updates.parse("""{"tag_name":"v1.2.0","assets":[{"name":"$other","browser_download_url":"$good","digest":"sha256:$hash","size":5}]}"""))
    }

    @Test fun comparesVersionsAsNumbers() {
        assertTrue(Updates.newer("1.10.0", "1.9.9"))
        assertTrue(Updates.newer("1.0.1", "1.0"))
        assertFalse(Updates.newer("1.0", "1.0.0"))
        assertFalse(Updates.newer("0.9.9", "1.0.0"))
    }

    @Test fun csvKeepsUnknownApartFromZeroAndDisarmsFormulas() {
        val z = ZoneId.of("Asia/Kolkata")
        val d = LocalDate.of(2026, 12, 10)
        val (a, b) = Day.bounds(d, z)
        val s = listOf(Session("evil", a + 60_000, a + 120_000, EndState.COMPLETE), Session(YOUTUBE, a + 180_000, a + 240_000, EndState.ONGOING))
        val names = Names(listOf(AppRow("evil", "=HYPERLINK(\"x\"),1", "GAME", null, 0, 0)))
        val csv = Export.csvText(listOf(Day(d.minusDays(1), 0, 0, Kind.NONE), Day(d, a, b, Kind.MEASURED), Day(d, a, b, Kind.MEASURED, split(s, a, b))), names, Fmt(false, z)).lines()
        assertTrue(csv[1].endsWith("no record"))
        assertTrue(csv[2].contains(",0,") && csv[2].endsWith("\"recorded, no use\""))
        assertTrue(csv[3].startsWith("2026-12-10,\"'=HYPERLINK(\"\"x\"\"),1\",evil,Game,2026-12-10T00:01:00+05:30"))
        assertTrue(csv[4].contains("not available"))
    }

    @Test fun readsTakeoutAndSkipsWhatIsNotAVideo() {
        val json = """[
          {"header":"YouTube","title":"Watched A video","titleUrl":"https://www.youtube.com/watch?v=1","subtitles":[{"name":"Chan","url":"u"}],"time":"2026-12-01T10:00:00.5Z","products":["YouTube"]},
          {"header":"YouTube","title":"Viewed a post","time":"2026-12-01T10:00:00Z"},
          {"header":"YouTube","title":"Watched B","titleUrl":"https://www.youtube.com/watch?v=2","time":"nonsense"}]"""
        val v = Export.watched(json.byteInputStream()).single()
        assertEquals("A video" to "Chan", v.title to v.channel)
        assertNotNull(v.time)
    }

    @Test fun durationsNeverRoundUseDownToNothing() {
        val f = Fmt(false, ZoneId.of("UTC"))
        assertEquals(listOf("0m", "<1m", "1m", "59m", "1h 00m", "10h 05m"), listOf(0L, 5_000, 45_000, 59 * 60_000L, 3_600_000, 36_300_000).map(f::dur))
    }
}
