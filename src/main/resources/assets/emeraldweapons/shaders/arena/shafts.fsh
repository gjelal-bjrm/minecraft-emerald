#version 150 core
// Les rayons qui coulent d'un point du ciel entre les cimes : on remonte vers lui en comptant le ciel que l'on croise.
uniform sampler2D uAway;
uniform sampler2D uHeaven;
uniform vec2 uFrom;
uniform float uForce;
uniform float uWide;
in vec2 vUv;
out vec3 oColour;

void main() {
    ivec2 g = ivec2(gl_FragCoord.xy) & 3;
    int m[16] = int[16](0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5);
    float jitter = (float(m[g.x + g.y * 4]) + 0.5) / 16.0;
    vec2 to = uFrom - vUv;
    float far = length(to * vec2(uWide, 1.0));
    vec2 step1 = to * min(1.0, 1.1 / max(far, 0.001)) / 28.0;
    float sum = 0.0;
    float weight = 0.0;
    for (int i = 0; i < 28; i++) {
        vec2 p = vUv + step1 * (float(i) + jitter);
        float k = 1.0 - 0.72 * float(i) / 28.0;
        weight += k;
        if (p.x < 0.0 || p.x > 1.0 || p.y < 0.0 || p.y > 1.0) {
            sum += k * 0.55;                    // hors de l'image, on n'en sait rien
            continue;
        }
        if (texture(uAway, p).r > 1.0e8) {
            vec3 c = min(texture(uHeaven, p).rgb, vec3(3.0));
            sum += k * smoothstep(0.10, 0.90, dot(c, vec3(0.34, 0.40, 0.26)));
        }
    }
    float s = sum / weight;
    oColour = vec3(s * s * uForce * exp(-far * 1.35));
}
