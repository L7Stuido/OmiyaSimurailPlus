#version 150

#moj_import <fog.glsl>

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in ivec2 UV2;

uniform sampler2D Sampler2;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform int FogShape;
uniform vec4 SteamSky;

out float vertexDistance;
out vec2 texCoord0;
out vec4 vertexColor;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vertexDistance = fog_distance(Position, FogShape);
    texCoord0 = UV0;
    ivec2 light = UV2 / 16;
    vec3 illumination = texelFetch(Sampler2, light, 0).rgb;
    if (SteamSky.a > 0.0) {
        float sky = clamp(float(light.y) / 15.0, 0.0, 1.0);
        float block = clamp(float(light.x) / 15.0, 0.0, 1.0);
        vec3 ambient = SteamSky.rgb * mix(0.08, 1.0, sky * sky);
        vec3 local = vec3(0.95, 0.80, 0.62) * block * block;
        illumination = ambient + (1.0 - ambient) * local;
    }
    vertexColor = vec4(Color.rgb * illumination, Color.a);
}
