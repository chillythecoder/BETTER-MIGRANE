package com.chilly.bettermigrane

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.hardware.display.DisplayManager
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import com.flyfishxu.kadb.Kadb
import com.flyfishxu.kadb.cert.KadbCert
import kotlinx.coroutines.runBlocking
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URL
import java.security.MessageDigest
import java.util.Base64
import java.util.Locale
import java.util.concurrent.Executors
import java.util.regex.Pattern
import org.json.JSONObject
import org.json.JSONArray

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("better_migrane", MODE_PRIVATE) }
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private lateinit var statusText: TextView
    private lateinit var displayText: TextView
    private lateinit var adbStatusText: TextView
    private lateinit var updateText: TextView
    private lateinit var hostInput: EditText
    private lateinit var pairPortInput: EditText
    private lateinit var connectPortInput: EditText
    private lateinit var pairingCodeInput: EditText
    private lateinit var fpsInput: EditText
    private lateinit var autoUpdateSwitch: Switch
    private lateinit var autoApplySwitch: Switch
    private var adb: Kadb? = null
    private var lastRelease: JSONObject? = null
    private var detectedRates: List<Int> = listOf(72, 80, 90, 120)

    private val githubApi = "https://api.github.com/repos/chillythecoder/BETTER-MIGRANE/releases/latest"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        window.decorView.systemUiVisibility = 0
        restoreAdbIdentity()
        detectedRates = supportedRatesForDevice()
        buildUi()
        refreshDisplayInfo()
        loadSavedConnection()
        if (prefs.getBoolean("auto_update", true)) checkForUpdates(silent = true)
        if (prefs.getBoolean("auto_apply", false)) reconnectAndApplySavedTarget()
    }

    override fun onDestroy() {
        adb?.close()
        io.shutdown()
        super.onDestroy()
    }

    private fun buildUi() {
        val scroll = ScrollView(this).apply { setBackgroundColor(Color.BLACK); isFillViewport = true }
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(30))
            setBackgroundColor(Color.BLACK)
        }
        scroll.addView(page)

        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val logo = ImageView(this).apply {
            setImageResource(com.chilly.bettermigrane.R.drawable.better_migrane_logo)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        brand.addView(logo, LinearLayout.LayoutParams(dp(68), dp(68)))
        val brandText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(13), 0, 0, 0)
        }
        brandText.addView(text("BETTER MIGRANE", 22, true, Color.WHITE))
        brandText.addView(text("QUEST PERFORMANCE CONTROL", 10, true, Color.LTGRAY))
        brand.addView(brandText)
        page.addView(brand)
        page.addView(space(18))

        page.addView(section("HEADSET STATUS"))
        val displayCard = card()
        displayText = text("Reading display information…", 16, true, Color.WHITE)
        displayCard.addView(displayText)
        statusText = text("Checking headset compatibility", 12, false, Color.LTGRAY)
        displayCard.addView(statusText, marginTop(8))
        page.addView(displayCard)

        page.addView(space(18))
        page.addView(section("REFRESH RATE"))
        val rateCard = card()
        rateCard.addView(text("Choose a display mode supported by this headset.", 12, false, Color.LTGRAY))
        val rateGrid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val firstRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val secondRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        detectedRates.forEachIndexed { index, rate ->
            val b = actionButton("${rate} Hz") { applyTarget(rate) }
            val row = if (index < 2) firstRow else secondRow
            row.addView(b, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(8); topMargin = dp(10) })
        }
        rateGrid.addView(firstRow)
        if (detectedRates.size > 2) rateGrid.addView(secondRow)
        rateCard.addView(rateGrid)
        page.addView(rateCard)

        page.addView(space(18))
        page.addView(section("CUSTOM FPS TARGET"))
        val customCard = card()
        customCard.addView(text("Enter any FPS value. ",12, false, Color.LTGRAY))
        fpsInput = edit("Example: 45", prefs.getInt("custom_target", 0).takeIf { it > 0 }?.toString() ?: "")
        fpsInput.inputType = android.text.InputType.TYPE_CLASS_NUMBER
        fpsInput.imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
        fpsInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) {
                validateCustomTarget()
                true
            } else false
        }
        customCard.addView(fpsInput, marginTop(12))
        val quickTargets = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        // Show every exact cadence representable by the refresh modes reported by this headset.
        // Keep 15 FPS visible on every model; it is enabled only where an exact cadence exists.
        val presetTargets = (CadencePlanner.supportedTargets(detectedRates) + 15).distinct().sortedDescending()
        presetTargets.chunked(3).forEach { targets ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            targets.forEach { target ->
                val targetButton = actionButton("${target} FPS") {
                    fpsInput.setText(target.toString())
                    validateCustomTarget()
                }
                val available = findCadence(target) != null
                targetButton.isEnabled = available
                targetButton.alpha = if (available) 1f else 0.38f
                row.addView(
                    targetButton,
                    LinearLayout.LayoutParams(0, dp(44), 1f).apply {
                        marginEnd = dp(6)
                        topMargin = dp(8)
                    }
                )
            }
            repeat(3 - targets.size) {
                row.addView(View(this), LinearLayout.LayoutParams(0, dp(44), 1f).apply {
                    marginEnd = dp(6)
                    topMargin = dp(8)
                })
            }
            quickTargets.addView(row)
        }
        customCard.addView(quickTargets)
        customCard.addView(actionButton("CHECK CUSTOM FPS") { validateCustomTarget() }, marginTop(10))
        customCard.addView(text("FPS and display Hz are different. The FPS target is a frame-pacing for compatible VR content, not a guarantee that every game will render at that rate.", 11, false, Color.GRAY), marginTop(10))
        page.addView(customCard)

        page.addView(space(18))
        page.addView(section("RESTORE DEFAULT"))
        val defaultCard = card()
        defaultCard.addView(text("Return the Quest debug display settings to Meta’s documented defaults: 72 Hz and swap interval 1.", 12, false, Color.LTGRAY))
        defaultCard.addView(actionButton("RESTORE DEFAULT SETTINGS") { restoreDefaults() }, marginTop(12))
        page.addView(defaultCard)

        page.addView(space(18))
        page.addView(section("ON-DEVICE WIRELESS ADB"))
        val adbCard = card()
        adbStatusText = text("Not connected", 12, false, Color.LTGRAY)
        adbCard.addView(adbStatusText)
        adbCard.addView(text("Use the same headset’s Wi-Fi IP address (device ip). Pairing port and connection port are different values.", 11, false, Color.GRAY), marginTop(7))
        hostInput = edit("Headset IP address", localIpv4())
        pairPortInput = edit("Pairing port", prefs.getString("pair_port", "") ?: "")
        pairingCodeInput = edit("6-digit pairing code", "")
        pairingCodeInput.inputType = android.text.InputType.TYPE_CLASS_NUMBER
        connectPortInput = edit("Connection port", prefs.getString("connect_port", "") ?: "")
        adbCard.addView(hostInput, marginTop(12))
        adbCard.addView(pairPortInput, marginTop(8))
        adbCard.addView(pairingCodeInput, marginTop(8))
        adbCard.addView(connectPortInput, marginTop(8))
        adbCard.addView(actionButton("PAIR AND CONNECT") { pairAndConnect() }, marginTop(12))
        adbCard.addView(actionButton("CONNECT USING SAVED AUTHORIZATION") { connectOnly() }, marginTop(8))
        adbCard.addView(actionButton("DISCONNECT", top = 8, outline = true) { disconnectAdb() })
        adbCard.addView(text("Setup: Quest Settings(lightning launcher) about headset -> spam build number until your dev then → System → Developer → Wireless Debugging. Open the pairing-code dialog for the pairing port/code, then return to the main Wireless Debugging page for the connection port. Approve any on-headset authorization prompt.", 11, false, Color.GRAY), marginTop(10))
        page.addView(adbCard)

        page.addView(space(18))
        page.addView(section("UPDATES"))
        val updateCard = card()
        updateText = text("Installed version 1.0.0", 13, false, Color.LTGRAY)
        updateCard.addView(updateText)
        updateCard.addView(actionButton("CHECK FOR UPDATES ON THE REPO") { checkForUpdates(silent = false) }, marginTop(10))
        autoUpdateSwitch = Switch(this).apply {
            text = "Check automatically on launch"
            setTextColor(Color.WHITE)
            isChecked = prefs.getBoolean("auto_update", true)
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("auto_update", checked).apply() }
        }
        updateCard.addView(autoUpdateSwitch, marginTop(6))
        page.addView(updateCard)

        page.addView(space(18))
        page.addView(section("SETTINGS"))
        val settings = card()
        autoApplySwitch = Switch(this).apply {
            text = "Reconnect and reapply"
            setTextColor(Color.WHITE)
            isChecked = prefs.getBoolean("auto_apply", false)
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("auto_apply", checked).apply() }
        }
        settings.addView(autoApplySwitch)
        settings.addView(text("Wireless Debugging ports may change after reboot.", 11, false, Color.GRAY), marginTop(5))
        settings.addView(text("Device: ${Build.MODEL}\nAndroid: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\nApp: 1.0.0", 12, false, Color.LTGRAY), marginTop(12))
        settings.addView(actionButton("OPEN GITHUB REPO", top = 10, outline = true) {
            openUrl("https://github.com/chillythecoder/BETTER-MIGRANE")
        })
        page.addView(settings)

        page.addView(space(18))
        page.addView(text("BETTER MIGRANE", 10, true, Color.DKGRAY).apply { gravity = Gravity.CENTER })
        page.addView(text("Refresh-rate changes use Meta Horizon OS developer properties.", 10, false, Color.DKGRAY).apply { gravity = Gravity.CENTER }, marginTop(6))
        setContentView(scroll)
    }

    private fun validateCustomTarget() {
        val target = fpsInput.text.toString().trim().toIntOrNull()
        if (target == null || target !in 1..240) {
            toast("Enter a whole-number FPS target between 1 and 240. (IF SUPPORTED)")
            return
        }
        prefs.edit().putInt("custom_target", target).apply()
        val choice = findCadence(target)
        if (choice == null) {
            AlertDialog.Builder(this)
                .setTitle("Target not available")
                .setMessage("$target FPS cannot be represented by the refresh rates reported for ${Build.MODEL} using the supported frame intervals. No setting was changed.")
                .setPositiveButton("OK", null).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Apply $target FPS target?")
            .setMessage("Use ${choice.first} Hz with swap interval ${choice.second}. This requests a ${target} FPS cadence for compatible VR applications. It does not force every game's renderer to obey it.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("APPLY") { _, _ -> applyCadence(target, choice.first, choice.second) }
            .show()
    }

    private fun findCadence(target: Int): Pair<Int, Int>? {
        // Check exact integer frame cadences against this headset's reported display modes.
        return CadencePlanner.findCadence(target, detectedRates)
    }

    private fun applyTarget(rate: Int) = applyCadence(rate, rate, 1)

    private fun applyCadence(targetFps: Int, refreshHz: Int, interval: Int) {
        val client = adb
        if (client == null) {
            toast("Connect Wireless ADB first.")
            return
        }
        status("Applying ${targetFps} FPS target…")
        io.execute {
            try {
                val debugMode = client.shell("setprop debug.oculus.sysPropDebug ${if (interval > 1) 1 else 0}")
                val setRate = client.shell("setprop debug.oculus.refreshRate $refreshHz")
                val setInterval = client.shell("setprop debug.oculus.swapInterval $interval")
                val rateRead = client.shell("getprop debug.oculus.refreshRate").allOutput.trim()
                val intervalRead = client.shell("getprop debug.oculus.swapInterval").allOutput.trim()
                val debugRead = client.shell("getprop debug.oculus.sysPropDebug").allOutput.trim()
                val expectedDebug = if (interval > 1) "1" else "0"
                val ok = debugMode.exitCode == 0 && setRate.exitCode == 0 && setInterval.exitCode == 0 && rateRead == refreshHz.toString() && intervalRead == interval.toString() && debugRead == expectedDebug
                main.post {
                    if (ok) {
                        prefs.edit().putInt("saved_target", targetFps).putInt("saved_rate", refreshHz).putInt("saved_interval", interval).apply()
                        status("ADB confirmed properties: ${refreshHz} Hz / interval $interval. Requested cadence: $targetFps FPS. Launch or restart the VR title to test the cadence.")
                        refreshDisplayInfo()
                        toast("Quest properties accepted.")
                    } else {
                        status("The Quest did not confirm the requested properties. Rate='$rateRead', interval='$intervalRead'.")
                        toast("Setting was not confirmed. Check Developer Mode and ADB permission.")
                    }
                }
            } catch (e: Exception) {
                main.post { status("Apply failed: ${e.message ?: "ADB error"}") }
            }
        }
    }

    private fun restoreDefaults() {
        val client = adb
        if (client == null) {
            toast("Connect Wireless ADB before restoring defaults.")
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Restore Quest defaults?")
            .setMessage("Set debug.oculus.refreshRate to 72 and debug.oculus.swapInterval to 1, Meta’s documented default settings?")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("RESTORE") { _, _ ->
                status("Restoring default settings…")
                io.execute {
                    try {
                        client.shell("setprop debug.oculus.sysPropDebug 0")
                        client.shell("setprop debug.oculus.refreshRate 72")
                        client.shell("setprop debug.oculus.swapInterval 1")
                        val rate = client.shell("getprop debug.oculus.refreshRate").allOutput.trim()
                        val interval = client.shell("getprop debug.oculus.swapInterval").allOutput.trim()
                        val debugMode = client.shell("getprop debug.oculus.sysPropDebug").allOutput.trim()
                        main.post {
                            if (rate == "72" && interval == "1" && debugMode == "0") {
                                prefs.edit().remove("saved_target").remove("saved_rate").remove("saved_interval").remove("custom_target").apply()
                                fpsInput.setText("")
                                status("Default properties confirmed: 72 Hz / swap interval 1.")
                                refreshDisplayInfo()
                                toast("Default settings restored.")
                            } else status("Default reset was not confirmed: rate='$rate', interval='$interval'.")
                        }
                    } catch (e: Exception) {
                        main.post { status("Restore failed: ${e.message ?: "ADB error"}") }
                    }
                }
            }.show()
    }

    private fun pairAndConnect() {
        val host = hostInput.text.toString().trim()
        val pairPort = pairPortInput.text.toString().trim().toIntOrNull()
        val connectPort = connectPortInput.text.toString().trim().toIntOrNull()
        val code = pairingCodeInput.text.toString().trim()
        if (host.isBlank() || pairPort == null || pairPort !in 1..65535 || connectPort == null || connectPort !in 1..65535 || !code.matches(Regex("\\d{6}"))) {
            toast("Enter the IP, pairing port, connection port, and six-digit pairing code.")
            return
        }
        saveConnection(host, pairPort!!, connectPort!!)
        setAdbStatus("Pairing with $host:$pairPort…")
        io.execute {
            try {
                ensureAdbIdentity()
                runBlocking { Kadb.pair(host, pairPort, code) }
                val connection = Kadb.create(host, connectPort, connectTimeout = 7000, socketTimeout = 7000)
                val probe = connection.shell("echo BETTER_MIGRANE_CONNECTED")
                if (probe.exitCode != 0 || !probe.allOutput.contains("BETTER_MIGRANE_CONNECTED")) {
                    connection.close()
                    throw IllegalStateException("Pairing completed, but the separate connection port did not accept a shell session.")
                }
                adb?.close()
                adb = connection
                main.post {
                    pairingCodeInput.setText("")
                    setAdbStatus("Connected and authorized at $host:$connectPort. Shell verification passed.")
                    toast("Wireless ADB connected.")
                    val target = prefs.getInt("saved_target", 0)
                    if (target > 0) findCadence(target)?.let { applyCadence(target, it.first, it.second) }
                }
            } catch (e: Exception) {
                main.post { setAdbStatus("Pair/connect failed: ${e.message ?: "Unknown ADB error"}") }
            }
        }
    }

    private fun connectOnly() {
        val host = hostInput.text.toString().trim()
        val port = connectPortInput.text.toString().trim().toIntOrNull()
        if (host.isBlank() || port == null || port !in 1..65535) { toast("Enter the headset IP and connection port."); return }
        saveConnection(host, prefs.getString("pair_port", "")?.toIntOrNull() ?: 0, port!!)
        setAdbStatus("Connecting to $host:$port…")
        io.execute {
            try {
                ensureAdbIdentity()
                val connection = Kadb.create(host, port, connectTimeout = 7000, socketTimeout = 7000)
                val probe = connection.shell("echo BETTER_MIGRANE_CONNECTED")
                if (probe.exitCode != 0 || !probe.allOutput.contains("BETTER_MIGRANE_CONNECTED")) {
                    connection.close(); throw IllegalStateException("ADB shell verification failed.")
                }
                adb?.close(); adb = connection
                main.post { setAdbStatus("Connected and authorized at $host:$port. Shell verification passed."); toast("Wireless ADB connected.") }
            } catch (e: Exception) {
                main.post { setAdbStatus("Connection failed: ${e.message ?: "Check the connection port and pairing authorization."}") }
            }
        }
    }

    private fun disconnectAdb() {
        adb?.close(); adb = null
        setAdbStatus("Disconnected.")
    }

    private fun saveConnection(host: String, pairPort: Int, connectPort: Int) {
        prefs.edit().putString("host", host).putString("pair_port", pairPort.toString()).putString("connect_port", connectPort.toString()).apply()
    }

    private fun loadSavedConnection() {
        hostInput.setText(prefs.getString("host", localIpv4()) ?: localIpv4())
    }

    private fun reconnectAndApplySavedTarget() {
        val host = prefs.getString("host", null) ?: return
        val port = prefs.getString("connect_port", null)?.toIntOrNull() ?: return
        io.execute {
            try {
                ensureAdbIdentity()
                val connection = Kadb.create(host, port, connectTimeout = 4000, socketTimeout = 4000)
                if (!connection.shell("echo ready").allOutput.contains("ready")) { connection.close(); return@execute }
                adb?.close(); adb = connection
                val target = prefs.getInt("saved_target", 0)
                val choice = findCadence(target)
                if (target > 0 && choice != null) applyCadence(target, choice.first, choice.second)
            } catch (_: Exception) { /* Port may have rotated. The user can pair/connect manually. */ }
        }
    }

    private fun restoreAdbIdentity() {
        try {
            val cert = prefs.getString("adb_cert", null)
            val key = prefs.getString("adb_key", null)
            if (!cert.isNullOrBlank() && !key.isNullOrBlank()) {
                KadbCert.set(android.util.Base64.decode(cert, android.util.Base64.DEFAULT), android.util.Base64.decode(key, android.util.Base64.DEFAULT))
            }
        } catch (_: Exception) { prefs.edit().remove("adb_cert").remove("adb_key").apply() }
    }

    private fun ensureAdbIdentity() {
        val existing = prefs.getString("adb_cert", null)
        val existingKey = prefs.getString("adb_key", null)
        if (!existing.isNullOrBlank() && !existingKey.isNullOrBlank()) {
            KadbCert.set(android.util.Base64.decode(existing, android.util.Base64.DEFAULT), android.util.Base64.decode(existingKey, android.util.Base64.DEFAULT))
        } else {
            val identity = KadbCert.get()
            prefs.edit()
                .putString("adb_cert", android.util.Base64.encodeToString(identity.first, android.util.Base64.NO_WRAP))
                .putString("adb_key", android.util.Base64.encodeToString(identity.second, android.util.Base64.NO_WRAP))
                .apply()
        }
    }

    private fun supportedRatesForDevice(): List<Int> {
        // Prefer the modes Android reports for the actual connected headset. This avoids
        // hard-coding one Quest model's refresh-rate list and supports future Quest headsets.
        val displayManager = getSystemService(DISPLAY_SERVICE) as? DisplayManager
        val reportedRates = displayManager
            ?.getDisplay(android.view.Display.DEFAULT_DISPLAY)
            ?.supportedModes
            ?.map { it.refreshRate.toInt() }
            ?.filter { it in 30..240 }
            ?.distinct()
            ?.sorted()
            .orEmpty()

        if (reportedRates.isNotEmpty()) return reportedRates

        // Fallback only for devices whose Android display service does not expose supportedModes.
        val description = (Build.MODEL + " " + Build.DEVICE + " " + Build.PRODUCT).lowercase(Locale.US)
        return when {
            description.contains("quest pro") -> listOf(72, 80, 90)
            description.contains("quest 1") || (description.contains("oculus quest") && !description.contains("quest 2")) -> listOf(72)
            description.contains("quest 2") -> listOf(72, 80, 90, 120)
            else -> listOf(72, 80, 90, 120)
        }
    }

    private fun refreshDisplayInfo() {
        val display = (getSystemService(DISPLAY_SERVICE) as? DisplayManager)?.getDisplay(android.view.Display.DEFAULT_DISPLAY)
        val actual = display?.mode?.refreshRate?.let { String.format(Locale.US, "%.1f Hz", it) } ?: "Unavailable"
        val rateProp = prefs.getInt("saved_rate", 0).let { if (it > 0) "$it Hz requested" else "No app override recorded" }
        displayText.text = "${Build.MODEL}\nCurrent Android display mode: $actual\nApp request: $rateProp"
        statusText.text = "Reported Quest modes: ${detectedRates.joinToString(" / ")} Hz\nAndroid ${Build.VERSION.RELEASE} • API ${Build.VERSION.SDK_INT}"
    }

    private fun checkForUpdates(silent: Boolean) {
        updateText.text = "Checking GitHub Releases…"
        io.execute {
            try {
                val connection = (URL(githubApi).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10000; readTimeout = 10000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                    setRequestProperty("User-Agent", "BETTER-MIGRANE-Android-Updater")
                }
                val responseCode = connection.responseCode
                if (responseCode == HttpURLConnection.HTTP_NOT_FOUND) {
                    connection.disconnect()
                    main.post {
                        updateText.text = "No GitHub Release has been published yet. The updater is connected to the official repository.\nLast checked: ${lastChecked()}"
                        if (!silent) toast("No published release yet.")
                    }
                    return@execute
                }
                if (responseCode !in 200..299) throw IllegalStateException("GitHub returned HTTP $responseCode")
                val jsonText = connection.inputStream.bufferedReader().use { it.readText() }
                connection.disconnect()
                val release = JSONObject(jsonText)
                val tag = release.optString("tag_name", "").removePrefix("v")
                val current = packageManager.getPackageInfo(packageName, 0).versionName ?: "1.0.0"
                val newer = compareVersions(tag, current) > 0
                lastRelease = release
                main.post {
                    val notes = release.optString("body", "No release notes provided.")
                    val apk = findApkAsset(release.optJSONArray("assets"))
                    if (newer && apk != null) {
                        updateText.text = "Update available: $tag (installed $current)\nLast checked: ${lastChecked()}\n${notes.take(500)}"
                        val installButton = actionButton("DOWNLOAD AND INSTALL $tag") { downloadAndInstall(release, apk) }
                        val parent = updateText.parent as? LinearLayout
                        if (parent != null) {
                            if (parent.childCount > 3) parent.removeViewAt(1)
                            parent.addView(installButton, 1)
                        }
                        toast("BETTER MIGRANE $tag is available.")
                    } else if (!newer) {
                        updateText.text = "You're up to date. Installed version: $current. Latest release: ${tag.ifBlank { "unknown" }}.\nLast checked: ${lastChecked()}"
                        if (!silent) toast("You're up to date.")
                    } else {
                        updateText.text = "Release $tag exists, but no APK asset was found.\nLast checked: ${lastChecked()}"
                        if (!silent) toast("The latest release has no APK asset.")
                    }
                }
            } catch (e: Exception) {
                main.post {
                    updateText.text = "Could not check GitHub: ${e.message ?: "Network error"}\nLast checked: ${lastChecked()}"
                    if (!silent) toast("GitHub update check failed.")
                }
            }
        }
    }

    private fun findApkAsset(assets: JSONArray?): JSONObject? {
        if (assets == null) return null
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name", "")
            if (name.lowercase(Locale.US).endsWith(".apk")) return asset
        }
        return null
    }

    private fun downloadAndInstall(release: JSONObject, asset: JSONObject) {
        if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))
            startActivity(intent)
            toast("Allow installs from BETTER MIGRANE, then tap download again.")
            return
        }
        updateText.text = "Downloading ${asset.optString("name")}…"
        io.execute {
            var file: File? = null
            try {
                val url = asset.optString("browser_download_url")
                require(url.startsWith("https://github.com/") || url.startsWith("https://objects.githubusercontent.com/") || url.startsWith("https://release-assets.githubusercontent.com/")) { "Unexpected GitHub asset URL." }
                val dir = File(filesDir, "updates").apply { mkdirs() }
                val downloadedApk = File(dir, "better-migrane-update.apk")
                file = downloadedApk
                val conn = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 15000; readTimeout = 30000; setRequestProperty("User-Agent", "BETTER-MIGRANE-Updater") }
                val total = conn.contentLengthLong
                BufferedInputStream(conn.inputStream).use { input ->
                    FileOutputStream(downloadedApk).use { output ->
                        val buffer = ByteArray(64 * 1024); var read: Int; var done = 0L
                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read); done += read
                            if (total > 0) {
                                val progress = (done * 100 / total).toInt()
                                main.post { updateText.text = "Downloading update: $progress%" }
                            }
                        }
                        output.fd.sync()
                    }
                }
                conn.disconnect()
                val expected = expectedSha256(release, asset)
                    ?: throw IllegalStateException("This release has no SHA-256 digest or .sha256 sidecar. Refusing to install an unverified APK.")
                val actual = sha256(downloadedApk)
                if (!actual.equals(expected, ignoreCase = true)) throw SecurityException("SHA-256 mismatch. Download rejected.")
                main.post {
                    updateText.text = "Download verified (SHA-256). Opening Android installer…"
                    try {
                        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", downloadedApk)
                        val install = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, "application/vnd.android.package-archive")
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(install)
                    } catch (e: Exception) { updateText.text = "Installer could not open: ${e.message}" }
                }
            } catch (e: Exception) {
                file?.delete()
                main.post { updateText.text = "Update download failed: ${e.message ?: "Unknown error"}" }
            }
        }
    }

    private fun expectedSha256(release: JSONObject, apk: JSONObject): String? {
        val digest = apk.optString("digest", "")
        if (digest.startsWith("sha256:", true)) return digest.substringAfter(':').takeIf { it.matches(Regex("(?i)[0-9a-f]{64}")) }
        val assets = release.optJSONArray("assets") ?: return null
        for (i in 0 until assets.length()) {
            val candidate = assets.optJSONObject(i) ?: continue
            val name = candidate.optString("name", "")
            if (name.equals(apk.optString("name") + ".sha256", true) || name.equals(apk.optString("name") + ".sha256sum", true)) {
                val c = (URL(candidate.optString("browser_download_url")).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10000; readTimeout = 10000; setRequestProperty("User-Agent", "BETTER-MIGRANE-Updater")
                }
                val body = c.inputStream.bufferedReader().use { it.readText() }; c.disconnect()
                return Pattern.compile("(?i)\\b([0-9a-f]{64})\\b").matcher(body).let { m -> if (m.find()) m.group(1) else null }
            }
        }
        return null
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024); var count: Int
            while (input.read(buffer).also { count = it } != -1) digest.update(buffer, 0, count)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun lastChecked(): String = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(java.util.Date())

    private fun compareVersions(a: String, b: String): Int {
        fun parts(s: String) = s.trim().removePrefix("v").split(Regex("[.+-]" )).map { it.toIntOrNull() ?: 0 }
        val aa = parts(a); val bb = parts(b)
        for (i in 0 until maxOf(aa.size, bb.size)) {
            val diff = (aa.getOrElse(i) { 0 }).compareTo(bb.getOrElse(i) { 0 })
            if (diff != 0) return diff
        }
        return 0
    }

    private fun localIpv4(): String {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val nic = interfaces.nextElement()
                if (!nic.isUp || nic.isLoopback) continue
                val addresses = nic.inetAddresses
                while (addresses.hasMoreElements()) {
                    val addr = addresses.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) return addr.hostAddress ?: ""
                }
            }
            ""
        } catch (_: Exception) { "" }
    }

    private fun openUrl(url: String) {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    private fun status(message: String) { if (::statusText.isInitialized) statusText.text = message }
    private fun setAdbStatus(message: String) { if (::adbStatusText.isInitialized) adbStatusText.text = message }
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun text(value: String, size: Int, bold: Boolean, color: Int): TextView = TextView(this).apply {
        text = value; textSize = size.toFloat(); setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setLineSpacing(dp(2).toFloat(), 1f)
    }
    private fun section(value: String) = text(value, 12, true, Color.WHITE).apply { letterSpacing = 0.12f }
    private fun space(height: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(height)) }
    private fun marginTop(top: Int) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(top) }
    private fun edit(hintValue: String, value: String) = EditText(this).apply {
        hint = hintValue; setText(value); textSize = 14f; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY)
        setSingleLine(true); setPadding(dp(12), dp(10), dp(12), dp(10))
        background = rounded(Color.rgb(25,25,25), Color.rgb(70,70,70), 10)
    }
    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(15), dp(15), dp(15), dp(15))
        background = rounded(Color.rgb(12,12,12), Color.rgb(48,48,48), 16)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) }
    }
    private fun actionButton(label: String, top: Int = 0, outline: Boolean = false, action: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; textSize = 13f; setTextColor(if (outline) Color.WHITE else Color.BLACK)
        background = rounded(if (outline) Color.TRANSPARENT else Color.WHITE, if (outline) Color.GRAY else Color.WHITE, 11)
        setOnClickListener { action() }
        minHeight = dp(44); minimumHeight = dp(44); setPadding(dp(8), dp(6), dp(8), dp(6))
        layoutParams = marginTop(top)
    }
    private fun rounded(fill: Int, stroke: Int, radius: Int) = GradientDrawable().apply {
        setColor(fill); cornerRadius = dp(radius).toFloat(); setStroke(dp(1), stroke)
    }
}
