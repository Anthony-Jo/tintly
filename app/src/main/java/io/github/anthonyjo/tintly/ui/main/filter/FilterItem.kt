package io.github.anthonyjo.tintly.ui.main.filter

import io.github.anthonyjo.tintly.model.FilterType

data class FilterItem(
    val name: Int,
    val type: FilterType,
    val thumbnail: Int
) {
    companion object {
        fun getFilters(): List<FilterItem> {
            return FilterType.entries.map {
                FilterItem(
                    name = it.title,
                    type = it,
                    thumbnail = it.thumbnail
                )
            }
        }
    }
}
