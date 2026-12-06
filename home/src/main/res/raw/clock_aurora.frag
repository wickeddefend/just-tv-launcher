precision mediump float;
varying mediump vec2 vUv;
uniform float uPhase;

float hash(vec2 p) {
    return fract(sin(dot(mod(p, 43.0), vec2(12.9898, 7.233))) * 95.37);
}

// Projected curtain columns widen overhead; the lower end fades into the horizon haze.
vec3 curtain(vec2 p, float origin, float sweep, float bend, float phase, float strength) {
    float z = clamp((p.y - 0.19) * 1.24, 0.0, 1.0);
    float width = 0.011 + 0.067 * z * z + 0.019 * z;
    float fold = sin(p.y * 10.0 + phase) + 0.16 * sin(p.y * 21.0 - 2.0 * phase);
    float path = origin + sweep * z * z + bend * z * (1.0 - z) + width * 0.45 * fold;
    float across = (p.x - path) / width;
    float core = exp2(-2.2 * across * across);
    float halo = exp2(-0.88 * abs(across));
    float ray = 0.5 + 0.5 * sin(19.0 * across + 2.7 * sin(p.y * 13.0 + phase)
                                     + 1.4 * sin(7.5 * across - phase));
    float drift = 0.75 + 0.24 * sin(p.y * 12.0 - phase + 1.0 * across);
    float taper = smoothstep(0.20, 0.59, p.y) * strength;
    vec3 emerald = mix(vec3(0.22, 0.97, 0.47), vec3(0.12, 0.91, 0.62), z);
    vec3 veil = vec3(0.048, 0.47, 0.36);
    return taper * drift * (emerald * core * (0.61 + 0.075 * ray) + veil * halo * 0.81);
}

// A second projected sheet: narrow lit folds start at the same hem and
// dissolve at different heights. The x-coordinate stays coherent up each ray.
vec3 spectralFolds(vec2 p, float center, float hemY, float width, float height, float phase) {
    float rise = p.y - hemY;
    float x = p.x - center - rise * 0.13;
    float coord = x / width;
    float hem = 0.047 * sin(coord * 2.4 + phase) + 0.019 * sin(coord * 5.2 - phase);
    float y = (rise - hem) / height;
    float band = floor((coord + 1.0) * 14.0);
    float r = hash(vec2(band, 7.0));
    float period = fract((coord + 1.0) * 14.0);
    float stripe = 1.0 - smoothstep(0.03, 0.23 + r * 0.17, abs(period - (0.19 + r * 0.56)));
    float intensity = (0.10 + 0.90 * r * r) * (0.80 + 0.20 * sin(phase + r * 6.28));
    float taper = 1.0 - smoothstep(0.015, 0.42 + 0.65 * r, y);
    float edge = exp2(-13.0 * abs(y));
    float envelope = (1.0 - smoothstep(0.24, 1.0, abs(coord)));
    vec3 base = vec3(0.15, 0.80, 0.52);
    vec3 crown = mix(vec3(0.09, 0.36, 0.65), vec3(0.34, 0.20, 0.61), r);
    vec3 hue = mix(base, crown, smoothstep(0.06, 0.68, y));
    return envelope * (hue * stripe * smoothstep(-0.02, 0.07, y) * taper * intensity * 0.30
                      + base * edge * (0.13 + 0.08 * stripe)
                      + hue * exp2(-4.8 * abs(y)) * 0.048);
}

void main() {
    vec2 p = vUv;
    float x = p.x;
    float haze = exp2(-4.3 * abs(p.y - 0.23));
    vec3 sky = vec3(0.012, 0.033, 0.075) + vec3(0.010, 0.047, 0.065) * haze;
    vec2 starGrid = p * vec2(191.0, 108.0);
    float seed = hash(floor(starGrid));
    vec2 point = fract(starGrid) - vec2(0.2 + 0.58 * seed, 0.18 + 0.61 * fract(seed * 13.7));
    float star = (1.0 - smoothstep(0.025, 0.22, length(point))) * step(0.912, seed);
    sky += star * vec3(0.45, 0.57, 0.69) * smoothstep(0.32, 0.73, p.y);

    sky += curtain(p, 0.38, -0.22, -0.28,  uPhase, 1.00);
    sky += curtain(p, 0.45,  0.13, -0.05, -uPhase + 2.7, 0.92);
    sky += curtain(p, 0.58,  0.24,  0.41,  uPhase + 4.0, 0.69);
    sky += spectralFolds(p, 0.333, 0.55, 0.166, 0.28, uPhase);
    sky += spectralFolds(p, 0.584, 0.40, 0.245, 0.31, -uPhase + 2.3) * 0.77;
    float horizonGlow = exp2(-8.0 * abs(x - 0.53))
                      * exp2(-12.0 * abs(p.y - 0.29));
    sky += vec3(0.26, 0.43, 0.10) * horizonGlow;

    // Low clouds cut in front of the green haze, but never cover the overhead beams.
    float clouds = 0.255 + 0.082 * sin(8.6 * x + 0.6)
                 + 0.030 * sin(27.5 * x + uPhase) + 0.012 * sin(62.0 * x);
    float cloudBand = exp2(-abs(p.y - clouds) * 13.0);
    sky = mix(sky, vec3(0.014, 0.053, 0.062),
              cloudBand * 0.56 * (1.0 - 0.74 * horizonGlow));

    float shore = 0.14 + 0.098 * (1.0 - smoothstep(0.03, 0.69, x))
                + 0.019 * abs(sin(23.0 * x)) + 0.005 * sin(87.0 * x);
    float waterline = 0.15;
    float ripples = sin(458.0 * p.y + 3.5 * sin(21.0 * x + uPhase)
                        + 1.6 * sin(78.0 * p.y - uPhase));
    float reflected = exp2(-6.0 * abs(x - 0.59 + ripples * 0.017))
                    * (0.20 + 0.55 * clamp(p.y / waterline, 0.0, 1.0));
    vec3 water = vec3(0.009, 0.028, 0.045)
               + vec3(0.052, 0.17, 0.15) * reflected * (0.74 + 0.26 * ripples);
    float landEdge = 0.39 + 0.40 * clamp(p.y / waterline, 0.0, 1.0) - 0.18 * p.y;
    float terrain = 0.64 + 0.36 * sin(37.0 * x + 13.0 * p.y) * sin(71.0 * x - 28.0 * p.y);
    vec3 land = vec3(0.014, 0.061, 0.072) * terrain;
    vec3 ground = mix(water, land, 1.0 - smoothstep(landEdge - 0.007, landEdge + 0.008, x));
    float profile = mix(max(shore, waterline), waterline, smoothstep(0.56, 0.71, x));
    vec3 color = mix(ground, sky, smoothstep(profile - 0.003, profile + 0.005, p.y));
    gl_FragColor = vec4(color, 1.0);
}
