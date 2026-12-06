precision mediump float;
varying mediump vec2 vUv;
uniform float uPhase;

// Project the curtain from a shared vanishing point toward one side of the camera.
vec3 curtain(vec2 p, float side, float pitch, float height, float phase,
             vec3 rimColor, vec3 crownColor) {
    float along = (p.x - 0.72) * side;
    float depth = clamp(along + 0.035, 0.0, 0.82);
    float scale = 0.012 + depth * 0.095 + depth * depth * 0.26;
    float path = depth / (0.32 + depth);
    float bend = sin(15.0 * path + phase) + 0.38 * sin(31.0 * path - phase * 2.0);
    float hemY = height + pitch * depth + scale * 0.65 * bend;
    float offset = (p.y - hemY) / scale;
    float foldPhase = 82.0 * path + 3.2 * sin(11.0 * path + phase) - phase;
    float fold = 0.5 + 0.5 * sin(foldPhase);
    float thread = 0.5 + 0.5 * sin(foldPhase * 3.0 - 0.8 * sin(17.0 * path));
    float texture = 0.25 + 0.67 * fold * fold + 0.14 * thread;

    float positive = max(0.0, offset);
    float lineWidth = max(0.20, min(1.0, scale * 62.0));
    float hem = exp2(-abs(offset) * (15.0 * lineWidth));
    float glow = exp2(-abs(offset) * 3.2);
    float rays = exp2(-positive * 1.13) * smoothstep(-0.02, 0.23, offset);
    vec3 silk = mix(rimColor, crownColor, smoothstep(0.04, 1.5, positive));
    float distanceFade = smoothstep(-0.04, 0.13, along) * mix(0.33, 1.0, path);
    return distanceFade * (rimColor * (0.98 * hem * texture + 0.20 * glow)
                           + silk * rays * (0.18 + 0.53 * texture));
}

void main() {
    vec2 p = vUv;
    float x = p.x;
    float horizon = exp2(-abs(p.y - 0.17) * 7.0);
    vec3 sky = vec3(0.004, 0.009, 0.024) + vec3(0.016, 0.032, 0.069) * horizon;
    vec2 grid = p * vec2(108.0, 61.0);
    vec2 cell = floor(grid);
    float seed = fract(sin(dot(mod(cell, 47.0), vec2(12.9898, 7.233))) * 95.37);
    vec2 dotOffset = fract(grid) - vec2(0.18 + 0.63 * seed, 0.21 + 0.57 * fract(seed * 13.7));
    float star = (1.0 - smoothstep(0.015, 0.21, length(dotOffset))) * step(0.955, seed);
    sky += star * vec3(0.30, 0.40, 0.55) * smoothstep(0.17, 0.61, p.y);

    vec3 farCurtain = curtain(p, -1.0, 0.43, 0.246, -uPhase + 2.8,
                             vec3(0.48, 0.18, 0.98), vec3(0.98, 0.24, 0.52));
    vec3 bentCurtain = curtain(p, 1.0, 1.35, 0.27, uPhase + 1.4,
                              vec3(0.09, 0.71, 0.91), vec3(0.53, 0.24, 0.96));
    vec3 overhead = curtain(p, -1.0, 1.23, 0.32, uPhase,
                            vec3(0.16, 0.98, 0.57), vec3(0.09, 0.52, 0.95));
    vec3 reflected = curtain(p, -1.0, 0.80, 0.27, -uPhase + 0.2,
                             vec3(0.13, 0.63, 0.92), vec3(0.63, 0.22, 0.92));
    vec2 clockOffset = p - vec2(0.50, 0.45);
    float clockShade = 1.0 - 0.22 * exp2(-15.0 * dot(clockOffset, clockOffset));
    sky += (farCurtain * 0.67 + bentCurtain * 0.73 + overhead + reflected * 0.64) * clockShade;
    sky += vec3(0.017, 0.041, 0.061) * exp2(-17.0 * distance(p, vec2(0.72, 0.23)));

    // Two silhouettes anchor the perspective without bringing detail behind the clock.
    float distant = 0.126 + 0.025 * sin(13.0 * x + 1.7)
        + 0.021 * abs(sin(29.0 * x)) + 0.011 * abs(sin(73.0 * x + 0.6));
    float foreground = 0.065 + 0.066 * exp2(-5.3 * x) + 0.018 * sin(9.0 * x + 0.5)
        + 0.018 * abs(sin(25.0 * x + 1.2)) + 0.008 * abs(sin(88.0 * x));
    sky = mix(vec3(0.010, 0.020, 0.039), sky, smoothstep(distant - 0.002, distant + 0.003, p.y));
    sky = mix(vec3(0.004, 0.007, 0.014), sky, smoothstep(foreground - 0.002, foreground + 0.003, p.y));
    gl_FragColor = vec4(sky, 1.0);
}
