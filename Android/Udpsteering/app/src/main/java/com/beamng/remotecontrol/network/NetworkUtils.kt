package com.beamng.remotecontrol.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Log
import java.io.IOException
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InterfaceAddress
import java.net.NetworkInterface
import java.net.SocketException
import java.util.Locale

/** Small helpers shared by the welcome screen and the QR/connect flow. */
object NetworkUtils {

    /**
     * One network the game PC may be on. [network] is what sockets get pinned to
     * (null = unpinned, the kernel routes by subnet). [fast] = takes the quick
     * broadcast sweep (see UdpDiscovery.sweep).
     */
    data class GameLan(
        val address: InetAddress,
        val broadcast: InetAddress,
        val network: Network?,
        val usb: Boolean,
        val fast: Boolean,
    )

    /**
     * The networks to look for the game on, best first: the USB cable (USB
     * tethering) when it is up, then Wi-Fi or the phone's hotspot. Both are
     * returned because the cable may lead to a different computer.
     */
    fun gameLans(context: Context): List<GameLan> {
        val lans = ArrayList<GameLan>(2)
        usbLan()?.let { lans += it }
        val local = localInetAddress(wifiIpv4String(context))
        val broadcast = local?.let { broadcastAddress(it) }
        if (local != null && broadcast != null) {
            // Network is null on hotspot (no Wi-Fi client network): sockets stay
            // unpinned and route by subnet, which is the hotspot interface.
            lans += GameLan(local, broadcast, wifiNetwork(context), usb = false, fast = isWifi5Ghz(context))
        }
        return lans
    }

    /** The USB cable's network, or null when USB tethering is off. */
    fun usbLan(): GameLan? {
        val usb = usbInterfaceAddress() ?: return null
        return broadcastOf(usb)?.let { GameLan(usb.address, it, network = null, usb = true, fast = true) }
    }

    /**
     * Pins [socket] for talking to [host]: to Wi-Fi as before, except when [host]
     * is at the other end of the USB cable. Pinned to Wi-Fi, those packets would
     * never reach the cable.
     */
    fun bindForHost(context: Context, host: InetAddress, socket: DatagramSocket) {
        val usb = usbInterfaceAddress()
        if (usb != null && inSubnet(host, usb.address, usb.networkPrefixLength.toInt())) return
        bindToNetwork(wifiNetwork(context), socket)
    }

    /** IPv4 of the USB tethering interface, or null when tethering is off. */
    private fun usbInterfaceAddress(): InterfaceAddress? {
        try {
            for (iface in NetworkInterface.getNetworkInterfaces() ?: return null) {
                if (!isUsbTether(iface.name) || !iface.isUp) continue
                iface.interfaceAddresses.firstOrNull { it.address is Inet4Address }?.let { return it }
            }
        } catch (e: SocketException) {
            Log.w("NetworkUtils", "Could not list interfaces", e)
        }
        return null
    }

    private fun broadcastOf(address: InterfaceAddress): InetAddress? =
        address.broadcast ?: directedBroadcast(address.address, address.networkPrefixLength.toInt())

    /** USB tethering interfaces: rndis0, ncm0 or usb0 depending on vendor and Android version. */
    internal fun isUsbTether(name: String): Boolean {
        val lower = name.lowercase(Locale.US)
        return USB_IFACE_PREFIXES.any { lower.startsWith(it) }
    }

    /** Last address of the subnet, for interfaces that do not report their broadcast address. */
    internal fun directedBroadcast(address: InetAddress, prefix: Int): InetAddress? {
        val bytes = address.address
        if (bytes.size != 4 || prefix !in 1..30) return null
        for (bit in prefix until 32) bytes[bit / 8] = (bytes[bit / 8].toInt() or (0x80 shr (bit % 8))).toByte()
        return InetAddress.getByAddress(bytes)
    }

    /** Are both IPv4 addresses in the same /[prefix] network? */
    internal fun inSubnet(a: InetAddress, b: InetAddress, prefix: Int): Boolean {
        val x = a.address
        val y = b.address
        if (x.size != 4 || y.size != 4 || prefix !in 1..32) return false
        return (0 until prefix).all { bit ->
            val mask = 0x80 shr (bit % 8)
            (x[bit / 8].toInt() and mask) == (y[bit / 8].toInt() and mask)
        }
    }

