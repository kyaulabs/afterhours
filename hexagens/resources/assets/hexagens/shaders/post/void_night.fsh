#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D SceneSampler;
uniform sampler2D DepthSampler;
layout(std140) uniform HexagensSkyView {
    mat4 ClipToSky;
    vec4 Phase;
};
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

float hash(vec3 cell) {
    cell = fract(cell * vec3(0.1031, 0.1030, 0.0973));
    cell += dot(cell, cell.yzx + 33.33);
    return fract((cell.x + cell.y) * cell.z);
}

vec3 stars(vec3 ray) {
    // Project onto the dominant cube face. A star's seed is fixed in the sky.
    vec3 a = abs(ray);
    vec2 face;
    float id;
    if (a.x >= a.y && a.x >= a.z) {
        face = ray.yz / a.x;
        id = sign(ray.x);
    } else if (a.y >= a.z) {
        face = ray.zx / a.y;
        id = 2.0 * sign(ray.y);
    } else {
        face = ray.xy / a.z;
        id = 3.0 * sign(ray.z);
    }
    vec2 grid = (face + 1.0) * 70.0;
    vec3 cell = vec3(floor(grid), id);
    float seed = hash(cell);
    if (seed < 0.92) return vec3(0.0);
    vec2 center = 0.18 + 0.64 * vec2(hash(cell + 13.1), hash(cell + 29.7));
    float radius = mix(0.032, 0.093, hash(cell + 51.2));
    float distanceToStar = length(fract(grid) - center);
    float light = 1.0 - smoothstep(radius * 0.28, radius * 1.7, distanceToStar);
    float hue = hash(cell + 73.5);
    vec3 tint = hue < 0.25 ? vec3(0.52, 0.90, 1.0) :
                hue < 0.50 ? vec3(0.78, 0.64, 1.0) :
                hue < 0.75 ? vec3(1.0, 0.80, 0.46) : vec3(1.0);
    return tint * light * mix(0.5, 1.0, hash(cell + 8.3));
}

// Smooth noise around a closed circle. Both ends of the azimuth share the same knot.
float skyline(float turn, float knots, float seed) {
    float x = fract(turn) * knots;
    float i = floor(x);
    float f = fract(x);
    return mix(hash(vec3(i, seed, 5.7)), hash(vec3(mod(i + 1.0, knots), seed, 5.7)),
               f * f * (3.0 - 2.0 * f));
}

vec3 aurora(vec3 ray) {
    if (ray.y < -0.20 || ray.y > 0.46) return vec3(0.0);
    float turn = atan(ray.z, ray.x) / 6.2831853;
    float t = Phase.x;
    float drift = 0.008 * sin(t);
    float sweep = skyline(turn - drift, 5.0, 67.8);
    float bank = skyline(turn + drift, 9.0, 21.3);
    float bend = turn + 0.075 * (sweep - 0.5) + 0.044 * (bank - 0.5);
    float fold = skyline(bend - drift, 19.0, 41.7);
    float rim = 0.10 + (0.055 + 0.083 * sweep) * sin(12.566371 * bend + 0.5)
              + 0.14 * (sweep - 0.5) + 0.084 * (bank - 0.5) + 0.064 * (fold - 0.5);
    float height = ray.y - rim;
    if (height < -0.030 || height > 0.12) return vec3(0.0);

    // Some folds show their broad face, others turn almost edge-on.
    float bunch = skyline(bend + 0.008 * fold, 31.0, 83.2);
    float width = mix(0.011, 0.024, smoothstep(0.12, 0.85, 0.6 * fold + 0.4 * bunch));
    float ribbon = 1.0 - smoothstep(0.05, 1.0, abs(height) / width);
    float veil = smoothstep(-0.40, 0.55, sin(18.849556 * turn + 1.3)
                            + 0.9 * (bank - 0.5) + 0.46 * (bunch - 0.5));

    // Narrow filaments lean with the folds and gather in irregular groups.
    float swept = bend + height * (bank - 0.45) * 0.16 + 0.002 * sin(t);
    float filament = skyline(swept, 157.0, 12.4) * skyline(swept, 63.0, 38.1);
    float reach = 0.030 + 0.052 * bunch + 0.028 * fold;
    float curtain = smoothstep(-0.002, 0.010, height) * (1.0 - smoothstep(0.012, reach, height));
    float spill = 1.0 - smoothstep(0.0, 0.011, abs(height - (width + 0.017 * fold)));
    float split = smoothstep(0.45, 0.85, bunch) * smoothstep(0.3, 0.8, bank);
    return veil * (ribbon * mix(vec3(0.18, 0.060, 0.29), vec3(0.34, 0.16, 0.47), bunch)
                 + curtain * (0.16 + 1.12 * filament) * vec3(0.26, 0.10, 0.43)
                 + spill * split * vec3(0.13, 0.054, 0.23));
}

void main() {
    float depth = texture(DepthSampler, texCoord).r;
    if (depth > 0.000001 && depth < 0.999999) {
        fragColor = texture(SceneSampler, texCoord);
        return;
    }
    vec4 world = ClipToSky * vec4(2.0 * texCoord - 1.0, 0.5, 1.0);
    vec3 ray = normalize(world.xyz / world.w);
    fragColor = vec4(stars(ray) + aurora(ray), 1.0);
}
