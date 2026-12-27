package io.github.anthonyjo.tintly.camera

import io.github.anthonyjo.tintly.filter.FrameStats
import platform.Foundation.NSData
import platform.UIKit.UIView

/**
 * The camera and Metal side of the iOS app, written in Swift (iosApp). It stays out of Kotlin
 * because Metal drawables must be released every frame: Swift does that at once, while
 * Kotlin/Native would hold them until its next garbage collection and starve the preview.
 */
interface IosCameraEngine {
    /** Shows the filtered picture; fills whatever size it is given. */
    val view: UIView

    fun start(front: Boolean)
    fun stop()
    fun setFilter(id: String)

    /** Answers with exactly one [IosCameraListener.onPhoto] or [IosCameraListener.onPhotoFailed]. */
    fun capture()
}

/** Called from background queues. */
interface IosCameraListener {
    fun onFrameStats(summary: FrameStats.Summary)

    /** The filtered picture as tightly packed BGRA rows, top row first. */
    fun onPhoto(bgraTopDown: NSData, width: Int, height: Int)
    fun onPhotoFailed(reason: String)
}

/** Entry point the Swift app hands to [io.github.anthonyjo.tintly.initTintly]. */
interface IosGraphics {
    fun createCamera(listener: IosCameraListener): IosCameraEngine

    /**
     * Draws the encoded [photo] through each of [filterIds] into a [sizePx] square; returns one
     * picture per filter as BGRA rows, top row first, or null when Metal is unavailable.
     */
    fun renderSquares(photo: NSData, filterIds: List<String>, sizePx: Int): List<NSData>?
}