    /**
     * The device's active Wi-Fi [Network], or null if none.
     *
     * Discovery sockets are pinned to this so they use Wi-Fi even when mobile
     * data is on. Without it, Android routes app traffic over cellular whenever
     * the Wi-Fi has no internet (a LAN-only game network is exactly that): the
     * broadcast still leaks out and the game registers the device, but the reply
     * never reaches us — the app just sits on "searching".
     */
    fun wifiNetwork(context: Context): Network? {
        return try {
            val cm = context.applicationContext
                .getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            @Suppress("DEPRECATION")
            cm.allNetworks.firstOrNull {
                cm.getNetworkCapabilities(it)
                    ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            }
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Pins [socket] to [network] (Wi-Fi) so it can't fall back to cellular. This
     * is what makes discovery and control work with mobile data on — see
     * [wifiNetwork]. No-op when [network] is null (e.g. phone is the hotspot).
     */
    fun bindToNetwork(network: Network?, socket: DatagramSocket) {
        if (network == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP_MR1) return
        try {
            network.bindSocket(socket)
        } catch (e: IOException) {
            Log.w("NetworkUtils", "Could not pin socket to Wi-Fi", e)
        }
    }

    /** Phone's Wi-Fi IPv4 as "a.b.c.d", or null when Wi-Fi is down. */
    @Suppress("DEPRECATION")
    fun wifiIpv4String(context: Context): String? {
        return try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val ip = wm.connectionInfo.ipAddress
            if (ip == 0) null else String.format(
                Locale.US, "%d.%d.%d.%d",
                ip and 0xff, ip shr 8 and 0xff, ip shr 16 and 0xff, ip shr 24 and 0xff
            )
        } catch (e: Exception) {
            null
        }
    }

    /**
     * The address to type into the game's settings, for a PC at [host] (null = not
     * connected yet). With the USB network up the phone has two addresses and only one
     * reaches the PC: the one on the PC's side, or both, labelled, when that is unknown.
     * Without a Wi-Fi client address it is the phone's hotspot (WifiManager reports 0
     * then). Null if there is no address at all.
     */
    fun phoneIpv4String(context: Context, host: InetAddress?): String? {
        val usb = usbInterfaceAddress()
        return phoneAddressFor(
            usb = usb?.address?.hostAddress,
            wifi = wifiIpv4String(context) ?: localInetAddress()?.hostAddress,
            hostOnUsb = if (host == null || usb == null) null else inSubnet(host, usb.address, usb.networkPrefixLength.toInt()),
        )
    }

    /** [hostOnUsb]: is the PC at the other end of the cable; null = not known. */
    internal fun phoneAddressFor(usb: String?, wifi: String?, hostOnUsb: Boolean?): String? = when {
        usb == null || wifi == null -> usb ?: wifi
        hostOnUsb == null -> "$wifi (Wi-Fi)\n$usb (USB)"
        hostOnUsb -> usb
        else -> wifi
    }

    /**
     * IPv4 of the Wi-Fi client or hotspot interface (one that has a broadcast
     * address, which discovery needs). Interface names vary by vendor: wlan0/wlan1
     * for the client, ap0/swlan0/softap0/wlan1 for the hotspot. When [preferIp] is
     * given (the Wi-Fi client IP), that interface wins.
     */
    fun localInetAddress(preferIp: String? = null): InetAddress? {
        var fallback: InetAddress? = null
        try {
            for (iface in NetworkInterface.getNetworkInterfaces()) {
                if (!iface.isUp || iface.isLoopback) continue
                val name = iface.name.lowercase(Locale.US)
                if (LAN_IFACE_PREFIXES.none { name.startsWith(it) }) continue
                for (ifaceAddress in iface.interfaceAddresses) {
                    val address = ifaceAddress.address
                    if (address !is Inet4Address || ifaceAddress.broadcast == null) continue
                    if (preferIp == null || address.hostAddress == preferIp) return address
                    if (fallback == null) fallback = address
                }
            }
        } catch (ex: SocketException) {
            ex.printStackTrace()
        }
        return fallback
    }

    private val LAN_IFACE_PREFIXES = listOf("wlan", "swlan", "ap", "softap", "eth")
    private val USB_IFACE_PREFIXES = listOf("rndis", "ncm", "usb")

    /**
     * True only when the phone is a Wi-Fi client on the 5/6 GHz band. Auto-connect
     * uses it to pick its broadcast pace: 2.4 GHz APs (and the phone's own
     * hotspot, where this is false) can't take a fast broadcast sweep.
     */
    @Suppress("DEPRECATION")
    fun isWifi5Ghz(context: Context): Boolean {
        return try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val info = wm.connectionInfo
            info.ipAddress != 0 && info.frequency >= 4900
        } catch (e: Exception) {
            false
        }
    }

    /** Broadcast address of the interface owning [inetAddr]. */
    fun broadcastAddress(inetAddr: InetAddress?): InetAddress? {
        try {
            val temp = NetworkInterface.getByInetAddress(inetAddr) ?: return null
            for (interfaceAddress in temp.interfaceAddresses) {
                if (interfaceAddress.broadcast != null) {
                    return interfaceAddress.broadcast
                }
            }
        } catch (e: SocketException) {
            e.printStackTrace()
        }
        return null
    }
}
