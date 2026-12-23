package com.autotap.app.backend

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.autotap.app.MainActivity
import com.autotap.app.R
import com.autotap.app.model.ExecutionMode
import com.autotap.app.model.LogLevel
import com.autotap.app.model.UiNode
import com.autotap.app.model.label
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

class FloatingPickerService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var windowManager: WindowManager

    private var bubbleView: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var panelView: View? = null
    private var isCapturing = false
    private var dimJob: Job? = null
    private var snapAnimator: ValueAnimator? = null

    private val accessibilityBackend by lazy { AccessibilityAutomationBackend(applicationContext) }
    private val shizukuBackend by lazy { ShizukuAutomationBackend(applicationContext) }
    private val rootBackend by lazy { RootAutomationBackend(applicationContext) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        ensureNotificationChannel()
        startForegroundCompat()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!Settings.canDrawOverlays(this)) {
            PickerBridge.emitLog(LogLevel.WARN, getString(R.string.picker_no_overlay_perm))
            stopSelf()
            return START_NOT_STICKY
        }
        if (bubbleView == null) {
            showBubble()
        }
        PickerBridge.setOverlayActive(true)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        dimJob?.cancel()
        snapAnimator?.cancel()
        removePanel()
        removeBubble()
        PickerBridge.setOverlayActive(false)
        scope.cancel()
        super.onDestroy()
    }

    private fun currentBackend(): AutomationBackend = when (PickerBridge.activeMode) {
        ExecutionMode.ACCESSIBILITY -> accessibilityBackend
        ExecutionMode.SHIZUKU -> shizukuBackend
        ExecutionMode.ROOT -> rootBackend
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.picker_channel_name),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    setShowBadge(false)
                    enableVibration(false)
                    setSound(null, null)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun startForegroundCompat() {
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FloatingPickerService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val openIntent = PendingIntent.getActivity(
            this,
            2,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(getString(R.string.picker_notif_title))
            .setContentText(getString(R.string.picker_notif_text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.action_close), stopIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun showBubble() {
        val sizePx = dp(38)
        val container = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(COLOR_TEAL)
                setStroke(dp(1), Color.WHITE)
            }
            elevation = dp(5).toFloat()
        }
        val icon = ImageView(this).apply {
            setImageResource(android.R.drawable.ic_menu_mylocation)
            setColorFilter(Color.WHITE)
            val pad = dp(9)
            setPadding(pad, pad, pad, pad)
        }
        container.addView(
            icon,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )

        val dm = resources.displayMetrics
        val edgeMargin = dp(4)
        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dm.widthPixels - sizePx - edgeMargin
            y = (dm.heightPixels * 0.42f).toInt()
        }

        container.setOnTouchListener(object : View.OnTouchListener {
            private var startX = 0
            private var startY = 0
            private var touchX = 0f
            private var touchY = 0f
            private var moved = false

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        snapAnimator?.cancel()
                        restoreBubbleOpacity(v)
                        startX = params.x
                        startY = params.y
                        touchX = event.rawX
                        touchY = event.rawY
                        moved = false
                        return true
                    }

                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - touchX).toInt()
                        val dy = (event.rawY - touchY).toInt()
                        if (abs(dx) > dp(6) || abs(dy) > dp(6)) {
                            moved = true
                        }
                        params.x = (startX + dx).coerceIn(0, dm.widthPixels - sizePx)
                        params.y = (startY + dy).coerceIn(dp(24), dm.heightPixels - sizePx - dp(24))
                        runCatching { windowManager.updateViewLayout(v, params) }
                        return true
                    }

                    MotionEvent.ACTION_UP -> {
                        if (!moved) {
                            captureCurrentScreen()
                        } else {
                            snapBubbleToEdge(v, params, sizePx, edgeMargin)
                        }
                        scheduleIdleDim(v)
                        return true
                    }

                    MotionEvent.ACTION_CANCEL -> {
                        scheduleIdleDim(v)
                        return true
                    }
                }
                return false
            }
        })

        bubbleView = container
        bubbleParams = params
        runCatching { windowManager.addView(container, params) }
        scheduleIdleDim(container)
    }

    private fun restoreBubbleOpacity(view: View) {
        dimJob?.cancel()
        view.animate().alpha(1f).setDuration(120L).start()
    }

    private fun scheduleIdleDim(view: View) {
        dimJob?.cancel()
        dimJob = scope.launch {
            delay(2_200L)
            if (bubbleView === view && panelView == null) {
                view.animate().alpha(IDLE_ALPHA).setDuration(260L).start()
            }
        }
    }

    private fun snapBubbleToEdge(
        view: View,
        params: WindowManager.LayoutParams,
        sizePx: Int,
        edgeMargin: Int,
    ) {
        val screenW = resources.displayMetrics.widthPixels
        val centerX = params.x + sizePx / 2
        val targetX = if (centerX < screenW / 2) {
            edgeMargin
        } else {
            (screenW - sizePx - edgeMargin).coerceAtLeast(edgeMargin)
        }
        snapAnimator?.cancel()
        snapAnimator = ValueAnimator.ofInt(params.x, targetX).apply {
            duration = 200L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                params.x = anim.animatedValue as Int
                runCatching { windowManager.updateViewLayout(view, params) }
            }
            start()
        }
    }

    private fun removeBubble() {
        bubbleView?.let { runCatching { windowManager.removeView(it) } }
        bubbleView = null
        bubbleParams = null
    }

    private fun removePanel() {
        panelView?.let { runCatching { windowManager.removeView(it) } }
        panelView = null
    }

    private fun captureCurrentScreen() {
        if (isCapturing) return
        isCapturing = true
        removePanel()

        val backend = currentBackend()
        bubbleView?.visibility = View.INVISIBLE

        scope.launch {
            try {
                // Wait one frame so the bubble doesn't appear inside the dumped hierarchy.
                delay(120L)
                val status = backend.checkStatus()
                if (!status.ready) {
                    toast(getString(R.string.picker_toast_not_ready, backend.mode.label(this@FloatingPickerService)))
                    PickerBridge.emitLog(LogLevel.ERROR, getString(R.string.log_picker_failed, status.detail))
                    return@launch
                }

                val result = withContext(Dispatchers.IO) { backend.dumpNodes() }
                if (result.isSuccess) {
                    val (sw, sh) = backend.screenSize()
                    val nodes = result.getOrDefault(emptyList())
                        .filter {
                            (it.text.isNotBlank() || it.contentDesc.isNotBlank()) &&
                                NodeMatcher.isVisibleOnScreen(it.bounds, sw, sh)
                        }
                        .distinctBy { "${it.text}|${it.contentDesc}|${it.bounds.left},${it.bounds.top}" }
                    if (nodes.isEmpty()) {
                        toast(getString(R.string.picker_toast_empty))
                        PickerBridge.emitLog(LogLevel.WARN, getString(R.string.log_picker_empty))
                    } else {
                        PickerBridge.emitLog(LogLevel.INFO, getString(R.string.log_picker_captured, nodes.size))
                        showPickerPanel(nodes, backend.mode.label(this@FloatingPickerService))
                    }
                } else {
                    val err = result.exceptionOrNull()?.message ?: getString(R.string.picker_toast_failed)
                    toast(getString(R.string.picker_toast_failed))
                    PickerBridge.emitLog(LogLevel.ERROR, getString(R.string.log_picker_failed, err))
                }
            } finally {
                bubbleView?.let {
                    it.visibility = View.VISIBLE
                    scheduleIdleDim(it)
                }
                isCapturing = false
            }
        }
    }

    private fun showPickerPanel(nodes: List<UiNode>, modeLabel: String) {
        removePanel()
        val dm = resources.displayMetrics

        val backdrop = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#66000000"))
            setOnClickListener { removePanel() }
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundRect(COLOR_CARD, dp(10), COLOR_BORDER, dp(1))
            isClickable = true
            isFocusable = true
        }

        // Header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(10), dp(10))
        }
        val titleBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        titleBox.addView(
            TextView(this).apply {
                text = getString(R.string.picker_panel_title)
                setTextColor(COLOR_TEXT)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                typeface = Typeface.DEFAULT_BOLD
            }
        )
        titleBox.addView(
            TextView(this).apply {
                text = getString(R.string.picker_panel_subtitle, modeLabel, nodes.size)
                setTextColor(COLOR_TEXT_SUB)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            }
        )
        header.addView(titleBox, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(
            chipButton(getString(R.string.picker_btn_recapture), COLOR_TEAL, COLOR_TEAL_SOFT) {
                captureCurrentScreen()
            }
        )
        header.addView(
            chipButton(getString(R.string.picker_btn_stop), COLOR_DANGER, COLOR_DANGER_SOFT) {
                stopSelf()
            }.apply {
                (layoutParams as? LinearLayout.LayoutParams)?.marginStart = dp(6)
            },
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { marginStart = dp(6) },
        )
        header.addView(
            chipButton(getString(R.string.action_close), COLOR_TEXT_SUB, COLOR_SUBTLE) {
                removePanel()
            },
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { marginStart = dp(6) },
        )
        card.addView(header)
        card.addView(divider())

        // Search filter
        val searchInput = EditText(this).apply {
            hint = getString(R.string.picker_search_hint)
            setHintTextColor(COLOR_TEXT_TERTIARY)
            setTextColor(COLOR_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            isSingleLine = true
            background = roundRect(COLOR_SUBTLE, dp(7), COLOR_BORDER, dp(1))
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        card.addView(
            searchInput,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                setMargins(dp(14), dp(10), dp(14), dp(10))
            },
        )

        // Scrollable list
        val listContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val scrollView = ScrollView(this).apply {
            addView(listContainer)
        }
        val maxListHeight = (dm.heightPixels * 0.50f).toInt()
        card.addView(
            scrollView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                maxListHeight,
            ),
        )

        fun renderList(filter: String) {
            listContainer.removeAllViews()
            val items = if (filter.isBlank()) {
                nodes
            } else {
                nodes.filter {
                    it.text.contains(filter, ignoreCase = true) ||
                        it.contentDesc.contains(filter, ignoreCase = true) ||
                        it.viewId.contains(filter, ignoreCase = true)
                }
            }
            if (items.isEmpty()) {
                listContainer.addView(
                    TextView(this).apply {
                        text = getString(R.string.picker_empty_match)
                        setTextColor(COLOR_TEXT_TERTIARY)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                        gravity = Gravity.CENTER
                        setPadding(dp(16), dp(28), dp(16), dp(28))
                    }
                )
                return
            }
            items.forEach { node ->
                val label = node.text.ifBlank { node.contentDesc }
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(14), dp(10), dp(14), dp(10))
                    setOnClickListener {
                        PickerBridge.emitPickedNode(node)
                        PickerBridge.emitLog(LogLevel.SUCCESS, getString(R.string.log_picker_added, label))
                        toast(getString(R.string.picker_toast_added, label))
                        removePanel()
                    }
                }
                val textCol = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                }
                textCol.addView(
                    TextView(this).apply {
                        text = label
                        setTextColor(COLOR_TEXT)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                        maxLines = 2
                        ellipsize = TextUtils.TruncateAt.END
                    }
                )
                val meta = buildString {
                    append("[${node.bounds.left},${node.bounds.top}][${node.bounds.right},${node.bounds.bottom}]")
                    if (node.clickable || node.parentClickableBounds != null) {
                        append("  ")
                        append(getString(R.string.picker_clickable))
                    }
                }
                textCol.addView(
                    TextView(this).apply {
                        text = meta
                        setTextColor(COLOR_TEXT_TERTIARY)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                        typeface = Typeface.MONOSPACE
                    }
                )
                row.addView(textCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                row.addView(
                    TextView(this).apply {
                        text = getString(R.string.picker_btn_add)
                        setTextColor(COLOR_TEAL)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        typeface = Typeface.DEFAULT_BOLD
                        background = roundRect(COLOR_TEAL_SOFT, dp(6))
                        setPadding(dp(10), dp(5), dp(10), dp(5))
                    },
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    ).apply { marginStart = dp(8) },
                )
                listContainer.addView(row)
                listContainer.addView(divider())
            }
        }

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                renderList(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
        renderList("")

        val cardParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER,
        ).apply {
            marginStart = dp(18)
            marginEnd = dp(18)
        }
        backdrop.addView(card, cardParams)

        val panelParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        )
        panelView = backdrop
        runCatching { windowManager.addView(backdrop, panelParams) }
    }

    private fun chipButton(text: String, textColor: Int, bgColor: Int, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            this.text = text
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            background = roundRect(bgColor, dp(6))
            setPadding(dp(10), dp(6), dp(10), dp(6))
            setOnClickListener { onClick() }
        }
    }

    private fun divider(): View = View(this).apply {
        setBackgroundColor(COLOR_BORDER)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1).coerceAtLeast(1))
    }

    private fun roundRect(fill: Int, radiusPx: Int, stroke: Int? = null, strokeWidth: Int = 0): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx.toFloat()
            setColor(fill)
            if (stroke != null && strokeWidth > 0) {
                setStroke(strokeWidth, stroke)
            }
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics,
        ).toInt()
    }

    private fun toast(message: String) {
        Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        const val ACTION_START = "com.autotap.app.action.START_PICKER"
        const val ACTION_STOP = "com.autotap.app.action.STOP_PICKER"
        private const val CHANNEL_ID = "autotap_picker_overlay"
        private const val NOTIFICATION_ID = 4202
        private const val IDLE_ALPHA = 0.42f

        private val COLOR_TEAL = Color.parseColor("#0F766E")
        private val COLOR_TEAL_SOFT = Color.parseColor("#E6FAF5")
        private val COLOR_CARD = Color.parseColor("#FFFFFF")
        private val COLOR_SUBTLE = Color.parseColor("#E9EFEF")
        private val COLOR_BORDER = Color.parseColor("#D6E0E0")
        private val COLOR_TEXT = Color.parseColor("#101C1C")
        private val COLOR_TEXT_SUB = Color.parseColor("#4F6262")
        private val COLOR_TEXT_TERTIARY = Color.parseColor("#7B8E8E")
        private val COLOR_DANGER = Color.parseColor("#B91C1C")
        private val COLOR_DANGER_SOFT = Color.parseColor("#FEE2E2")

        fun start(context: Context) {
            val intent = Intent(context, FloatingPickerService::class.java).setAction(ACTION_START)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingPickerService::class.java))
        }
    }
}
