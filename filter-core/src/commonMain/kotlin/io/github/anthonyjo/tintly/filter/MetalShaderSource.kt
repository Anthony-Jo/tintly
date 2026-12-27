package io.github.anthonyjo.tintly.filter

/**
 * Builds the Metal Shading Language source the iOS renderer compiles. The filter bodies are the
 * same GLSL statements Android runs: the aliases below give them the names they expect, so a
 * filter is written once and [FilterSpec] stays the only definition of its colours.
 *
 * Metal 셰이더 언어(MSL)는 C++를 바탕으로 한 언어로 GLSL과 이렇게 대응한다.
 * - `float2/3/4` = `vec2/3/4`. 아래 typedef가 GLSL 이름을 붙여 준다
 * - `[[position]]` = `gl_Position`, `[[vertex_id]]` = `gl_VertexID`
 * - `[[stage_in]]` = 정점 셰이더에서 넘어온 값(varying)
 * - `[[buffer(0)]]`, `[[texture(0)]]` = uniform. 이름 대신 번호로 연결하며, Swift의 `FilterRenderer.encode`가
 *   같은 번호로 값을 넣는다
 * - `u_Texture.sample(sampler, 좌표)` = `texture2D(u_Texture, 좌표)`
 *
 * 설명을 셰이더 문자열 안에 적으면 앱이 컴파일하는 소스가 달라지므로 여기에 적는다.
 */
object MetalShaderSource {
    const val VERTEX_FUNCTION = "tintly_vertex"
    const val FRAGMENT_FUNCTION = "tintly_fragment"

    /**
     * One library with both functions for [spec]. The vertex function draws a full-target
     * triangle strip of 4 vertices; buffer 0 is a float4 (scale.xy, offset.xy) applied to the
     * texture coordinates, which start at the top left. Fragment texture 0 is the picture.
     *
     * 꼭짓점 번호 0~3에서 화면 네 모서리를 계산하므로 정점 버퍼가 없다. 화면 좌표는 위쪽이 +1이고 Metal 텍스처는
     * 맨 윗줄이 0이라, 텍스처 좌표를 구할 때 y를 뒤집는다(`1.0 - corner.y`).
     */
    fun library(spec: FilterSpec, values: Map<String, Float> = emptyMap()): String =
        """
        |#include <metal_stdlib>
        |using namespace metal;
        |typedef float2 vec2;
        |typedef float3 vec3;
        |typedef float4 vec4;
        |
        |struct VertexOut {
        |  float4 position [[position]];
        |  float2 texCoord;
        |};
        |
        |vertex VertexOut $VERTEX_FUNCTION(uint id [[vertex_id]], constant float4 &crop [[buffer(0)]]) {
        |  float2 corner = float2(id & 1, id >> 1);
        |  VertexOut out;
        |  out.position = float4(corner * 2.0 - 1.0, 0.0, 1.0);
        |  out.texCoord = float2(corner.x, 1.0 - corner.y) * crop.xy + crop.zw;
        |  return out;
        |}
        |
        |fragment float4 $FRAGMENT_FUNCTION(VertexOut in [[stage_in]], texture2d<float> u_Texture [[texture(0)]]) {
        |  constexpr sampler linearSampler(filter::linear, address::clamp_to_edge);
        |  vec2 v_TexCoord = in.texCoord;
        |  vec4 color = u_Texture.sample(linearSampler, v_TexCoord);
        |  vec4 gl_FragColor;
        |  ${spec.resolveBody(values)}
        |  return gl_FragColor;
        |}
        """.trimMargin()
}
