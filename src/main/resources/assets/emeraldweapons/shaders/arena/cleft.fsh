#version 150 core
// LA TERRE QUI SE FEND (cahier §134, les Meteores). Ce n'est pas un trait pose dans l'air : chaque point du decor regarde a combien il
// est de la fente, et se peint lui-meme, au pixel du jeu (un seizieme de bloc). Elle suit donc les marches, descend le long des blocs,
// passe sous les herbes, et reste au fond du trou quand le sol a cede.
uniform sampler2D uAway;
uniform sampler3D uNoise;
uniform mat3 uBack;
uniform vec2 uPixel;
uniform float uTime;
uniform float uFine;        // la part de bloc que couvre un point de l'image, a un bloc de l'oeil
uniform vec3 uRoot;         // l'oeil dans la grille du monde
uniform vec3 uLow;
uniform vec3 uHigh;
uniform int uPoints;
uniform vec4 uAt[54];       // un point de la ligne, depuis l'oeil ; sa demi-largeur
uniform vec2 uWhen[54];     // quand la fente y passe (0 a 1) ; 1 : un autre trait commence ici
uniform vec4 uIs;           // jusqu'ou elle a couru, sa chaleur en surface, celle du fond, ce qu'il reste d'elle
uniform vec4 uAlso;         // sa graine, la profondeur du trou, l'eclat du bout qui court, rien
in vec2 vUv;
out vec4 oColour;

vec2 hash2(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    q += dot(q, q.yzx + 33.33);
    return fract((q.xx + q.yz) * q.zy);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash2(i).x, hash2(i + vec2(1, 0)).x, f.x), mix(hash2(i + vec2(0, 1)).x, hash2(i + vec2(1, 1)).x, f.x), f.y);
}

/** A combien est le bord de la plaque de terre ou l'on est, et le hasard de cette plaque. */
vec2 plate(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 near = vec2(0.0);
    vec2 cell = vec2(0.0);
    float best = 9.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            vec2 g = vec2(float(x), float(y));
            vec2 r = g + 0.12 + 0.76 * hash2(i + g) - f;
            float d = dot(r, r);
            if (d < best) {
                best = d;
                near = r;
                cell = g;
            }
        }
    }
    float edge = 9.0;
    for (int y = -2; y <= 2; y++) {
        for (int x = -2; x <= 2; x++) {
            vec2 g = cell + vec2(float(x), float(y));
            vec2 r = g + 0.12 + 0.76 * hash2(i + g) - f;
            vec2 d = r - near;
            if (dot(d, d) > 1.0e-5) edge = min(edge, dot(0.5 * (near + r), normalize(d)));
        }
    }
    return vec2(edge, hash2(i + cell + 7.0).y);
}

vec3 place(vec2 p) {
    return uBack * vec3(p * 2.0 - 1.0, 1.0) * texture(uAway, p).r;
}

vec3 facing(vec2 p, vec3 c) {
    vec3 l = c - place(p - vec2(uPixel.x, 0.0));
    vec3 r = place(p + vec2(uPixel.x, 0.0)) - c;
    vec3 d = c - place(p - vec2(0.0, uPixel.y));
    vec3 u = place(p + vec2(0.0, uPixel.y)) - c;
    vec3 n = cross(dot(l, l) < dot(r, r) ? l : r, dot(d, d) < dot(u, u) ? d : u);
    float k = length(n);
    n = k > 0.0 ? n / k : vec3(0.0, 1.0, 0.0);
    return dot(n, c) > 0.0 ? -n : n;
}

/** Du noir de la fente (0) au blanc de la roche en fusion (1 et plus). */
vec3 molten(float t) {
    vec3 c = mix(vec3(0.020, 0.012, 0.010), vec3(0.42, 0.035, 0.012), smoothstep(0.05, 0.30, t));
    c = mix(c, vec3(1.25, 0.34, 0.045), smoothstep(0.26, 0.58, t));
    c = mix(c, vec3(1.95, 1.02, 0.24), smoothstep(0.56, 0.86, t));
    return mix(c, vec3(2.9, 2.35, 1.45), smoothstep(0.86, 1.25, t));
}

