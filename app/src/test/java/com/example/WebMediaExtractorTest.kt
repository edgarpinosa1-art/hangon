package com.example

import com.example.data.extractor.WebMediaExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebMediaExtractorTest {

    @Test
    fun normalizeUrl_prependsHttpsWhenSchemeMissing() {
        assertEquals("https://animerevival.xyz/", WebMediaExtractor.normalizeUrl("animerevival.xyz/"))
        assertEquals("https://nmovies.cc/", WebMediaExtractor.normalizeUrl("https://nmovies.cc/"))
        assertEquals("", WebMediaExtractor.normalizeUrl("   "))
    }

    @Test
    fun classifyStreamUrl_detectsHlsDashMp4AndSkipsTsFragments() {
        assertEquals("HLS M3U8", WebMediaExtractor.classifyStreamUrl("https://cdn.site.com/master.m3u8?token=abc"))
        assertEquals("DASH MPD", WebMediaExtractor.classifyStreamUrl("https://cdn.site.com/stream.mpd"))
        assertEquals("MP4", WebMediaExtractor.classifyStreamUrl("https://cdn.site.com/movie.mp4"))
        assertNull(WebMediaExtractor.classifyStreamUrl("https://cdn.site.com/seg_01.ts?hash=123"))
        assertNull(WebMediaExtractor.classifyStreamUrl("https://cdn.site.com/poster.jpg"))
    }

    @Test
    fun cleanTitleAndEpisode_stripsNoiseAndExtractsEpisodeInfo() {
        val parsed = WebMediaExtractor.cleanTitleAndEpisode(
            rawTitle = "Watch Solo Leveling Episode 12 Eng Sub HD",
            url = "https://animerevival.xyz/watch/solo-leveling-ep-12"
        )
        assertEquals("Solo Leveling", parsed.cleanTitle)
        assertEquals("solo leveling", parsed.normalizedKey)
        assertEquals(12, parsed.episodeNumber)

        val seParsed = WebMediaExtractor.cleanTitleAndEpisode("Inception S02E05 1080p")
        assertEquals("Inception", seParsed.cleanTitle)
        assertEquals(2, seParsed.seasonNumber)
        assertEquals(5, seParsed.episodeNumber)
    }

    @Test
    fun isJunkNavLink_filtersMenuAndPaginationLinks() {
        assertTrue(WebMediaExtractor.isJunkNavLink("Login", "https://site.com/login"))
        assertTrue(WebMediaExtractor.isJunkNavLink("2", "https://site.com/page/2"))
        assertFalse(WebMediaExtractor.isJunkNavLink("Attack on Titan", "https://site.com/anime/aot"))
    }

    @Test
    fun parseLinksFromText_parsesPlainUrlsTitlesAndExtinf() {
        val txt = """
            #EXTM3U
            #EXTINF:-1,My Movie Stream
            https://cdn.example.com/movie.m3u8
            Cyber City | https://ronflix.pages.dev/movie/1
            https://animerevival.xyz/
        """.trimIndent()

        val entries = WebMediaExtractor.parseLinksFromText(txt)
        assertEquals(3, entries.size)
        assertEquals("https://cdn.example.com/movie.m3u8", entries[0].url)
        assertEquals("My Movie Stream", entries[0].customTitle)
        assertEquals("Cyber City", entries[1].customTitle)
        assertEquals("https://animerevival.xyz/", entries[2].url)
    }

    @Test
    fun isAdOrPopupHost_identifiesKnownAdNetworks() {
        assertTrue(WebMediaExtractor.isAdOrPopupHost("https://a.popads.net/click"))
        assertFalse(WebMediaExtractor.isAdOrPopupHost("https://ronflix.pages.dev/watch/123"))
    }

    @Test
    fun inferGenresAndLanguage_extractsMetadataFromCues() {
        assertTrue(WebMediaExtractor.inferGenres("Trending Action & Sci-Fi Movies").contains("Action"))
        assertEquals("Tagalog / Filipino", WebMediaExtractor.inferLanguage("Pinoy Tagalog Dubbed 2025"))
        assertEquals("Japanese • Eng Sub", WebMediaExtractor.inferLanguage("Episode 12 Sub", "anime"))
        assertEquals("Anime", WebMediaExtractor.inferMediaKind("Anime", "https://animerevival.xyz/watch/1"))
    }

    @Test
    fun parseDomPayloadJson_extractsStreamsCardsEpisodesAndLanguage() {
        val sampleJson = """
            {
              "pageTitle": "RonFlix",
              "faviconUrl": "https://ronflix.pages.dev/favicon.ico",
              "description": "Stream movies and anime.",
              "language": "en-US",
              "streams": [
                {"url": "https://edge.cdn/video/index.m3u8", "kind": "VIDEO"}
              ],
              "cards": [
                {
                  "title": "Watch Cyber Horizon Episode 1 (2025)",
                  "pageUrl": "https://ronflix.pages.dev/movie/10",
                  "posterUrl": "https://ronflix.pages.dev/p/10.jpg",
                  "sectionGenre": "Action & Sci-Fi",
                  "badgeText": "2025 Eng Dub"
                }
              ],
              "episodes": [
                {"title": "Episode 1", "pageUrl": "https://ronflix.pages.dev/movie/10/ep-1", "episodeNumber": 1},
                {"title": "Episode 2", "pageUrl": "https://ronflix.pages.dev/movie/10/ep-2", "episodeNumber": 2}
              ]
            }
        """.trimIndent()

        val (payload, items, episodes) = WebMediaExtractor.parseDomPayloadJson(
            rawJson = sampleJson,
            portalUrl = "https://ronflix.pages.dev/",
            currentPageUrl = "https://ronflix.pages.dev/"
        )

        assertEquals("RonFlix", payload?.pageTitle)
        assertEquals(2, items.size)
        assertEquals("HLS M3U8", items[0].item.formatLabel)
        assertEquals("Cyber Horizon (2025)", items[1].item.title)
        assertEquals("2025", items[1].item.releaseYear)
        assertTrue(items[1].item.genre.contains("Action"))
        assertEquals("English Dub", items[1].item.language)
        assertEquals(2, episodes.size)
        assertEquals(2, episodes[1].episodeNumber)
    }

    @Test
    fun upgradePosterUrl_upgradesLowResAndRejectsPlaceholders() {
        assertEquals(
            "https://image.tmdb.org/t/p/w500/abc123.jpg",
            WebMediaExtractor.upgradePosterUrl("https://image.tmdb.org/t/p/w185/abc123.jpg")
        )
        assertEquals(
            "https://cdn.site.com/posters/1.jpg",
            WebMediaExtractor.upgradePosterUrl("/posters/1.jpg", "https://cdn.site.com/movies")
        )
        assertEquals("", WebMediaExtractor.upgradePosterUrl("data:image/gif;base64,R0lGODlhAQABAAAAACw="))
        assertEquals("", WebMediaExtractor.upgradePosterUrl("https://site.com/assets/loading.gif"))
    }

    @Test
    fun cleanTitle_stripsRatingsAndDurations() {
        val cleaned = WebMediaExtractor.cleanTitleAndEpisode("HD 8.6 Spirited Away IMDb 8.6 125m")
        assertEquals("Spirited Away", cleaned.cleanTitle)
    }
}
