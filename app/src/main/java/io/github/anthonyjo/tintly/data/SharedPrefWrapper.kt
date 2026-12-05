package io.github.anthonyjo.tintly.data

import android.content.SharedPreferences
import io.github.anthonyjo.tintly.model.FilterType
import javax.inject.Inject
import javax.inject.Singleton
import androidx.core.content.edit
import io.github.anthonyjo.tintly.model.CameraType

@Singleton // Hilt가 이 클래스도 싱글톤으로 관리하도록 합니다.
class SharedPrefWrapper @Inject constructor(
    private val prefs: SharedPreferences
) {

    companion object {
        private const val KEY_LAST_FILTER = "last_filter"
        private const val KEY_LAST_CAMERA = "last_camera"
    }

    /**
     * 마지막으로 사용한 필터 타입을 저장합니다.
     */
    fun setLastFilter(filterType: FilterType) {
        prefs.edit { putString(KEY_LAST_FILTER, filterType.name) }
    }

    /**
     * 마지막으로 사용한 필터 타입을 불러옵니다.
     * @return 저장된 FilterType. 없으면 기본값으로 NONE을 반환합니다.
     */
    fun getLastFilter(): FilterType {
        val filterName = prefs.getString(KEY_LAST_FILTER, FilterType.NONE.name)
        return try {
            FilterType.valueOf(filterName ?: FilterType.NONE.name)
        } catch (_: IllegalArgumentException) {
            FilterType.NONE
        }
    }

    /**
     * 마지막으로 사용한 카메라 방향을 저장합니다.
     * - enum 으로 안정성 강화
     */
    fun setLaseCamera(cameraLensFacing: CameraType) {
        prefs.edit { putInt(KEY_LAST_CAMERA, cameraLensFacing.value) }
    }

    /**
     * 마지막으로 사용한 카메라 방향을 불러옵니다.
     * @return 저장된 카메라 방향. 없으면 기본값으로 후면 카메라를 반환합니다.
     */
    fun getLastCamera(): Int {
        return prefs.getInt(KEY_LAST_CAMERA, CameraType.Back.value)
    }
}
