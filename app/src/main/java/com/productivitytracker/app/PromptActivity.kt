package com.productivitytracker.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class PromptActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_SET_MINUTES = "set_minutes"
        const val EXTRA_GREEN_MINUTES = "green_minutes"
        const val EXTRA_RED_MINUTES = "red_minutes"
        const val RESULT_GREEN = 1
        const val RESULT_RED = 2
        private const val CHANNEL_ID = "alarm_channel"
        private const val NOTIFICATION_ID = 1001
    }

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Show on lock screen
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
            WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        )

        setContentView(R.layout.activity_prompt)

        // Immersive mode
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        WindowCompat.setDecorFitsSystemWindows(window, false)

        // Read extras
        val setMinutes = intent.getIntExtra(EXTRA_SET_MINUTES, 10)
        val greenMinutes = intent.getIntExtra(EXTRA_GREEN_MINUTES, 0)
        val redMinutes = intent.getIntExtra(EXTRA_RED_MINUTES, 0)

        // Update stats display
        findViewById<android.widget.TextView>(R.id.greenStats).text = "${greenMinutes} min"
        findViewById<android.widget.TextView>(R.id.redStats).text = "${redMinutes} min"

        // Start alarm
        startAlarm()
        showNotification()

        // Green half tap
        findViewById<android.widget.FrameLayout>(R.id.greenHalf).setOnClickListener {
            stopAlarm()
            val resultIntent = Intent().apply {
                putExtra("choice", RESULT_GREEN)
                putExtra("minutes", setMinutes)
            }
            setResult(RESULT_OK, resultIntent)
            finish()
        }

        // Red half tap
        findViewById<android.widget.FrameLayout>(R.id.redHalf).setOnClickListener {
            stopAlarm()
            val resultIntent = Intent().apply {
                putExtra("choice", RESULT_RED)
                putExtra("minutes", setMinutes)
            }
            setResult(RESULT_OK, resultIntent)
            finish()
        }
    }

    private fun startAlarm() {
        // Looping sound
        try {
            val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(this@PromptActivity, alarmUri)
                isLooping = true
                prepare()
                start()
            }
        } catch (_: Exception) { }

        // Repeating vibration
        try {
            vibrator = if (Build.VERSION.SDK_INT >= 31) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            // Pattern: wait 0ms, vibrate 500ms, pause 500ms — repeating from index 0
            val pattern = longArrayOf(0, 500, 500)
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
        } catch (_: Exception) { }
    }

    private fun stopAlarm() {
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
            mediaPlayer = null
        } catch (_: Exception) { }

        try {
            vibrator?.cancel()
            vibrator = null
        } catch (_: Exception) { }

        // Cancel notification
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(NOTIFICATION_ID)
    }

    private fun showNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // Create channel
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Timer Alarm",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alarm when timer finishes"
            setSound(null, null) // sound handled by MediaPlayer
        }
        nm.createNotificationChannel(channel)

        // Intent to bring this activity to front
        val intent = Intent(this, PromptActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
        }
        val pi = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Timer Finished!")
            .setContentText("Tap to categorize: Productive or Unproductive")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .build()

        nm.notify(NOTIFICATION_ID, notification)
    }

    override fun onDestroy() {
        super.onDestroy()
        stopAlarm()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Don't allow dismissing without choosing
    }
}
