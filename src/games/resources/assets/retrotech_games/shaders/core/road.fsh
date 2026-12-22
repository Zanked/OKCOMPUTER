#version 150

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform vec4 AirColor;
uniform vec3 AirFog;

in vec2 texCoord0;
in float depth;

out vec4 fragColor;

void main() {
    vec4 color = texture(Sampler0, texCoord0) * ColorModulator;
    if (color.a == 0.0) discard;
    float fog = pow(clamp((depth - AirFog.x) / (AirFog.y - AirFog.x), 0.0, 1.0), 1.1) * AirColor.a * AirFog.z;
    fragColor = vec4(mix(color.rgb, AirColor.rgb, fog), color.a);
}