void main() {
    vec3 at = place(vUv);
    vec3 n = facing(vUv, at);
    float far = length(at);
    if (far < 1.25 || any(lessThan(at, uLow)) || any(greaterThan(at, uHigh))) discard;
    vec3 cell = floor((at + uRoot - n * 0.02) * 16.0);
    vec2 w = (cell.xz + 0.5) / 16.0;
    // dentelee au pixel : la terre ne se fend pas au cordeau
    vec2 q = w - uRoot.xz + 0.34 * vec2(noise(w * 1.7 + uAlso.x) - 0.5, noise(w * 1.7 + 31.7 + uAlso.x) - 0.5)
            + 0.15 * vec2(noise(w * 5.3 + 3.1) - 0.5, noise(w * 5.3 + 57.3) - 0.5);
    bool wall = n.y < 0.5;
    if (wall) {
        // le long d'une paroi, elle descend en zigzag
        float y = (cell.y + 0.5) / 16.0;
        q += vec2(-n.z, n.x) * (0.62 * (noise(vec2(y * 1.9, uAlso.x + floor(w.x + w.y))) - 0.5) + 0.22 * (noise(vec2(y * 6.1, 9.0 + uAlso.x)) - 0.5));
    }
    float best = 1.0e9;
    float wide = 0.0;
    float late = 0.0;
    vec2 tall = vec2(0.0);
    vec2 way = vec2(0.0);
    for (int i = 1; i < uPoints; i++) {
        if (uWhen[i].y > 0.5) continue;
        vec4 a = uAt[i - 1];
        vec4 b = uAt[i];
        vec2 ab = b.xz - a.xz;
        float t = clamp(dot(q - a.xz, ab) / max(dot(ab, ab), 1.0e-4), 0.0, 1.0);
        float since = uIs.x - mix(uWhen[i - 1].x, uWhen[i].x, t);
        if (since <= 0.0) continue;
        float h = mix(a.w, b.w, t) * min(1.0, 0.25 + since * 7.0);
        float d = length(q - a.xz - ab * t) - h;
        if (d < best) {
            best = d;
            wide = h;
            late = since;
            tall = vec2(min(a.y, b.y), max(a.y, b.y));
            way = ab;
        }
    }
    float below = tall.x - at.y;
    // une paroi ne se fend que si la fente la traverse ; et la fente s'y perd en descendant
    if (wall) best += 0.34 * (1.0 - abs(dot(normalize(way + 1.0e-5), n.xz))) + 0.13 * max(below - 0.2, 0.0);
    // une creature ou un arbre debout sur la fente n'en porte pas la marque
    if (best > 1.7 || at.y > tall.y + 1.05 || n.y < 0.5 && at.y > tall.y + 0.12 || below > uAlso.y + 2.0) discard;

    float fuzz = uFine * far / max(0.10, abs(dot(n, at / far)));          // ce que couvre ici un point de l'image, en blocs
    float hole = smoothstep(0.35, 1.0, below) * step(0.01, uAlso.y);      // dans le trou
    float flow = noise(w * 2.1 - vec2(uTime * 0.55, uTime * 0.31)) * 0.6 + noise(w * 5.7 + vec2(uTime * 0.9, -uTime * 0.6)) * 0.4;
    float front = exp(-late * 11.0) * uAlso.z;

    // le coeur : un trait d'au moins un pixel, ou l'on voit la roche en fusion
    float soft = max(0.0, fuzz * 0.75 - 0.03);
    float core = smoothstep(0.047 + soft, 0.0, best - 0.0) * (1.0 - hole);
    core = soft > 0.0 ? core : step(best, 0.012);
    core *= 1.0 - hole;
    float inside = clamp(-best / max(wide, 0.02), 0.0, 1.0);
    float hot = uIs.y * (0.52 + 0.40 * inside + 0.34 * (flow - 0.5)) + 0.75 * front;

    // autour, la terre se craquelle en plaques : des cheveux qui partent du coeur et s'eteignent
    float close = smoothstep(1.35, 0.0, best);
    vec2 p = plate(w * 1.75 + uAlso.x * 3.0);
    float web = step(p.x / 1.75, mix(0.022, 0.050, close)) * step(0.30 + 0.55 * p.y, close) * smoothstep(0.20, 0.07, fuzz) * (1.0 - hole);
    float warm = uIs.y * (0.20 + 0.42 * close * close) * (0.70 + 0.6 * flow) + 0.55 * front * close;

    // la terre brulee, au bord
    float burnt = smoothstep(0.52, 0.02, best + 0.30 * (hash2(cell.xz).x - 0.5)) * 0.62 * min(1.0, uIs.y + 0.35) * (1.0 - hole);

    // froide, elle n'est plus que de la terre brulee : on revoit la matiere dessous, jamais une plaque noire
    float alive = smoothstep(0.03, 0.30, max(uIs.y, front));
    vec3 c = vec3(0.0);
    float a = burnt;
    c = mix(c, molten(warm), web);
    a = mix(a, mix(0.38, 0.94, alive), web);
    c = mix(c, molten(hot), core);
    a = mix(a, mix(wall ? 0.42 : 0.55, 1.0, alive), core);

    if (hole > 0.0) {
        // le fond : la roche a nu, craquelee de feu, plus claire en bas ; les parois en gardent des coulures
        float deep = clamp(below / max(uAlso.y, 1.0), 0.0, 1.0);
        vec3 u = vec3(w, cell.y / 16.0);
        vec2 f = abs(n.y) > 0.5 ? u.xy : vec2(abs(n.x) > abs(n.z) ? u.y : u.x, u.z * 0.8);
        vec2 r = plate(f * 1.25 + 11.0 + uAlso.x);
        float lace = smoothstep(0.070 + fuzz, 0.030, r.x / 1.25) * smoothstep(0.25, 0.85, deep + 0.25 * (r.y - 0.5));
        float heat = uIs.z * (0.34 + 0.62 * deep) * (0.72 + 0.56 * flow);
        c = mix(c, molten(heat), lace * hole);
        a = mix(a, 0.96, lace * hole * min(1.0, uIs.z * 2.0));
        // la lueur qui monte des braises
        c += vec3(0.62, 0.155, 0.030) * uIs.z * deep * deep * 0.30 * hole * (1.0 - lace);
    }
    oColour = vec4(c * a, a) * uIs.w;
}
