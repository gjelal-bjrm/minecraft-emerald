#version 150 core
// LE PASSAGE D'UNE FAILLE (cahier §134) : la derniere image d'avant, coupee en eclats de verre qui partent vers les bords.
// Aucun sommet ne vient du jeu : la carte compte, et chaque triangle sait d'ou il part.
uniform float uGone;        // de 0 a 1 : ou en est le passage
uniform float uWide;        // la largeur de l'ecran pour une hauteur de 1
out vec2 vUv;
out vec3 vEdge;
flat out float vLit;
flat out float vLeft;
flat out float vGlint;

const ivec2 CELLS = ivec2(17, 10);

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

/** Un point de la trame, pousse au hasard ; ceux du bord restent au bord. */
vec2 knot(ivec2 i) {
    vec2 p = vec2(i);
    vec2 j = (vec2(hash(p + 1.7), hash(p.yx + 9.1)) - 0.5) * 0.86;
    if (i.x == 0 || i.x == CELLS.x) j.x = 0.0;
    if (i.y == 0 || i.y == CELLS.y) j.y = 0.0;
    return (p + j) / vec2(CELLS);
}

void main() {
    int tri = gl_VertexID / 3;
    int cor = gl_VertexID - tri * 3;
    ivec2 cell = ivec2((tri / 2) % CELLS.x, (tri / 2) / CELLS.x);
    bool cut = hash(vec2(cell) + 4.4) > 0.5;                // la diagonale change de sens d'une case a l'autre
    bool second = (tri & 1) == 1;
    ivec2 at[3];
    if (cut) {
        at = second ? ivec2[3](ivec2(1, 0), ivec2(1, 1), ivec2(0, 1)) : ivec2[3](ivec2(0, 0), ivec2(1, 0), ivec2(0, 1));
    } else {
        at = second ? ivec2[3](ivec2(0, 0), ivec2(1, 1), ivec2(0, 1)) : ivec2[3](ivec2(0, 0), ivec2(1, 0), ivec2(1, 1));
    }
    vec2 a = knot(cell + at[0]);
    vec2 b = knot(cell + at[1]);
    vec2 c = knot(cell + at[2]);
    vec2 mid = (a + b + c) / 3.0;
    vUv = cor == 0 ? a : cor == 1 ? b : c;
    vEdge = vec3(cor == 0, cor == 1, cor == 2);

    vec3 r = vec3(hash(mid + 0.3), hash(mid + 5.1), hash(mid + 8.8));
    vec2 way = (mid - vec2(0.5, 0.48)) * vec2(uWide, 1.0);
    float far = length(way);
    // le verre cede au centre d'abord
    float t = clamp((uGone - 0.10 - 0.16 * far) / (0.90 - 0.16 * far), 0.0, 1.0);
    float ease = t * t * (0.55 + 0.45 * t) + 0.22 * t;
    vec3 spin = normalize(r - 0.5 + 1.0e-3) * ease * (2.2 + 4.5 * r.y);
    vec3 p = vec3((vUv - mid) * vec2(uWide, 1.0), 0.0);
    vec3 k = normalize(spin + 1.0e-5);
    float w = length(spin);
    p = p * cos(w) + cross(k, p) * sin(w) + k * dot(k, p) * (1.0 - cos(w));
    vec3 n = vec3(0.0, 0.0, 1.0) * cos(w) + cross(k, vec3(0.0, 0.0, 1.0)) * sin(w) + k * k.z * (1.0 - cos(w));
    // il part vers l'oeil et vers les bords, puis tombe un peu
    vec2 place = (mid - 0.5) * vec2(uWide, 1.0) + way / max(far, 0.05) * ease * (0.55 + 0.75 * r.x) + vec2(0.0, -0.28 * ease * ease);
    float deep = 1.0 - ease * (0.15 + 0.62 * r.z) - p.z * 0.6;
    vec2 xy = (place + p.xy) / max(deep, 0.12);
    vLit = 0.62 + 0.38 * abs(n.z) + 1.1 * pow(max(0.0, dot(n, normalize(vec3(-0.35, 0.55, 0.75)))), 12.0) * step(0.001, t);
    vGlint = r.x * r.x * (1.0 - 0.6 * smoothstep(0.25, 0.9, far));
    vLeft = 1.0 - smoothstep(0.55, 1.0, t);
    gl_Position = vec4(xy.x * 2.0 / uWide, xy.y * 2.0, 0.0, 1.0);
}
