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
import com.example.ui.CategoryKeys
import com.example.ui.MubasherUiState
import org.junit.Assert.assertEquals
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
  fun allSevenSnrtChannelsPresentWithExactUrlsLogosAndEpgIds() {
    val snrt = PlaylistRepository.BUILT_IN_SNRT_CHANNELS
    assertEquals(7, snrt.size)

    val expected =
      mapOf(
        "snrt_al_aoula" to Triple(
          "https://live.snrtlive.ma/aoula/smil:aoula.smil/playlist.m3u8",
          "https://www.snrtlive.ma/assets/img/channels/aoula.png",
          "AlAoula.ma",
        ),
        "snrt_laayoune" to Triple(
          "https://live.snrtlive.ma/laayoune/smil:laayoune.smil/playlist.m3u8",
          "https://www.snrtlive.ma/assets/img/channels/laayoune.png",
          "AlAoulaLaayoune.ma",
        ),
        "snrt_al_maghribia" to Triple(
          "https://live.snrtlive.ma/maghribia/smil:maghribia.smil/playlist.m3u8",
          "https://www.snrtlive.ma/assets/img/channels/maghribia.png",
          "AlMaghribia.ma",
        ),
        "snrt_arryadia" to Triple(
          "https://live.snrtlive.ma/arryadia/smil:arryadia.smil/playlist.m3u8",
          "https://www.snrtlive.ma/assets/img/channels/arryadia.png",
          "Arryadia.ma",
        ),
        "snrt_tamazight" to Triple(
          "https://live.snrtlive.ma/tamazight/smil:tamazight.smil/playlist.m3u8",
          "https://www.snrtlive.ma/assets/img/channels/tamazight.png",
          "TamazightTV.ma",
        ),
        "snrt_athaqafia" to Triple(
          "https://live.snrtlive.ma/athaqafia/smil:athaqafia.smil/playlist.m3u8",
          "https://www.snrtlive.ma/assets/img/channels/athaqafia.png",
          "Athaqafia.ma",
        ),
        "snrt_assadissa" to Triple(
          "https://live.snrtlive.ma/assadissa/smil:assadissa.smil/playlist.m3u8",
          "https://www.snrtlive.ma/assets/img/channels/assadissa.png",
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
    }

    assertTrue(
      PlaylistRepository.INSTANT_FALLBACK_CHANNELS.map { it.id }.containsAll(expected.keys)
    )
  }

  @Test
  fun ensureBuiltInSnrtChannelsMergesMissingWithoutDuplicates() {
    val remoteWithoutSnrt =
      PlaylistData(
        updatedAt = "12:00",
        epgUrl = "",
        channels =
          listOf(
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
          ),
      )

    val mergedOnce = PlaylistRepository.ensureBuiltInSnrtChannels(remoteWithoutSnrt)
    assertEquals(8, mergedOnce.channels.size)
    assertEquals((1..8).toList(), mergedOnce.channels.map { it.number })

    val mergedTwice = PlaylistRepository.ensureBuiltInSnrtChannels(mergedOnce)
    assertEquals(8, mergedTwice.channels.size)
  }

  @Test
  fun newsCategoryIncludesSnrtAndSnrtCategoryFiltersOnlySnrt() {
    val state =
      MubasherUiState(
        channels = PlaylistRepository.INSTANT_FALLBACK_CHANNELS,
        selectedCategory = CategoryKeys.NEWS,
      )

    assertTrue(CategoryKeys.NEWS in state.availableCategories)
    assertTrue(CategoryKeys.SNRT_MAROC in state.availableCategories)
    assertEquals(12, state.sidebarChannels.size)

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
}
