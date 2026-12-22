package com.example.service

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import com.example.data.StillwaterRepository
import com.example.ui.overlay.BlockActivity

enum class BlockScreenMode {
    FEED_GUARD,
    SHUTTER,
    DAILY_CAP,
    BREATH_GATE,
    SEALED_HOUR,
    BARE_MODE,
    LOCKDOWN,
    KOUSTAV_STRICT,
    SCROLL_BUDGET,
    CLEAN_NET,
    TAMPER_GUARD
}

/**
 * Manages:
 * 1. Launching the full-bleed transparent BlockActivity (singleTask, excludeFromRecents)
 *    for all block/gate flows cleanly across Android versions.
 * 2. Hosting the floating Break countdown pill via TYPE_APPLICATION_OVERLAY when permitted
 *    (degrading gracefully without crashing when SYSTEM_ALERT_WINDOW is not granted).
 */
class BlockOverlayController(
    private val context: Context,
    private val repository: StillwaterRepository
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pillView: TextView? = null
    private var windowManager: WindowManager? = null

    fun showBlockScreen(
        mode: BlockScreenMode,
        packageName: String,
        surface: String,
        headline: String,
        subtitle: String,
        todayBlockCount: Int = 0,
        canBorrowLoan: Boolean = false,
        borrowDisabledReason: String = "",
        countdownSeconds: Int = 0,
        strict: Boolean = false,
        lockSessionId: Long = 0L
    ) {
        val intent = Intent(context, BlockActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(BlockActivity.EXTRA_MODE, mode.name)
            putExtra(BlockActivity.EXTRA_PACKAGE, packageName)
            putExtra(BlockActivity.EXTRA_SURFACE, surface)
            putExtra(BlockActivity.EXTRA_HEADLINE, headline)
            putExtra(BlockActivity.EXTRA_SUBTITLE, subtitle)
            putExtra(BlockActivity.EXTRA_TODAY_COUNT, todayBlockCount)
            putExtra(BlockActivity.EXTRA_CAN_BORROW, canBorrowLoan)
            putExtra(BlockActivity.EXTRA_BORROW_REASON, borrowDisabledReason)
            putExtra(BlockActivity.EXTRA_COUNTDOWN_SEC, countdownSeconds)
            putExtra(BlockActivity.EXTRA_STRICT, strict)
            putExtra(BlockActivity.EXTRA_LOCK_SESSION_ID, lockSessionId)
        }
        runCatching { context.startActivity(intent) }

        // Android 14/15/16 (Google Pixel 10a) Background Activity Launch (BAL) safety net:
        // Show an immediate TYPE_APPLICATION_OVERLAY shield banner whenever Draw Over Other Apps is granted
        // so the user ALWAYS gets crisp visual confirmation even if the OS delays BlockActivity.
        if (Settings.canDrawOverlays(context)) {
            showInstantShieldBanner(mode, headline, subtitle)
        }
    }

    private var shieldBannerView: TextView? = null
    private val hideShieldBannerRunnable = Runnable { removeShieldBannerInternal() }

    private fun showInstantShieldBanner(mode: BlockScreenMode, headline: String, subtitle: String) {
        mainHandler.post {
            try {
                val wm = windowManager ?: (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager)
                    .also { windowManager = it }
                mainHandler.removeCallbacks(hideShieldBannerRunnable)
                removeShieldBannerInternal()

                val borderColor = when (mode) {
                    BlockScreenMode.KOUSTAV_STRICT, BlockScreenMode.LOCKDOWN, BlockScreenMode.TAMPER_GUARD ->
                        Color.parseColor("#F0616D")
                    else -> Color.parseColor("#58C468")
                }

                val tv = TextView(context).apply {
                    text = "KouFocus · $headline\n$subtitle"
                    setTextColor(Color.parseColor("#EAF2EE"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setPadding(36, 22, 36, 22)
                    maxLines = 4
                    elevation = 16f
                    background = GradientDrawable().apply {
                        cornerRadius = 36f
                        setColor(Color.parseColor("#EE101714"))
                        setStroke(3, borderColor)
                    }
                    setOnClickListener {
                        mainHandler.removeCallbacks(hideShieldBannerRunnable)
                        removeShieldBannerInternal()
                    }
                }

                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    y = 110
                }

                wm.addView(tv, params)
                shieldBannerView = tv
                mainHandler.postDelayed(hideShieldBannerRunnable, 3_200L)
            } catch (_: Throwable) {
            }
        }
    }

    private fun removeShieldBannerInternal() {
        try {
            shieldBannerView?.let { v -> windowManager?.removeView(v) }
        } catch (_: Throwable) {
        } finally {
            shieldBannerView = null
        }
    }

    fun showOrUpdateLoanPill(
        grantedSeconds: Int,
        usedSeconds: Int,
        isOnFeed: Boolean,
        packageName: String,
        endAtMs: Long = 0L
    ) {
        val now = System.currentTimeMillis()
        val remaining = if (endAtMs > 0L) {
            (((endAtMs - now) + 999L) / 1000L).toInt().coerceIn(0, grantedSeconds)
        } else {
            (grantedSeconds - usedSeconds).coerceAtLeast(0)
        }
        val effectiveUsed = (grantedSeconds - remaining).coerceIn(0, grantedSeconds)
        RuntimeEngineState.updateLoanPill(
            LiveLoanPillState(
                visible = remaining > 0,
                grantedSeconds = grantedSeconds,
                usedSeconds = effectiveUsed,
                endAtMs = endAtMs,
                isOnFeed = true,
                packageName = packageName
            )
        )

        if (!Settings.canDrawOverlays(context)) return

        mainHandler.post {
            try {
                if (remaining <= 0) {
                    removeLoanPillInternal()
                    return@post
                }
                val wm = windowManager ?: (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager)
                    .also { windowManager = it }

                val mins = remaining / 60
                val secs = remaining % 60
                val label = "● Break ${String.format("%d:%02d", mins, secs)}"

                val fraction = if (grantedSeconds > 0) remaining.toFloat() / grantedSeconds.toFloat() else 0f
                val bgColor = when {
                    remaining <= 30 || fraction <= 0.25f -> Color.parseColor("#F0616D")
                    fraction <= 0.55f -> Color.parseColor("#E8B04A")
                    else -> Color.parseColor("#3FA652")
                }

                val tv = pillView ?: TextView(context).apply {
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setPadding(30, 14, 30, 14)
                    elevation = 10f
                    val params = WindowManager.LayoutParams(
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                        PixelFormat.TRANSLUCENT
                    ).apply {
                        gravity = Gravity.TOP or Gravity.END
                        x = 28
                        y = 140
                    }
                    wm.addView(this, params)
                    pillView = this
                }

                val shape = GradientDrawable().apply {
                    cornerRadius = 999f
                    setColor(bgColor)
                }
                tv.background = shape
                tv.text = label
                tv.alpha = if (remaining <= 30 && remaining % 2 == 0) 0.78f else 0.96f
            } catch (_: Throwable) {
            }
        }
    }

    private var todoBannerView: TextView? = null
    private val hideTodoRunnable = Runnable { removeTodoBannerInternal() }

    /**
     * Shows a calm, non-intrusive floating To-Do reminder pill (and notification fallback)
     * while the user is scrolling or using their phone so they remember what is completed
     * and what still needs to be done today.
     */
    fun showTodoScrollReminder(
        completedCount: Int,
        pendingCount: Int,
        nextTaskTitle: String?
    ) {
        val summary = if (pendingCount > 0) {
            val nextPart = nextTaskTitle?.take(36)?.let { " · Next: $it" }.orEmpty()
            "✓ To-Do: $completedCount done, $pendingCount left$nextPart"
        } else {
            "✓ To-Do: All $completedCount tasks completed today!"
        }

        // 1. Floating top pill if Display-over-other-apps is granted
        if (Settings.canDrawOverlays(context)) {
            mainHandler.post {
                try {
                    val wm = windowManager ?: (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager)
                        .also { windowManager = it }

                    mainHandler.removeCallbacks(hideTodoRunnable)
                    removeTodoBannerInternal()

                    val tv = TextView(context).apply {
                        text = summary
                        setTextColor(Color.parseColor("#EAF2EE"))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                        setPadding(34, 18, 34, 18)
                        maxLines = 2
                        elevation = 12f
                        background = GradientDrawable().apply {
                            cornerRadius = 40f
                            setColor(Color.parseColor("#131A17"))
                            setStroke(2, Color.parseColor("#58C468"))
                        }
                        setOnClickListener {
                            mainHandler.removeCallbacks(hideTodoRunnable)
                            removeTodoBannerInternal()
                        }
                    }

                    val params = WindowManager.LayoutParams(
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                        PixelFormat.TRANSLUCENT
                    ).apply {
                        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                        y = 120
                    }

                    wm.addView(tv, params)
                    todoBannerView = tv
                    mainHandler.postDelayed(hideTodoRunnable, 5_500L)
                } catch (_: Throwable) {
                }
            }
        }

        // 2. Also post a quiet update notification so it's visible in the shade even without overlay
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
            val notif = androidx.core.app.NotificationCompat.Builder(
                context,
                com.example.StillwaterApp.CHANNEL_ALERTS
            )
                .setSmallIcon(com.example.R.drawable.ic_launcher_foreground)
                .setContentTitle("KouFocus To-Do Reminder")
                .setContentText(summary)
                .setPriority(androidx.core.app.NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .build()
            nm?.notify(4102, notif)
        } catch (_: Throwable) {
        }
    }

    fun hideLoanPill() {
        RuntimeEngineState.updateLoanPill(LiveLoanPillState(visible = false))
        mainHandler.post { removeLoanPillInternal() }
    }

    private fun removeLoanPillInternal() {
        try {
            pillView?.let { v -> windowManager?.removeView(v) }
        } catch (_: Throwable) {
        } finally {
            pillView = null
        }
    }

    private fun removeTodoBannerInternal() {
        try {
            todoBannerView?.let { v -> windowManager?.removeView(v) }
        } catch (_: Throwable) {
        } finally {
            todoBannerView = null
        }
    }
}
