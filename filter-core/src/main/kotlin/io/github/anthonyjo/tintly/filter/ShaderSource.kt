package io.github.anthonyjo.tintly.filter

/**
 * Builds the GLSL ES 1.00 sources the Android renderer compiles. The text is identical to stage 1.
 * (iOS in stage 3 will translate the same [FilterSpec]s to Metal.)
 */
object ShaderSource {
    const val VERTEX: String = "#version 100\n" +
        "attribute vec4 a_Position;\n" +
        "attribute vec2 a_TexCoord;\n" +
        "varying vec2 v_TexCoord;\n" +
        "uniform mat4 u_TransformMatrix;\n" +
        "void main() {\n" +
        "  gl_Position = a_Position;\n" +
        "  v_TexCoord = (u_TransformMatrix * vec4(a_TexCoord, 0.0, 1.0)).xy;\n" +
        "}"

    /** Fragment shader sampling the camera's external OES texture. */
    fun fragment(spec: FilterSpec, values: Map<String, Float> = emptyMap()): String =
        "#version 100\n" +
            "#extension GL_OES_EGL_image_external : require\n" +
            "precision mediump float;\n" +
            "varying vec2 v_TexCoord;\n" +
            "uniform samplerExternalOES u_Texture;\n" +
            "void main() {\n" +
            "  vec4 color = texture2D(u_Texture, v_TexCoord);\n" +
            "  ${spec.resolveBody(values)}\n" +
            "}"
}
