package com.beamng.remotecontrol

import android.app.Application
import java.net.InetAddress

class RemoteControlApplication : Application() {
    var hostAddress: InetAddress? = null

    /**
     * Set when the current link is the RemoteControlPro mod (code-free, more
     * controls); null when we are talking to the stock game.
     */
    var modInfo: com.beamng.remotecontrol.protocol.ModProtocol.ModInfo? = null

    /** QR security code of the current session — fuels the reconnect heartbeat. */
    var securityCode: String? = null

    /**
     * No automatic USB connect until the cable network has gone away once: set when
     * a drive starts or a search is cancelled, so leaving the drive screen is not
     * undone a second later. UI thread only.
     */
    var usbAutoHold = false
}
