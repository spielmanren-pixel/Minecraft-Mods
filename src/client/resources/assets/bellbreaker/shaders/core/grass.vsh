#version 330
#extension GL_ARB_separate_shader_objects : require

#include <bellbreaker:frame.glsl>
#include <bellbreaker:sky.glsl>
#include <bellbreaker:light.glsl>
layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Normal;
layout(location = 2) in vec4 Baked;
layout(location = 3) in vec4 Tuft;     // xyz, scale
layout(location = 4) in vec4 TuftB;    // yaw, occlusion, sun, dry
layout(location = 0) out vec3 vLit;
layout(location = 1) out vec4 vAir;
void main() {
    float c = cos(TuftB.x), s = sin(TuftB.x), h = Position.y;
    float d = distance(Tuft.xyz, Cam.xyz);
    vec3 n = normalize(vec3(Normal.x * c - Normal.z * s, Normal.y, Normal.x * s + Normal.z * c));
#ifdef PEBBLE
    float size = Tuft.w * smoothstep(46.0, 34.0, d);
    vec3 p = Tuft.xyz + vec3(Position.x * c - Position.z * s, h * 0.7, Position.x * s + Position.z * c) * size;
    float shade = TuftB.w * 0.7 + 0.45;
    vec3 alb = mix(vec3(0.17, 0.105, 0.07), vec3(0.115, 0.10, 0.092), step(0.62, fract(TuftB.w * 7.0))) * shade;
    float ao = TuftB.y * mix(0.35, 1.0, sat(h + 0.6));
    vec3 lit = alb * (ambient(n) * ao + SUN_COLOUR * Sun.w * TuftB.z * cloudShade(Tuft.xyz) * castShadow(p, n, 0.4) * max(dot(n, Sun.xyz), 0.0));
#else
    // Kind of plant: dry stalks, green blades and low scrub share one mesh at different proportions.
    float size = Tuft.w * smoothstep(78.0, 52.0, d), dry = TuftB.w;
    vec3 p = vec3(Position.x * c - Position.z * s, h, Position.x * s + Position.z * c) * size;
    p += Tuft.xyz;
    float gust = textureLod(NoiseTex, Tuft.xz * 0.011 - TIME * vec2(0.055, 0.012), 0.0).r;
    float flutter = sin(TIME * 4.0 + Tuft.x * 2.1 + Tuft.z * 1.7) * 0.05;
    vec2 bend = vec2(-0.85, -0.2) * (gust * gust * 0.8 + 0.08 + flutter);
    for (int i = 0; i < min(4, int(Count.x)); i++) {
        vec2 away = p.xz - Occ[i].xz;
        float r = length(vec3(away, (p.y - Occ[i].y) * 0.5));
        bend += away / max(r, 0.1) * smoothstep(1.3, 0.2, r) * 1.2;
    }
    for (int i = 0; i < int(Count.z); i++) {
        vec2 away = p.xz - Shock[i].xz;
        float r = length(away);
        bend += away / max(r, 0.1) * exp(-abs(r - Shock[i].w) * 0.35) * 1.6;
    }
    p.xz += bend * h * h * size;
    p.y -= dot(bend, bend) * h * h * size * 0.28;
    vec3 alb = mix(vec3(0.115, 0.135, 0.050), vec3(0.370, 0.270, 0.130), smoothstep(0.3, 0.7, dry)) * (0.75 + 0.6 * fract(dry * 13.0)) * mix(0.45, 1.25, h);
    float sun = TuftB.z * castShadow(p, vec3(0.0, 1.0, 0.0), 0.4) * cloudShade(Tuft.xyz), through = pow(max(dot(normalize(p - Cam.xyz), Sun.xyz), 0.0), 3.0);
    vec3 up = normalize(n * 0.6 + vec3(0.0, 1.2, 0.0));
    vec3 lit = alb * (ambient(up) * TuftB.y * mix(0.4, 1.0, h) * contact(p, up)
        + SUN_COLOUR * Sun.w * sun * (0.4 * max(dot(up, Sun.xyz), 0.0) + 0.2 + 1.3 * through * h));
#endif
    if (Count.y > 0.5) lit += pointLights(p, n, vec3(0.0, 1.0, 0.0), alb, 0.0);
    vLit = lit;
    vAir = air(p);
    gl_Position = ViewProj * vec4(p, 1.0);
}
