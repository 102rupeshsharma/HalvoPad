package com.halvopad.app.core

import com.halvopad.app.core.BluetoothNaming.Change
import org.junit.Assert.assertEquals
import org.junit.Test

class BluetoothNamingTest {

    @Test
    fun `in use - the phone is renamed Halvopad and its own name is remembered`() {
        assertEquals(
            Change(setTo = "Halvopad", rememberOriginal = "Galaxy A52"),
            BluetoothNaming.whileInUse("Galaxy A52"),
        )
    }

    @Test
    fun `in use - already Halvopad, nothing changes and the remembered name is kept`() {
        assertEquals(Change(), BluetoothNaming.whileInUse("Halvopad"))
    }

    @Test
    fun `in use - name cannot be read, nothing changes`() {
        assertEquals(Change(), BluetoothNaming.whileInUse(null))
    }

    @Test
    fun `away - the phone gets its own name back`() {
        assertEquals(
            Change(setTo = "Galaxy A52", forgetOriginal = true),
            BluetoothNaming.whenAway("Halvopad", "Galaxy A52"),
        )
    }

    @Test
    fun `away - nothing remembered, nothing to put back`() {
        assertEquals(Change(), BluetoothNaming.whenAway("Galaxy A52", null))
        assertEquals(Change(), BluetoothNaming.whenAway("Halvopad", null))
    }

    @Test
    fun `away - the person renamed the phone meanwhile, their name stays`() {
        assertEquals(Change(forgetOriginal = true), BluetoothNaming.whenAway("My phone", "Galaxy A52"))
    }

    @Test
    fun `a full round - open, leave, open again, close`() {
        var name: String? = "Pixel 8"
        var original: String? = null
        fun apply(c: Change) {
            c.rememberOriginal?.let { original = it }
            c.setTo?.let { name = it }
            if (c.forgetOriginal) original = null
        }
        apply(BluetoothNaming.whileInUse(name))
        assertEquals("Halvopad", name)
        apply(BluetoothNaming.whenAway(name, original))
        assertEquals("Pixel 8", name)
        apply(BluetoothNaming.whileInUse(name))
        apply(BluetoothNaming.whileInUse(name)) // a second refresh changes nothing
        assertEquals("Pixel 8", original)
        apply(BluetoothNaming.whenAway(name, original))
        assertEquals("Pixel 8", name)
        assertEquals(null, original)
    }
}
