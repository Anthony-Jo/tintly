package io.github.anthonyjo.tintly.filter

/**
 * The filter list, in picker order. Shader bodies are the stage 1 ones verbatim
 * (see FiltersTest, which pins the generated GLSL), so the output colors do not change.
 */
object Filters {
    val NONE = FilterSpec(
        id = "none",
        nameKey = "filter_title_none",
        shaderBody = "gl_FragColor = color;",
        placeholderRgb = 0x5B6B7C,
    )

    // 단순 평균이 아니라 눈이 느끼는 밝기에 맞춘 비율이다. 초록을 가장 밝게, 파랑을 가장 어둡게 느낀다.
    val GRAYSCALE = FilterSpec(
        id = "grayscale",
        nameKey = "filter_title_grayscale",
        shaderBody = "float gray = dot(color.rgb, vec3(0.299, 0.587, 0.114));\n" +
            "    gl_FragColor = vec4(gray, gray, gray, 1.0);",
        placeholderRgb = 0x7A7A7A,
    )

    val SEPIA = FilterSpec(
        id = "sepia",
        nameKey = "filter_title_sepia",
        shaderBody = "vec3 sepiaColor = vec3(" +
            "dot(color.rgb, vec3(0.393, 0.769, 0.189)), " +
            "dot(color.rgb, vec3(0.349, 0.686, 0.168)), " +
            "dot(color.rgb, vec3(0.272, 0.534, 0.131)));\n" +
            "    gl_FragColor = vec4(sepiaColor, 1.0);",
        placeholderRgb = 0x8E6B43,
    )

    val INVERT = FilterSpec(
        id = "invert",
        nameKey = "filter_title_invert",
        shaderBody = "gl_FragColor = vec4(1.0 - color.r, 1.0 - color.g, 1.0 - color.b, 1.0);",
        placeholderRgb = 0x3E8E90,
    )

    // 중심에서 0.4까지는 그대로, 0.8에서 완전히 검게 되도록 부드럽게 어두워진다. 텍스처 좌표(0~1) 기준 거리이며
    // 모서리가 약 0.71이라 완전히 검어지지는 않는다.
    val VIGNETTE = FilterSpec(
        id = "vignette",
        nameKey = "filter_title_vignette",
        shaderBody = "float d = distance(v_TexCoord, vec2(0.5, 0.5));\n" +
            "    float vignette = smoothstep({{outer}}, {{inner}}, d);\n" +
            "    gl_FragColor = vec4(color.rgb * vignette, 1.0);",
        params = listOf(
            FilterParam(key = "outer", default = 0.8f, min = 0.1f, max = 1.5f),
            FilterParam(key = "inner", default = 0.4f, min = 0.0f, max = 1.4f),
        ),
        placeholderRgb = 0x3A3350,
    )

    // 0~1 색 값을 levels로 곱해 내림하고 다시 나눠, 연속된 색을 몇 단계로 끊는다.
    val POSTERIZE = FilterSpec(
        id = "posterize",
        nameKey = "filter_title_posterize",
        shaderBody = "float numColors = {{levels}};\n" +
            "    gl_FragColor = vec4(floor(color.r * numColors) / numColors, " +
            "floor(color.g * numColors) / numColors, " +
            "floor(color.b * numColors) / numColors, 1.0);",
        params = listOf(
            FilterParam(key = "levels", default = 8f, min = 2f, max = 32f),
        ),
        placeholderRgb = 0xC0563A,
    )

    val all: List<FilterSpec> = listOf(NONE, GRAYSCALE, SEPIA, INVERT, VIGNETTE, POSTERIZE)

    val default: FilterSpec = NONE

    init {
        val ids = all.map { it.id }
        check(ids.size == ids.toSet().size) { "Duplicate filter ids: $ids" }
    }

    fun byId(id: String): FilterSpec? = all.firstOrNull { it.id == id }

    fun byIdOrDefault(id: String?): FilterSpec = id?.let(::byId) ?: default

    fun indexOf(id: String): Int = all.indexOfFirst { it.id == id }.coerceAtLeast(0)
}
