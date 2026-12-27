package io.github.anthonyjo.tintly.filter

/**
 * A tunable number inside a filter's shader body, written as `{{key}}` in [FilterSpec.shaderBody].
 */
data class FilterParam(
    val key: String,
    val default: Float,
    val min: Float,
    val max: Float,
) {
    init {
        require(key.isNotBlank()) { "Param key must not be blank" }
        require(min <= max) { "Param '$key': min $min > max $max" }
        require(default in min..max) { "Param '$key': default $default outside $min..$max" }
    }

    /** Returns [value] if it is inside the range, otherwise throws. */
    fun validate(value: Float): Float {
        require(!value.isNaN() && value in min..max) {
            "Param '$key': $value outside $min..$max"
        }
        return value
    }
}

/**
 * One filter, independent of any platform.
 *
 * @param id stable identifier, also the persisted value
 * @param nameKey key of the display name (Android maps it to a string resource)
 * @param shaderBody GLSL statements that read `color` (the camera texel) and write `gl_FragColor`.
 *   `{{key}}` placeholders are filled from [params].
 * @param placeholderRgb solid colour (0xRRGGBB) the picker shows until this filter's button image
 *   has been rendered from the sample photo
 */
data class FilterSpec(
    val id: String,
    val nameKey: String,
    val shaderBody: String,
    val params: List<FilterParam> = emptyList(),
    val placeholderRgb: Int = 0x808080,
) {
    init {
        require(placeholderRgb in 0..0xFFFFFF) { "Filter '$id': placeholder colour must be 0xRRGGBB" }
        require(ID_PATTERN.matches(id)) { "Filter id '$id' must match ${ID_PATTERN.pattern}" }
        val keys = params.map { it.key }
        require(keys.size == keys.toSet().size) { "Filter '$id' has duplicate param keys" }
        val placeholders = placeholdersIn(shaderBody)
        require(placeholders == keys.toSet()) {
            "Filter '$id': placeholders $placeholders do not match params $keys"
        }
    }

    /** Default value of every param. */
    val defaults: Map<String, Float> get() = params.associate { it.key to it.default }

    /**
     * Validates [values] (unknown keys and out-of-range values throw) and returns the shader body
     * with every placeholder replaced. Missing keys use their default.
     */
    fun resolveBody(values: Map<String, Float> = emptyMap()): String {
        val unknown = values.keys - params.map { it.key }.toSet()
        require(unknown.isEmpty()) { "Filter '$id' has no params $unknown" }
        var body = shaderBody
        for (param in params) {
            val value = param.validate(values[param.key] ?: param.default)
            body = body.replace("{{${param.key}}}", glslFloat(value))
        }
        return body
    }

    companion object {
        private val ID_PATTERN = Regex("[a-z][a-z0-9_]*")
        private val PLACEHOLDER = Regex("\\{\\{([a-zA-Z0-9_]+)\\}\\}")

        internal fun placeholdersIn(body: String): Set<String> =
            PLACEHOLDER.findAll(body).map { it.groupValues[1] }.toSet()

        // GLSL ES 1.00은 정수를 float로 자동 변환하지 않아서 "8"을 그대로 넣으면 컴파일 오류가 난다.
        /** GLSL ES 1.00 float literal: always has a decimal point (8 -> "8.0"). */
        internal fun glslFloat(value: Float): String {
            val text = value.toString()
            return if ('.' in text || 'E' in text) text else "$text.0"
        }
    }
}
