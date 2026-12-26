package com.hfuu.schedule.ui.viewmodel

import com.hfuu.schedule.data.model.Archive
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.InputStream

internal const val MAX_BACKUP = 12 * 1024 * 1024
internal val archiveJson = Json { encodeDefaults = true }

internal fun decodeBackup(input: InputStream): Archive {
    val bytes = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val n = input.read(buffer)
        if (n < 0) break
        require(bytes.size() + n <= MAX_BACKUP)
        bytes.write(buffer, 0, n)
    }
    return archiveJson.decodeFromString<Archive>(bytes.toByteArray().decodeToString(throwOnInvalidSequence = true)).checked()
}

internal fun encodeBackup(archive: Archive): ByteArray =
    archiveJson.encodeToString(archive.checked()).encodeToByteArray().also { require(it.size <= MAX_BACKUP) }
