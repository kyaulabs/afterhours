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

vec3 curtainFace(float height, float width, float fibers, float facing) {
    float v = height / width;
    if (v < -0.18 || v > 1.0) return vec3(0.0);
    float base = smoothstep(-0.18, 0.05, v);
    float face = base * (1.0 - smoothstep(0.16, 1.0, v));
    float lip = 1.0 - smoothstep(0.0, 0.25, abs(v - 0.08));
    vec3 purple = mix(vec3(0.40, 0.12, 0.61), vec3(0.67, 0.29, 0.87), facing);
    return purple * face * (0.36 + 0.64 * fibers)
         + lip * vec3(0.23, 0.12, 0.29) * (0.56 + 0.44 * fibers);
}

vec3 aurora(vec3 ray) {
    if (ray.y < -0.38 || ray.y > 0.55) return vec3(0.0);
    float turn = atan(ray.z, ray.x) / 6.2831853;
    float t = Phase.x;
    float drift = 0.008 * sin(t);
    float sweep = skyline(turn - drift, 5.0, 67.8);
    float bank = skyline(turn + drift, 9.0, 21.3);
    float bend = turn + 0.075 * (sweep - 0.5) + 0.044 * (bank - 0.5);
    float fold = skyline(bend - drift, 19.0, 41.7);
    // ray.y == 0 is the world horizon; the same fold travels through it in both directions.
    float pleat = sin(31.41593 * bend + 4.2 * bank + 1.2 * sin(18.84956 * turn - t));
    float rim = (0.115 + 0.060 * sweep) * sin(12.566371 * bend + 0.5)
              + 0.12 * (sweep - 0.5) + 0.075 * (bank - 0.5)
              + (0.033 + 0.066 * fold) * atan(3.0 * pleat) - 0.032;
    float height = ray.y - rim;
    if (height < -0.035 || height > 0.245) return vec3(0.0);

    // Some folds show their broad face, others turn almost edge-on.
    float bunch = skyline(bend + 0.008 * fold, 31.0, 83.2);
    float facing = smoothstep(0.12, 0.85, 0.55 * fold + 0.45 * bunch);
    float width = mix(0.068, 0.158, facing);
    float veil = smoothstep(-1.02, 0.24, sin(18.849556 * turn + 1.3)
                            + 0.9 * (bank - 0.5) + 0.46 * (bunch - 0.5));

    // Narrow filaments lean with the folds and gather in irregular groups.
    float swept = bend + height * (bank - 0.45) * 0.22 + 0.002 * sin(t);
    float filament = 0.6 * skyline(swept, 227.0, 12.4) + 0.4 * skyline(swept, 73.0, 38.1);
    vec3 front = curtainFace(height, width * (0.76 + 0.42 * filament), filament, facing);

    // The returning side starts within the first face and peels away as a fold opens.
    float opening = smoothstep(-0.12, 0.74, pleat + 0.48 * (bank - 0.5));
    float returnEdge = width * (0.15 + 0.66 * opening);
    float backFibers = skyline(swept - 0.009 * opening, 139.0, 46.8);
    vec3 back = curtainFace(height - returnEdge, width * 0.74, backFibers, 0.25);
    return veil * (front + back * opening * 0.57);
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
