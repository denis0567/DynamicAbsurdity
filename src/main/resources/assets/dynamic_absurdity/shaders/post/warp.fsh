#version 330

#moj_import <minecraft:globals.glsl>

uniform sampler2D InSampler;

in vec2 texCoord;

layout(std140) uniform WarpConfig {
    float Wave;
    float Hue;
    float Split;
    float Gray;
    float Breath;
};

out vec4 fragColor;

void main() {
    // GameTime: доля игровых суток, 1200 секунд на круг
    float t = GameTime * 1200.0;
    vec2 uv = texCoord;

    uv.x += sin(uv.y * 11.0 + t * 1.7) * 0.012 * Wave;
    uv.y += cos(uv.x * 9.0 + t * 1.3) * 0.010 * Wave;
    uv = (uv - 0.5) * (1.0 + sin(t * 1.1) * 0.025 * Breath) + 0.5;

    vec2 shift = vec2(cos(t * 0.9), sin(t * 0.7)) * 0.012 * Split;
    vec3 color = vec3(
        texture(InSampler, uv + shift).r,
        texture(InSampler, uv).g,
        texture(InSampler, uv - shift).b);

    // Медленный поворот цветового круга, без мигания
    float angle = (t * 0.6 + texCoord.x * 3.0) * step(0.001, Hue);
    vec3 axis = vec3(0.57735);
    vec3 turned = color * cos(angle) + cross(axis, color) * sin(angle) + axis * dot(axis, color) * (1.0 - cos(angle));
    color = mix(color, turned, Hue);

    color = mix(color, vec3(dot(color, vec3(0.3, 0.59, 0.11))), Gray);
    fragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
}
