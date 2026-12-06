precision mediump float;
varying mediump vec2 vUv;
uniform float uPhase;

float hash(vec2 p) {
    return fract(sin(dot(mod(p, 43.0), vec2(12.9898, 7.233))) * 95.37);
}

// Equidistant ultra-wide lens. The camera is on the surface, tilted up.
vec3 cameraRay(vec2 uv) {
    vec2 film = (uv - vec2(0.5)) * vec2(1.77778, 1.0);
    float radius = length(film);
    float theta = radius * 1.52;
    vec2 plane = film * (sin(theta) / max(radius, 0.0001));
    float front = cos(theta);
    return vec3(plane.x, 0.966 * plane.y + 0.259 * front,
                0.966 * front - 0.259 * plane.y);
}

// Stable mid-level, irregular bright breaths and faster narrow dimming.
float emission(vec2 position) {
    float q = position.y * 68.0 + position.x * 17.0 + 0.41 * sin(uPhase);
    float cell = floor(q);
    float t = fract(q);
    float seed = hash(vec2(cell, 12.7));
    float start = 0.13 + 0.23 * fract(seed * 11.7);
    float flash = step(0.55, seed) * smoothstep(start, start + 0.15, t)
                * (1.0 - smoothstep(start + 0.15, start + 0.58, t));
    float lull = (1.0 - step(0.28, seed)) * smoothstep(start, start + 0.07, t)
               * (1.0 - smoothstep(start + 0.09, start + 0.36, t));
    return 0.65 + 0.06 * sin(39.0 * position.y + uPhase) + 0.35 * flash - 0.34 * lull;
}

vec2 traceOnShell(vec2 point) {
    float z = point.y;
    float snake = -0.056 + 0.045 * sin(z * 18.0 + 0.55)
                + 0.009 * sin(z * 43.0 - uPhase)
                + 0.003 * sin(z * 91.0 + 2.0 * uPhase);
    float offset = 0.081 + 0.025 * sin(z * 23.0 + 1.7);
    return vec2(point.x - snake, point.x - snake - offset);
}

vec3 overheadAurora(vec3 ray) {
    vec3 light = vec3(0.0);
    float rayHeightSquared = ray.y * ray.y;
    const float floorRadius = 1.044;
    float baseDistance = sqrt(rayHeightSquared + floorRadius * floorRadius - 1.0) - ray.y;
    vec2 foot = baseDistance * ray.xz;
    float baseLight = emission(foot);
    for (int i = 0; i < 8; ++i) {
        float layer = (float(i) + 0.5) * 0.125;
        float radius = floorRadius + layer * 0.065;
        float t = sqrt(rayHeightSquared + radius * radius - 1.0) - ray.y;
        vec2 point = t * ray.xz;
        vec2 delta = traceOnShell(point);
        float width = 0.012 + layer * 0.008 + 0.068 * t;
        vec2 crossSection = delta / width;
        vec2 glow = exp2(-crossSection * crossSection * 1.75);
        float z = point.y;
        float mask = smoothstep(-0.15, -0.02, z) * (1.0 - smoothstep(0.23, 0.50, t));
        float folds = 0.91 + 0.09 * sin(146.0 * foot.y + 38.0 * foot.x + uPhase);
        float attenuation = (1.0 - layer) * (1.0 - 0.42 * layer) * mask * folds * baseLight;
        vec3 green = mix(vec3(0.13, 0.94, 0.47), vec3(0.12, 0.52, 0.66), layer);
        vec3 cyan = mix(vec3(0.10, 0.80, 0.60), vec3(0.25, 0.27, 0.65), layer);
        light += (green * glow.x + cyan * 0.65 * glow.y) * attenuation;
    }
    return 1.0 - exp2(-light * 0.94);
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

    vec3 ray = cameraRay(p);
    sky += overheadAurora(ray) * smoothstep(-0.11, 0.035, ray.y);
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
