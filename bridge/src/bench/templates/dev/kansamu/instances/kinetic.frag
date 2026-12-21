#version 330 core
in vec3 normal;
in vec4 color;
in vec2 uv;
in vec3 relativePosition;
flat in uvec2 lightOverlay;
uniform sampler2D atlas;
uniform sampler2D lightmap;
uniform vec3 eye;
uniform vec3 fogLimits;
uniform vec4 fogColor;
out vec4 pixel;
void main() {
    vec4 surface = texture(atlas,uv)*color;
    if(surface.a < 0.1) discard;
    vec3 n = normalize(normal);
    vec2 lv = vec2(lightOverlay.x & 65535u,lightOverlay.x >> 16u);
    vec3 light = texture(lightmap,clamp(lv/256.0,vec2(0.5/16.0),vec2(15.5/16.0))).rgb;
    float shade = dot(n*n,vec3(0.6,n.y < 0.0 ? 0.5 : 1.0,0.8));
    vec3 v=relativePosition-eye;
    float distanceToEye=fogLimits.z>0.5 ? max(length(v.xz),abs(v.y)) : length(v);
    float opacity=smoothstep(fogLimits.x,fogLimits.y,distanceToEye)*fogColor.a;
    pixel=vec4(mix(surface.rgb*light*shade,fogColor.rgb,opacity),surface.a);
}
