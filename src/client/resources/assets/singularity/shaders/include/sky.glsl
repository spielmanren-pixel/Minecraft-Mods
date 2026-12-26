#ifndef SINGULARITY_SKY
#define SINGULARITY_SKY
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
    c += Sky.y * vec3(0.5, 0.55, 0.9) * (0.25 + up) * (0.3 + 1.4 * texture(NoiseTex, d.xz * 0.35).r);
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
    return max(c, 0.0) * Sky.z + Sky.y * vec3(0.35, 0.4, 0.7) * (0.4 + 0.6 * max(n.y, 0.0));
}

const vec3 SUN_COLOUR = vec3(1.0, 0.50, 0.23);

vec3 fogged(vec3 colour, vec3 pos) {
    vec3 v = pos - Cam.xyz;
    float d = length(v);
    vec3 dir = v / max(d, 1e-3);
    float avgY = max(0.0, (pos.y + Cam.y) * 0.5 - 60.0);
    float haze = d * Sky.w * exp(-avgY * 0.011);
    float mistN = texture(NoiseTex, pos.xz * 0.006 + TIME * vec2(0.004, 0.0015)).r;
    float mist = sat((72.0 - pos.y) / 12.0) * mistN * mistN * min(d, 160.0) * 0.0075;
    float f = 1.0 - exp(-haze - mist);
    vec3 fogDir = normalize(vec3(dir.x, max(dir.y, 0.0) * 0.5 + 0.035, dir.z));
    vec3 fog = skyColour(fogDir, 5.0) * 0.72;
    float toSun = max(dot(dir, normalize(vec3(Sun.x, 0.06, Sun.z))), 0.0);
    fog += SUN_COLOUR * (0.55 * pow(toSun, 6.0) + 0.9 * pow(toSun, 40.0)) * Sun.w * 0.16;
    return mix(colour, fog, sat(f));
}
#endif
