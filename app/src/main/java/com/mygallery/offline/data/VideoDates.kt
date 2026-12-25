package com.mygallery.offline.data

import java.io.RandomAccessFile

/** Writes the taken date into an MP4 or MOV header. Only existing fields change, so the size doesn't. */
object VideoDates {
    private const val EPOCH_1904 = 2_082_844_800L

    fun write(path: String, millis: Long) {
        RandomAccessFile(path, "rw").use { walk(it, 0L, it.length(), millis / 1000 + EPOCH_1904) }
    }

    private fun walk(file: RandomAccessFile, start: Long, end: Long, seconds: Long) {
        var position = start
        val name = ByteArray(4)
        while (position + 8 <= end) {
            file.seek(position)
            var size = file.readInt().toLong() and 0xFFFFFFFFL
            file.readFully(name)
            var header = 8L
            if (size == 1L) {
                size = file.readLong()
                header = 16L
            } else if (size == 0L) {
                size = end - position
            }
            if (size < header || position + size > end) return
            when (String(name, Charsets.ISO_8859_1)) {
                "moov", "trak", "mdia" -> walk(file, position + header, position + size, seconds)
                "mvhd", "tkhd", "mdhd" -> {
                    file.seek(position + header)
                    val version = file.read()
                    file.seek(position + header + 4)
                    if (version == 1) {
                        file.writeLong(seconds)
                        file.writeLong(seconds)
                    } else {
                        file.writeInt(seconds.toInt())
                        file.writeInt(seconds.toInt())
                    }
                }
            }
            position += size
        }
    }
}
