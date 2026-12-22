package com.beamng.remotecontrol

import com.beamng.remotecontrol.network.NetworkUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class NetworkUtilsTest {

    private fun ip(text: String): InetAddress = InetAddress.getByName(text)

    @Test
    fun usbTether_isKnownByName_andOtherInterfacesAreNot() {
        for (name in listOf("rndis0", "ncm0", "usb0", "RNDIS0")) assertTrue(name, NetworkUtils.isUsbTether(name))
        // rmnet_usb0 is a cellular modem on some older phones.
        for (name in listOf("wlan0", "ap0", "eth0", "lo", "rmnet_usb0", "rmnet_data0")) {
            assertFalse(name, NetworkUtils.isUsbTether(name))
        }
    }

    @Test
    fun directedBroadcast_isTheLastAddressOfTheSubnet() {
        assertEquals(ip("192.168.42.255"), NetworkUtils.directedBroadcast(ip("192.168.42.129"), 24))
        assertEquals(ip("10.1.3.255"), NetworkUtils.directedBroadcast(ip("10.1.2.3"), 23))
        assertEquals(ip("192.168.1.15"), NetworkUtils.directedBroadcast(ip("192.168.1.9"), 29))
        assertNull(NetworkUtils.directedBroadcast(ip("192.168.1.9"), 32))
        assertNull(NetworkUtils.directedBroadcast(ip("fe80::1"), 24))
    }

    @Test
    fun inSubnet_tellsTheCableFromTheWifi() {
        assertTrue(NetworkUtils.inSubnet(ip("192.168.42.7"), ip("192.168.42.129"), 24))
        assertFalse(NetworkUtils.inSubnet(ip("192.168.0.7"), ip("192.168.42.129"), 24))
        assertTrue(NetworkUtils.inSubnet(ip("10.1.3.7"), ip("10.1.2.3"), 23))
        assertFalse(NetworkUtils.inSubnet(ip("fe80::1"), ip("192.168.42.129"), 24))
    }

    @Test
    fun phoneAddress_isTheOneThatReachesThePc() {
        val usb = "192.168.42.129"
        val wifi = "192.168.1.5"
        assertEquals(wifi, NetworkUtils.phoneAddressFor(null, wifi, null))
        assertEquals(usb, NetworkUtils.phoneAddressFor(usb, null, null))
        assertEquals(usb, NetworkUtils.phoneAddressFor(usb, wifi, hostOnUsb = true))
        // Charging from a laptop while the game runs on a desktop over Wi-Fi.
        assertEquals(wifi, NetworkUtils.phoneAddressFor(usb, wifi, hostOnUsb = false))
        assertEquals("$wifi (Wi-Fi)\n$usb (USB)", NetworkUtils.phoneAddressFor(usb, wifi, null))
        assertEquals(null, NetworkUtils.phoneAddressFor(null, null, null))
    }
}
