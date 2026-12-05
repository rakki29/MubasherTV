package com.example.dvr

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.example.data.PlaylistRepository
import com.example.data.RecordingRepository
import com.example.util.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class DvrBootAndAlarmReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent?) {
    val action = intent?.action ?: return
    val isHandledAction =
      action == Intent.ACTION_BOOT_COMPLETED ||
        action == ACTION_QUICKBOOT_POWERON ||
        action == ACTION_HTC_QUICKBOOT_POWERON ||
        action == Intent.ACTION_MY_PACKAGE_REPLACED ||
        action == DvrAlarmScheduler.ACTION_RUN_DVR_ALARM
    if (!isHandledAction) return

    val pendingResult = goAsync()
    val appCtx = context.applicationContext
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        val now = System.currentTimeMillis()
        val recRepo = RecordingRepository(appCtx)
        recRepo.purgeExpiredRecordings(now)

        val scheduled = recRepo.getScheduledRecordings().filter { it.programEndMillis > now + 5_000L }
        val dailyRules = recRepo.getDailyRules()
        val tzMode = PlaylistRepository(appCtx).getEpgTimeZoneMode()
        val triggeredKeys = DvrAlarmScheduler.getTriggeredDailyKeys(appCtx)
        val next =
          DvrAlarmScheduler.computeNextTrigger(
            scheduled = scheduled,
            dailyRules = dailyRules,
            timeZoneMode = tzMode,
            nowMillis = now,
            triggeredDailyKeys = triggeredKeys,
          )

        val isDueSoon = next != null && next.triggerAtMillis <= now + 120_000L
        if (isDueSoon) {
          AppLogger.log("DvrBootAndAlarmReceiver starting background DVR service ($action)")
          val serviceIntent = Intent(appCtx, DvrRecordingService::class.java)
          ContextCompat.startForegroundService(appCtx, serviceIntent)
        }
        DvrAlarmScheduler.syncAlarms(appCtx)
      } catch (t: Throwable) {
        AppLogger.logError("DvrBootAndAlarmReceiver.onReceive", t)
      } finally {
        runCatching { pendingResult.finish() }
      }
    }
  }

  companion object {
    private const val ACTION_QUICKBOOT_POWERON = "android.intent.action.QUICKBOOT_POWERON"
    private const val ACTION_HTC_QUICKBOOT_POWERON = "com.htc.intent.action.QUICKBOOT_POWERON"
  }
}
