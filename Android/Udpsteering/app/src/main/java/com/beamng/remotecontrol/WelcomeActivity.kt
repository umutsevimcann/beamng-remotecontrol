package com.beamng.remotecontrol

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.core.view.WindowCompat
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.beamng.remotecontrol.network.NetworkUtils
import com.beamng.remotecontrol.network.UdpDiscovery
import com.beamng.remotecontrol.network.UpdateCheck
import com.beamng.remotecontrol.network.UsbCable
import com.beamng.remotecontrol.settings.SettingsManager
import com.beamng.remotecontrol.network.UdpDiscovery.SweepPhase
import com.beamng.remotecontrol.ui.AppLanguage
import com.beamng.remotecontrol.ui.ManualCodeDialog
import com.beamng.remotecontrol.ui.dash.DashLayout
import com.beamng.remotecontrol.ui.drive.PedalStyle
import com.beamng.remotecontrol.ui.drive.WheelStyle
import com.beamng.remotecontrol.ui.menu.MainMenuScreen
import com.beamng.remotecontrol.ui.menu.SearchUi
import com.beamng.remotecontrol.ui.menu.UpdateUi
import com.beamng.remotecontrol.ui.settings.SettingsSection
import com.beamng.remotecontrol.ui.theme.RemoteTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetAddress

class WelcomeActivity : AppCompatActivity() {

    private lateinit var settings: SettingsManager

    // Mirrors of the settings the menu shows; refreshed in onResume.
    private var savedPcIp by mutableStateOf<String?>(null)
    private var savedPcName by mutableStateOf<String?>(null)
    private var dashLayout by mutableStateOf(DashLayout.MODERN)
    private var wheelStyle by mutableStateOf(WheelStyle.SPORT)
    private var controlType by mutableIntStateOf(SettingsManager.CONTROL_GYROSCOPE)
    private var pedalPhone by mutableIntStateOf(SettingsManager.PEDAL_PHONE_OFF)
    private var pedalStyle by mutableStateOf(PedalStyle.SPORT)

    // Search state: null = idle.
    private var sweepJob: Job? = null
    private var search by mutableStateOf<SearchUi?>(null)
    /** Bumped per search; late callbacks from an older sweep are ignored. */
    private var searchGeneration = 0

