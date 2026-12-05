package io.github.anthonyjo.tintly.ui

import androidx.annotation.StringRes
import io.github.anthonyjo.tintly.R
import io.github.anthonyjo.tintly.filter.FilterSpec

/** Maps a platform-free [FilterSpec.nameKey] to an Android string resource. */
object FilterNames {
    private val byKey = mapOf(
        "filter_title_none" to R.string.filter_title_none,
        "filter_title_grayscale" to R.string.filter_title_grayscale,
        "filter_title_sepia" to R.string.filter_title_sepia,
        "filter_title_invert" to R.string.filter_title_invert,
        "filter_title_vignette" to R.string.filter_title_vignette,
        "filter_title_posterize" to R.string.filter_title_posterize,
    )

    @StringRes
    fun titleRes(spec: FilterSpec): Int =
        byKey[spec.nameKey] ?: error("No string resource for ${spec.nameKey}")
}
