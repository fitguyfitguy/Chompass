package app.chompass.ui.components

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression for modal sheet drag-to-dismiss policy.
 *
 * Permanently rejecting [SheetValue.Hidden] blocks Material3 downward drag
 * while still showing a drag handle (the Edit / Recipe / Copy-from-day bug).
 * Hide may only be refused while a transient operation is busy.
 */
@OptIn(ExperimentalMaterial3Api::class)
class SheetDismissPolicyTest {
    @Test
    fun allowsHide_whenIdle() {
        assertTrue(allowsSheetHide(SheetValue.Hidden, busy = false))
        assertTrue(allowsSheetHide(SheetValue.Expanded, busy = false))
        assertTrue(allowsSheetHide(SheetValue.PartiallyExpanded, busy = false))
    }

    @Test
    fun blocksOnlyHide_whenBusy() {
        assertFalse(allowsSheetHide(SheetValue.Hidden, busy = true))
        assertTrue(allowsSheetHide(SheetValue.Expanded, busy = true))
        assertTrue(allowsSheetHide(SheetValue.PartiallyExpanded, busy = true))
    }

    @Test
    fun vetoCallback_blocksOnlyHide() {
        val veto = { false }
        assertFalse(allowsSheetHide(SheetValue.Hidden, busy = false, onHideRequested = veto))
        assertTrue(allowsSheetHide(SheetValue.Expanded, busy = false, onHideRequested = veto))
        assertTrue(allowsSheetHide(SheetValue.PartiallyExpanded, busy = false, onHideRequested = veto))
    }

    @Test
    fun vetoCallback_allowsHide_whenItAgrees() {
        var calls = 0
        val allow = { calls++; true }
        assertTrue(allowsSheetHide(SheetValue.Hidden, busy = false, onHideRequested = allow))
        assertEquals(1, calls)
    }

    @Test
    fun vetoCallback_isNotConsulted_whenBusyOrNotHiding() {
        var calls = 0
        val allow = { calls++; true }
        assertFalse(allowsSheetHide(SheetValue.Hidden, busy = true, onHideRequested = allow))
        assertTrue(allowsSheetHide(SheetValue.Expanded, busy = true, onHideRequested = allow))
        assertTrue(allowsSheetHide(SheetValue.PartiallyExpanded, busy = false, onHideRequested = allow))
        assertEquals(0, calls)
    }
}