    // USB cable: the button shows only while a computer is at the other end.
    private var usbCable by mutableStateOf(false)
    /** The user went to switch USB tethering on: connect by ourselves once it is up. */
    private var awaitingUsb = false
    private var usbWaitJob: Job? = null
    private var usbAutoJob: Job? = null
    /** The drive screen is on its way: a second search must not open another one on top. */
    private var opening = false
    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            usbCable = UsbCable.isComputer(intent)
        }
    }

    // A newer version to announce beside the title; null = nothing to say.
    private var update by mutableStateOf<UpdateUi?>(null)
    private var updateJob: Job? = null

    // The app language this instance was built with (see AppLanguage.apply).
    private var builtLanguage = ""

    private val cameraPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) openScanner()
        }

    private val pickImage =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) decodeFromPhoto(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        builtLanguage = AppLanguage.requestedTags()
        // Draw edge to edge on every Android version; the screens pad themselves
        // with safeDrawingPadding (system bars + display cutout).
        WindowCompat.setDecorFitsSystemWindows(window, false)
        settings = SettingsManager.getInstance(this)
        setContent {
            RemoteTheme {
                var showManual by remember { mutableStateOf(false) }
                MainMenuScreen(
                    savedPcIp = savedPcIp,
                    savedPcName = savedPcName,
                    layout = dashLayout,
                    controlType = controlType,
                    pedalPhone = pedalPhone,
                    pedals = pedalStyle,
                    wheel = wheelStyle,
                    search = search,
                    usbCable = usbCable,
                    onConnect = { startSearch(useSavedPc = true) },
                    onConnectUsb = ::connectOverUsb,
                    onNewPc = { startSearch(useSavedPc = false) },
                    onCancel = {
                        (application as RemoteControlApplication).usbAutoHold = true
                        cancelSearch()
                    },
                    onScanQr = ::scanRequested,
                    onEnterCode = { showManual = true },
                    onDashboard = { startActivity(SettingsActivity.intent(this, SettingsSection.DASHBOARD)) },
                    onControls = { startActivity(SettingsActivity.intent(this, SettingsSection.DRIVING)) },
                    onSetupGuide = { startActivity(Intent(this, SetupGuideActivity::class.java)) },
                    onSettings = { startActivity(Intent(this, SettingsActivity::class.java)) },
                    update = update,
                    onDownload = { UpdateCheck.openDownload(this) },
                    onHideUpdate = {
                        settings.hiddenVersion = update?.version ?: ""
                        update = null
                    },
                )
                if (showManual) {
                    ManualCodeDialog(
                        onDismiss = { showManual = false },
                        onConnect = { input ->
                            showManual = false
                            connectManually(input)
                        },
                        onPickPhoto = {
                            showManual = false
                            pickImage.launch("image/*")
                        },
                    )
                }
            }
        }
    }

    private fun connectManually(input: String) {
        startActivity(
            Intent(this, QRCodeScanner::class.java)
                .putExtra(QRCodeScanner.EXTRA_CODE, input),
        )
    }

    /** Decode the game QR from a photo the user took (works when live scan can't). */
    private fun decodeFromPhoto(uri: Uri) {
        lifecycleScope.launch {
            // Off the main thread: full-size camera photos (12–108 MP) take
            // hundreds of ms to decode and can exhaust the heap.
            val bitmap = withContext(Dispatchers.IO) { loadPhoto(uri) }
            if (bitmap == null) {
                Toast.makeText(this@WelcomeActivity, getString(R.string.toast_no_qr_in_photo), Toast.LENGTH_LONG).show()
                return@launch
            }
            QrImageDecoder.decode(bitmap) { text ->
                if (text != null) {
                    connectManually(text)
                } else {
                    Toast.makeText(this@WelcomeActivity, getString(R.string.toast_no_qr_in_photo), Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    /**
     * Decodes [uri] with power-of-two downsampling so the long edge stays ≤
     * [MAX_PHOTO_EDGE_PX]. Deliberately generous: the game draws its QR tiny, so
     * it often covers few pixels of the photo and aggressive downsampling would
     * make it unreadable. Retries smaller if the heap still runs out.
     */
    private fun loadPhoto(uri: Uri): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val longEdge = maxOf(bounds.outWidth, bounds.outHeight)
            if (longEdge <= 0) return null

            var sample = 1
            while (longEdge / sample > MAX_PHOTO_EDGE_PX) sample *= 2

            while (sample <= 16) {
                try {
                    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                    return contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, opts)
                    }
                } catch (e: OutOfMemoryError) {
                    sample *= 2
                }
            }
            null
        } catch (e: Exception) {
            null
        }
    }

    override fun onStart() {
        super.onStart()
        // Sticky: the current state is delivered right away. Exported is safe, only the system may
        // send this action; NOT_EXPORTED never gets the sticky one before Android 13.
        ContextCompat.registerReceiver(
            this, usbReceiver, IntentFilter(UsbCable.ACTION_USB_STATE), ContextCompat.RECEIVER_EXPORTED,
        )
    }

    override fun onResume() {
        super.onResume()
        opening = false
        // The language was changed in Settings: rebuild instead of trusting the
        // in-place update. No search can be running here (onStop cancels it).
        if (AppLanguage.changedSince(builtLanguage)) {
            recreate()
            return
        }
        savedPcIp = settings.lastIP.takeIf { it.isNotEmpty() }
        savedPcName = settings.lastPcName.takeIf { it.isNotEmpty() }
        dashLayout = settings.dashLayout
        controlType = settings.controlType
        pedalPhone = if (settings.isDashboardOnly) SettingsManager.PEDAL_PHONE_OFF else settings.pedalPhone
        pedalStyle = settings.pedalStyle
        wheelStyle = settings.wheelStyle
        if (awaitingUsb) {
            awaitingUsb = false
            waitForUsbNetwork()
        }
        watchUsbNetwork()
        lookForUpdate()
    }

    /** Shows what is known at once; asks GitHub at most once a day, and stays silent when that fails. */
    private fun lookForUpdate() {
        val installed = UpdateCheck.installed(this)
        update = UpdateCheck.announced(settings, installed)?.let { UpdateUi(it, installed) }
        if (!settings.isUpdateNotice || updateJob?.isActive == true || !UpdateCheck.isDue(settings.lastUpdateCheck)) return
        updateJob = lifecycleScope.launch {
            if (UpdateCheck.run(settings)) update = UpdateCheck.announced(settings, installed)?.let { UpdateUi(it, installed) }
        }
    }

    override fun onPause() {
        super.onPause()
        usbAutoJob?.cancel()
    }

    override fun onStop() {
        super.onStop()
        unregisterReceiver(usbReceiver)
        usbWaitJob?.cancel()
        // A search that finishes while we're in the background can't open the drive
        // screen (background activity starts are blocked), so don't leave one running.
        cancelSearch()
    }

    /**
     * The cable alone carries no network: Android needs USB tethering on, and only
     * the user may switch it. Already on = connect; else open that settings page
     * and connect when the user comes back.
     */
    private fun connectOverUsb() {
        if (NetworkUtils.gameLans(this).any { it.usb }) {
            startSearch(useSavedPc = true)
            return
        }
        if (UsbCable.openTetherSettings(this)) {
            awaitingUsb = true
            Toast.makeText(this, getString(R.string.toast_usb_tether), Toast.LENGTH_LONG).show()
        }
    }

    /** Back from the settings page: the interface gets its address a moment after the switch. */
    private fun waitForUsbNetwork() {
        usbWaitJob?.cancel()
        usbWaitJob = lifecycleScope.launch {
            repeat(USB_WAIT_TRIES) {
                if (NetworkUtils.gameLans(this@WelcomeActivity).any { it.usb }) {
                    startSearch(useSavedPc = true, usbJustUp = true)
                    return@launch
                }
                delay(USB_WAIT_STEP_MS)
            }
        }
    }

    /**
     * While the menu is open: once the cable network is up, quietly ask it for the
     * mod about every second and connect as soon as the game answers, so the order of
     * plugging in, opening the app and starting the game does not matter. Mod only:
     * the stock game would need the whole code sweep, which stays behind the button.
     */
    private fun watchUsbNetwork() {
        usbAutoJob?.cancel()
        usbAutoJob = lifecycleScope.launch {
            val app = application as RemoteControlApplication
            while (true) {
                val usb = withContext(Dispatchers.IO) { NetworkUtils.usbLan() }
                if (usb == null) {
                    app.usbAutoHold = false
                } else if (settings.isUsbAutoConnect && mayAutoConnect(app)) {
                    val mod = UdpDiscovery.findMod(usb.broadcast, null, usb.network)
                    if (mod != null && mayAutoConnect(app)) {
                        openMod(mod, usb = true)
                        return@launch
                    }
                }
                delay(USB_AUTO_STEP_MS)
            }
        }
    }

    private fun mayAutoConnect(app: RemoteControlApplication): Boolean =
        !app.usbAutoHold && !opening && search == null && usbWaitJob?.isActive != true

    /** Opens the drive screen on the mod that answered. */
    private fun openMod(mod: UdpDiscovery.ModFound, usb: Boolean) {
        val app = application as RemoteControlApplication
        app.hostAddress = mod.host
        app.securityCode = null
        app.modInfo = mod.info
        if (!usb) savePc(mod.host, mod.info.pcName)
        settings.lastModVersion = mod.info.modVersion
        openDriveScreen()
    }

    /**
     * Camera-free connect: try codes until the game answers (see UdpDiscovery.sweep).
     * [useSavedPc] = false skips the saved address and searches the whole network.
     * [usbJustUp] = give the PC time to join the new cable network before deciding
     * that it has no mod.
     */
    private fun startSearch(useSavedPc: Boolean, usbJustUp: Boolean = false) {
        if (search != null || opening) return
        // USB cable first, then Wi-Fi or hotspot. A missing Wi-Fi client IP is fine:
        // it's absent when the phone is the hotspot the PC joined, and aborting on
        // it broke hotspot play in v3.0.0–3.0.2.
        val lans = NetworkUtils.gameLans(this)
        if (lans.isEmpty()) {
            Toast.makeText(this, getString(R.string.toast_wifi_required), Toast.LENGTH_LONG).show()
            return
        }
        // Literal IP, so no DNS lookup happens here.
        val lastHost = if (useSavedPc) {
            settings.lastIP.takeIf { it.isNotEmpty() }?.let { runCatching { InetAddress.getByName(it) }.getOrNull() }
        } else {
            null
        }
        // The cable needs no saved address (a broadcast is just as quick there), and
        // its address changes between sessions, so it is not saved either.
        fun savedHostOn(lan: NetworkUtils.GameLan) = if (lan.usb) null else lastHost

        val generation = ++searchGeneration
        search = SearchUi(if (lastHost != null) SweepPhase.SAVED_PC else SweepPhase.FULL_SEARCH, 0f)
        sweepJob = lifecycleScope.launch {
            val app = application as RemoteControlApplication
            // The mod pairs without a code and answers at once: ask it first.
            for (lan in lans) {
                val probeMs = if (lan.usb && usbJustUp) USB_MOD_PROBE_MS else UdpDiscovery.MOD_PROBE_MS
                val mod = UdpDiscovery.findMod(lan.broadcast, savedHostOn(lan), lan.network, probeMs) ?: continue
                search = null
                openMod(mod, lan.usb)
                return@launch
            }
            app.modInfo = null
            var foundOverUsb = false
            var result: UdpDiscovery.Result = UdpDiscovery.Result.Failed("No network")
            for ((index, lan) in lans.withIndex()) {
                result = UdpDiscovery.sweep(
                    lan.broadcast, savedHostOn(lan), !lan.fast, lan.network,
                    // One pass is enough when there is another network left to try.
                    broadcastPasses = if (index < lans.lastIndex) 1 else 2,
                    onPhase = { phase ->
                        runOnUiThread { if (generation == searchGeneration) search = search?.copy(phase = phase, progress = 0f) }
                    },
                    onProgress = { tried, total ->
                        runOnUiThread { if (generation == searchGeneration) search = search?.copy(progress = tried.toFloat() / total) }
                    },
                )
                if (result is UdpDiscovery.Result.Connected) {
                    foundOverUsb = lan.usb
                    break
                }
            }
            search = null
            when (result) {
                is UdpDiscovery.Result.Connected -> {
                    app.hostAddress = result.host
                    app.securityCode = result.code
                    // Next time we sweep this PC by unicast first (fast, no flood).
                    if (!foundOverUsb) savePc(result.host, null)
                    openDriveScreen()
                }
                is UdpDiscovery.Result.Failed -> {
                    Toast.makeText(
                        this@WelcomeActivity,
                        getString(R.string.toast_auto_connect_failed),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }
    }

    private fun openDriveScreen() {
        opening = true
        startActivity(Intent(this, MainActivity::class.java))
    }

    /**
     * Remembers the PC for the next time. Address and name belong together: [name] is
     * null when the game does not tell it (no mod), and then a name saved for another
     * address must not stay on the card.
     */
    private fun savePc(host: InetAddress, name: String?) {
        val ip = host.hostAddress ?: return
        if (name != null) settings.lastPcName = name else if (ip != settings.lastIP) settings.lastPcName = ""
        settings.lastIP = ip
        savedPcIp = ip
        savedPcName = settings.lastPcName.takeIf { it.isNotEmpty() }
    }

    private fun cancelSearch() {
        searchGeneration++
        sweepJob?.cancel()
        sweepJob = null
        search = null
    }

    private fun scanRequested() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED
        ) {
            openScanner()
        } else {
            cameraPermission.launch(Manifest.permission.CAMERA)
        }
    }

    private fun openScanner() {
        startActivity(Intent(this, QRCodeScanner::class.java))
    }

    private companion object {
        const val MAX_PHOTO_EDGE_PX = 4096
        const val USB_WAIT_TRIES = 20
        const val USB_WAIT_STEP_MS = 250L
        const val USB_MOD_PROBE_MS = 8_000L
        const val USB_AUTO_STEP_MS = 1_000L
    }
}
