#ifndef SINGULARITY_FRAME
#define SINGULARITY_FRAME
layout(std140) uniform Frame {
    mat4 ViewProj;
    mat4 InvViewProj;
    vec4 Cam;        // xyz, world time
    vec4 Sun;        // direction, intensity
    vec4 Sky;        // yaw, lightning flash, ambient, fog density
    vec4 Hole;       // direction, distance in horizon radii (0 = hidden)
    vec4 HoleUp;     // disc normal, brightness
    vec4 Screen;     // width, height, unused, exposure
    vec4 Grade;      // fade to black, letterbox, saturation, white out
    vec4 Grade2;     // slow time, aberration, speed blur, sharpen
    vec4 SunScreen;  // uv, visibility, aspect
    vec4 Lens[4];    // uv, radius, strength
    vec4 Occ[12];    // sphere occluders
    vec4 Light[8];   // xyz, radius
    vec4 LightCol[8];
    vec4 Shock[2];   // xyz, radius
};
#define TIME Cam.w

float sat(float x) { return clamp(x, 0.0, 1.0); }
float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}
#endif
