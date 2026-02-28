package com.productivitytracker.app

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class MainActivity : AppCompatActivity() {

    private lateinit var wheelView: WheelView
    private lateinit var promptLauncher: ActivityResultLauncher<Intent>
    private lateinit var prefs: SharedPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        prefs = getSharedPreferences("productivity_stats", Context.MODE_PRIVATE)

        // Full immersive mode
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        WindowCompat.setDecorFitsSystemWindows(window, false)

        // Register prompt result handler
        promptLauncher = registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->
            if (result.resultCode == RESULT_OK) {
                val data = result.data
                val choice = data?.getIntExtra("choice", 0) ?: 0
                val minutes = data?.getIntExtra("minutes", 0) ?: 0

                when (choice) {
                    PromptActivity.RESULT_GREEN -> {
                        wheelView.greenMinutes += minutes
                        wheelView.greenRounds++
                    }
                    PromptActivity.RESULT_RED -> {
                        wheelView.redMinutes += minutes
                        wheelView.redRounds++
                    }
                }

                // Save to SharedPreferences
                saveTodayStats()

                wheelView.advanceRound()
            }
        }

        // Load today's stats
        loadTodayStats()

        // Wire up wheel
        wheelView = findViewById(R.id.wheel)

        // Restore stats to wheel
        val todayStats = getTodayStats()
        wheelView.greenMinutes = todayStats.greenMinutes
        wheelView.redMinutes = todayStats.redMinutes
        wheelView.greenRounds = todayStats.greenRounds
        wheelView.redRounds = todayStats.redRounds

        wheelView.onTimerFinished = {
            val intent = Intent(this, PromptActivity::class.java).apply {
                putExtra(PromptActivity.EXTRA_SET_MINUTES, wheelView.setMinutes)
                putExtra(PromptActivity.EXTRA_GREEN_MINUTES, wheelView.greenMinutes)
                putExtra(PromptActivity.EXTRA_RED_MINUTES, wheelView.redMinutes)
            }
            promptLauncher.launch(intent)
        }

        // Two-finger swipe down → today's stats
        wheelView.onRequestTodayStats = {
            WheelView.StatsData(
                greenMinutes = wheelView.greenMinutes,
                redMinutes = wheelView.redMinutes,
                greenRounds = wheelView.greenRounds,
                redRounds = wheelView.redRounds
            )
        }

        // Two-finger swipe up → weekly/monthly reports
        wheelView.onRequestReports = {
            calculateReports()
        }
    }

    private fun todayKey(): String {
        return "stats_" + LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
    }

    private fun getTodayStats(): WheelView.StatsData {
        val json = prefs.getString(todayKey(), null) ?: return WheelView.StatsData(0, 0, 0, 0)
        return try {
            val obj = JSONObject(json)
            WheelView.StatsData(
                greenMinutes = obj.optInt("greenMinutes", 0),
                redMinutes = obj.optInt("redMinutes", 0),
                greenRounds = obj.optInt("greenRounds", 0),
                redRounds = obj.optInt("redRounds", 0)
            )
        } catch (_: Exception) {
            WheelView.StatsData(0, 0, 0, 0)
        }
    }

    private fun loadTodayStats() {
        // Just ensures prefs are loaded; actual restore happens in onCreate
    }

    private fun saveTodayStats() {
        val obj = JSONObject().apply {
            put("greenMinutes", wheelView.greenMinutes)
            put("redMinutes", wheelView.redMinutes)
            put("greenRounds", wheelView.greenRounds)
            put("redRounds", wheelView.redRounds)
        }
        prefs.edit().putString(todayKey(), obj.toString()).apply()
    }

    private fun calculateReports(): WheelView.ReportsData {
        val today = LocalDate.now()
        var weekGreen = 0; var weekRed = 0
        var monthGreen = 0; var monthRed = 0

        // Last 7 days for weekly
        for (i in 0 until 7) {
            val date = today.minusDays(i.toLong())
            val key = "stats_" + date.format(DateTimeFormatter.ISO_LOCAL_DATE)
            val json = prefs.getString(key, null) ?: continue
            try {
                val obj = JSONObject(json)
                weekGreen += obj.optInt("greenMinutes", 0)
                weekRed += obj.optInt("redMinutes", 0)
            } catch (_: Exception) { }
        }

        // Current month
        val firstOfMonth = today.withDayOfMonth(1)
        var date = firstOfMonth
        while (!date.isAfter(today)) {
            val key = "stats_" + date.format(DateTimeFormatter.ISO_LOCAL_DATE)
            val json = prefs.getString(key, null)
            if (json != null) {
                try {
                    val obj = JSONObject(json)
                    monthGreen += obj.optInt("greenMinutes", 0)
                    monthRed += obj.optInt("redMinutes", 0)
                } catch (_: Exception) { }
            }
            date = date.plusDays(1)
        }

        return WheelView.ReportsData(weekGreen, weekRed, monthGreen, monthRed)
    }
}
