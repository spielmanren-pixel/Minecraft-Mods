#ifndef BELLBREAKER_FRAME
#define BELLBREAKER_FRAME
layout(std140) uniform Frame {
    mat4 ViewProj;
    mat4 InvViewProj;
    mat4 PrevViewProj;
    mat4 ShadowNear; // straight to texture space
    mat4 ShadowFar;
    vec4 Cam;        // xyz, world time
    vec4 Sun;        // direction, intensity
    vec4 Sky;        // yaw, lightning flash, ambient, fog density
    vec4 Tint;       // colour of the shade under that sky, how much of the clear one is left
    vec4 Weather;    // dark sky, wet ground, sand in the air
    vec4 Hole;       // direction, distance in horizon radii (0 = hidden)
    vec4 HoleUp;     // disc normal, brightness
    vec4 Screen;     // width, height, texture gradient scale, exposure
    vec4 Target;     // width, height, 1 / width, 1 / height of the finished picture
    vec4 Jitter;     // uv offset of this frame's samples, 1 = no history, near / far depth layout
    vec4 Grade;      // fade to black, letterbox, saturation, white out
    vec4 Grade2;     // slow time, aberration, speed blur, hurt
    vec4 SunScreen;  // uv, visibility, aspect
    vec4 Body;       // the player: xyz, 1 when shown
    vec4 BodyMove;   // how far they moved since the last frame
    vec4 Count;      // occluders, lights, shocks, far shadow in use
    vec4 Lens[4];    // uv, radius, strength
    vec4 Occ[8];     // sphere occluders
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
// Evenly spread over neighbouring pixels and frames, so the temporal filter can average it away.
float dither(vec2 p) {
    return fract(52.9829189 * fract(dot(p + 5.588238 * fract(TIME * 7.31) * 64.0, vec2(0.06711056, 0.00583715))));
}
#endif
