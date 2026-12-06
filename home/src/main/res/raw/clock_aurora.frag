precision mediump float;
varying mediump vec2 vUv;
uniform float uPhase;

// A receding curtain: the folds get narrower toward the right-hand horizon.
// A narrow hem, a wide halo and vertical rays share the same projected spine.
vec3 curtain(vec2 p, float height, float scale, float tilt, float phase,
             vec3 rimColor, vec3 crownColor) {
    float x = p.x;
    float perspective = mix(1.34, 0.46, x);
    float along = x * (0.70 + 0.62 * x);
    float drape = sin(6.7 * along + phase) + 0.31 * sin(14.5 * along - phase * 2.0);
    float hemY = height + tilt * (x - 0.5) + scale * 0.79 * perspective * drape;
    float y = (p.y - hemY) / (scale * perspective);
    float wave = 33.0 * along + 3.0 * sin(8.7 * along + phase) - phase;
    float fold = 0.5 + 0.5 * sin(wave);
    float thread = 0.5 + 0.5 * sin(3.0 * wave + 1.8 * sin(12.0 * along - phase));
    float texture = 0.26 + fold * fold * 0.58 + 0.16 * thread;
    float positive = max(0.0, y);
    float edge = exp2(-abs(y) * 21.0);
    float halo = exp2(-abs(y) * 4.2);
    float rays = exp2(-positive * 1.6) * smoothstep(-0.02, 0.14, y);
    float strength = (1.0 - 0.55 * x)
        * smoothstep(-0.05, 0.16, x) * (1.0 - smoothstep(0.82, 1.04, x));
    vec3 silk = mix(rimColor, crownColor, smoothstep(0.05, 1.75, positive));
    return strength * (rimColor * (0.96 * edge * texture + 0.17 * halo)
                       + silk * rays * (0.19 + 0.48 * texture));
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

    vec3 farCurtain = curtain(p, 0.48, 0.057, -0.12, -uPhase + 2.8,
                             vec3(0.42, 0.17, 0.99), vec3(0.99, 0.18, 0.49));
    vec3 midCurtain = curtain(p, 0.60, 0.084, -0.24, uPhase + 1.45,
                             vec3(0.04, 0.72, 0.86), vec3(0.36, 0.20, 0.88));
    vec3 nearCurtain = curtain(p, 0.73, 0.125, -0.39, uPhase,
                              vec3(0.19, 0.98, 0.61), vec3(0.13, 0.49, 0.95));
    float clockShade = 1.0 - 0.22 * exp2(-15.0 * dot(p - vec2(0.51, 0.45), p - vec2(0.51, 0.45)));
    sky += (farCurtain * 0.73 + midCurtain * 0.82 + nearCurtain) * clockShade;

    // Two silhouettes anchor the perspective without bringing detail behind the clock.
    float distant = 0.126 + 0.025 * sin(13.0 * x + 1.7)
        + 0.021 * abs(sin(29.0 * x)) + 0.011 * abs(sin(73.0 * x + 0.6));
    float foreground = 0.083 + 0.034 * sin(9.0 * x + 0.5)
        + 0.018 * abs(sin(25.0 * x + 1.2)) + 0.008 * abs(sin(88.0 * x));
    sky = mix(vec3(0.010, 0.020, 0.039), sky, smoothstep(distant - 0.002, distant + 0.003, p.y));
    sky = mix(vec3(0.004, 0.007, 0.014), sky, smoothstep(foreground - 0.002, foreground + 0.003, p.y));
    gl_FragColor = vec4(sky, 1.0);
}
