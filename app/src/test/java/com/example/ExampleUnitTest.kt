package com.example

import androidx.compose.ui.unit.LayoutDirection
import com.example.config.AppConstants
import com.example.data.PlaylistRepository
import com.example.i18n.AppLanguage
import com.example.i18n.AppStringsProvider
import com.example.model.Channel
import com.example.model.ChannelEpg
import com.example.model.EpgProgram
import com.example.model.PlaylistData
import com.example.player.SnrtStreamResolver
import com.example.player.SnrtTokenStore
import com.example.ui.CategoryKeys
import com.example.ui.MubasherUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
  @Test
  fun defaultLanguageIsEnglishLtrAndArabicIsRtl() {
    assertEquals(AppLanguage.ENGLISH, AppLanguage.fromCode(null))
    assertEquals(LayoutDirection.Ltr, AppLanguage.ENGLISH.layoutDirection)
    assertEquals(LayoutDirection.Rtl, AppLanguage.ARABIC.layoutDirection)
    assertEquals(LayoutDirection.Ltr, AppLanguage.FRENCH.layoutDirection)

    val enStrings = AppStringsProvider.forLanguage(AppLanguage.ENGLISH)
    val arStrings = AppStringsProvider.forLanguage(AppLanguage.ARABIC)
    val frStrings = AppStringsProvider.forLanguage(AppLanguage.FRENCH)
    assertEquals("Settings", enStrings.settingsTitle)
    assertEquals("الإعدادات", arStrings.settingsTitle)
    assertEquals("Paramètres", frStrings.settingsTitle)
  }

  @Test
  fun channelDisplayNameRespectsLanguage() {
    val ch =
      Channel(
        number = 1,
        id = "aj",
        nameAr = "الجزيرة",
        nameEn = "Al Jazeera",
        logoUrl = "https://example.com/aj.png",
        streamUrl = "https://example.com/aj.m3u8",
        epgId = "AlJazeera.qa",
      )
    assertEquals("Al Jazeera", ch.displayName(AppLanguage.ENGLISH))
    assertEquals("الجزيرة", ch.displayName(AppLanguage.ARABIC))
    assertEquals("Al Jazeera", ch.displayName(AppLanguage.FRENCH))
  }

  @Test
  fun builtInDefaultPlaylistUrlMatchesSpecification() {
    assertTrue(
      AppConstants.DEFAULT_PLAYLIST_URL ==
        "https://gist.githubusercontent.com/rakki29/48dc78847aac15c0d07a38749b38c259/raw/newslive.m3u"
    )
  }

  @Test
  fun allLanguagesProvideFull24HourEpgTitles() {
    AppLanguage.entries.forEach { lang ->
      val strings = AppStringsProvider.forLanguage(lang)
      assertEquals(24, strings.epgHourlyTitles.size)
    }
  }

  @Test
  fun allSevenSnrtChannelsPresentWithValidStreamsLogosAndEpgIds() {
    val snrt = PlaylistRepository.BUILT_IN_SNRT_CHANNELS
    assertEquals(7, snrt.size)

    val expected =
      mapOf(
        "snrt_al_aoula" to Triple(
          "https://cdn.live.easybroadcast.io/abr_corp/73_aloula_w1dqfwm/playlist_dvr.m3u8",
          "https://upload.wikimedia.org/wikipedia/commons/e/e4/%D8%B4%D8%B9%D8%A7%D8%B1_%D9%82%D9%86%D8%A7%D8%A9_%D8%A7%D9%84%D8%A3%D9%88%D9%84%D9%89_Al_Aoula_Tv_Logo.png",
          "AlAoula.ma",
        ),
        "snrt_laayoune" to Triple(
          "https://cdn.live.easybroadcast.io/abr_corp/73_laayoune_pgagr52/playlist_dvr.m3u8",
          "https://commons.wikimedia.org/wiki/Special:FilePath/Laayoune_Tv.png?width=320",
          "AlAoulaLaayoune.ma",
        ),
        "snrt_al_maghribia" to Triple(
          "https://cdn.live.easybroadcast.io/abr_corp/73_almaghribia_83tz85q/playlist_dvr.m3u8",
          "https://upload.wikimedia.org/wikipedia/commons/e/e3/Almaghribiax2.png",
          "AlMaghribia.ma",
        ),
        "snrt_arryadia" to Triple(
          "https://cdn.live.easybroadcast.io/abr_corp/73_arryadia_k2tgcj0/playlist_dvr.m3u8",
          "https://upload.wikimedia.org/wikipedia/commons/0/03/Logo%2Barryadia%2Bmorocco.png",
          "Arryadia.ma",
        ),
        "snrt_tamazight" to Triple(
          "https://cdn.live.easybroadcast.io/abr_corp/73_tamazight_tccybxt/playlist_dvr.m3u8",
          "https://commons.wikimedia.org/wiki/Special:FilePath/Tamazight-tv-chaine.png?width=320",
          "TamazightTV.ma",
        ),
        "snrt_athaqafia" to Triple(
          "https://cdn.live.easybroadcast.io/abr_corp/73_arrabia_hthcj4p/playlist_dvr.m3u8",
          "https://commons.wikimedia.org/wiki/Special:FilePath/Logo_tv_med_arrabia_nouveau.png?width=320",
          "Athaqafia.ma",
        ),
        "snrt_assadissa" to Triple(
          "https://cdn.live.easybroadcast.io/abr_corp/73_assadissa_7b7u5n1/playlist_dvr.m3u8",
          "https://upload.wikimedia.org/wikipedia/commons/7/7e/Assadissa.png",
          "Assadissa.ma",
        ),
      )

    expected.forEach { (id, info) ->
      val channel = snrt.firstOrNull { it.id == id }
      assertNotNull("Missing channel $id", channel)
      assertEquals(info.first, channel!!.streamUrl)
      assertEquals(info.second, channel.logoUrl)
      assertEquals(info.third, channel.epgId)
      assertEquals(PlaylistRepository.CATEGORY_SNRT_MAROC, channel.category)
      assertEquals("MA", channel.country)
      assertTrue(channel.backupStreamUrl.isNotBlank())
    }

    assertTrue(
      PlaylistRepository.INSTANT_FALLBACK_CHANNELS.map { it.id }.containsAll(expected.keys)
    )
  }

  @Test
  fun ensureBuiltInSnrtChannelsUpgradesStaleCacheAndAvoidsDuplicates() {
    val staleSnrt =
      Channel(
        number = 11,
        id = "snrt_al_aoula",
        nameAr = "الأولى",
        nameEn = "Al Aoula",
        logoUrl = "https://www.snrtlive.ma/assets/img/channels/aoula.png",
        streamUrl = "https://live.snrtlive.ma/aoula/smil:aoula.smil/playlist.m3u8",
        epgId = "AlAoula.ma",
        category = "News",
      )
    val newsCh =
      Channel(
        number = 1,
        id = "aljazeera_ar",
        nameAr = "الجزيرة",
        nameEn = "Al Jazeera",
        logoUrl = "",
        streamUrl = "https://live-hls-web-aja.getaj.net/AJA/index.m3u8",
        epgId = "AlJazeera.qa",
        category = "news",
      )

    val mergedOnce =
      PlaylistRepository.ensureBuiltInSnrtChannels(
        PlaylistData(updatedAt = "12:00", epgUrl = "", channels = listOf(newsCh, staleSnrt))
      )
    assertEquals(8, mergedOnce.channels.size)
    assertEquals((1..8).toList(), mergedOnce.channels.map { it.number })
    val upgradedAoula = mergedOnce.channels.first { it.id == "snrt_al_aoula" }
    assertTrue(upgradedAoula.streamUrl.contains("easybroadcast.io"))
    assertFalse(upgradedAoula.logoUrl.contains("assets/img/channels"))
    assertEquals(PlaylistRepository.CATEGORY_SNRT_MAROC, upgradedAoula.category)

    val mergedTwice = PlaylistRepository.ensureBuiltInSnrtChannels(mergedOnce)
    assertEquals(8, mergedTwice.channels.size)
  }

  @Test
  fun newsAndSnrtMarocCategoriesAreStrictlySeparated() {
    val state =
      MubasherUiState(
        channels = PlaylistRepository.INSTANT_FALLBACK_CHANNELS,
        selectedCategory = CategoryKeys.NEWS,
      )

    assertTrue(CategoryKeys.NEWS in state.availableCategories)
    assertTrue(CategoryKeys.SNRT_MAROC in state.availableCategories)
    assertEquals(5, state.sidebarChannels.size)
    assertTrue(state.sidebarChannels.none { it.id.startsWith("snrt_") })

    val snrtOnlyState = state.copy(selectedCategory = CategoryKeys.SNRT_MAROC)
    assertEquals(7, snrtOnlyState.sidebarChannels.size)
    assertTrue(
      snrtOnlyState.sidebarChannels.all { it.category == PlaylistRepository.CATEGORY_SNRT_MAROC }
    )
  }

  @Test
  fun findEpgForChannelSupportsTvgIdAliasesAndCaseInsensitivity() {
    val arryadia = PlaylistRepository.BUILT_IN_SNRT_CHANNELS.first { it.id == "snrt_arryadia" }
    val prog = EpgProgram("arriyadia.ma", "Botola Pro Live", "", 100L, 200L)
    val epgMap = mapOf("arriyadia.ma" to ChannelEpg(current = prog, next = null))

    val resolved = PlaylistRepository.findEpgForChannel(arryadia, epgMap)
    assertNotNull(resolved)
    assertEquals("Botola Pro Live", resolved?.current?.title)

    AppLanguage.entries.forEach { lang ->
      assertNotNull(PlaylistRepository.snrtHourlyTitles(arryadia, lang))
    }
  }

  @Test
  fun snrtStreamResolverExtractsPageUrlAndSignsEasyBroadcastToken() {
    SnrtTokenStore.clearAll()
    val sampleHtml =
      """<script>var src = "https:\/\/cdn.live.easybroadcast.io\/abr_corp\/73_aloula_w1dqfwm\/playlist_dvr.m3u8";</script>"""
    val extracted = SnrtStreamResolver.extractM3u8FromHtml(sampleHtml)
    assertEquals(
      "https://cdn.live.easybroadcast.io/abr_corp/73_aloula_w1dqfwm/playlist_dvr.m3u8",
      extracted,
    )

    val signed =
      SnrtStreamResolver.applyTokenResponse(
        extracted!!,
        "token=abc123xyz&expires=1893456000",
      )
    assertEquals(
      "https://cdn.live.easybroadcast.io/abr_corp/73_aloula_w1dqfwm/playlist_dvr.m3u8?token=abc123xyz&expires=1893456000",
      signed,
    )

    val childQuery =
      SnrtTokenStore.getTokenQueryFor(
        "https://cdn.live.easybroadcast.io/abr_corp/73_aloula_w1dqfwm/corp/73_aloula_w1dqfwm_720p/chunks_dvr.m3u8"
      )
    assertEquals("token=abc123xyz&expires=1893456000", childQuery)
  }

  @Test
  fun snrtTokenStoreStrictlyIsolatesChannelsAndNeverUsesAbrCorpKey() {
    SnrtTokenStore.clearAll()
    val arryadiaUrl = "https://cdn.live.easybroadcast.io/abr_corp/73_arryadia_k2tgcj0/playlist_dvr.m3u8"
    val aloulaUrl = "https://cdn.live.easybroadcast.io/abr_corp/73_aloula_w1dqfwm/playlist_dvr.m3u8"
    val aloulaSegmentUrl =
      "https://edge01.cdn.live.easybroadcast.io/abr_corp/73_aloula_w1dqfwm_720p/12345.ts"

    assertEquals("73_arryadia_k2tgcj0", SnrtTokenStore.extractStreamKey(arryadiaUrl))
    assertEquals("73_aloula_w1dqfwm", SnrtTokenStore.extractStreamKey(aloulaUrl))
    assertEquals("73_aloula_w1dqfwm", SnrtTokenStore.extractStreamKey(aloulaSegmentUrl))

    SnrtTokenStore.putTokenQuery(arryadiaUrl, "token=arryadia_tok&expires=1893456000")
    assertEquals("token=arryadia_tok&expires=1893456000", SnrtTokenStore.getTokenQueryFor(arryadiaUrl))
    // Al Aoula must NOT receive Arryadia's token!
    assertEquals(null, SnrtTokenStore.getTokenQueryFor(aloulaUrl))
  }

  @Test
  fun snrtStreamResolverExtractsIframesIdsAndMaM3uUpdatesModeledOnArryadia() {
    val iframeAndIdHtml =
      """
      <iframe src="https://snrt.player.easybroadcast.io/embed/player.html?stream=73_laayoune_pgagr52"></iframe>
      <script>window.snrtCfg = {"streamId": "73_laayoune_pgagr52"};</script>
      """.trimIndent()

    val iframes = SnrtStreamResolver.extractPlayerIframeUrls(iframeAndIdHtml)
    assertEquals(
      listOf("https://snrt.player.easybroadcast.io/embed/player.html?stream=73_laayoune_pgagr52"),
      iframes,
    )

    val candidates = SnrtStreamResolver.extractStreamCandidatesFromHtml(iframeAndIdHtml)
    assertTrue(
      "https://cdn.live.easybroadcast.io/abr_corp/73_laayoune_pgagr52/playlist_dvr.m3u8" in candidates
    )
    assertTrue(
      "https://cdn.live.easybroadcast.io/ts_corp/73_laayoune_pgagr52/playlist_dvr.m3u8" in candidates
    )

    val sampleMaM3u =
      """
      #EXTM3U
      #EXTINF:-1 tvg-id="2M.ma",2M Monde
      https://example.com/2m.m3u8
      #EXTINF:-1 tvg-id="AlAoula.ma",Al Aoula
      https://cdn.live.easybroadcast.io/abr_corp/73_aloula_new123/playlist_dvr.m3u8
      #EXTINF:-1 tvg-id="Assadissa.ma",Assadissa
      https://cdnamd-hls-globecast.akamaized.net/live/ramdisk/assadissa/hls_snrt/index.m3u8
      """.trimIndent()

    val parsedUpdates = SnrtStreamResolver.parseSnrtUpdatesFromM3u(sampleMaM3u)
    assertEquals(2, parsedUpdates.size)
    assertTrue(
      "https://cdn.live.easybroadcast.io/abr_corp/73_aloula_new123/playlist_dvr.m3u8" in
        parsedUpdates["snrt_al_aoula"].orEmpty()
    )
    assertTrue(
      "https://cdnamd-hls-globecast.akamaized.net/live/ramdisk/assadissa/hls_snrt/index.m3u8" in
        parsedUpdates["snrt_assadissa"].orEmpty()
    )
  }
}
