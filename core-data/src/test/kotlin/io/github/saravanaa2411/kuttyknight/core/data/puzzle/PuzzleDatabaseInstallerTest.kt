package io.github.saravanaa2411.kuttyknight.core.data.puzzle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

/** The bundled puzzle file is copied only when missing or when its data version changes. */
class PuzzleDatabaseInstallerTest {

    @get:Rule
    val temporary = TemporaryFolder()

    private var opens = 0

    private fun installer(
        content: String,
        version: () -> String,
        failAfter: Int? = null,
    ): PuzzleDatabaseInstaller = PuzzleDatabaseInstaller(
        folder = temporary.root,
        databaseName = "puzzles.db",
        openAsset = {
            opens++
            streamOf(content.toByteArray(), failAfter)
        },
        bundledVersion = version,
    )

    @Test
    fun missingFileIsCopiedAndTheMarkerIsWritten() {
        val target = installer("v1", { "1" }).install()

        assertEquals("v1", target.readText())
        assertEquals("1", File(temporary.root, "puzzles.db.version").readText())
        assertEquals(1, opens)
        assertFalse(File(temporary.root, "puzzles.db.tmp").exists())
    }

    @Test
    fun sameVersionDoesNotCopyAgain() {
        val first = installer("v1", { "1" }).install()
        val second = installer("v1", { "1" }).install()

        assertEquals(first, second)
        assertEquals("v1", second.readText())
        assertEquals(1, opens)
    }

    @Test
    fun newBundledVersionReplacesTheOldFile() {
        installer("old", { "1" }).install()

        val target = installer("new", { "2" }).install()

        assertEquals("new", target.readText())
        assertEquals("2", File(temporary.root, "puzzles.db.version").readText())
        assertEquals(2, opens)
        assertFalse(File(temporary.root, "puzzles.db.tmp").exists())
    }

    @Test
    fun missingMarkerCausesACopy() {
        installer("v1", { "1" }).install()
        File(temporary.root, "puzzles.db.version").delete()

        installer("v1", { "1" }).install()

        assertEquals(2, opens)
        assertEquals("1", File(temporary.root, "puzzles.db.version").readText())
    }

    @Test
    fun failedCopyKeepsTheOldFileAndRemovesTheTempFile() {
        installer("old", { "1" }).install()

        val failing = installer("new", { "2" }, failAfter = 3)
        assertThrows(IOException::class.java) { failing.install() }

        val target = File(temporary.root, "puzzles.db")
        assertEquals("old", target.readText())
        assertEquals("1", File(temporary.root, "puzzles.db.version").readText())
        assertFalse(File(temporary.root, "puzzles.db.tmp").exists())
    }

    @Test
    fun leftoverTempFileFromAKilledAppIsReplaced() {
        File(temporary.root, "puzzles.db.tmp").writeText("half")

        val target = installer("v1", { "1" }).install()

        assertEquals("v1", target.readText())
        assertFalse(File(temporary.root, "puzzles.db.tmp").exists())
    }

    @Test
    fun staleMarkerCausesOneMoreCopyAfterTheFileWasReplaced() {
        File(temporary.root, "puzzles.db").writeText("new")
        File(temporary.root, "puzzles.db.version").writeText("1")

        val target = installer("new", { "2" }).install()

        assertEquals("new", target.readText())
        assertEquals("2", File(temporary.root, "puzzles.db.version").readText())
        assertTrue(opens == 1)
    }

    private fun streamOf(bytes: ByteArray, failAfter: Int?): InputStream {
        if (failAfter == null) return ByteArrayInputStream(bytes)
        return object : InputStream() {
            private var index = 0
            override fun read(): Int {
                if (index >= failAfter) throw IOException("Simulated kill during copy")
                return if (index < bytes.size) bytes[index++].toInt() and 0xFF else -1
            }
        }
    }
}
