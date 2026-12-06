precision mediump float;
varying mediump vec2 vUv;
uniform float uPhase;

float hash(vec2 p) {
    return fract(sin(dot(mod(p, 43.0), vec2(12.9898, 7.233))) * 95.37);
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

    float horizonGlow = exp2(-8.0 * abs(x - 0.53))
                      * exp2(-12.0 * abs(p.y - 0.29));
    sky += vec3(0.055, 0.083, 0.102) * horizonGlow;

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
