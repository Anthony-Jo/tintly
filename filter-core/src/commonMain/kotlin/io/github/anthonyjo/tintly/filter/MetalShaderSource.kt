package io.github.anthonyjo.tintly.filter

/**
 * Builds the Metal Shading Language source the iOS renderer compiles. The filter bodies are the
 * same GLSL statements Android runs: the aliases below give them the names they expect, so a
 * filter is written once and [FilterSpec] stays the only definition of its colours.
 */
object MetalShaderSource {
    const val VERTEX_FUNCTION = "tintly_vertex"
    const val FRAGMENT_FUNCTION = "tintly_fragment"

    /**
     * One library with both functions for [spec]. The vertex function draws a full-target
     * triangle strip of 4 vertices; buffer 0 is a float4 (scale.xy, offset.xy) applied to the
     * texture coordinates, which start at the top left. Fragment texture 0 is the picture.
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
