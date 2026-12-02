#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D SceneSampler;
uniform sampler2D DepthSampler;
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec4 scene = texture(SceneSampler, texCoord);
    float depth = texture(DepthSampler, texCoord).r;
    // Iris and vanilla can use different depth conventions. Geometry lies between the clear values.
    if (depth > 0.000001 && depth < 0.999999) {
        fragColor = scene;
        return;
    }
    vec3 rgb = scene.rgb;
    float violet = smoothstep(0.02, 0.16, min(rgb.b - rgb.g, rgb.r - rgb.g));
    // Keep bright star cores and neutrals. The broad low-contrast violet cloud sits in the midtones.
    float glow = violet * (1.0 - smoothstep(0.70, 0.98, max(rgb.r, rgb.b)));
    vec3 night = rgb * vec3(0.44, 0.58, 0.58);
    vec3 graded = mix(rgb, night, glow);
    // Complementary draws its own stars over the vanilla cube. Color the isolated points,
    // preserving their shapes and the shader pack's moving aurora.
    float light = max(rgb.r, max(rgb.g, rgb.b));
    if (light > 0.43) {
        vec2 pixel = 5.0 / vec2(textureSize(SceneSampler, 0));
        vec3 surround = 0.25 * (texture(SceneSampler, texCoord + vec2(pixel.x, 0)).rgb
                              + texture(SceneSampler, texCoord - vec2(pixel.x, 0)).rgb
                              + texture(SceneSampler, texCoord + vec2(0, pixel.y)).rgb
                              + texture(SceneSampler, texCoord - vec2(0, pixel.y)).rgb);
        float peak = max(0.0, light - max(surround.r, max(surround.g, surround.b)));
        vec3 tint = mix(vec3(0.77, 0.63, 1.0), vec3(0.57, 0.91, 1.0), smoothstep(0.13, 0.23, peak));
        tint = mix(tint, vec3(1.0, 0.83, 0.52), smoothstep(0.32, 0.44, peak));
        tint = mix(tint, vec3(1.0), smoothstep(0.54, 0.70, peak));
        graded = mix(graded, tint * light, smoothstep(0.045, 0.13, peak));
    }
    fragColor = vec4(graded, scene.a);
}
