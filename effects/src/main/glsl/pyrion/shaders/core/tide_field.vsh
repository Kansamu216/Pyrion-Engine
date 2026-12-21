#version 150

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
out vec3 viewPoint;
out vec4 tint;
out vec2 uv;
flat out int shape;
flat out vec3 control;

void main() {
    vec4 p = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * p;
    viewPoint = p.xyz;
    tint = Color;
    uv = UV0;
    shape = UV1.x;
    control = vec3(float(UV1.y)/32767.0, float(UV2.x)/128.0, float(UV2.y)/32767.0);
}
