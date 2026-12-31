package com.askew137.gcwatch.core.communication

import java.io.File

/** Renaming `.map` files, the same way on the phone and on the watch. */
object MapNames {
    private const val EXTENSION = ".map"

    /** Room for the ".part.size" notes of a transfer within the 255 bytes of a file name, accents included. */
    private const val MAX_LENGTH = 60

    /** What the user edits: the name without the extension. */
    fun editable(file: File): String = file.name.removeSuffix(EXTENSION)

    /** The file name for what the user typed, null when it cannot be one. */
    fun fileNameFor(typed: String): String? {
        val name = typed.trim().removeSuffix(EXTENSION).trim()
        if (name.isEmpty() || name.length > MAX_LENGTH || name.startsWith(".") || name.any { it.isISOControl() }) return null
        return (name + EXTENSION).takeIf { MapTransferProtocol.isSafeMapName(it) }
    }

    /** Renames [file]; null (and nothing changes) when the name cannot be used or another map has it. */
    fun rename(file: File, typed: String): File? {
        val name = fileNameFor(typed) ?: return null
        if (name == file.name) return file
        val target = File(file.parentFile, name)
        return target.takeIf { !it.exists() && file.renameTo(it) }
    }
}
