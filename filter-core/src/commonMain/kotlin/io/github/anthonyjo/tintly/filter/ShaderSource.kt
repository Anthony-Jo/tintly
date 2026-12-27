package io.github.anthonyjo.tintly.filter

/**
 * Builds the GLSL ES 1.00 sources the Android renderer compiles. The camera text is identical to
 * stage 1. (iOS in stage 3 will translate the same [FilterSpec]s to Metal.)
 */
object ShaderSource {
    /** What the fragment shader samples. The filter body is the same for both. */
    enum class Input {
        // 카메라 버퍼는 보통 YUV 같은 기기 고유 형식이라 일반 텍스처로 읽을 수 없다. OES 외부 텍스처로 읽으면
        // 드라이버가 RGB로 바꿔 준다. 그래서 확장 선언과 전용 샘플러(samplerExternalOES)가 필요하다.
        /** CameraX frames: an external OES texture. */
        CAMERA,

        /** A plain GL_TEXTURE_2D, e.g. the bundled sample photo behind the filter buttons. */
        IMAGE,
    }

    // u_TransformMatrix는 SurfaceTexture가 프레임마다 주는 회전·자르기 행렬이다. 샘플 사진에는 단위 행렬을 넣는다.
    const val VERTEX: String = "#version 100\n" +
        "attribute vec4 a_Position;\n" +
        "attribute vec2 a_TexCoord;\n" +
        "varying vec2 v_TexCoord;\n" +
        "uniform mat4 u_TransformMatrix;\n" +
        "void main() {\n" +
        "  gl_Position = a_Position;\n" +
        "  v_TexCoord = (u_TransformMatrix * vec4(a_TexCoord, 0.0, 1.0)).xy;\n" +
        "}"

    /** Fragment shader applying [spec]; samples the camera's external OES texture unless [input] says otherwise. */
    fun fragment(spec: FilterSpec, values: Map<String, Float> = emptyMap(), input: Input = Input.CAMERA): String {
        val header = when (input) {
            Input.CAMERA -> "#extension GL_OES_EGL_image_external : require\n"
            Input.IMAGE -> ""
        }
        val sampler = when (input) {
            Input.CAMERA -> "samplerExternalOES"
            Input.IMAGE -> "sampler2D"
        }
        return "#version 100\n" +
            header +
            "precision mediump float;\n" +
            "varying vec2 v_TexCoord;\n" +
            "uniform $sampler u_Texture;\n" +
            "void main() {\n" +
            "  vec4 color = texture2D(u_Texture, v_TexCoord);\n" +
            "  ${spec.resolveBody(values)}\n" +
            "}"
    }
}
