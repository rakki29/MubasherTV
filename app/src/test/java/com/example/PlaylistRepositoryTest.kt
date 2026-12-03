package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.PlaylistRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlaylistRepositoryTest {

  @Test
  fun `loads all 47 bundled direct channels across categories`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = PlaylistRepository(context)
    val playlist = repo.loadCachedOrBundledPlaylist()

    assertEquals(47, playlist.channels.size)
    assertEquals("aljazeera_ar", playlist.channels[0].id)
    assertEquals("الجزيرة", playlist.channels[0].nameAr)
    assertEquals("snrt_al_aoula", playlist.channels[10].id)
    assertEquals("ma_2m", playlist.channels[17].id)
    assertEquals("fr_france24", playlist.channels[19].id)
    assertEquals("fr_euronews", playlist.channels[28].id)
    assertEquals("fr_france5", playlist.channels[34].id)
    assertEquals("fr_tf1", playlist.channels[35].id)
    assertEquals("fr_m6", playlist.channels[36].id)
    assertEquals("fr_cstar", playlist.channels[46].id)
  }

  @Test
  fun `parses xmltv programme entries for current and next`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = PlaylistRepository(context)

    val now = System.currentTimeMillis()
    val sdf = java.text.SimpleDateFormat("yyyyMMddHHmmss Z", java.util.Locale.US)
    val startNow = sdf.format(java.util.Date(now - 600_000L))
    val endNow = sdf.format(java.util.Date(now + 600_000L))
    val startNext = sdf.format(java.util.Date(now + 600_000L))
    val endNext = sdf.format(java.util.Date(now + 1_800_000L))

    val xml =
      """
      <?xml version="1.0" encoding="UTF-8"?>
      <tv>
        <programme start="$startNow" stop="$endNow" channel="AlJazeera.qa">
          <title lang="ar">نشرة الأخبار</title>
        </programme>
        <programme start="$startNext" stop="$endNext" channel="AlJazeera.qa">
          <title lang="ar">ما وراء الخبر</title>
        </programme>
      </tv>
      """.trimIndent()

    val parsed = repo.parseXmlTv(xml)
    val epg = parsed["AlJazeera.qa"]
    assertNotNull(epg)
    assertEquals("نشرة الأخبار", epg?.current?.title)
    assertEquals("ما وراء الخبر", epg?.next?.title)
  }
}
