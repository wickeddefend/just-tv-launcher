precision mediump float;
varying mediump vec2 vUv;
uniform float uPhase;

float hash(vec2 p) {
    return fract(sin(dot(mod(p, 43.0), vec2(12.9898, 7.233))) * 95.37);
}

// A curtain has one projected lower edge. Its halo and each upward
// fold use the same signed elevation above that edge at this x.
vec3 curtain(vec2 p, float center, float direction, float pitch,
             float phase, float strength, vec3 tint) {
    float x = p.x;
    float along = (x - center) * direction;
    float depth = clamp(along + 0.075, 0.0, 0.9);
    float path = depth / (0.32 + depth);

    // Low-cost spherical-shell approximation: the shell drops below the local
    // tangent plane as distance increases. Altitude barely changes; the big
    // sweep on screen comes from different distances and perspective.
    float depthFold = sin(15.0 * path + phase) + 0.28 * sin(31.0 * path - 2.0 * phase);
    float inverseDistance = (1.0 + pitch * 5.3 * depth + 7.6 * depth * depth)
                          * (1.0 + 0.065 * depthFold);
    float distance = 1.0 / inverseDistance;
    float altitude = 0.111 + 0.0032 * sin(6.7 * path + phase);
    float shellDrop = 0.021 * distance * distance;
    float edgeY = 0.164 + (altitude - shellDrop) * inverseDistance;
    float span = 0.018 + 0.029 * inverseDistance;
    float y = (p.y - edgeY) / span;

    // Continuous waves of emission: no discrete rays or discontinuous gaps.
    // The finer folds blur with altitude while wider patches drift along the curtain.
    float rise = max(0.0, y) * 0.5; // Double the curtain height without moving its hem.
    float shimmer = sin(17.0 * path - 2.0 * phase + 1.6 * rise);
    float drift = 0.5 + 0.5 * sin(29.0 * path + 1.4 * shimmer + phase - 0.62 * rise);
    float fold = 0.5 + 0.5 * sin(61.0 * path + 1.3 * shimmer - phase + 0.82 * rise);
    float detail = mix(fold, 0.5, smoothstep(0.78, 3.2, rise));
    // A slowly drifting mid-range with sparse asymmetric pulses. Each event
    // returns to zero before the next cell; its random seed can change without a seam.
    float pulseCoord = 21.0 * path + 0.38 * sin(phase + 2.0 * path) - 0.33 * rise;
    float cell = floor(pulseCoord);
    float t = fract(pulseCoord);
    float seed = hash(vec2(cell + 17.0 * direction, 7.0 + pitch * 8.0));
    float onset = 0.09 + 0.30 * fract(seed * 11.7);
    float flash = step(0.55, seed) * smoothstep(onset, onset + 0.14, t)
                * (1.0 - smoothstep(onset + 0.14, onset + 0.56, t));
    float lull = (1.0 - step(0.27, seed)) * smoothstep(onset, onset + 0.055, t)
               * (1.0 - smoothstep(onset + 0.10, onset + 0.39, t));
    float mid = 0.64 + 0.06 * sin(9.0 * path + phase + 0.43 * rise)
              + 0.035 * sin(19.0 * path - phase);
    float level = mid + 0.35 * flash - 0.40 * lull;
    float brightness = level * (0.78 + 0.22 * detail);
    float hem = exp2(-abs(y) * 11.0);
    float halo = exp2(-abs(y) * (y < 0.0 ? 6.0 : 3.3));
    float aboveHem = smoothstep(-0.02, 0.17, y);
    float veil = exp2(-1.22 * rise) * aboveHem;
    float height = 1.75 + 2.15 * drift;
    float emission = brightness * aboveHem * exp2(-0.65 * rise)
                   * (1.0 - smoothstep(0.22, height, rise));
    vec3 base = tint;
    vec3 crown = mix(vec3(0.12, 0.53, 0.73), vec3(0.31, 0.28, 0.63), drift);
    vec3 spectrum = mix(base, crown, smoothstep(0.25, 2.6, rise));
    float fade = strength * smoothstep(-0.048, 0.18, along) * (0.48 + 0.52 * path);
    return fade * (base * ((0.48 + 0.11 * flash - 0.10 * lull) * hem + 0.17 * halo)
                   + spectrum * (0.19 * veil + 1.31 * emission));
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

    sky += curtain(p, 0.51, -1.0, 1.43, uPhase, 1.00, vec3(0.22, 0.99, 0.59));
    sky += curtain(p, 0.65, -1.0, 0.54, -uPhase + 2.7, 0.76, vec3(0.08, 0.74, 0.59));
    sky += curtain(p, 0.54, 1.0, 0.78, uPhase + 4.0, 0.75, vec3(0.17, 0.78, 0.53));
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
