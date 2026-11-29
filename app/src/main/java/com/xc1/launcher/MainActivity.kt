package com.xc1.launcher

import android.Manifest
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.xc1.launcher.databinding.ActivityMainBinding
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var b: ActivityMainBinding
    private lateinit var prefs: Prefs
    private lateinit var repo: AppRepository
    private var apps: List<AppEntry> = emptyList()
    private var selectedTile: View? = null
    private var onboardStep = 1
    private var selectedLang = "system"
    private var selectedTime = "device"
    private var pcMode = false
    private var cursorX = 400f
    private var cursorY = 300f
    private var twoFingerDownAt = 0L
    private val handler = Handler(Looper.getMainLooper())

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)
        prefs = Prefs(this)
        repo = AppRepository(this)
        selectedLang = prefs.language
        selectedTime = prefs.timeMode

        setupQuickMenu()
        setupPcDesktop()
        loadAppsAsync()

        if (prefs.onboardingDone) {
            showConsole()
        } else {
            playSplash()
        }
    }

    private fun loadAppsAsync() {
        Thread {
            val loaded = repo.loadApps()
            runOnUiThread {
                apps = loaded
                buildConsoleTiles()
                buildStartMenu()
            }
        }.start()
    }

    private fun playSplash() {
        b.onboardingRoot.isVisible = true
        b.consoleRoot.isVisible = false
        b.pcRoot.isVisible = false
        b.splashGroup.alpha = 0f
        b.splashGroup.translationX = -300f
        b.splashCircle.scaleX = 0.7f
        b.splashCircle.scaleY = 0.7f
        b.splashGroup.animate().alpha(1f).translationX(0f).setDuration(700).start()
        b.splashCircle.animate().scaleX(1f).scaleY(1f).setDuration(700).start()

        handler.postDelayed({
            b.splashGroup.animate().translationX(resources.displayMetrics.widthPixels * 0.22f).setDuration(700).start()
            b.onboardPanel.isVisible = true
            b.onboardPanel.alpha = 0f
            b.onboardPanel.translationX = -80f
            b.onboardPanel.animate().alpha(1f).translationX(0f).setDuration(500).start()
            showOnboardStep(1)
        }, 1400)
    }

    private fun showOnboardStep(step: Int) {
        onboardStep = step
        b.stepIndicator.text = "$step / 3"
        b.onboardOptions.removeAllViews()
        b.onboardSkip.isVisible = step == 3
        b.onboardAccept.text = when (step) {
            3 -> getString(R.string.start_work)
            else -> getString(R.string.accept)
        }
        when (step) {
            1 -> {
                b.onboardTitle.text = getString(R.string.choose_language)
                addOption("Системный / System", "system", selectedLang) { selectedLang = it }
                addOption("Русский", "ru", selectedLang) { selectedLang = it }
                addOption("English", "en", selectedLang) { selectedLang = it }
                addOption("Українська", "uk", selectedLang) { selectedLang = it }
                b.onboardAccept.setOnClickListener {
                    prefs.language = selectedLang
                    fadeStep { showOnboardStep(2) }
                }
            }
            2 -> {
                b.onboardTitle.text = getString(R.string.choose_time)
                addOption(getString(R.string.time_device), "device", selectedTime) { selectedTime = it }
                addOption(getString(R.string.time_us), "us", selectedTime) { selectedTime = it }
                b.onboardAccept.setOnClickListener {
                    prefs.timeMode = selectedTime
                    fadeStep { showOnboardStep(3) }
                }
            }
            3 -> {
                b.onboardTitle.text = getString(R.string.gamepad_setup)
                addInfo("Нажмите «Принять», чтобы начать поиск геймпада. Android может попросить включить Bluetooth.")
                val status = addInfo(getString(R.string.searching_gamepad))
                status.isVisible = false
                val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                b.onboardOptions.addView(list)
                b.onboardAccept.setOnClickListener {
                    status.isVisible = true
                    pulseCircle(b.splashCircle)
                    requestBluetoothAndScan(list, status)
                }
                b.onboardSkip.setOnClickListener { finishOnboarding() }
            }
        }
    }

    private fun addOption(label: String, value: String, current: String, onSelect: (String) -> Unit) {
        val tv = TextView(this).apply {
            text = label
            textSize = 18f
            setTextColor(if (value == current) Color.WHITE else Color.parseColor("#CCFFFFFF"))
            setPadding(24, 22, 24, 22)
            background = ContextCompat.getDrawable(context, if (value == current) R.drawable.bg_tile_selected else R.drawable.bg_tile)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = 14
            }
            setOnClickListener {
                onSelect(value)
                showOnboardStep(onboardStep)
            }
        }
        b.onboardOptions.addView(tv)
    }

    private fun addInfo(text: String): TextView {
        val tv = TextView(this).apply {
            this.text = text
            textSize = 16f
            setTextColor(Color.parseColor("#DDFFFFFF"))
            setPadding(8, 8, 8, 20)
        }
        b.onboardOptions.addView(tv)
        return tv
    }

    private fun fadeStep(next: () -> Unit) {
        b.onboardPanel.animate().alpha(0f).setDuration(180).withEndAction {
            next()
            b.onboardPanel.alpha = 0f
            b.onboardPanel.animate().alpha(1f).setDuration(220).start()
        }.start()
    }

    private fun pulseCircle(v: View) {
        val sx = ObjectAnimator.ofFloat(v, View.SCALE_X, 1f, 1.15f, 1f)
        val sy = ObjectAnimator.ofFloat(v, View.SCALE_Y, 1f, 1.15f, 1f)
        sx.repeatCount = ValueAnimator.INFINITE
        sy.repeatCount = ValueAnimator.INFINITE
        AnimatorSet().apply { playTogether(sx, sy); duration = 900; start(); v.tag = this }
    }

    private fun requestBluetoothAndScan(list: LinearLayout, status: TextView) {
        val perms = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 31) {
            perms += Manifest.permission.BLUETOOTH_CONNECT
            perms += Manifest.permission.BLUETOOTH_SCAN
        }
        val missing = perms.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray())

        val mgr = getSystemService(BluetoothManager::class.java)
        val adapter = mgr?.adapter
        if (adapter == null) {
            status.text = "Bluetooth недоступен на устройстве"
            b.onboardSkip.isVisible = true
            return
        }
        if (!adapter.isEnabled) {
            try { startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) } catch (_: Exception) {}
        }
        list.removeAllViews()
        val bonded = try { adapter.bondedDevices?.toList().orEmpty() } catch (_: SecurityException) { emptyList() }
        if (bonded.isEmpty()) {
            addDeviceRow(list, "Устройства не найдены. Подключите геймпад в Bluetooth и попробуйте снова.", null)
        } else {
            bonded.forEach { dev ->
                val name = try { dev.name ?: dev.address } catch (_: SecurityException) { dev.address }
                addDeviceRow(list, name, name)
            }
        }
        b.onboardSkip.isVisible = true
        b.onboardAccept.text = getString(R.string.start_work)
        b.onboardAccept.setOnClickListener { finishOnboarding() }
    }

    private fun addDeviceRow(list: LinearLayout, label: String, connectName: String?) {
        val tv = TextView(this).apply {
            text = label
            textSize = 16f
            setTextColor(Color.WHITE)
            setPadding(20, 18, 20, 18)
            background = ContextCompat.getDrawable(context, R.drawable.bg_tile)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 10 }
            if (connectName != null) {
                setOnClickListener {
                    prefs.gamepadName = connectName
                    text = "✓ $connectName подключён"
                    background = ContextCompat.getDrawable(context, R.drawable.bg_tile_selected)
                    (b.splashCircle.tag as? AnimatorSet)?.cancel()
                }
            }
        }
        list.addView(tv)
    }

    private fun finishOnboarding() {
        requestStartupPermissions()
        prefs.onboardingDone = true
        b.onboardPanel.animate().alpha(0f).translationX(-60f).setDuration(250).start()
        b.splashGroup.animate().translationX(0f).setDuration(600).withEndAction {
            b.onboardingRoot.animate().alpha(0f).setDuration(300).withEndAction {
                b.onboardingRoot.isVisible = false
                b.onboardingRoot.alpha = 1f
                showConsole()
            }.start()
        }.start()
    }

    private fun requestStartupPermissions() {
        val perms = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 33) perms += Manifest.permission.POST_NOTIFICATIONS
        if (Build.VERSION.SDK_INT >= 33) perms += Manifest.permission.READ_MEDIA_AUDIO
        else perms += Manifest.permission.READ_EXTERNAL_STORAGE
        perms += Manifest.permission.READ_PHONE_STATE
        val missing = perms.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray())
    }

    private fun showConsole() {
        pcMode = false
        b.pcRoot.isVisible = false
        b.consoleRoot.isVisible = true
        b.consoleRoot.alpha = 0f
        b.consoleRoot.animate().alpha(1f).setDuration(350).start()
        buildConsoleTiles()
    }

    private fun showPcDesktop() {
        pcMode = true
        b.consoleRoot.isVisible = false
        b.pcRoot.isVisible = true
        b.pcRoot.alpha = 0f
        b.pcRoot.scaleX = 0.96f
        b.pcRoot.scaleY = 0.96f
        b.pcRoot.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(350).start()
        b.startMenu.isVisible = false
        updateCursor()
    }

    private fun buildConsoleTiles() {
        b.tileRow.removeAllViews()
        val pinned = prefs.consolePins
        val featured = mutableListOf<AppEntry>()
        apps.firstOrNull { it.packageName.contains("youtube") }?.let { featured += it }
        apps.filter { pinned.contains(it.packageName) }.forEach { if (featured.none { f -> f.packageName == it.packageName }) featured += it }
        apps.filter { it.isGame }.take(4).forEach { if (featured.none { f -> f.packageName == it.packageName }) featured += it }
        if (featured.isEmpty()) featured += apps.take(5)

        featured.forEach { app -> addTile(app.label, app.icon, wide = app.isGame) { showAppDetail(app) } }
        addTile(getString(R.string.all_apps), null, wide = true) { showAllAppsDialog() }
        addTile(getString(R.string.pc_desktop), null, wide = true) { showPcDesktop() }
    }

    private fun addTile(label: String, icon: Drawable?, wide: Boolean, onClick: () -> Unit) {
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = ContextCompat.getDrawable(context, R.drawable.bg_tile)
            val w = if (wide) dp(220) else dp(150)
            layoutParams = LinearLayout.LayoutParams(w, dp(150)).apply { marginEnd = dp(16) }
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        if (icon != null) {
            val iv = ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(dp(56), dp(56))
                setImageDrawable(icon)
            }
            tile.addView(iv)
        }
        val tv = TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, 0)
        }
        tile.addView(tv)
        tile.setOnClickListener {
            selectTile(tile)
            onClick()
        }
        tile.setOnFocusChangeListener { _, hasFocus -> if (hasFocus) selectTile(tile) }
        b.tileRow.addView(tile)
    }

    private fun selectTile(tile: View) {
        selectedTile?.let { it.background = ContextCompat.getDrawable(this, R.drawable.bg_tile); animateTileWidth(it, false) }
        selectedTile = tile
        tile.background = ContextCompat.getDrawable(this, R.drawable.bg_tile_selected)
        animateTileWidth(tile, true)
    }

    private fun animateTileWidth(tile: View, selected: Boolean) {
        val lp = tile.layoutParams
        val from = lp.width
        val to = if (selected) (from * 1.12f).toInt() else (from / 1.12f).toInt().coerceAtLeast(dp(150))
        ValueAnimator.ofInt(from, to).apply {
            duration = 180
            addUpdateListener { lp.width = it.animatedValue as Int; tile.layoutParams = lp }
            start()
        }
    }

    private fun showAllAppsDialog() {
        val dialog = android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#EE0B0D12"))
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }
        val title = TextView(this).apply { text = "Все приложения"; setTextColor(Color.WHITE); textSize = 28f; setPadding(0,0,0,dp(16)) }
        root.addView(title)
        val scroll = android.widget.ScrollView(this)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        apps.forEach { app -> list.addView(appRow(app, onClick = {
            dialog.dismiss(); showAppDetail(app)
        }, longAction = {
            prefs.consolePins = prefs.consolePins + app.packageName
            Toast.makeText(this, "Добавлено на главный экран консоли", Toast.LENGTH_SHORT).show()
            buildConsoleTiles()
        })) }
        scroll.addView(list)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        dialog.setContentView(root)
        dialog.show()
    }

    private fun appRow(app: AppEntry, onClick: () -> Unit, longAction: (() -> Unit)? = null): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = ContextCompat.getDrawable(context, R.drawable.bg_tile)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
        }
        val iv = ImageView(this).apply { layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)); setImageDrawable(app.icon) }
        val tv = TextView(this).apply { text = app.label; setTextColor(Color.WHITE); textSize = 17f; setPadding(dp(14),0,0,0) }
        row.addView(iv); row.addView(tv)
        row.setOnClickListener { onClick() }
        if (longAction != null) row.setOnLongClickListener { longAction(); true }
        return row
    }

    private fun showAppDetail(app: AppEntry) {
        b.detailIcon.setImageDrawable(app.icon)
        b.detailName.text = app.label
        b.detailAction.text = if (app.isGame) getString(R.string.play) else getString(R.string.launch_app)
        b.detailOverlay.isVisible = true
        b.detailOverlay.alpha = 0f
        b.detailOverlay.animate().alpha(1f).setDuration(220).start()
        b.detailClose.setOnClickListener { hideDetail() }
        b.detailAction.setOnClickListener { hideDetail(); launchWithAnimation(app) }
        setBlurBg(app.icon)
    }

    private fun hideDetail() {
        b.detailOverlay.animate().alpha(0f).setDuration(180).withEndAction { b.detailOverlay.isVisible = false }.start()
    }

    private fun setBlurBg(icon: Drawable) {
        b.bgBlur.setImageDrawable(icon)
        if (Build.VERSION.SDK_INT >= 31) {
            b.bgBlur.setRenderEffect(RenderEffect.createBlurEffect(40f, 40f, Shader.TileMode.CLAMP))
        }
    }

    private fun launchWithAnimation(app: AppEntry) {
        b.launchOverlay.isVisible = true
        b.launchOverlay.alpha = 1f
        b.launchIcon.isVisible = true
        b.launchLogo.isVisible = false
        b.launchIcon.setImageDrawable(app.icon)
        b.launchIcon.scaleX = 1f; b.launchIcon.scaleY = 1f; b.launchIcon.translationY = 0f
        b.launchText.text = if (app.isGame) getString(R.string.loading_game) else getString(R.string.loading_app)
        b.launchText.alpha = 1f

        b.launchIcon.animate().scaleX(1.2f).scaleY(1.2f).setDuration(500).withEndAction {
            b.launchText.animate().alpha(0f).setDuration(300).start()
            b.launchIcon.animate().alpha(0f).scaleX(0.8f).scaleY(0.8f).setDuration(400).withEndAction {
                b.launchIcon.isVisible = false
                b.launchLogo.isVisible = true
                b.launchLogo.alpha = 0f
                b.launchLogo.animate().alpha(1f).setDuration(300).withEndAction {
                    handler.postDelayed({
                        b.launchLogo.animate().alpha(0f).setDuration(350).withEndAction {
                            b.launchOverlay.isVisible = false
                            b.launchIcon.alpha = 1f
                            launchApp(app.packageName)
                        }.start()
                    }, 1200)
                }.start()
            }.start()
        }.start()
    }

    private fun launchApp(packageName: String) {
        val intent = packageManager.getLaunchIntentForPackage(packageName)
        if (intent != null) startActivity(intent)
        else Toast.makeText(this, "Не удалось запустить", Toast.LENGTH_SHORT).show()
    }

    private fun setupPcDesktop() {
        b.startBtn.setOnClickListener { b.startMenu.isVisible = !b.startMenu.isVisible }
    }

    private fun buildStartMenu() {
        b.startMenuApps.removeAllViews()
        apps.forEach { app ->
            b.startMenuApps.addView(appRow(app, onClick = {
                b.startMenu.isVisible = false
                showAppDetail(app)
            }, longAction = {
                prefs.desktopApps = prefs.desktopApps + app.packageName
                addDesktopIcon(app)
                Toast.makeText(this, getString(R.string.add_to_desktop), Toast.LENGTH_SHORT).show()
            }))
        }
        renderDesktopIcons()
    }

    private fun renderDesktopIcons() {
        b.desktopArea.removeAllViews()
        val pkgs = prefs.desktopApps.toList()
        apps.filter { pkgs.contains(it.packageName) }.forEachIndexed { i, app -> addDesktopIcon(app, i) }
    }

    private fun addDesktopIcon(app: AppEntry, index: Int = -1) {
        val idx = if (index >= 0) index else b.desktopArea.childCount
        val col = idx % 6
        val row = idx / 6
        val v = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = FrameLayout.LayoutParams(dp(96), dp(110)).apply {
                leftMargin = dp(24) + col * dp(110)
                topMargin = dp(24) + row * dp(120)
            }
        }
        val iv = ImageView(this).apply { layoutParams = LinearLayout.LayoutParams(dp(52), dp(52)); setImageDrawable(app.icon) }
        val tv = TextView(this).apply { text = app.label; setTextColor(Color.WHITE); textSize = 12f; gravity = Gravity.CENTER; maxLines = 2 }
        v.addView(iv); v.addView(tv)
        v.setOnClickListener { showAppDetail(app) }
        b.desktopArea.addView(v)
    }

    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var touchDownTime = 0L
    private var touchMoved = false

    private fun handlePcTouch(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastTouchX = ev.x; lastTouchY = ev.y; touchDownTime = System.currentTimeMillis(); touchMoved = false
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = ev.x - lastTouchX
                val dy = ev.y - lastTouchY
                if (kotlin.math.abs(dx) + kotlin.math.abs(dy) > 6) touchMoved = true
                cursorX = (cursorX + dx).coerceIn(0f, (b.pcRoot.width - dp(22)).toFloat().coerceAtLeast(0f))
                cursorY = (cursorY + dy).coerceIn(0f, (b.pcRoot.height - dp(22)).toFloat().coerceAtLeast(0f))
                lastTouchX = ev.x; lastTouchY = ev.y
                updateCursor()
            }
            MotionEvent.ACTION_UP -> {
                val dt = System.currentTimeMillis() - touchDownTime
                if (dt > 550 && !touchMoved) performRightClickAt(cursorX, cursorY)
                else if (!touchMoved || dt < 200) performLeftClickAt(cursorX, cursorY)
            }
        }
        return true
    }

    private fun updateCursor() {
        b.mouseCursor.x = cursorX
        b.mouseCursor.y = cursorY
    }

    private fun performLeftClickAt(x: Float, y: Float) {
        if (b.startMenu.isVisible) {
            val loc = IntArray(2); b.startMenu.getLocationInWindow(loc)
            val rootLoc = IntArray(2); b.pcRoot.getLocationInWindow(rootLoc)
            val l = loc[0] - rootLoc[0]; val t = loc[1] - rootLoc[1]
            if (x < l || y < t || x > l + b.startMenu.width || y > t + b.startMenu.height) {
                val sb = IntArray(2); b.startBtn.getLocationInWindow(sb)
                val sl = sb[0] - rootLoc[0]; val st = sb[1] - rootLoc[1]
                if (!(x >= sl && x <= sl + b.startBtn.width && y >= st && y <= st + b.startBtn.height)) {
                    b.startMenu.isVisible = false
                }
            }
        }
        for (i in 0 until b.desktopArea.childCount) {
            val child = b.desktopArea.getChildAt(i)
            if (x >= child.x && x <= child.x + child.width && y >= child.y && y <= child.y + child.height) {
                child.performClick(); return
            }
        }
        val rootLoc = IntArray(2); b.pcRoot.getLocationInWindow(rootLoc)
        val sb = IntArray(2); b.startBtn.getLocationInWindow(sb)
        val sl = sb[0] - rootLoc[0]; val st = sb[1] - rootLoc[1]
        if (x >= sl && x <= sl + b.startBtn.width && y >= st && y <= st + b.startBtn.height) b.startBtn.performClick()
    }

    private fun performRightClickAt(x: Float, y: Float) {
        for (i in 0 until b.desktopArea.childCount) {
            val child = b.desktopArea.getChildAt(i)
            if (x >= child.x && x <= child.x + child.width && y >= child.y && y <= child.y + child.height) {
                Toast.makeText(this, "Удержание: правая кнопка (меню можно расширить)", Toast.LENGTH_SHORT).show()
                return
            }
        }
    }

    private fun setupQuickMenu() {
        b.quickScrim.setOnClickListener { hideQuickMenu() }
        b.quickConsole.setOnClickListener { hideQuickMenu(); showConsole() }
        b.quickPc.setOnClickListener { hideQuickMenu(); showPcDesktop() }
        b.quickMusic.setOnClickListener { hideQuickMenu(); openMusicPicker() }
    }

    private fun handleTwoFinger(ev: MotionEvent) {
        if (ev.pointerCount >= 2 && ev.actionMasked == MotionEvent.ACTION_POINTER_DOWN) {
            twoFingerDownAt = System.currentTimeMillis()
        }
        if (ev.pointerCount >= 2 && (ev.actionMasked == MotionEvent.ACTION_MOVE || ev.actionMasked == MotionEvent.ACTION_POINTER_DOWN)) {
            if (twoFingerDownAt != 0L && System.currentTimeMillis() - twoFingerDownAt > 350 && !b.quickMenu.isVisible) showQuickMenu()
        }
        if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
            twoFingerDownAt = 0L
        }
    }

    private fun showQuickMenu() {
        b.quickMenu.isVisible = true
        b.quickButtons.isVisible = false
        b.quickCircle.translationY = 200f
        b.quickCircle.animate().translationY(0f).setDuration(250).withEndAction {
            b.quickButtons.isVisible = true
            b.quickButtons.alpha = 0f
            b.quickButtons.animate().alpha(1f).setDuration(200).start()
        }.start()
    }

    private fun hideQuickMenu() {
        b.quickMenu.animate().alpha(0f).setDuration(180).withEndAction {
            b.quickMenu.isVisible = false
            b.quickMenu.alpha = 1f
        }.start()
    }

    private fun openMusicPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/*"
        }
        try { startActivity(intent) } catch (_: Exception) { Toast.makeText(this, "Не удалось открыть выбор музыки", Toast.LENGTH_SHORT).show() }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        handleTwoFinger(ev)
        if (pcMode && b.pcRoot.isVisible && !b.quickMenu.isVisible && !b.detailOverlay.isVisible && !b.launchOverlay.isVisible) {
            // When start menu is open, allow normal taps for usability in MVP.
            if (b.startMenu.isVisible) return super.dispatchTouchEvent(ev)
            if (ev.pointerCount == 1) {
                handlePcTouch(ev)
                return true
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
