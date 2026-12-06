precision mediump float;
varying mediump vec2 vUv;
uniform float uPhase;

float ribbon(vec2 p, float center, float phase, float w) {
    float x = p.x;
    float curve = center + 0.107 * sin(5.4 * x + phase)
        + 0.039 * sin(12.0 * x - phase * 2.0);
    float d = p.y - curve;
    // A crisp hem and a broad glow above it give the curtains their shape.
    float falloff = d > 0.0 ? w : w * 0.31;
    float glow = exp2(-abs(d) / falloff);
    float fold = sin(27.0 * x + 3.5 * sin(6.7 * x + phase) - phase);
    float grain = sin(91.0 * x + phase * 3.0) * sin(53.0 * x - phase);
    return glow * (0.58 + 0.23 * fold + 0.10 * grain);
}

void main() {
    vec2 p = vUv;
    vec3 sky = mix(vec3(0.003, 0.006, 0.017), vec3(0.013, 0.028, 0.054),
                   smoothstep(0.0, 0.85, p.y));
    vec2 grid = p * vec2(119.0, 69.0);
    vec2 cell = floor(grid);
    float seed = fract(sin(dot(mod(cell, 47.0), vec2(12.9898, 7.233))) * 95.37);
    vec2 point = fract(grid) - vec2(0.16 + 0.66 * seed, 0.21 + 0.61 * fract(seed * 13.7));
    float star = (1.0 - smoothstep(0.012, 0.22, length(point))) * step(0.955, seed);
    sky += star * vec3(0.32, 0.42, 0.55) * smoothstep(0.15, 0.72, p.y);

    float a = ribbon(p, 0.50, uPhase, 0.075);
    float b = ribbon(p, 0.64, -uPhase + 2.1, 0.060);
    float c = ribbon(p, 0.71, uPhase + 3.3, 0.093);
    float edgeFade = smoothstep(0.0, 0.16, p.x) * (1.0 - smoothstep(0.83, 1.0, p.x));
    vec3 glow = a * mix(vec3(0.017, 0.35, 0.14), vec3(0.020, 0.24, 0.26), p.x)
              + b * vec3(0.012, 0.21, 0.20)
              + c * vec3(0.093, 0.025, 0.15);
    sky += glow * (0.52 + 0.48 * edgeFade);

    float ridgeline = 0.095 + 0.021 * sin(17.0 * p.x) + 0.016 * sin(38.0 * p.x + 0.8);
    sky *= mix(0.18, 1.0, smoothstep(ridgeline - 0.012, ridgeline + 0.016, p.y));
    gl_FragColor = vec4(sky, 1.0);
}
