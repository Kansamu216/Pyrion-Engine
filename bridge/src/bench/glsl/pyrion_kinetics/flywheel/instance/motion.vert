// Initial orientation and tooth phase are combined once per upload.
vec3 pyrionRotate(vec4 q, vec3 v) {
    return v + 2.0 * cross(q.xyz, cross(q.xyz,v) + q.w*v);
}
void flw_instanceVertex(in FlwInstance item) {
    vec4 rest = normalize(item.restPose);
    float halfSpin = radians(0.5 * item.pivotRate.w * flw_renderSeconds);
    vec3 a = item.spinAxis.xyz * sin(halfSpin);
    float b = cos(halfSpin);
    vec4 q = vec4(b*rest.xyz + rest.w*a + cross(a,rest.xyz), b*rest.w - dot(a,rest.xyz));
    flw_vertexPos.xyz = item.pivotRate.xyz + pyrionRotate(q, flw_vertexPos.xyz - vec3(0.5));
    flw_vertexNormal = pyrionRotate(q, flw_vertexNormal);
    flw_vertexLight = max(flw_vertexLight, vec2(item.pLight) * (1.0/256.0));
    flw_vertexOverlay = ivec2(item.pOverlay);
    flw_vertexColor *= item.tint;
}
