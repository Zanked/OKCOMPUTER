#version 150

in vec3 Position;
in vec2 UV0;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 uv;
out vec3 eye;

void main() {
    vec4 e = ModelViewMat * vec4(Position, 1.0);
    eye = e.xyz;
    uv = UV0;
    gl_Position = ProjMat * e;
}
