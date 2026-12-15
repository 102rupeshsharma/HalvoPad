package com.halvopad.app.core

/** A device the phone found while searching ("Find my PC"). */
data class FoundPc(
    val address: String,
    val name: String?,
    val isComputer: Boolean,
    val alreadyPaired: Boolean,
)

/**
 * Which found devices to offer for pairing from the phone, and in what order.
 *
 * Pairing from the phone avoids the PC's "Add device" list, which on Windows 11 hides phones
 * unless "Bluetooth devices discovery" is set to Advanced. Google's WearMouse sample pairs the
 * same way and works with Windows.
 */
object NearbyPcs {

    /** Computers first, then devices with a name, by name. Devices already paired are left out. */
    fun forPairing(found: Collection<FoundPc>): List<FoundPc> =
        found
            .filterNot { it.alreadyPaired }
            .distinctBy { it.address }
            .sortedWith(
                compareBy<FoundPc>({ !it.isComputer }, { it.name.isNullOrBlank() })
                    .thenBy { (it.name ?: it.address).lowercase() },
            )

    /** A newer sighting of the same device replaces the older one, but never loses its name. */
    fun merge(old: FoundPc?, new: FoundPc): FoundPc =
        if (old == null) new else new.copy(name = new.name ?: old.name)
}
