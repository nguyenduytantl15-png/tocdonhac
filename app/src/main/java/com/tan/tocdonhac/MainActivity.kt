package com.tan.tocdonhac

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.Settings
import android.provider.OpenableColumns
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.widget.ImageViewCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.slider.Slider
import com.google.common.util.concurrent.ListenableFuture
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var prefs: SharedPreferences
    private var userSeeking = false
    private var pendingViewUri: Uri? = null
    private val pendingItems = mutableListOf<MediaItem>()
    private var pendingPlay = false
    private var lastRenderedIndex = -2
    private var lastPlaying: Boolean? = null
    private lateinit var waveView: WaveSeekView
    @Volatile private var waveGen = 0
    private var waveKey: String? = null
    @Volatile private var updateCancelled = false

    // Chọn nhiều
    private var selectMode = false
    private val selected = linkedSetOf<String>()
    private var currentRow: View? = null

    // Gập / mở các thẻ
    private val sections = mutableMapOf<String, Pair<View, View>>()

    private lateinit var pagePlayer: ScrollView
    private lateinit var pageList: View
    private lateinit var listScroll: ScrollView
    private lateinit var tabs: MaterialButtonToggleGroup
    private lateinit var tabList: MaterialButton
    private lateinit var tvTitle: TextView
    private lateinit var tvSub: TextView
    private lateinit var tvBadge: TextView
    private lateinit var seekPos: Slider
    private lateinit var tvPos: TextView
    private lateinit var tvDur: TextView
    private lateinit var btnPlay: ImageButton
    private lateinit var btnRepeat: ImageButton
    private lateinit var btnShuffle: ImageButton
    private lateinit var btnTimer: ImageButton
    private lateinit var tvSpeed: TextView
    private lateinit var seekSpeed: Slider
    private lateinit var presetRow: ChipGroup
    private lateinit var tvPitch: TextView
    private lateinit var seekPitch: Slider
    private lateinit var cbTape: MaterialSwitch
    private lateinit var cbFade: MaterialSwitch
    private lateinit var tvAB: TextView
    private lateinit var tvSleep: TextView
    private lateinit var sumSpeed: TextView
    private lateinit var sumPitch: TextView
    private lateinit var sumSleep: TextView
    private lateinit var sumAB: TextView
    private lateinit var tvCount: TextView
    private lateinit var playlistBox: LinearLayout
    private lateinit var barNormal: View
    private lateinit var barSelect: View
    private lateinit var tvSelCount: TextView
    private lateinit var btnSelRename: MaterialButton

    private val presetSpeeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

    private val picker =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            addUris(uris, playFirstAdded = false)
        }

    private val folderPicker =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
            if (tree != null) addFolder(tree)
        }

    private val uiTick = object : Runnable {
        override fun run() {
            updateUi()
            handler.postDelayed(this, 100)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = getSharedPreferences("settings", MODE_PRIVATE)

        pagePlayer = findViewById(R.id.pagePlayer)
        pageList = findViewById(R.id.pageList)
        listScroll = findViewById(R.id.listScroll)
        tabs = findViewById(R.id.tabs)
        tabList = findViewById(R.id.tabList)
        tvTitle = findViewById(R.id.tvTitle)
        tvSub = findViewById(R.id.tvSub)
        tvBadge = findViewById(R.id.tvBadge)
        seekPos = findViewById(R.id.seekPos)
        tvPos = findViewById(R.id.tvPos)
        tvDur = findViewById(R.id.tvDur)
        btnPlay = findViewById(R.id.btnPlay)
        btnRepeat = findViewById(R.id.btnRepeat)
        btnShuffle = findViewById(R.id.btnShuffle)
        btnTimer = findViewById(R.id.btnTimer)
        tvSpeed = findViewById(R.id.tvSpeed)
        seekSpeed = findViewById(R.id.seekSpeed)
        presetRow = findViewById(R.id.presetRow)
        tvPitch = findViewById(R.id.tvPitch)
        seekPitch = findViewById(R.id.seekPitch)
        cbTape = findViewById(R.id.cbTape)
        cbFade = findViewById(R.id.cbFade)
        tvAB = findViewById(R.id.tvAB)
        tvSleep = findViewById(R.id.tvSleep)
        sumSpeed = findViewById(R.id.sumSpeed)
        sumPitch = findViewById(R.id.sumPitch)
        sumSleep = findViewById(R.id.sumSleep)
        sumAB = findViewById(R.id.sumAB)
        tvCount = findViewById(R.id.tvCount)
        playlistBox = findViewById(R.id.playlistBox)
        barNormal = findViewById(R.id.barNormal)
        barSelect = findViewById(R.id.barSelect)
        tvSelCount = findViewById(R.id.tvSelCount)
        btnSelRename = findViewById(R.id.btnSelRename)
        tvTitle.isSelected = true // cho chữ chạy khi tên dài

        waveView = findViewById(R.id.waveView)
        waveView.windowMs = prefs.getLong("waveWindow", 30_000L)
        waveView.listener = object : WaveSeekView.Listener {
            override fun onScrub(ms: Long) {
                tvPos.text = fmt(ms)
            }

            override fun onSeek(ms: Long) {
                controller?.seekTo(ms)
                tvPos.text = fmt(ms)
            }

            override fun onZoomChanged(windowMs: Long) {
                prefs.edit().putLong("waveWindow", windowMs).apply()
                toast(if (windowMs >= 60_000) "Khung sóng: ${windowMs / 60_000} phút" else "Khung sóng: ${windowMs / 1000} giây")
            }
        }

        // Khôi phục cài đặt
        seekSpeed.value = prefs.getInt("speed", speedToProgress(1f)).coerceIn(0, 75).toFloat()
        seekPitch.value = prefs.getInt("pitch", 12).coerceIn(0, 24).toFloat()
        cbTape.isChecked = prefs.getBoolean("tape", false)
        cbFade.isChecked = prefs.getBoolean("fade", true)
        Shared.fadeOut = cbFade.isChecked

        // Các thẻ gập/mở: mặc định chỉ mở Tốc độ
        setupSection("speed", R.id.hdrSpeed, R.id.bodySpeed, R.id.ivSpeed, true)
        setupSection("pitch", R.id.hdrPitch, R.id.bodyPitch, R.id.ivPitch, false)
        setupSection("sleep", R.id.hdrSleep, R.id.bodySleep, R.id.ivSleep, false)
        setupSection("ab", R.id.hdrAB, R.id.bodyAB, R.id.ivAB, false)
        setupSection("settings", R.id.hdrSettings, R.id.bodySettings, R.id.ivSettings, false)
        setupSettings()

        buildChips()
        setupButtons()
        setupPlaylistActions()
        updateLabels()

        Fonts.load(this)
        Fonts.apply(findViewById(android.R.id.content))

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    selectMode -> exitSelectMode()
                    pageList.visibility == View.VISIBLE -> tabs.check(R.id.tabPlayer)
                    else -> {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                        isEnabled = true
                    }
                }
            }
        })

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        connectController()
        handleViewIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleViewIntent(intent)
    }

    private fun handleViewIntent(i: Intent?) {
        if (i?.action == Intent.ACTION_VIEW && i.data != null) {
            pendingViewUri = i.data
            if (controller != null) {
                addUris(listOf(i.data!!), playFirstAdded = true)
                pendingViewUri = null
            }
        }
    }

    // ================== Kết nối trình phát ==================

    private fun connectController() {
        if (controllerFuture != null) return
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val f = MediaController.Builder(this, token).buildAsync()
        controllerFuture = f
        f.addListener({
            controller = try { f.get() } catch (e: Exception) { null }
            if (controller == null) {
                controllerFuture = null
                toast("Không kết nối được trình phát")
            } else onControllerReady()
        }, ContextCompat.getMainExecutor(this))
    }

    override fun onStart() {
        super.onStart()
        connectController()
        if (controller != null) {
            handler.removeCallbacks(uiTick)
            handler.post(uiTick)
        }
    }

    override fun onStop() {
        handler.removeCallbacks(uiTick)
        controller?.takeIf { it.mediaItemCount > 0 }?.let {
            prefs.edit()
                .putInt("idx", it.currentMediaItemIndex)
                .putLong("posMs", it.currentPosition)
                .apply()
        }
        lastPlaying = null
        super.onStop()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        waveGen++
        updateCancelled = true
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controller = null
        super.onDestroy()
    }

    private fun onControllerReady() {
        val c = controller ?: return
        c.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                updateUi()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                renderPlaylist()
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                renderPlaylist()
                savePlaylist()
            }

            override fun onPlayerError(error: PlaybackException) {
                toast("Không phát được bài này (file bị xóa, đổi tên hoặc không hỗ trợ)")
                if (c.hasNextMediaItem()) {
                    c.seekToNextMediaItem()
                    c.prepare()
                    c.play()
                }
            }
        })

        if (c.mediaItemCount == 0) restorePlaylist(c)
        applyParams()

        pendingViewUri?.let {
            addUris(listOf(it), playFirstAdded = true)
            pendingViewUri = null
        }
        if (pendingItems.isNotEmpty()) {
            val items = pendingItems.toList()
            pendingItems.clear()
            addItems(items, pendingPlay)
            pendingPlay = false
        }

        lastRenderedIndex = -2
        renderPlaylist()
        handler.removeCallbacks(uiTick)
        handler.post(uiTick)
    }

    // ================== Thẻ gập / mở ==================

    private fun setupSection(key: String, hdrId: Int, bodyId: Int, ivId: Int, defOpen: Boolean) {
        val body = findViewById<View>(bodyId)
        val iv = findViewById<View>(ivId)
        sections[key] = body to iv
        setSectionOpen(key, prefs.getBoolean("open_$key", defOpen), save = false)
        findViewById<View>(hdrId).setOnClickListener {
            setSectionOpen(key, body.visibility != View.VISIBLE, save = true)
        }
    }

    private fun setSectionOpen(key: String, open: Boolean, save: Boolean) {
        val (body, iv) = sections[key] ?: return
        body.visibility = if (open) View.VISIBLE else View.GONE
        iv.animate().rotation(if (open) 180f else 0f).setDuration(150).start()
        if (save) prefs.edit().putBoolean("open_$key", open).apply()
    }

    /** Mở thẻ và cuộn tới nó (dùng khi chạm vào tốc độ / hẹn giờ ở thanh dưới). */
    private fun revealSection(key: String) {
        tabs.check(R.id.tabPlayer)
        setSectionOpen(key, true, save = true)
        val body = sections[key]?.first ?: return
        val card = body.parent as? View ?: return
        pagePlayer.post { pagePlayer.smoothScrollTo(0, max(0, card.top - dp(8))) }
    }

    // ================== Chip chọn nhanh ==================

    private fun makeChip(text: String, checkable: Boolean): Chip {
        val chip = Chip(this)
        chip.id = View.generateViewId()
        chip.text = text
        chip.isCheckable = checkable
        chip.isCheckedIconVisible = false
        chip.textSize = 14f
        chip.chipStrokeWidth = 0f
        chip.chipBackgroundColor = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(0xFFFF5E9C.toInt(), 0x26FFFFFF)
        )
        chip.setTextColor(0xFFFFFFFF.toInt())
        Fonts.load(this)
        Fonts.style(chip, "f_medium")
        return chip
    }

    private val sleepOptions = listOf(
        "15 phút" to 15, "30 phút" to 30, "45 phút" to 45, "60 phút" to 60,
        "90 phút" to 90, "Hết bài" to -1, "Khác…" to -2, "Tắt" to 0
    )

    private fun applySleepOption(m: Int) {
        when {
            m > 0 -> setSleepMinutes(m)
            m == -1 -> {
                Shared.sleepEndAt = 0L; Shared.sleepEndOfTrack = true
                toast("Nhạc sẽ tắt khi hết bài này")
            }
            m == -2 -> askCustomMinutes()
            else -> {
                Shared.sleepEndAt = 0L; Shared.sleepEndOfTrack = false
                toast("Đã tắt hẹn giờ")
            }
        }
        updateUi()
    }

    private fun buildChips() {
        for (v in presetSpeeds) {
            val label = String.format(Locale.US, "%sx", v.toString().removeSuffix(".0"))
            val chip = makeChip(label, checkable = true)
            chip.tag = speedToProgress(v)
            chip.setOnClickListener { seekSpeed.value = speedToProgress(v).toFloat() }
            presetRow.addView(chip)
        }
        val sleepRow = findViewById<ChipGroup>(R.id.sleepRow)
        for ((label, m) in sleepOptions) {
            val chip = makeChip(label, checkable = false)
            chip.setOnClickListener { applySleepOption(m) }
            sleepRow.addView(chip)
        }
    }

    // ================== Nút bấm ==================

    private fun setupButtons() {
        findViewById<View>(R.id.btnPrev).setOnClickListener { controller?.seekToPrevious() }
        findViewById<View>(R.id.btnNext).setOnClickListener { controller?.seekToNext() }
        findViewById<View>(R.id.btnBack).setOnClickListener {
            controller?.let { it.seekTo(max(0L, it.currentPosition - 10_000)) }
        }
        findViewById<View>(R.id.btnFwd).setOnClickListener {
            controller?.let {
                val d = it.duration
                val target = it.currentPosition + 10_000
                it.seekTo(if (d > 0) min(d, target) else target)
            }
        }
        btnPlay.setOnClickListener {
            val c = controller ?: return@setOnClickListener
            if (c.mediaItemCount == 0) { tabs.check(R.id.tabList); return@setOnClickListener }
            if (c.isPlaying) {
                c.pause()
            } else {
                if (c.playbackState == Player.STATE_IDLE) c.prepare()
                if (c.playbackState == Player.STATE_ENDED) c.seekToDefaultPosition()
                c.play()
            }
        }
        btnRepeat.setOnClickListener {
            val c = controller ?: return@setOnClickListener
            c.repeatMode = when (c.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
            toast(when (c.repeatMode) {
                Player.REPEAT_MODE_ALL -> "Lặp cả danh sách"
                Player.REPEAT_MODE_ONE -> "Lặp 1 bài"
                else -> "Tắt lặp"
            })
            updateUi()
        }
        btnShuffle.setOnClickListener {
            val c = controller ?: return@setOnClickListener
            c.shuffleModeEnabled = !c.shuffleModeEnabled
            toast(if (c.shuffleModeEnabled) "Bật trộn bài" else "Tắt trộn bài")
            updateUi()
        }
        btnTimer.setOnClickListener { showSleepDialog() }
        btnTimer.setOnLongClickListener { revealSection("sleep"); true }

        // Tốc độ nhanh ở thanh dưới
        findViewById<View>(R.id.btnQuickMinus).setOnClickListener { stepSlider(seekSpeed, -1) }
        findViewById<View>(R.id.btnQuickPlus).setOnClickListener { stepSlider(seekSpeed, +1) }
        tvBadge.setOnClickListener { revealSection("speed") }
        tvBadge.setOnLongClickListener {
            seekSpeed.value = speedToProgress(1f).toFloat()
            toast("Tốc độ về 1x")
            true
        }

        // Chuyển trang
        tabs.addOnButtonCheckedListener { _, id, isChecked ->
            if (isChecked) showListPage(id == R.id.tabList)
        }

        // Thanh vị trí
        seekPos.setLabelFormatter { v ->
            val d = controller?.duration ?: 0L
            if (d > 0) fmt((d * v / 1000f).toLong()) else "0:00"
        }
        seekPos.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                val d = controller?.duration ?: 0L
                if (d > 0) tvPos.text = fmt((d * value / 1000f).toLong())
            }
        }
        seekPos.addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
            override fun onStartTrackingTouch(slider: Slider) {
                userSeeking = true
            }

            override fun onStopTrackingTouch(slider: Slider) {
                userSeeking = false
                val c = controller ?: return
                val d = c.duration
                if (d > 0) c.seekTo((d * slider.value / 1000f).toLong())
            }
        })

        // Tốc độ & cao độ
        seekSpeed.setLabelFormatter { v ->
            String.format(Locale.US, "%.2fx", progressToSpeed(v.roundToInt()))
        }
        seekPitch.setLabelFormatter { v -> semitoneText(v.roundToInt() - 12) }
        seekSpeed.addOnChangeListener { _, _, _ -> applyParams() }
        seekPitch.addOnChangeListener { _, _, _ -> applyParams() }
        findViewById<View>(R.id.btnSpeedMinus).setOnClickListener { stepSlider(seekSpeed, -1) }
        findViewById<View>(R.id.btnSpeedPlus).setOnClickListener { stepSlider(seekSpeed, +1) }
        findViewById<View>(R.id.btnPitchMinus).setOnClickListener { stepSlider(seekPitch, -1) }
        findViewById<View>(R.id.btnPitchPlus).setOnClickListener { stepSlider(seekPitch, +1) }
        cbTape.setOnCheckedChangeListener { _, _ -> applyParams() }
        findViewById<View>(R.id.btnReset).setOnClickListener {
            seekSpeed.value = speedToProgress(1f).toFloat()
            seekPitch.value = 12f
            cbTape.isChecked = false
            applyParams()
        }

        // A-B
        findViewById<View>(R.id.btnA).setOnClickListener {
            val c = controller ?: return@setOnClickListener
            Shared.abA = c.currentPosition
            if (Shared.abB in 0..Shared.abA) Shared.abB = -1L
            updateUi()
        }
        findViewById<View>(R.id.btnB).setOnClickListener {
            val c = controller ?: return@setOnClickListener
            if (Shared.abA < 0) { toast("Hãy đặt điểm A trước"); return@setOnClickListener }
            val p = c.currentPosition
            if (p <= Shared.abA) { toast("Điểm B phải sau điểm A"); return@setOnClickListener }
            Shared.abB = p
            c.seekTo(Shared.abA)
            updateUi()
        }
        findViewById<View>(R.id.btnClearAB).setOnClickListener {
            Shared.abA = -1L; Shared.abB = -1L; updateUi()
        }

        cbFade.setOnCheckedChangeListener { _, checked ->
            Shared.fadeOut = checked
            prefs.edit().putBoolean("fade", checked).apply()
        }
    }

    private fun showListPage(list: Boolean) {
        pagePlayer.visibility = if (list) View.GONE else View.VISIBLE
        pageList.visibility = if (list) View.VISIBLE else View.GONE
        if (list) {
            currentRow?.let { row -> listScroll.post { listScroll.smoothScrollTo(0, max(0, row.top - dp(80))) } }
        } else if (selectMode) {
            exitSelectMode()
        }
    }

    private fun stepSlider(s: Slider, delta: Int) {
        s.value = (s.value + delta).coerceIn(s.valueFrom, s.valueTo)
    }

    private fun pickFiles() {
        try {
            picker.launch(arrayOf("audio/*"))
        } catch (e: Exception) {
            toast("Không mở được trình chọn file")
        }
    }

    private fun showSleepDialog() {
        val labels = sleepOptions.map { it.first }.toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle("Hẹn giờ tắt nhạc")
            .setItems(labels) { _, which -> applySleepOption(sleepOptions[which].second) }
            .show()
    }

    private fun askCustomMinutes() {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "Ví dụ: 25"
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Tắt nhạc sau bao nhiêu phút?")
            .setView(wrapDialogInput(input))
            .setPositiveButton("Đặt") { _, _ ->
                val m = input.text.toString().toIntOrNull()
                if (m != null && m > 0) setSleepMinutes(m) else toast("Số phút không hợp lệ")
                updateUi()
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun wrapDialogInput(input: EditText): View = FrameLayout(this).apply {
        setPadding(dp(24), dp(8), dp(24), 0)
        addView(input)
    }

    private fun setSleepMinutes(m: Int) {
        Shared.sleepEndOfTrack = false
        Shared.sleepEndAt = SystemClock.elapsedRealtime() + m * 60_000L
        toast("Nhạc sẽ tắt sau $m phút")
    }

    // ================== Tốc độ / cao độ ==================

    private fun progressToSpeed(p: Int) = 0.25f + p * 0.05f
    private fun speedToProgress(s: Float) = ((s - 0.25f) / 0.05f).roundToInt()

    private fun semitoneText(semis: Int): String {
        val sign = if (semis > 0) "+" else ""
        return "$sign$semis nửa cung"
    }

    private fun applyParams() {
        val sp = seekSpeed.value.roundToInt()
        val pp = seekPitch.value.roundToInt()
        val speed = progressToSpeed(sp)
        val semis = pp - 12
        val semiFactor = 2.0.pow(semis / 12.0).toFloat()
        val pitch = if (cbTape.isChecked) speed * semiFactor else semiFactor
        controller?.playbackParameters = PlaybackParameters(speed, pitch)
        prefs.edit()
            .putInt("speed", sp)
            .putInt("pitch", pp)
            .putBoolean("tape", cbTape.isChecked)
            .apply()
        updateLabels()
    }

    private fun updateLabels() {
        val sp = seekSpeed.value.roundToInt()
        val speedText = String.format(Locale.US, "%.2fx", progressToSpeed(sp))
        tvSpeed.text = speedText
        tvBadge.text = speedText
        sumSpeed.text = speedText
        val semis = seekPitch.value.roundToInt() - 12
        tvPitch.text = semitoneText(semis)
        sumPitch.text = when {
            cbTape.isChecked -> "Cassette"
            semis == 0 -> "Gốc"
            else -> (if (semis > 0) "+" else "") + semis
        }

        var matched = false
        for (i in 0 until presetRow.childCount) {
            val chip = presetRow.getChildAt(i) as? Chip ?: continue
            if (chip.tag == sp) {
                if (!chip.isChecked) presetRow.check(chip.id)
                matched = true
            }
        }
        if (!matched) presetRow.clearCheck()
    }

    // ================== Danh sách phát: thêm ==================

    private fun makeItem(uri: Uri, name: String? = null): MediaItem {
        val title = if (name.isNullOrBlank()) displayName(uri) else name.substringBeforeLast('.', name)
        return MediaItem.Builder()
            .setMediaId(uri.toString())
            .setUri(uri)
            .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
            .setMediaMetadata(MediaMetadata.Builder().setTitle(title).build())
            .build()
    }

    /** Tên file đầy đủ (có đuôi), null nếu không đọc được. */
    private fun fileName(uri: Uri): String? {
        try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) return it.getString(0)
            }
        } catch (_: Exception) { }
        return null
    }

    private fun displayName(uri: Uri): String {
        val n = fileName(uri) ?: Uri.decode(uri.lastPathSegment ?: "Bài hát").substringAfterLast('/')
        return n.substringBeforeLast('.', n)
    }

    /** Xin giữ quyền đọc + ghi (ghi để đổi tên / xóa file). */
    private fun persist(u: Uri) {
        try {
            contentResolver.takePersistableUriPermission(
                u, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (e: Exception) {
            try {
                contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) { }
        }
    }

    private fun addUris(uris: List<Uri>, playFirstAdded: Boolean) {
        if (uris.isEmpty()) return
        for (u in uris) persist(u)
        addItems(uris.map { makeItem(it) }, playFirstAdded)
    }

    /** Thêm vào danh sách; nếu trình phát chưa kết nối thì xếp hàng chờ. */
    private fun addItems(items: List<MediaItem>, playFirstAdded: Boolean) {
        if (items.isEmpty()) return
        val c = controller
        if (c == null) {
            pendingItems.addAll(items)
            pendingPlay = pendingPlay || playFirstAdded
            connectController()
            return
        }
        val wasEmpty = c.mediaItemCount == 0
        val firstNew = c.mediaItemCount
        c.addMediaItems(items)
        if (playFirstAdded || wasEmpty) {
            c.seekTo(firstNew, 0)
            c.prepare()
            c.play()
        }
        toast("Đã thêm ${items.size} bài")
    }

    private val audioExt = setOf(
        "mp3", "m4a", "aac", "wav", "ogg", "oga", "opus", "flac", "wma", "amr", "3gp", "mid", "midi", "mp4", "m4b"
    )

    /** Quét thư mục (cả thư mục con, tối đa 4 cấp) và thêm mọi file nhạc, sắp theo tên. */
    private fun addFolder(tree: Uri) {
        persist(tree)
        toast("Đang quét thư mục…")
        Thread {
            val found = mutableListOf<Pair<String, Uri>>()
            fun scan(docId: String, depth: Int) {
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
                val cols = arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE
                )
                val subDirs = mutableListOf<Pair<String, String>>()
                try {
                    contentResolver.query(childrenUri, cols, null, null, null)?.use { cur ->
                        while (cur.moveToNext()) {
                            val id: String? = cur.getString(0)
                            val name = cur.getString(1) ?: ""
                            val mime = cur.getString(2) ?: ""
                            if (id == null) {
                                // bỏ qua
                            } else if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                                subDirs.add(name to id)
                            } else if (mime.startsWith("audio/") ||
                                name.substringAfterLast('.', "").lowercase() in audioExt
                            ) {
                                found.add(name to DocumentsContract.buildDocumentUriUsingTree(tree, id))
                            }
                        }
                    }
                } catch (_: Exception) { }
                if (depth < 4) {
                    for ((_, id) in subDirs.sortedBy { it.first.lowercase() }) scan(id, depth + 1)
                }
            }
            scan(DocumentsContract.getTreeDocumentId(tree), 0)
            val sorted = found.sortedWith(compareBy(NaturalOrder) { it.first })
            runOnUiThread {
                if (sorted.isEmpty()) toast("Không tìm thấy file nhạc trong thư mục này")
                else addItems(sorted.map { makeItem(it.second, it.first) }, playFirstAdded = false)
            }
        }.start()
    }

    /** Sắp xếp tự nhiên: "Bài 2" đứng trước "Bài 10". */
    private object NaturalOrder : Comparator<String> {
        private val re = Regex("(\\d+)|(\\D+)")
        override fun compare(a: String, b: String): Int {
            val pa = re.findAll(a.lowercase()).map { it.value }.toList()
            val pb = re.findAll(b.lowercase()).map { it.value }.toList()
            for (i in 0 until min(pa.size, pb.size)) {
                val x = pa[i]; val y = pb[i]
                val nx = x.toBigIntegerOrNull(); val ny = y.toBigIntegerOrNull()
                val r = if (nx != null && ny != null) nx.compareTo(ny) else x.compareTo(y)
                if (r != 0) return r
            }
            return pa.size - pb.size
        }
    }

    /** Lưu danh sách dạng "uri<TAB>tên" mỗi dòng (để mở lại nhanh). */
    private fun savePlaylist() {
        val c = controller ?: return
        val sb = StringBuilder()
        for (i in 0 until c.mediaItemCount) {
            val item = c.getMediaItemAt(i)
            val u = item.requestMetadata.mediaUri ?: item.localConfiguration?.uri
                ?: Uri.parse(item.mediaId)
            val t = (item.mediaMetadata.title ?: "").toString().replace('\t', ' ').replace('\n', ' ')
            sb.append(u.toString()).append('\t').append(t).append('\n')
        }
        prefs.edit().putString("list", sb.toString()).apply()
    }

    private fun restorePlaylist(c: MediaController) {
        val saved = prefs.getString("list", "") ?: ""
        val items = saved.split('\n').filter { it.isNotBlank() }.map { line ->
            val parts = line.split('\t', limit = 2)
            val uri = Uri.parse(parts[0])
            val name = parts.getOrNull(1)
            if (name.isNullOrBlank()) makeItem(uri)
            else MediaItem.Builder()
                .setMediaId(uri.toString())
                .setUri(uri)
                .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
                .setMediaMetadata(MediaMetadata.Builder().setTitle(name).build())
                .build()
        }
        if (items.isEmpty()) return
        val idx = prefs.getInt("idx", 0).coerceIn(0, items.size - 1)
        val pos = prefs.getLong("posMs", 0L).coerceAtLeast(0L)
        c.setMediaItems(items, idx, pos)
        c.prepare()
    }

    // ================== Danh sách phát: chọn nhiều, đổi tên, xóa ==================

    private fun setupPlaylistActions() {
        findViewById<View>(R.id.btnAdd).setOnClickListener { pickFiles() }
        findViewById<View>(R.id.btnAddFolder).setOnClickListener {
            try { folderPicker.launch(null) } catch (e: Exception) { toast("Không mở được trình chọn thư mục") }
        }
        findViewById<View>(R.id.btnSelect).setOnClickListener {
            if ((controller?.mediaItemCount ?: 0) == 0) toast("Danh sách trống") else enterSelectMode()
        }
        findViewById<View>(R.id.btnSelAll).setOnClickListener {
            val all = allIds()
            if (selected.size >= all.size) selected.clear() else { selected.clear(); selected.addAll(all) }
            refreshSelection()
        }
        btnSelRename.setOnClickListener {
            val id = selected.firstOrNull() ?: return@setOnClickListener
            val idx = indexOfId(id)
            if (idx >= 0) renameDialog(idx)
        }
        findViewById<View>(R.id.btnSelRemove).setOnClickListener {
            if (selected.isEmpty()) { toast("Chưa chọn bài nào"); return@setOnClickListener }
            val ids = selected.toSet()
            removeFromList(ids)
            toast("Đã bỏ ${ids.size} bài khỏi danh sách")
            exitSelectMode()
        }
        findViewById<View>(R.id.btnSelDelete).setOnClickListener {
            if (selected.isEmpty()) { toast("Chưa chọn bài nào"); return@setOnClickListener }
            confirmDeleteFiles(selected.toSet())
        }
        findViewById<View>(R.id.btnSelCancel).setOnClickListener { exitSelectMode() }
    }

    private fun allIds(): List<String> {
        val c = controller ?: return emptyList()
        return (0 until c.mediaItemCount).map { c.getMediaItemAt(it).mediaId }
    }

    private fun indexOfId(id: String): Int {
        val c = controller ?: return -1
        for (i in 0 until c.mediaItemCount) if (c.getMediaItemAt(i).mediaId == id) return i
        return -1
    }

    private fun uriOf(item: MediaItem): Uri =
        item.requestMetadata.mediaUri ?: item.localConfiguration?.uri ?: Uri.parse(item.mediaId)

    private fun enterSelectMode() {
        selectMode = true
        selected.clear()
        refreshSelection()
    }

    private fun exitSelectMode() {
        selectMode = false
        selected.clear()
        refreshSelection()
    }

    private fun refreshSelection() {
        barNormal.visibility = if (selectMode) View.GONE else View.VISIBLE
        barSelect.visibility = if (selectMode) View.VISIBLE else View.GONE
        tvSelCount.text = "Đã chọn ${selected.size} bài"
        btnSelRename.isEnabled = selected.size == 1
        btnSelRename.alpha = if (selected.size == 1) 1f else 0.4f
        renderPlaylist()
    }

    private fun toggleSelect(id: String) {
        if (!selected.remove(id)) selected.add(id)
        refreshSelection()
    }

    private fun removeFromList(ids: Set<String>) {
        val c = controller ?: return
        val idxs = (0 until c.mediaItemCount).filter { c.getMediaItemAt(it).mediaId in ids }
        for (i in idxs.sortedDescending()) c.removeMediaItem(i)
    }

    private fun confirmDeleteFiles(ids: Set<String>) {
        MaterialAlertDialogBuilder(this)
            .setTitle("Xóa vĩnh viễn ${ids.size} file?")
            .setMessage("File nhạc sẽ bị xóa khỏi bộ nhớ điện thoại và không khôi phục được.")
            .setPositiveButton("Xóa file") { _, _ -> deleteFiles(ids) }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun deleteFiles(ids: Set<String>) {
        val c = controller ?: return
        val targets = (0 until c.mediaItemCount)
            .map { c.getMediaItemAt(it) }
            .filter { it.mediaId in ids }
            .associate { it.mediaId to uriOf(it) }
        val curId = c.currentMediaItem?.mediaId
        if (curId != null && curId in ids) c.pause()
        Thread {
            val ok = mutableSetOf<String>()
            for ((id, uri) in targets) {
                try {
                    if (DocumentsContract.deleteDocument(contentResolver, uri)) ok.add(id)
                } catch (_: Exception) { }
            }
            runOnUiThread {
                removeFromList(ok)
                val fail = targets.size - ok.size
                toast(
                    if (fail == 0) "Đã xóa ${ok.size} file"
                    else "Đã xóa ${ok.size} file • $fail file không xóa được (thiếu quyền – hãy thêm nhạc bằng nút “Thư mục”)"
                )
                exitSelectMode()
            }
        }.start()
    }

    private fun renameDialog(index: Int) {
        val c = controller ?: return
        if (index !in 0 until c.mediaItemCount) return
        val item = c.getMediaItemAt(index)
        val uri = uriOf(item)
        val full = fileName(uri)
        val ext = full?.let { n -> if (n.contains('.')) "." + n.substringAfterLast('.') else "" } ?: ""
        val base = full?.substringBeforeLast('.', full) ?: (item.mediaMetadata.title ?: "").toString()

        val input = EditText(this).apply {
            setText(base)
            setSelectAllOnFocus(true)
            inputType = InputType.TYPE_CLASS_TEXT
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Đổi tên file")
            .setMessage(if (ext.isNotEmpty()) "Phần đuôi $ext được giữ nguyên" else null)
            .setView(wrapDialogInput(input))
            .setPositiveButton("Đổi tên") { _, _ ->
                val newBase = input.text.toString().trim()
                    .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                if (newBase.isEmpty()) { toast("Tên không được để trống"); return@setPositiveButton }
                if (newBase == base) return@setPositiveButton
                doRename(item.mediaId, uri, newBase + ext, newBase)
            }
            .setNegativeButton("Hủy", null)
            .show()
        input.requestFocus()
    }

    private fun doRename(id: String, uri: Uri, newFileName: String, newTitle: String) {
        Thread {
            var newUri: Uri? = null
            try {
                newUri = DocumentsContract.renameDocument(contentResolver, uri, newFileName)
            } catch (_: Exception) { }
            val readable = newUri?.let { u ->
                try { contentResolver.openFileDescriptor(u, "r")?.close(); true } catch (e: Exception) { false }
            } ?: false
            runOnUiThread {
                val idx = indexOfId(id)
                if (newUri != null) {
                    persist(newUri)
                    if (idx >= 0) replaceItem(idx, makeItem(newUri, newFileName))
                    toast(
                        if (readable) "Đã đổi tên thành “$newTitle”"
                        else "Đã đổi tên file. Nếu bài không phát được, hãy thêm lại bằng nút “Thư mục”"
                    )
                } else {
                    // Không có quyền ghi: chỉ đổi tên hiển thị trong danh sách
                    if (idx >= 0) {
                        val old = controller?.getMediaItemAt(idx)
                        if (old != null) {
                            replaceItem(idx, old.buildUpon()
                                .setMediaMetadata(old.mediaMetadata.buildUpon().setTitle(newTitle).build())
                                .build())
                        }
                    }
                    toast("Không đổi được tên file trong máy (thiếu quyền) – đã đổi tên hiển thị trong danh sách")
                }
                if (selectMode) exitSelectMode()
            }
        }.start()
    }

    /** Thay 1 bài trong danh sách, giữ nguyên vị trí đang nghe nếu là bài hiện tại. */
    private fun replaceItem(index: Int, item: MediaItem) {
        val c = controller ?: return
        if (index !in 0 until c.mediaItemCount) return
        val isCurrent = index == c.currentMediaItemIndex
        val sameUri = uriOf(c.getMediaItemAt(index)) == uriOf(item)
        val pos = c.currentPosition
        val wasPlaying = c.playWhenReady
        c.replaceMediaItem(index, item)
        if (isCurrent && !sameUri) {
            c.seekTo(index, pos)
            c.prepare()
            c.playWhenReady = wasPlaying
        }
    }

    private fun showRowMenu(anchor: View, index: Int) {
        val c = controller ?: return
        if (index !in 0 until c.mediaItemCount) return
        val item = c.getMediaItemAt(index)
        val menu = PopupMenu(this, anchor)
        menu.menu.add(0, 1, 0, "Phát bài này")
        menu.menu.add(0, 2, 1, "Đổi tên")
        menu.menu.add(0, 3, 2, "Bỏ khỏi danh sách")
        menu.menu.add(0, 4, 3, "Xóa file khỏi máy")
        menu.menu.add(0, 5, 4, "Chọn nhiều…")
        menu.setOnMenuItemClickListener { mi ->
            when (mi.itemId) {
                1 -> { c.seekTo(index, 0); c.prepare(); c.play() }
                2 -> renameDialog(index)
                3 -> removeFromList(setOf(item.mediaId))
                4 -> confirmDeleteFiles(setOf(item.mediaId))
                5 -> { enterSelectMode(); toggleSelect(item.mediaId) }
            }
            true
        }
        menu.show()
    }

    private fun renderPlaylist() {
        val c = controller ?: return
        playlistBox.removeAllViews()
        currentRow = null
        val cur = c.currentMediaItemIndex
        val n = c.mediaItemCount
        tvCount.text = "$n bài"
        tabList.text = if (n > 0) "Danh sách ($n)" else "Danh sách"

        if (n == 0) {
            val empty = TextView(this).apply {
                text = "Danh sách trống\nBấm “Bài” hoặc “Thư mục” bên dưới để thêm nhạc"
                gravity = Gravity.CENTER
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_sub))
                setPadding(0, dp(40), 0, dp(40))
            }
            Fonts.style(empty)
            playlistBox.addView(empty)
        }

        val white = ContextCompat.getColor(this, R.color.text_main)
        val sub = ContextCompat.getColor(this, R.color.text_sub)
        val accent = ContextCompat.getColor(this, R.color.accent)

        for (i in 0 until n) {
            val item = c.getMediaItemAt(i)
            val id = item.mediaId
            val title = (item.mediaMetadata.title ?: "Bài ${i + 1}").toString()
            val active = i == cur
            val isSel = selectMode && id in selected

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(56)
                setPadding(dp(8), dp(6), dp(2), dp(6))
                when {
                    isSel -> setBackgroundResource(R.drawable.bg_row_selected)
                    active -> setBackgroundResource(R.drawable.bg_row_active)
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(4) }
            }

            // Ô bên trái: số thứ tự / nốt nhạc / dấu chọn
            val lead: View = if (selectMode) {
                ImageView(this).apply {
                    setImageResource(R.drawable.ic_check)
                    setBackgroundResource(if (isSel) R.drawable.bg_num_active else R.drawable.bg_num)
                    setPadding(dp(7), dp(7), dp(7), dp(7))
                    ImageViewCompat.setImageTintList(
                        this, ColorStateList.valueOf(if (isSel) white else 0x33FFFFFF)
                    )
                    layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
                }
            } else {
                TextView(this).apply {
                    text = if (active) "♪" else "${i + 1}"
                    gravity = Gravity.CENTER
                    textSize = if (active) 16f else 12f
                    setTextColor(white)
                    setBackgroundResource(if (active) R.drawable.bg_num_active else R.drawable.bg_num)
                    layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
                    Fonts.style(this, "f_semi")
                }
            }

            val tv = TextView(this).apply {
                text = title
                textSize = 15f
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(if (active && !selectMode) accent else white)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    .apply { marginStart = dp(12); marginEnd = dp(4) }
            }
            Fonts.style(tv, if (active) "f_semi" else null)

            row.addView(lead)
            row.addView(tv)

            if (!selectMode) {
                val more = ImageButton(this).apply {
                    setImageResource(R.drawable.ic_more)
                    setBackgroundResource(android.R.color.transparent)
                    ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(sub))
                    contentDescription = "Tùy chọn"
                    layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
                    setOnClickListener { showRowMenu(it, i) }
                }
                row.addView(more)
            }

            row.setOnClickListener {
                if (selectMode) toggleSelect(id)
                else { c.seekTo(i, 0); c.prepare(); c.play() }
            }
            row.setOnLongClickListener {
                if (!selectMode) enterSelectMode()
                toggleSelect(id)
                true
            }
            playlistBox.addView(row)
            if (active) currentRow = row
        }
        lastRenderedIndex = cur
    }

    // ================== Sóng nhạc ==================

    private fun loadWaveFor(item: MediaItem?) {
        if (item == null) {
            if (waveKey != null) { waveKey = null; waveGen++; waveView.data = null }
            return
        }
        val uri = uriOf(item)
        val key = uri.toString()
        if (key == waveKey) return
        waveKey = key
        val gen = ++waveGen
        waveView.data = null
        val app = applicationContext
        Thread {
            val res = Waveform.load(app, uri, { gen != waveGen }) { partial ->
                runOnUiThread { if (gen == waveGen) waveView.data = partial }
            }
            runOnUiThread { if (gen == waveGen && res != null) waveView.data = res }
        }.start()
    }

    // ================== Cài đặt & cập nhật ==================

    private fun setupSettings() {
        val tvVersion = findViewById<TextView>(R.id.tvVersion)
        val tvRepo = findViewById<TextView>(R.id.tvRepo)
        val cbAuto = findViewById<MaterialSwitch>(R.id.cbAutoUpdate)
        val ver = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (e: Exception) { "?" }
        tvVersion.text = "Phiên bản $ver (bản build #${Updater.currentRun})"
        findViewById<TextView>(R.id.sumSettings).text = "v$ver"
        tvRepo.text = if (Updater.repo.isNotEmpty()) "Nguồn cập nhật: github.com/${Updater.repo}"
        else "Bản này không build trên GitHub nên không tự cập nhật được"

        cbAuto.isChecked = prefs.getBoolean("autoUpdate", true)
        cbAuto.setOnCheckedChangeListener { _, v -> prefs.edit().putBoolean("autoUpdate", v).apply() }
        findViewById<View>(R.id.btnCheckUpdate).setOnClickListener { checkUpdate(silent = false) }
        findViewById<View>(R.id.btnClearWave).setOnClickListener {
            Thread { Waveform.clearCache(applicationContext) }.start()
            waveKey = null
            toast("Đã xóa bộ nhớ đệm sóng nhạc")
        }

        // Tự kiểm tra tối đa 1 lần / 6 giờ
        val last = prefs.getLong("lastUpdateCheck", 0L)
        if (cbAuto.isChecked && Updater.repo.isNotEmpty() &&
            System.currentTimeMillis() - last > 6 * 3600_000L
        ) {
            handler.postDelayed({ checkUpdate(silent = true) }, 2500)
        }
    }

    private fun checkUpdate(silent: Boolean) {
        if (Updater.repo.isEmpty()) {
            if (!silent) toast("Bản này không build trên GitHub nên không tự cập nhật được")
            return
        }
        if (!silent) toast("Đang kiểm tra bản mới…")
        Thread {
            var rel: Updater.Release? = null
            var err: String? = null
            try {
                rel = Updater.fetchLatest()
            } catch (e: Updater.NotFound) {
                err = "Chưa tìm thấy bản phát hành trên GitHub.\n\n• Hãy cập nhật file build.yml mới để GitHub tự tạo bản phát hành.\n• Repo cần để chế độ Public thì app mới đọc được."
            } catch (e: Exception) {
                err = "Không kiểm tra được (kiểm tra kết nối mạng).\n${e.message ?: ""}"
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val r = rel
                when {
                    r == null -> if (!silent) {
                        MaterialAlertDialogBuilder(this)
                            .setTitle("Cập nhật")
                            .setMessage(err)
                            .setPositiveButton("OK", null)
                            .show()
                    }
                    r.run <= Updater.currentRun -> if (!silent) toast("Bạn đang dùng bản mới nhất (#${Updater.currentRun})")
                    else -> {
                        val sizeMb = if (r.size > 0) String.format(Locale.US, " (%.1f MB)", r.size / 1048576f) else ""
                        val notes = r.notes.take(600)
                        MaterialAlertDialogBuilder(this)
                            .setTitle("Có bản mới #${r.run}")
                            .setMessage("Bạn đang dùng bản #${Updater.currentRun}.\nTải và cài bản #${r.run}$sizeMb?" +
                                if (notes.isNotBlank()) "\n\n$notes" else "")
                            .setPositiveButton("Cập nhật") { _, _ -> downloadAndInstall(r) }
                            .setNegativeButton("Để sau", null)
                            .show()
                    }
                }
                prefs.edit().putLong("lastUpdateCheck", System.currentTimeMillis()).apply()
            }
        }.start()
    }

    private fun downloadAndInstall(r: Updater.Release) {
        val dest = java.io.File(java.io.File(cacheDir, "updates"), "TocDoNhac-${r.run}.apk")
        if (dest.exists() && dest.length() > 0) { installApk(dest); return }

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(12), dp(24), 0)
        }
        val label = TextView(this).apply {
            text = "Đang tải… 0%"
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_main))
        }
        val bar = LinearProgressIndicator(this).apply {
            max = 100
            isIndeterminate = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(12) }
        }
        Fonts.style(label)
        box.addView(label)
        box.addView(bar)
        updateCancelled = false
        val dlg = MaterialAlertDialogBuilder(this)
            .setTitle("Tải bản #${r.run}")
            .setView(box)
            .setCancelable(false)
            .setNegativeButton("Hủy") { _, _ -> updateCancelled = true }
            .show()

        // Xóa các bản tải cũ
        java.io.File(cacheDir, "updates").listFiles()?.forEach { if (it.name != dest.name) it.delete() }

        Thread {
            var ok = false
            var err: String? = null
            try {
                ok = Updater.download(r.apkUrl, dest, { pct ->
                    runOnUiThread {
                        bar.setProgressCompat(pct, true)
                        label.text = "Đang tải… $pct%"
                    }
                }, { updateCancelled })
            } catch (e: Exception) {
                err = e.message
            }
            runOnUiThread {
                if (dlg.isShowing) dlg.dismiss()
                when {
                    ok -> installApk(dest)
                    updateCancelled -> toast("Đã hủy tải")
                    else -> toast("Tải không thành công: ${err ?: "lỗi mạng"}")
                }
            }
        }.start()
    }

    private fun installApk(file: java.io.File) {
        if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Cần cho phép cài đặt")
                .setMessage("Hãy bật “Cho phép từ nguồn này” cho Tốc Độ Nhạc, rồi quay lại bấm “Kiểm tra cập nhật” lần nữa (file đã tải sẵn, không cần tải lại).")
                .setPositiveButton("Mở cài đặt") { _, _ ->
                    try {
                        startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
                    } catch (e: Exception) {
                        toast("Không mở được phần cài đặt")
                    }
                }
                .setNegativeButton("Hủy", null)
                .show()
            return
        }
        try {
            val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
            val i = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(i)
        } catch (e: Exception) {
            toast("Không mở được trình cài đặt: ${e.message}")
        }
    }

    // ================== Cập nhật giao diện ==================

    private fun updateUi() {
        val c = controller ?: return
        val n = c.mediaItemCount

        val title = c.currentMediaItem?.mediaMetadata?.title?.toString()
            ?: if (n == 0) "Chưa có bài nào" else "…"
        if (tvTitle.text.toString() != title) tvTitle.text = title
        tvSub.text = if (n == 0) "Mở “Danh sách” để thêm nhạc"
        else "Bài ${c.currentMediaItemIndex + 1} / $n"

        val d = c.duration
        val p = c.currentPosition
        if (!userSeeking) {
            tvPos.text = fmt(p)
            seekPos.value = if (d > 0) (p * 1000f / d).coerceIn(0f, 1000f) else 0f
        }
        tvDur.text = if (d > 0) fmt(d) else "0:00"
        waveView.setPlayback(p, d)
        loadWaveFor(c.currentMediaItem)

        val playing = c.isPlaying
        if (playing != lastPlaying) {
            btnPlay.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
            lastPlaying = playing
        }

        val accent = ContextCompat.getColor(this, R.color.accent)
        val white = ContextCompat.getColor(this, R.color.text_main)
        btnRepeat.setImageResource(
            if (c.repeatMode == Player.REPEAT_MODE_ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat
        )
        ImageViewCompat.setImageTintList(
            btnRepeat, ColorStateList.valueOf(if (c.repeatMode == Player.REPEAT_MODE_OFF) 0x80FFFFFF.toInt() else accent)
        )
        ImageViewCompat.setImageTintList(
            btnShuffle, ColorStateList.valueOf(if (c.shuffleModeEnabled) accent else 0x80FFFFFF.toInt())
        )

        val a = Shared.abA
        val b = Shared.abB
        tvAB.text = when {
            a >= 0 && b > a -> "Đang lặp   A ${fmt(a)}  →  B ${fmt(b)}"
            a >= 0 -> "A = ${fmt(a)}  •  chờ đặt B"
            else -> "Chưa đặt"
        }
        sumAB.text = when {
            a >= 0 && b > a -> "Đang lặp"
            a >= 0 -> "Chờ B"
            else -> ""
        }

        val sleepActive = Shared.sleepEndAt > 0 || Shared.sleepEndOfTrack
        val sleepText = when {
            Shared.sleepEndAt > 0 -> fmt(max(0L, Shared.sleepEndAt - SystemClock.elapsedRealtime()))
            Shared.sleepEndOfTrack -> "Hết bài"
            else -> ""
        }
        tvSleep.text = when {
            Shared.sleepEndAt > 0 -> "Tắt sau $sleepText"
            Shared.sleepEndOfTrack -> "Tắt khi hết bài"
            else -> "Chưa hẹn giờ"
        }
        tvSleep.setTextColor(if (sleepActive) accent else white)
        sumSleep.text = sleepText
        ImageViewCompat.setImageTintList(
            btnTimer, ColorStateList.valueOf(if (sleepActive) accent else 0x80FFFFFF.toInt())
        )

        if (c.currentMediaItemIndex != lastRenderedIndex) renderPlaylist()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).roundToInt()

    private fun fmt(ms: Long): String {
        val s = ms / 1000
        val h = s / 3600
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, (s % 3600) / 60, s % 60)
        else String.format(Locale.US, "%d:%02d", s / 60, s % 60)
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}
