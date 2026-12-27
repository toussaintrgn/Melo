package org.francestudent.melo

import org.francestudent.melo.data.DecodingException
import org.francestudent.melo.data.RadioDirectory
import org.francestudent.melo.data.RadioGenre
import org.francestudent.melo.data.RadioID
import org.francestudent.melo.data.RadioRegistry
import org.francestudent.melo.data.RadioStation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioTest {
    private val sample = """
        [
          {
            "stationuuid": "abc-123",
            "name": "  FIP  ",
            "url": "http://insecure.example/stream",
            "url_resolved": "https://icecast.radiofrance.fr/fip-midfi.mp3",
            "favicon": "https://www.radiofrance.fr/favicon.png",
            "countrycode": "FR",
            "tags": " jazz, soul , , public ",
            "codec": "mp3",
            "bitrate": 128,
            "hls": 0
          },
          {
            "stationuuid": "plain-http",
            "name": "Insecure",
            "url": "http://only-http.example/stream.mp3",
            "codec": "MP3",
            "bitrate": 128
          },
          {
            "stationuuid": "bad-codec",
            "name": "Ogg only",
            "url": "https://ogg.example/stream.ogg",
            "codec": "OGG",
            "bitrate": 128
          },
          {
            "stationuuid": "hls-station",
            "name": "HLS Radio",
            "url": "https://hls.example/live/master.m3u8",
            "favicon": "http://hls.example/icon.png",
            "countrycode": "US",
            "codec": "UNKNOWN",
            "hls": 1
          },
          {
            "stationuuid": "no-name",
            "name": "   ",
            "url": "https://nolabel.example/stream.mp3",
            "codec": "AAC"
          }
        ]
    """.trimIndent()

    @Test fun decodesAndFiltersStations() {
        val stations = RadioStation.decode(sample)
        assertEquals(listOf("abc-123", "hls-station"), stations.map { it.id })
        assertEquals(stations to 5, RadioStation.decodeWithCount(sample))

        val fip = stations[0]
        assertEquals("FIP", fip.name)
        assertEquals("https://icecast.radiofrance.fr/fip-midfi.mp3", fip.streamUrl)
        assertEquals("https://www.radiofrance.fr/favicon.png", fip.artworkUrl)
        assertEquals("FR", fip.countryCode)
        assertEquals(listOf("jazz", "soul", "public"), fip.tags)
        assertEquals("MP3", fip.codec)
        assertEquals(128, fip.bitrate)
        assertNotNull(fip.countryName)
        assertFalse(fip.isHls)
        assertTrue(fip.details.endsWith("jazz, soul · MP3 128 kbit/s"))
        assertEquals("France · jazz, soul · MP3 128 kbit/s", fip.details.replace(fip.countryName.orEmpty(), "France"))

        val hls = stations[1]
        assertTrue(hls.isHls)
        assertNull(hls.artworkUrl)
        assertEquals("US", hls.countryCode)
        assertEquals("UNKNOWN", hls.codec)
    }

    @Test fun invalidJsonThrows() {
        assertThrows(DecodingException::class.java) { RadioStation.decode("<html>") }
        assertThrows(DecodingException::class.java) { RadioStation.decode("{}") }
    }

    @Test fun trackWrapsIdAndCountry() {
        val station = RadioStation(
            "abc-123", "FIP", "https://icecast.example/fip.mp3",
            artworkUrl = "https://example.com/a.png", countryCode = "FR", tags = listOf("jazz"),
        )
        val track = station.track
        assertEquals("radio.abc-123", track.id)
        assertEquals("FIP", track.title)
        assertEquals("https://example.com/a.png", track.artworkUrl)
        assertTrue(track.isLive)
        assertFalse(track.isDownloadable)
        assertNull(track.shareUrl)
        assertTrue(track.artistName.startsWith("En direct") || track.artistName.startsWith("Live"))
        assertEquals("Detail nulls", "", RadioStation("x", "X", "https://x.example/s").details)
    }

    @Test fun serialisesFavorites() {
        val stations = listOf(
            RadioStation("a", "A", "https://a.example/s.mp3", "https://a.example/i.png", "FR", listOf("pop", "rock"), "MP3", 128),
            RadioStation("b", "B", "https://b.example/s.m3u8", null, null, emptyList(), null, null, isHls = true),
        )
        val json = RadioStation.listToJson(stations)
        assertEquals(stations, RadioStation.listFromJson(json))
        assertEquals(emptyList<RadioStation>(), RadioStation.listFromJson("broken"))
    }

    @Test fun queryParametersFollowDirectoryRules() {
        val all = RadioDirectory.queryParameters("fip", "FR", "jazz", 60)
        assertEquals(
            listOf(
                "hidebroken" to "true", "is_https" to "true", "order" to "clickcount",
                "reverse" to "true", "limit" to "60", "offset" to "60",
                "name" to "fip", "countrycode" to "FR", "tag" to "jazz",
            ),
            all,
        )
        val bare = RadioDirectory.queryParameters("", "", null, 0)
        assertEquals(6, bare.size)
    }

    @Test fun genresPutHardtekkFirst() {
        val genres = RadioGenre.all()
        assertEquals(listOf("hardstyle", "techno"), genres.take(2).map { it.tag })
        assertEquals(genres.size, genres.map { it.tag }.distinct().size)
        assertEquals("Années 2000", RadioGenre("00s").title)
        assertEquals("Hip-hop", RadioGenre("hip hop").title)
        assertEquals("Lo-fi", RadioGenre("lofi").title)
        assertEquals("Classique", RadioGenre("classical").title)
        assertEquals("Infos", RadioGenre("news").title)
        assertEquals("Pop", RadioGenre("pop").title)
    }

    @Test fun idsAndRegistry() {
        assertEquals("radio.abc", RadioID.wrap("abc"))
        assertEquals("abc", RadioID.unwrap("radio.abc"))
        assertEquals("ytId", RadioID.unwrap("ytId"))
        assertTrue(RadioID.isRadio("radio.abc"))
        assertFalse(RadioID.isRadio("abc"))

        val station = RadioStation("id-1", "One", "https://one.example/s.mp3")
        RadioRegistry.remember(listOf(station))
        assertNotNull(RadioRegistry.station("id-1"))
        assertEquals(station, RadioRegistry.station("id-1"))
        RadioRegistry.clear()
        assertNull(RadioRegistry.station("id-1"))
    }
}
