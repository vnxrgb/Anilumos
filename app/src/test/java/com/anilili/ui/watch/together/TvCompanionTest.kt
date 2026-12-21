package com.anilili.ui.watch.together

import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import io.nayuki.qrcodegen.QrCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class TvCompanionTest {
    @Test fun mediaKeysLeaveNavigationAndVolumeToTv() {
        assertTrue(TvPartyMediaKeys.isTransport(android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
        assertTrue(TvPartyMediaKeys.isTransport(android.view.KeyEvent.KEYCODE_MEDIA_NEXT))
        assertFalse(TvPartyMediaKeys.isTransport(android.view.KeyEvent.KEYCODE_VOLUME_UP))
        assertFalse(TvPartyMediaKeys.isTransport(android.view.KeyEvent.KEYCODE_BACK))
        assertFalse(TvPartyMediaKeys.isTransport(android.view.KeyEvent.KEYCODE_DPAD_CENTER))
    }

    @Test fun tvQrDecodesWithIndependentReader() {
        val original = TvCompanionInvite(listOf("192.168.1.142", "10.0.0.51"), 45678, PartyCrypto.roomKey())
        val qr = QrCode.encodeText(original.encode(), QrCode.Ecc.MEDIUM)
        val side = 202
        val cell = (side - 36) / qr.size
        val offset = (side - qr.size * cell) / 2
        val pixels = IntArray(side * side) { i ->
            val x = i % side - offset
            val y = i / side - offset
            if (x >= 0 && y >= 0 && qr.getModule(x / cell, y / cell)) 0xff000000.toInt() else -1
        }
        val value = QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(side, side, pixels)))).text
        val decoded = requireNotNull(TvCompanionInvite.parse(value))
        assertEquals(original.addresses, decoded.addresses)
        assertEquals(original.port, decoded.port)
        assertArrayEquals(original.key, decoded.key)
        assertFalse(decoded.toString().contains(original.encode()))
    }

    @Test fun rejectUnrelatedOrMalformedQr() {
        val code = TvCompanionInvite(listOf("192.168.1.2"), 34567, PartyCrypto.roomKey()).encode()
        listOf("127.0.0.1", "0.0.0.0", "example.org", "169.254.1.1", "172.32.1.1", "10.999.1.1", "10.1.1.01").forEach {
            assertNull(TvCompanionInvite.parse(code.replace("192.168.1.2", it)))
        }
        assertNull(TvCompanionInvite.parse(code.replace("34567", "80")))
        assertNull(TvCompanionInvite.parse(code.dropLast(4)))
        assertNull(TvCompanionInvite.parse("anilumos://party/ABCDEFGH"))
    }

    @Test fun phoneAndTvExchangeCommandsAndRejectSecondPhone() = runBlocking {
        val server = requireNotNull(TvCompanionServer.open(Dispatchers.Default))
        val received = java.util.concurrent.CopyOnWriteArrayList<String>()
        try {
            server.start(this, {
                received.add(it.action)
                TvCompanionState(active = true, chat = listOf(it.value))
            }, {})
            val phone = TvCompanionClient(requireNotNull(TvCompanionInvite.parse(server.invite.encode())))
            assertTrue(phone.send().active)
            assertEquals(listOf("Hello 🌙"), phone.send("chat", "Hello 🌙").chat)
            assertFalse(TvCompanionClient(server.invite).send().accepted)
            assertEquals(listOf("status", "chat"), received.toList())
            assertTrue(phone.send("disconnect").active)
            assertTrue(runCatching { phone.send() }.isFailure)
        } finally { server.close() }
    }
}
