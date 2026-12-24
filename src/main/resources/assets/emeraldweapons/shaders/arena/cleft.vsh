#version 150 core
// Le rectangle de l'ecran qui contient la boite de la fente : quatre coins, comptes par la carte.
uniform mat4 uSee;
uniform vec3 uLow;
uniform vec3 uHigh;
out vec2 vUv;

void main() {
    vec2 a = vec2(1.0);
    vec2 b = vec2(-1.0);
    int behind = 0;
    for (int i = 0; i < 8; i++) {
        vec4 p = uSee * vec4(mix(uLow, uHigh, vec3(float(i & 1), float((i >> 1) & 1), float(i >> 2))), 1.0);
        if (p.w < 0.10) {
            behind++;
        } else {
            a = min(a, p.xy / p.w);
            b = max(b, p.xy / p.w);
        }
    }
    if (behind == 8) {
        a = b = vec2(0.0);
    } else if (behind > 0) {
        a = vec2(-1.0);
        b = vec2(1.0);
    }
    vec2 p = mix(clamp(a, -1.0, 1.0), clamp(b, -1.0, 1.0), vec2(float(gl_VertexID & 1), float(gl_VertexID >> 1)));
    vUv = p * 0.5 + 0.5;
    gl_Position = vec4(p, 0.0, 1.0);
}
