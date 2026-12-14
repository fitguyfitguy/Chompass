package app.chompass.scale

import com.health.openscale.core.bluetooth.scales.BeurerBF450Handler
import com.health.openscale.core.bluetooth.scales.BeurerSanitasHandler
import com.health.openscale.core.bluetooth.scales.MGBHandler
import com.health.openscale.core.bluetooth.scales.MedisanaBs44xHandler
import com.health.openscale.core.bluetooth.scales.MiScaleHandler
import com.health.openscale.core.bluetooth.scales.PlainSigScaleHandler
import com.health.openscale.core.bluetooth.scales.RenphoHandler
import com.health.openscale.core.bluetooth.scales.ScaleDeviceHandler
import com.health.openscale.core.bluetooth.scales.StandardBeurerSanitasHandler
import com.health.openscale.core.service.ScannedDeviceInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

/**
 * The scan path calls `handler.select(support)` before connecting, and `select` requires that
 * support to be one of the handler's own models. A handler whose `supportFor` returns a support
 * it does not list would throw on the first scan result, so every registered handler is driven
 * through the same two calls here.
 *
 * This is the closest a test gets to the scan path: the emulator has no Bluetooth adapter, so
 * the real handshake can only be exercised on hardware.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class ScaleDriverRegistrySelectTest {
    private fun device(name: String, vararg services: Int) = ScannedDeviceInfo(
        name = name,
        address = "AA:BB:CC:DD:EE:FF",
        rssi = -60,
        serviceUuids = services.map {
            UUID.fromString(String.format("0000%04x-0000-1000-8000-00805f9b34fb", it))
        },
        manufacturerData = null,
    )

    /** One representative advertisement per registered handler. */
    private val advertisements: Map<Class<out ScaleDeviceHandler>, ScannedDeviceInfo> = mapOf(
        PlainSigScaleHandler::class.java to device("A&D_UC-352BLE_1234"),
        BeurerBF450Handler::class.java to device("BEURER BF450"),
        BeurerSanitasHandler::class.java to device("BEURER BF-700"),
        StandardBeurerSanitasHandler::class.java to device("BEURER BF105", 0xFFFF),
        RenphoHandler::class.java to device("RENPHO-Scale"),
        MiScaleHandler::class.java to device("MIBCS"),
        MedisanaBs44xHandler::class.java to device("013197"),
        MGBHandler::class.java to device("SWAN", 0xFFB0),
    )

    @Test
    fun `every registered handler accepts the support it claims`() {
        assertEquals(
            "a representative advertisement is missing for a registered handler",
            ScaleDriverRegistry.handlers.size,
            advertisements.size,
        )
        for (handler in ScaleDriverRegistry.handlers) {
            val scan = advertisements[handler::class.java]
            assertNotNull("no advertisement scripted for ${handler::class.simpleName}", scan)

            val support = handler.supportFor(scan!!)
            assertNotNull("${handler::class.simpleName} did not claim ${scan.name}", support)
            assertTrue(
                "${handler::class.simpleName} claimed ${support!!.id}, which is not in its models",
                support in handler.models,
            )
            // Throws IllegalArgumentException when the support is not one of the handler's models.
            handler.select(support)
        }
    }
}
