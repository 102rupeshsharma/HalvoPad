package com.halvopad.app.core

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * PLAN.md rule 4: gesture rules, report encoding and connection state must not import
 * android.*, so they run as fast unit tests on the PC. This test fails if anything in core/ does.
 */
class CorePurityTest {

    @Test
    fun `core has no Android imports`() {
        // Gradle runs unit tests with the module folder (app/) as the working directory.
        val coreDir = File("src/main/java/com/halvopad/app/core")
        assertTrue("core folder not found at ${coreDir.absolutePath}", coreDir.isDirectory)

        val files = coreDir.walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue("no Kotlin files found in core/", files.isNotEmpty())

        val offenders = files.flatMap { file ->
            file.readLines()
                .filter { it.trim().startsWith("import android.") || it.trim().startsWith("import androidx.") }
                .map { "${file.name}: ${it.trim()}" }
        }
        assertTrue("Android imports in core/:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }
}
