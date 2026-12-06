package de.tecali.scootercontrol

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

class CopDetectionService : Service() {

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP) {
      (application as ScooterApp).controller.stopRide()
      ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
      stopSelf()
      return START_NOT_STICKY
    }

    createChannel()
    val started = try {
      ServiceCompat.startForeground(this, NOTIF_ID, buildNotification(), foregroundTypes(this))
      true
    } catch (e: Exception) {
      false
    }
    if (!started) stopSelf()
    return START_NOT_STICKY
  }

  private fun buildNotification(): Notification {
    val openIntent = Intent(this, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val open = PendingIntent.getActivity(
      this,
      0,
      openIntent,
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    val stopIntent = Intent(this, CopDetectionService::class.java).apply { action = ACTION_STOP }
    val stop = PendingIntent.getService(
      this,
      1,
      stopIntent,
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_stat_scooter)
      .setContentTitle(getString(R.string.notif_title))
      .setContentText(getString(R.string.notif_text))
      .setContentIntent(open)
      .addAction(0, getString(R.string.notif_stop), stop)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setCategory(NotificationCompat.CATEGORY_SERVICE)
      .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
      .build()
  }

  private fun createChannel() {
    val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val channel = NotificationChannel(
      CHANNEL_ID,
      getString(R.string.notif_channel_name),
      NotificationManager.IMPORTANCE_LOW,
    )
    mgr.createNotificationChannel(channel)
  }

  companion object {
    const val CHANNEL_ID = "scooter_cop_detection_channel"
    const val NOTIF_ID = 1042
    const val ACTION_START = "de.tecali.scootercontrol.action.START"
    const val ACTION_STOP = "de.tecali.scootercontrol.action.STOP"

    private fun has(context: Context, permission: String): Boolean =
      ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun foregroundTypes(context: Context): Int {
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return 0
      var type = 0
      if (has(context, Manifest.permission.ACCESS_FINE_LOCATION)) {
        type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
      }
      val bluetoothOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        has(context, Manifest.permission.BLUETOOTH_CONNECT)
      if (bluetoothOk) {
        type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
      }
      return type
    }

    fun start(context: Context) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && foregroundTypes(context) == 0) return
      try {
        val i = Intent(context, CopDetectionService::class.java).apply { action = ACTION_START }
        ContextCompat.startForegroundService(context, i)
      } catch (e: Exception) {
      }
    }

    fun stop(context: Context) {
      try {
        context.stopService(Intent(context, CopDetectionService::class.java))
      } catch (e: Exception) {
      }
    }
  }
}
