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

    /** The filtered picture as tightly packed RGBA rows, bottom row first. */
    fun onPhoto(rgbaBottomUp: NSData, width: Int, height: Int)
    fun onPhotoFailed(reason: String)
}

/** Entry point the Swift app hands to [io.github.anthonyjo.tintly.initTintly]. */
interface IosGraphics {
    fun createCamera(listener: IosCameraListener): IosCameraEngine

    /**
     * Draws the encoded [photo] through [filterId] into a [sizePx] square; returns BGRA rows, top
     * row first, or null when Metal is unavailable.
     */
    fun renderSquare(photo: NSData, filterId: String, sizePx: Int): NSData?
}
