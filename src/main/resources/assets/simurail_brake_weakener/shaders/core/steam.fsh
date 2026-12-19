#version 150

#moj_import <fog.glsl>

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in float vertexDistance;
in vec2 texCoord0;
in vec4 vertexColor;
out vec4 fragColor;

void main() {
    // Preserve the low-alpha rim, which the ordinary particle cutout discards.
    vec4 steam = vertexColor * texture(Sampler0, texCoord0) * ColorModulator;
    fragColor = linear_fog(steam, vertexDistance, FogStart, FogEnd, FogColor);
}
