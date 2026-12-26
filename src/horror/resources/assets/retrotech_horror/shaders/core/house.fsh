#version 150

// Цвет поверхности умножается на свет четырёх наборов ламп (он запечён, в каналах второй картинки лежит корень из яркости),
// потом туман, плёнка: кривая яркости, края темнее, зерно и мало оттенков.
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform vec3 Moon;
uniform vec3 LampA;
uniform vec3 LampB;
uniform vec3 LampC;
uniform vec4 Glow;   // цвет; w: 0 — свет из картинки, 1 — светится само, 2 — освещено сверху
uniform vec4 Fog;    // цвет и густота
uniform vec4 Film;   // яркость, зерно, время, непрозрачность

in vec2 uv;
in vec3 eye;

out vec4 fragColor;

float hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

void main() {
    vec4 tex = texture(Sampler0, uv);
    if (Glow.w > 1.5 && tex.a < 0.5) discard;
    vec3 c = pow(tex.rgb, vec3(2.2));
    if (Glow.w < 0.5) {
        vec4 l = texture(Sampler1, uv);
        l *= l * 4.0;
        c *= l.r * Moon + l.g * LampA + l.b * LampB + l.a * LampC;
    } else if (Glow.w < 1.5) {
        c *= Glow.rgb;
    } else {
        vec3 n = normalize(cross(dFdx(eye), dFdy(eye)));
        c *= Glow.rgb * (0.45 + 0.55 * max(0.0, n.y) + 0.25 * max(0.0, n.z));
    }
    float fog = 1.0 - exp(-length(eye) * Fog.w);
    c = mix(c, Fog.rgb, fog) * Film.x;
    c = clamp(c * (2.51 * c + 0.03) / (c * (2.43 * c + 0.59) + 0.14), 0.0, 1.0);
    c = pow(c, vec3(1.0 / 2.2));
    vec2 s = gl_FragCoord.xy / vec2(480.0, 320.0) - 0.5;
    c *= 1.0 - 0.6 * dot(s, s) * 2.0;
    vec2 p = floor(gl_FragCoord.xy);
    c += (hash(p + floor(Film.z * 18.0) * 7.31) - 0.5) * Film.y;
    int i = int(mod(p.x, 4.0)) + int(mod(p.y, 4.0)) * 4;
    float bayer = float((i == 0) ? 0 : (i == 1) ? 8 : (i == 2) ? 2 : (i == 3) ? 10 : (i == 4) ? 12 : (i == 5) ? 4 : (i == 6) ? 14 : (i == 7) ? 6
        : (i == 8) ? 3 : (i == 9) ? 11 : (i == 10) ? 1 : (i == 11) ? 9 : (i == 12) ? 15 : (i == 13) ? 7 : (i == 14) ? 13 : 5) / 16.0 - 0.47;
    c = floor(c * 40.0 + 0.5 + bayer) / 40.0;
    fragColor = vec4(clamp(c, 0.0, 1.0), Film.w);
}
