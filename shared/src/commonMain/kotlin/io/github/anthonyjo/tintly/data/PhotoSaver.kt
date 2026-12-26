package io.github.anthonyjo.tintly.data

interface PhotoSaver {
    /** Saves [frame] as a JPEG in the platform's photo library and returns where it went. */
    suspend fun save(frame: CapturedFrame): String
}
