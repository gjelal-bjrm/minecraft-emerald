#version 150 core
// Ce qui courbe l'image : de combien, en part d'ecran, il faut aller la chercher ailleurs.
uniform sampler2D uAway;
uniform vec2 uPixel;
uniform float uTime;
in vec2 vUv;
in vec4 vTint;        // la sorte, deux reglages, la force
in float vAway;
flat in vec3 vMore;
out vec2 oWarp;

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

void main() {
    vec2 d = vUv * 2.0 - 1.0;
    float r = max(length(d), 1.0e-4);
    vec2 o;
    if (vTint.x < 0.5) {
        if (r >= 1.0) discard;
        // la lentille : on voit en « r » ce qui est en r - E2/r ; l'effet s'eteint avant le bord de l'image
        float e = vTint.y;
        o = -d / r * e * e / max(r, e * 0.55) * smoothstep(1.0, 0.45, r);
    } else if (vTint.x < 1.5) {
        if (r >= 1.0) discard;
        float k = (r - vTint.z) / vTint.y;
        o = d / r * k * exp(-k * k * 2.0) * vTint.y * smoothstep(1.0, 0.85, r);
    } else {
        vec2 p = vec2(d.x * 3.0, d.y * 5.0 + uTime * 2.4);
        vec2 q = vec2(noise(p * 2.0) + 0.5 * noise(p * 4.3 + 7.0), noise(p * 2.0 + 31.0) + 0.5 * noise(p * 4.1 + 19.0)) - 0.75;
        o = q * 0.12 * smoothstep(1.0, 0.3, abs(d.x)) * smoothstep(-1.0, -0.5, d.y) * smoothstep(1.0, 0.0, d.y);
    }
    // de l'image a l'ecran
    mat2 j = mat2(dFdx(vUv), dFdy(vUv));
    float det = j[0][0] * j[1][1] - j[1][0] * j[0][1];
    if (abs(det) < 1.0e-12) discard;
    vec2 s = inverse(j) * (o * 0.5) * uPixel;
    float far = texture(uAway, gl_FragCoord.xy * uPixel).r;
    oWarp = clamp(s * vTint.a, vec2(-0.45), vec2(0.45)) * smoothstep(vAway * 0.98, vAway * 1.02, far);
}
