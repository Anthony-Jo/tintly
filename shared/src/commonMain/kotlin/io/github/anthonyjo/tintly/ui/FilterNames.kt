package io.github.anthonyjo.tintly.ui

import io.github.anthonyjo.tintly.resources.Res
import io.github.anthonyjo.tintly.resources.filter_title_grayscale
import io.github.anthonyjo.tintly.resources.filter_title_invert
import io.github.anthonyjo.tintly.resources.filter_title_none
import io.github.anthonyjo.tintly.resources.filter_title_posterize
import io.github.anthonyjo.tintly.resources.filter_title_sepia
import io.github.anthonyjo.tintly.resources.filter_title_vignette
import io.github.anthonyjo.tintly.filter.FilterSpec
import org.jetbrains.compose.resources.StringResource

/** Maps a platform-free [FilterSpec.nameKey] to a shared string resource. */
object FilterNames {
    private val byKey = mapOf(
        "filter_title_none" to Res.string.filter_title_none,
        "filter_title_grayscale" to Res.string.filter_title_grayscale,
        "filter_title_sepia" to Res.string.filter_title_sepia,
        "filter_title_invert" to Res.string.filter_title_invert,
        "filter_title_vignette" to Res.string.filter_title_vignette,
        "filter_title_posterize" to Res.string.filter_title_posterize,
    )

    fun title(spec: FilterSpec): StringResource =
        byKey[spec.nameKey] ?: error("No string resource for ${spec.nameKey}")
}
