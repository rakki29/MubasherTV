package com.example

import androidx.compose.ui.unit.LayoutDirection
import com.example.config.AppConstants
import com.example.i18n.AppLanguage
import com.example.i18n.AppStringsProvider
import com.example.model.Channel
import org.junit.Assert.assertEquals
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
}
