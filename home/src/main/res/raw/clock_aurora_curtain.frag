precision mediump float;
varying mediump vec3 vLight;
uniform vec3 uBase;
uniform vec3 uCrown;

void main() {
    float h = vLight.x;
    float hem = exp2(-10.0 * h);
    float veil = exp2(-2.2 * h) * (1.0 - smoothstep(0.52, 1.0, h));
    float opacity = smoothstep(0.0, 0.11, h) * (0.22 * hem + 0.87 * veil);
    // Both ribbons share one palette; the distant one leans into the cooler end.
    vec3 base = mix(uBase, uCrown, vLight.z * 0.24);
    vec3 hue = mix(base, uCrown, smoothstep(0.12, 0.91, h));
    gl_FragColor = vec4(hue * opacity * vLight.y, 0.0);
}
