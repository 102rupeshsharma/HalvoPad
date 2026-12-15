package com.halvopad.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

class NearbyPcsTest {

    private val desktop = FoundPc("AA:00", "DESKTOP-1", isComputer = true, alreadyPaired = false)
    private val laptop = FoundPc("AA:01", "laptop-2", isComputer = true, alreadyPaired = false)
    private val speaker = FoundPc("AA:02", "Speaker", isComputer = false, alreadyPaired = false)
    private val nameless = FoundPc("AA:03", null, isComputer = false, alreadyPaired = false)
    private val paired = FoundPc("AA:04", "OLD-PC", isComputer = true, alreadyPaired = true)

    @Test
    fun `computers come first, then named devices, then unnamed ones`() {
        assertEquals(
            listOf(desktop, laptop, speaker, nameless),
            NearbyPcs.forPairing(listOf(nameless, speaker, laptop, desktop)),
        )
    }

    @Test
    fun `devices already paired are not offered again`() {
        assertEquals(listOf(desktop), NearbyPcs.forPairing(listOf(paired, desktop)))
    }

    @Test
    fun `the same device seen twice is listed once`() {
        assertEquals(listOf(desktop), NearbyPcs.forPairing(listOf(desktop, desktop.copy())))
    }

    @Test
    fun `a later sighting without a name keeps the name seen before`() {
        val later = desktop.copy(name = null)
        assertEquals("DESKTOP-1", NearbyPcs.merge(desktop, later).name)
        assertEquals("NEW", NearbyPcs.merge(desktop, desktop.copy(name = "NEW")).name)
        assertEquals(desktop, NearbyPcs.merge(null, desktop))
    }

    @Test
    fun `nothing found gives an empty list`() {
        assertEquals(emptyList<FoundPc>(), NearbyPcs.forPairing(emptyList()))
    }
}
