#ifndef BELLBREAKER_SKY
#define BELLBREAKER_SKY
uniform sampler2D SkyTex;
uniform sampler2D NoiseTex;

vec3 toSky(vec3 d) {
    float c = cos(Sky.x), s = sin(Sky.x);
    return vec3(d.x * c + d.z * s, d.y, d.z * c - d.x * s);
}

vec3 skyColour(vec3 dir, float lod) {
    vec3 d = toSky(dir);
    vec2 uv = vec2(0.5 + atan(d.z, d.x) / 6.2831853, acos(clamp(d.y, -0.12, 1.0)) / 3.14159265 / 0.56);
    vec3 c = textureLod(SkyTex, uv, lod).rgb;
    c = c * c * c * 12.0;
    float up = sat(d.y * 1.6);
    c *= mix(1.0, 0.62, up);
    // Under cloud the colour goes first; blown sand turns everything the colour of itself.
    float grey = dot(c, vec3(0.3, 0.55, 0.15));
    c = mix(c, grey * vec3(0.24, 0.29, 0.40) + c * 0.10, Weather.x);
    c = mix(c, (grey * 0.7 + 0.12) * vec3(1.30, 0.80, 0.44), Weather.z * mix(0.85, 0.45, up));
    c += Sky.y * vec3(0.5, 0.55, 0.9) * (0.25 + up) * (0.3 + 1.4 * textureLod(NoiseTex, d.xz * 0.35, 0.0).r);
    return c;
}

const vec3 SH[9] = vec3[9](
    vec3(1.2447, 1.0468, 1.2145), vec3(0.3433, 0.3397, 0.4875), vec3(0.2505, 0.2019, 0.2026),
    vec3(0.6292, 0.4348, 0.3259), vec3(0.0529, 0.0440, 0.0461), vec3(0.0160, 0.0168, 0.0247),
    vec3(-0.0534, -0.0350, -0.0283), vec3(0.1159, 0.0885, 0.0723), vec3(0.1985, 0.1205, 0.0569));

vec3 ambient(vec3 normal) {
    vec3 n = toSky(normal);
    vec3 c = SH[0] * 0.282095 + SH[1] * 0.488603 * n.y + SH[2] * 0.488603 * n.z + SH[3] * 0.488603 * n.x
        + SH[4] * 1.092548 * n.x * n.y + SH[5] * 1.092548 * n.y * n.z + SH[6] * 0.315392 * (3.0 * n.z * n.z - 1.0)
        + SH[7] * 1.092548 * n.x * n.z + SH[8] * 0.546274 * (n.x * n.x - n.y * n.y);
    c = c * Tint.w + dot(c, vec3(0.3, 0.55, 0.15)) * Tint.rgb;
    return max(c, 0.0) * Sky.z + Sky.y * vec3(0.35, 0.4, 0.7) * (0.4 + 0.6 * max(n.y, 0.0));
}

const vec3 SUN_COLOUR = vec3(1.0, 0.50, 0.23);

/** Inside the storm: rags of cloud rushing up past the viewer, lit from within by lightning. */
float storm() { return smoothstep(0.018, 0.055, Sky.w); }
vec3 stormColour(vec3 dir) {
    float a = atan(dir.z, dir.x) / 6.2831853, y = dir.y / (0.25 + length(dir.xz));
    float n = textureLod(NoiseTex, vec2(a * 2.0, y * 0.22 + TIME * -0.55), 0.0).r * 0.6 + textureLod(NoiseTex, vec2(a * 5.0 + 0.3, y * 0.5 + TIME * -1.3), 0.0).g * 0.4;
    float cells = textureLod(NoiseTex, vec2(a * 3.0 + 0.7, y * 0.3 + TIME * -0.25), 0.0).b;
    vec3 c = mix(vec3(0.018, 0.024, 0.045), vec3(0.13, 0.12, 0.19), n * n * 1.6) * (0.75 + 0.5 * dir.y);
    c += vec3(0.5, 0.24, 0.12) * pow(sat(dot(dir, Hole.xyz)), 5.0) * 0.5 * n;
    return c + Sky.y * vec3(0.75, 0.85, 1.5) * (0.25 + 2.6 * pow(n, 3.0) + 1.5 * smoothstep(0.55, 0.9, cells));
}

// Broken cloud drifting over: great slow patches of light and shade on the ground.
float cloudShade(vec3 p) {
    float n = textureLod(NoiseTex, (p.xz + Sun.xz * (100.0 - p.y)) * 0.0031 + TIME * vec2(0.0042, 0.0016), 1.0).r;
    return mix(0.42, 1.0, smoothstep(0.34, 0.56, n));
}

// Air between the eye and a point: light scattered in, and how much of the point survives. Smooth enough to work out per vertex.
vec4 air(vec3 pos) {
    vec3 v = pos - Cam.xyz;
    float d = length(v);
    float inStorm = storm();
    if (inStorm > 0.0) {
        float k = (1.0 - exp(-d * 0.03)) * inStorm;
        return vec4(stormColour(v / max(d, 1e-3)) * k, 1.0 - k);
    }
    vec3 dir = v / max(d, 1e-3);
    float avgY = max(0.0, (pos.y + Cam.y) * 0.5 - 60.0);
    float haze = max(d - 9.0, 0.0) * Sky.w * exp(-avgY * 0.018);
    float mistN = textureLod(NoiseTex, pos.xz * 0.006 + TIME * vec2(0.004, 0.0015), 0.0).r;
    float mist = sat((72.0 - pos.y) / 12.0) * mistN * mistN * clamp(d - 14.0, 0.0, 150.0) * 0.0056;
    haze += d * 0.0012 * sat((Cam.y - 220.0) / 200.0); // from the air
    float f = 1.0 - exp(-haze - mist);
    vec3 fogDir = normalize(vec3(dir.x, max(dir.y, 0.0) * 0.5 + 0.035, dir.z));
    vec3 fog = skyColour(fogDir, 6.0) * 0.72;
    fog = mix(fog, dot(fog, vec3(0.3, 0.55, 0.15)) * vec3(1.22, 0.92, 0.86), 0.55);
    float toSun = max(dot(dir, normalize(vec3(Sun.x, 0.06, Sun.z))), 0.0);
    // Cool in the shade, warm toward the light.
    fog *= mix(vec3(0.70, 0.80, 1.04), vec3(1.12, 0.98, 0.86), smoothstep(0.05, 0.8, toSun));
    fog *= mix(1.0, 0.3, sat(-dir.y * 2.2)); // looking down, away from the bright horizon
    fog += SUN_COLOUR * (0.55 * pow(toSun, 6.0) + 0.9 * pow(toSun, 40.0)) * Sun.w * 0.16;
    f = sat(f);
    return vec4(fog * f, 1.0 - f);
}
#endif
