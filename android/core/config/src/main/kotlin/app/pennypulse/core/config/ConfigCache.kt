package app.pennypulse.core.config

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * The last two verified signed files: current.json and previous.json. The signed envelope is stored, not the payload,
 * so every read is verified again. A swap writes a temp file then renames, so a crash never leaves a half file.
 */
class ConfigCache(private val dir: File) {
    private val current get() = File(dir, "current.json")
    private val previous get() = File(dir, "previous.json")

    fun readCurrent(): String? = current.takeIf { it.isFile }?.readText()

    fun readPrevious(): String? = previous.takeIf { it.isFile }?.readText()

    fun modifiedAt(): Long? = current.takeIf { it.isFile }?.lastModified()

    fun swap(envelopeJson: String) {
        dir.mkdirs()
        val temp = File(dir, "incoming.tmp")
        temp.writeText(envelopeJson)
        if (current.isFile) move(current, previous)
        move(temp, current)
    }

    private fun move(from: File, to: File) {
        Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }
}
