package io.github.saravanaa2411.kuttyknight.core.data.puzzle

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream

/**
 * Installs the bundled puzzle database as a private file.
 *
 * The asset is copied only when the private file is missing or when the bundled data version
 * changed. The copy goes to a temp file and is renamed over the old file, so a killed app
 * never leaves a half file. The version marker is written after the rename, so a kill before
 * the marker only causes one more copy on the next start.
 */
class PuzzleDatabaseInstaller(
    private val folder: File,
    private val databaseName: String,
    private val openAsset: () -> InputStream,
    private val bundledVersion: () -> String,
) {
    private val target = File(folder, databaseName)
    private val marker = File(folder, "$databaseName.version")
    private val temp = File(folder, "$databaseName.tmp")
    private val markerTemp = File(folder, "$databaseName.version.tmp")

    /** Returns the installed database file, copying the asset first when needed. */
    @Synchronized
    fun install(): File {
        val version = bundledVersion().trim()
        require(version.isNotEmpty()) { "The bundled puzzle version is empty" }
        if (target.isFile && target.length() > 0L && readMarker() == version) {
            temp.delete()
            return target
        }
        if (!folder.isDirectory && !folder.mkdirs()) {
            throw IOException("Cannot make folder ${folder.path}")
        }
        temp.delete()
        try {
            openAsset().use { input ->
                FileOutputStream(temp).use { output ->
                    input.copyTo(output)
                    output.flush()
                    output.fd.sync()
                }
            }
        } catch (error: IOException) {
            temp.delete()
            throw error
        }
        if (!replace(temp, target)) {
            temp.delete()
            throw IOException("Cannot install $databaseName")
        }
        try {
            writeMarker(version)
        } catch (error: IOException) {
            // The database is complete. A missing marker means one more copy on the next start.
        }
        return target
    }

    private fun readMarker(): String? {
        if (!marker.isFile) return null
        return try {
            marker.readText().trim()
        } catch (error: IOException) {
            null
        }
    }

    private fun writeMarker(version: String) {
        markerTemp.delete()
        FileOutputStream(markerTemp).use { output ->
            output.write(version.toByteArray(Charsets.UTF_8))
            output.flush()
            output.fd.sync()
        }
        if (!replace(markerTemp, marker)) {
            markerTemp.delete()
            throw IOException("Cannot write the puzzle version marker")
        }
    }

    /** Renames [from] over [to]. Android replaces the target in one step. */
    private fun replace(from: File, to: File): Boolean {
        if (from.renameTo(to)) return true
        // Some file systems (for example Windows) do not replace an existing file on rename.
        if (to.exists() && !to.delete()) return false
        return from.renameTo(to)
    }
}
