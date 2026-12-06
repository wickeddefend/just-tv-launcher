precision mediump float;
varying mediump vec3 vLight;

void main() {
    float h = vLight.x;
    float hem = exp2(-10.0 * h);
    float veil = exp2(-2.2 * h) * (1.0 - smoothstep(0.52, 1.0, h));
    float opacity = smoothstep(0.0, 0.11, h) * (0.22 * hem + 0.87 * veil);
    vec3 base = mix(vec3(0.17, 0.91, 0.48), vec3(0.09, 0.77, 0.68), vLight.z);
    vec3 crown = mix(vec3(0.12, 0.54, 0.67), vec3(0.27, 0.24, 0.65), vLight.z);
    vec3 hue = mix(base, crown, smoothstep(0.12, 0.91, h));
    gl_FragColor = vec4(hue * opacity * vLight.y, 0.0);
}
