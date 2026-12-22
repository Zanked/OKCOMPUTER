#version 150

in vec3 Position;
in vec2 UV0;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec2 Bend;

out vec2 texCoord0;
out float depth;

void main() {
    vec4 eye = ModelViewMat * vec4(Position, 1.0);
    depth = max(0.0, -eye.z);
    eye.x += Bend.x * depth * depth;
    eye.y -= Bend.y * depth * depth;
    gl_Position = ProjMat * eye;
    texCoord0 = UV0;
}
