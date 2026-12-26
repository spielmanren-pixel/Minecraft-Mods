#version 330
#extension GL_ARB_separate_shader_objects : require

#include <singularity:frame.glsl>
// Builds a sharp full-size picture out of the last few smaller ones, each drawn a fraction of a pixel apart.
uniform sampler2D SceneTex;
uniform sampler2D DepthTex;
uniform sampler2D HistoryTex;
layout(location = 0) in vec2 vUv;
layout(location = 0) out vec4 fragColor;

vec3 squash(vec3 c) { // bright things must not drown the rest; then luma and two chromas
    c *= 1.0 / (1.0 + max(c.r, max(c.g, c.b)));
    float o = c.r - c.b, t = c.b + o * 0.5, g = c.g - t;
    return vec3(t + g * 0.5, o, g);
}
vec3 expand(vec3 y) {
    float t = y.x - y.z * 0.5, b = t - y.y * 0.5;
    vec3 c = max(vec3(b + y.y, y.z + t, b), 0.0);
    return c / max(1.0 - max(c.r, max(c.g, c.b)), 0.004);
}

vec3 history(vec2 uv) { // Catmull-Rom in five taps
    vec2 p = uv * Target.xy, c = floor(p - 0.5) + 0.5, f = p - c;
    vec2 w0 = f * (-0.5 + f * (1.0 - 0.5 * f)), w1 = 1.0 + f * f * (-2.5 + 1.5 * f), w2 = f * (0.5 + f * (2.0 - 1.5 * f)), w3 = f * f * (-0.5 + 0.5 * f);
    vec2 w12 = w1 + w2, t0 = (c - 1.0) * Target.zw, t3 = (c + 2.0) * Target.zw, t12 = (c + w2 / w12) * Target.zw;
    vec4 s = vec4(textureLod(HistoryTex, vec2(t12.x, t0.y), 0.0).rgb, 1.0) * w12.x * w0.y
        + vec4(textureLod(HistoryTex, vec2(t0.x, t12.y), 0.0).rgb, 1.0) * w0.x * w12.y
        + vec4(textureLod(HistoryTex, t12, 0.0).rgb, 1.0) * w12.x * w12.y
        + vec4(textureLod(HistoryTex, vec2(t3.x, t12.y), 0.0).rgb, 1.0) * w3.x * w12.y
        + vec4(textureLod(HistoryTex, vec2(t12.x, t3.y), 0.0).rgb, 1.0) * w12.x * w3.y;
    return max(s.rgb / s.a, 0.0);
}

void main() {
    vec2 at = (vUv + Jitter.xy) * Screen.xy, mid = floor(at) + 0.5, f = mid - at, px = 1.0 / Screen.xy, c0 = mid * px;
    vec3 wx = exp(-2.6 * (f.x + vec3(-1.0, 0.0, 1.0)) * (f.x + vec3(-1.0, 0.0, 1.0)));
    vec3 wy = exp(-2.6 * (f.y + vec3(-1.0, 0.0, 1.0)) * (f.y + vec3(-1.0, 0.0, 1.0)));
    vec3 now = vec3(0.0), m1 = vec3(0.0), m2 = vec3(0.0), c;
#define TAP(X, Y) c = squash(textureLodOffset(SceneTex, c0, 0.0, ivec2(X, Y)).rgb); now += c * (wx[X + 1] * wy[Y + 1]); m1 += c; m2 += c * c;
    TAP(-1, -1) TAP(0, -1) TAP(1, -1)
    TAP(-1, 0) TAP(0, 0) TAP(1, 0)
    TAP(-1, 1) TAP(0, 1) TAP(1, 1)
    float weight = (wx.x + wx.y + wx.z) * (wy.x + wy.y + wy.z), sharpest = wx.y * wy.y;
    // Follow whichever neighbour is closest, so edges move with the thing in front.
    vec3 near = vec3(c0, textureLod(DepthTex, c0, 0.0).r);
    vec2 d = px * vec2(1.0, -1.0);
    vec3 e;
    e = vec3(c0 + d.xx, 0.0); e.z = textureLod(DepthTex, e.xy, 0.0).r; near = e.z > near.z ? e : near;
    e = vec3(c0 + d.xy, 0.0); e.z = textureLod(DepthTex, e.xy, 0.0).r; near = e.z > near.z ? e : near;
    e = vec3(c0 - d.xx, 0.0); e.z = textureLod(DepthTex, e.xy, 0.0).r; near = e.z > near.z ? e : near;
    e = vec3(c0 - d.xy, 0.0); e.z = textureLod(DepthTex, e.xy, 0.0).r; near = e.z > near.z ? e : near;
    vec2 uv = near.xy;
    float depth = near.z;
    now /= weight;
    vec4 world = InvViewProj * vec4(uv * 2.0 - 1.0, Jitter.w > 0.5 ? depth : depth * 2.0 - 1.0, 1.0);
    world.xyz /= world.w;
    vec3 off = world.xyz - Body.xyz;
    if (Body.w > 0.5 && dot(off.xz, off.xz) < 1.9 && off.y > 0.06 && off.y < 2.4) world.xyz -= BodyMove.xyz;
    vec4 before = PrevViewProj * vec4(world.xyz, 1.0);
    vec2 motion = uv - Jitter.xy - (before.xy / before.w * 0.5 + 0.5);
    vec2 old = vUv - motion;
    vec3 result = now;
    if (Jitter.z < 0.5 && before.w > 0.0 && all(greaterThan(old, vec2(0.0))) && all(lessThan(old, vec2(1.0)))) {
        vec3 h = squash(history(old));
        m1 /= 9.0;
        vec3 spread = sqrt(max(m2 / 9.0 - m1 * m1, 0.0)) * 1.25 + 0.0015;
        vec3 v = h - m1, r = abs(v / spread);
        float over = max(r.x, max(r.y, r.z));
        if (over > 1.0) h = m1 + v / over;
        float speed = length(motion * Target.xy);
        // Things that move by themselves have no history worth keeping.
        float lost = smoothstep(1.3, 3.5, over) * 0.45;
        result = mix(h, now, clamp(max(0.025 + 0.12 * sharpest * sharpest + 0.004 * min(speed, 20.0), lost), 0.0, 1.0));
    }
    fragColor = vec4(expand(result), 1.0);
}
