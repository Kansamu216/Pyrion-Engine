#version 330 core
layout(location=0) in vec3 modelPoint;
layout(location=1) in vec2 modelUV;
layout(location=2) in vec3 modelNormal;
layout(location=3) in vec4 originSpeed;
layout(location=4) in vec4 axisPhase;
layout(location=5) in vec4 orientation;
layout(location=6) in uvec4 packedData;
uniform mat4 clipFromWorld;
uniform float seconds;
out vec4 color;
out vec3 normal;
out vec2 uv;
out vec3 relativePosition;
flat out uvec2 lightOverlay;

vec3 orient(vec3 v) {
    vec3 p = cross(orientation.xyz, v);
    return v + 2.0 * (orientation.w * p + cross(orientation.xyz, p));
}
vec3 spin(vec3 v, vec3 axis, float c, float s) {
    return c*v + (1.0-c)*dot(v,axis)*axis + s*cross(axis,v);
}
void main() {
    vec3 axis = axisPhase.xyz;
    float len = length(axis);
    float a = len > 0.0 ? radians(mod(seconds * originSpeed.w + axisPhase.w,360.0)) : 0.0;
    axis /= max(len,0.00001);
    float c = cos(a), s = sin(a);
    vec3 worldPoint = originSpeed.xyz + vec3(0.5) + spin(orient(modelPoint - vec3(0.5)),axis,c,s);
    gl_Position = clipFromWorld * vec4(worldPoint,1.0);
    relativePosition = worldPoint;
    normal = spin(orient(modelNormal),axis,c,s);
    uv = modelUV;
    color = vec4((packedData.x >> uvec4(16,8,0,24)) & 255u)/255.0;
    lightOverlay = packedData.yz;
}
