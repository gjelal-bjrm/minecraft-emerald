#version 150 core
// UNE FAILLE DU SOL (cahier §134). L'air s'est brise comme une vitre : un trou borde de pointes, des fissures qui filent autour, des
// eclats de verre qui flottent devant et derriere ; et au travers, L'ENDROIT OU ELLE MENE, en blocs, qui se deplace quand on tourne.
//
// uKind : 0 un lieu utile, 1 un lieu dangereux, 2 le ciel, 3 le retour. uSight : 1 quand on a l'image du vrai lieu (uPlace).
// Avec BEND, le meme dessin rend seulement de combien chaque plaque de verre decale le paysage.
uniform sampler2D uAway;
uniform sampler3D uNoise;
uniform vec2 uPixel;
uniform vec2 uScale;        // un bloc, a un bloc de l'oeil, en part de l'ecran
uniform float uTime;
uniform vec3 uAt;
uniform vec3 uRight;
uniform float uKind;
uniform float uOpen;        // le trou, de 0 a 1
uniform float uCrack;       // les fissures, de 0 a 1
uniform float uAge;         // depuis qu'elle s'est ouverte, en secondes
uniform float uSeed;
uniform float uTall;        // 1 : quatre blocs et demi de haut
uniform float uFlash;       // l'instant ou elle cede
uniform float uSight;
uniform sampler3D uPlace;   // le rang de chaque bloc
uniform sampler3D uShine;   // sa lumiere : le ciel, les lampes
uniform sampler2D uKinds;   // la table des blocs (client/arena/Sight)
uniform sampler2D uAtlas;   // la planche des blocs du jeu
uniform sampler2D uChests;  // celle des coffres
uniform vec3 uFoot;
uniform vec2 uTurn;
uniform vec3 uBox;
uniform vec2 uGain;         // de combien ouvrir l'oeil ; 1 : sous le ciel
uniform vec3 uDayIs;        // la lumiere du ciel la-bas, son horizon, son zenith
uniform vec3 uAirIs;
uniform vec3 uTopIs;
in vec2 vAt;
in vec3 vRay;
in float vAway;
out vec4 oColour;

const float TAU = 6.2831853;
const float N = 20.0;       // les sommets du bord : un sur deux est une pointe tournee vers le dedans

float rnd(float i, float k) {
    vec2 p = fract(vec2(i + uSeed * 61.0, k + uSeed * 17.0) * vec2(0.1031, 0.1130) + 0.071);
    p += dot(p, p.yx + 19.19);
    return fract((p.x + p.y) * (p.x * 31.7 + 5.3));
}

float hash3(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}

float fog3(vec3 p) {
    return textureLod(uNoise, p, 0.0).a * 0.62 + textureLod(uNoise, p * 2.63 + 0.31, 0.0).a * 0.27 + textureLod(uNoise, p * 6.71 + 0.77, 0.0).a * 0.11;
}

vec3 rim() {
    return uKind < 0.5 ? vec3(0.42, 1.50, 0.66) : uKind < 1.5 ? vec3(1.70, 0.34, 0.20) : uKind < 2.5 ? vec3(0.55, 1.20, 1.75) : vec3(1.25, 0.95, 1.70);
}

// ---------------------------------------------------------------- la vitre

vec2 half2;                 // les demi-axes du trou, en blocs

float turn(float i) {
    return (i + 0.66 * (rnd(mod(i, N), 1.0) - 0.5)) / N * TAU;
}

/** A quelle part du trou est le sommet i : les pairs dehors, les impairs en pointe. En haut et en bas, le trou s'effile. */
float reach(float i) {
    float w = mod(i, N);
    float a = turn(i);
    float lens = 1.0 - 0.17 * abs(sin(2.0 * a)) + 0.16 * pow(abs(sin(a)), 14.0);
    float r = rnd(w, 2.0);
    return lens * (mod(w, 2.0) > 0.5 ? 0.91 - 0.34 * r * r : 0.98 + 0.16 * r);
}

vec2 corner(float i) {
    float a = turn(i);
    return half2 * reach(i) * vec2(cos(a), sin(a));
}

float segment(vec2 p, vec2 a, vec2 b) {
    vec2 ab = b - a;
    return length(p - a - ab * clamp(dot(p - a, ab) / dot(ab, ab), 0.0, 1.0));
}

/** L'angle d'une fissure a cette distance : elle casse net, une ou deux fois. */
float path(float k, float rho) {
    float w = mod(k, N);
    float u = max(0.0, rho - reach(k));
    float bend = 0.10 + 0.30 * rnd(w, 3.0);
    return turn(k) + (rnd(w, 4.0) - 0.5) * 0.9 * min(u, bend) + (rnd(w, 5.0) - 0.5) * 1.1 * max(0.0, u - bend);
}

/** De l'angle « a », la distance a la fissure, en blocs. */
float across(vec2 q, float a) {
    vec2 d = half2 * vec2(cos(a), sin(a));
    return abs(q.x * d.y - q.y * d.x) / length(d);
}

/** Le point d'une fissure a « b » blocs du trou, et la ou une fissure en travers la coupe. */
vec2 onCrack(float k, float b) {
    float a = turn(k);
    float rho = 1.0 + b / length(half2 * vec2(cos(a), sin(a)));
    a = path(k, rho);
    return half2 * rho * vec2(cos(a), sin(a));
}

float notch(float w, int j) {
    float r = rnd(w, 7.0 + float(j));
    return j == 0 ? 0.10 + 0.42 * r : 0.62 + 0.62 * r;
}

struct Glass {
    bool inside;
    float rimAt;            // la distance au bord du trou
    vec2 rimWay;            // ou regarde ce bord
    float plate;            // le numero de la plaque
    float crack;            // la distance a la fissure la plus proche
    float force;            // de zero a un : ce qu'il en reste ici
    float out1;             // a combien de blocs du trou
};

Glass glass(vec2 q) {
    Glass g;
    vec2 e = q / half2;
    float rho = max(length(e), 1.0e-4);
    float th = atan(e.y, e.x);
    if (th < 0.0) th += TAU;
    float i = floor(th / TAU * N);
    if (th < turn(i)) i -= 1.0;
    else if (th >= turn(i + 1.0)) i += 1.0;
    vec2 a = corner(i);
    vec2 b = corner(i + 1.0);
    vec2 ab = b - a;
    g.inside = ab.x * (q.y - a.y) - ab.y * (q.x - a.x) > 0.0;
    g.rimAt = segment(q, a, b);
    g.rimWay = normalize(vec2(-ab.y, ab.x));
    for (float k = -2.0; k <= 2.0; k += 1.0) {
        if (k == 0.0) continue;
        vec2 c = corner(i + k);
        vec2 d = corner(i + k + 1.0);
        float l = segment(q, c, d);
        if (l < g.rimAt) {
            g.rimAt = l;
            g.rimWay = normalize(vec2(c.y - d.y, d.x - c.x));
        }
    }
    float k = i - mod(i, 2.0);
    if (th < path(k, rho)) k -= 2.0;
    else if (th >= path(k + 2.0, rho)) k += 2.0;
    float a0 = path(k, rho);
    float a1 = path(k + 2.0, rho);
    vec2 way = half2 * vec2(cos(th), sin(th));
    float far = length(way);
    g.out1 = (rho - 1.0) * far;
    float w0 = mod(k, N);
    float w1 = mod(k + 2.0, N);
    // chaque fissure a sa longueur
    float l0 = 0.45 + 1.25 * rnd(w0, 6.0) * rnd(w0, 6.5);
    float l1 = 0.45 + 1.25 * rnd(w1, 6.0) * rnd(w1, 6.5);
    float f0 = smoothstep(1.0, 0.25, g.out1 / l0);
    float f1 = smoothstep(1.0, 0.25, g.out1 / l1);
    float c0 = across(q, a0);
    float c1 = across(q, a1);
    g.crack = c0;
    g.force = f0;
    if (c1 / max(f1, 0.02) < c0 / max(f0, 0.02)) {
        g.crack = c1;
        g.force = f1;
    }
    // les fissures en travers, droites, d'un rayon a l'autre, puis une de plus au milieu des grandes plaques
    float u = clamp((th - a0) / max(a1 - a0, 1.0e-4), 0.0, 1.0);
    float ring = 0.0;
    for (int j = 0; j < 2; j++) {
        float b0 = notch(w0, j);
        float b1 = notch(w1, j);
        vec2 p0 = onCrack(k, b0);
        vec2 p1 = onCrack(k + 2.0, b1);
        vec2 way1 = p1 - p0;
        float s = (way1.x * (q.y - p0.y) - way1.y * (q.x - p0.x)) / length(way1);
        if (s < 0.0) ring += 1.0;
        float f = min(smoothstep(1.0, 0.45, b0 / l0), smoothstep(1.0, 0.45, b1 / l1)) * step(0.36, rnd(w0, 11.0 + float(j)));
        if (f > 0.01 && abs(s) / f < g.crack / max(g.force, 0.02)) {
            g.crack = abs(s);
            g.force = f;
        }
    }
    float split = 0.5 + 0.3 * (rnd(w0, 13.0) - 0.5) + 0.12 * (rnd(w0, 14.0) - 0.5) * g.out1;
    if (ring > 0.5 && rnd(w0, 15.0) > 0.35) {
        float c = across(q, mix(a0, a1, split));
        float f = 0.75 * smoothstep(1.0, 0.3, g.out1 / (0.6 * (l0 + l1)));
        if (c / max(f, 0.02) < g.crack / max(g.force, 0.02)) {
            g.crack = c;
            g.force = f;
        }
        ring += u > split ? 0.5 : 0.0;
    }
    g.plate = w0 * 7.0 + ring * 2.0 + 1.0;
    return g;
}

// ---------------------------------------------------------------- l'autre cote

/** Le grain d'un bloc : seize pixels par cote, comme les textures du jeu. */
float pixel(vec3 at, vec3 n, float amount) {
    vec2 f = abs(n.x) > 0.5 ? at.zy : abs(n.y) > 0.5 ? at.xz : at.xy;
    vec2 t = floor(f * 16.0);
    float big = hash3(vec3(floor(f * 8.0), dot(n, vec3(5.0, 3.0, 13.0))));
    return 1.0 + amount * (0.65 * hash3(vec3(t, dot(n, vec3(3.0, 7.0, 11.0)))) + 0.35 * big - 0.5);
}

bool rock(vec3 cell) {
    vec3 c = cell + 0.5;
    float wide = 6.2 + 5.5 * (textureLod(uNoise, c * 0.043 + uSeed, 0.0).a - 0.5) * 2.0;
    vec2 pillar = abs(abs(cell.xz + 0.5) - vec2(4.5, 3.5));
    return length(c * vec3(1.0, 1.25, 1.0)) > wide || cell.y < -2.5 || max(pillar.x, pillar.y) < 0.6 && hash3(vec3(cell.xz, uSeed * 90.0)) > 0.45;
}

/** Une salle de blocs autour de la faille. « from » : ou le regard la traverse ; il avance d'un bloc a l'autre. */
vec3 cavern(vec3 from, vec3 dir, bool den) {
    vec3 o = from + vec3(0.5, 0.35, 0.5);
    vec3 cell = floor(o);
    vec3 way = sign(dir);
    vec3 slope = 1.0 / max(abs(dir), vec3(1.0e-5));
    vec3 next = (way * (cell - o) + way * 0.5 + 0.5) * slope;
    vec3 n = vec3(0.0);
    float t = 0.0;
    vec3 glow = vec3(0.0);
    vec3 warm = den ? vec3(1.25, 0.34, 0.13) : vec3(1.05, 0.98, 0.72);
    float beat = den ? 0.72 + 0.28 * pow(0.5 + 0.5 * sin(uTime * 3.4), 4.0) : 0.94 + 0.06 * sin(uTime * 1.3);
    for (int i = 0; i < 40; i++) {
        if (t > 0.0 && rock(cell)) {
            vec3 at = o + dir * t;
            float kind = hash3(cell + uSeed * 50.0);
            float vein = abs(sin(cell.x * 0.9 + cell.y * 1.1 + uSeed * 20.0) + sin(cell.z * 1.0 - cell.y * 0.7 + uSeed * 40.0));
            bool ground = n.y > 0.5;
            vec3 shine = vec3(0.0);
            float g = pixel(at, n, 0.55);
            vec2 f = abs(n.x) > 0.5 ? at.zy : abs(n.y) > 0.5 ? at.xz : at.xy;
            vec2 px = floor(f * 16.0);
            vec2 mid = abs(fract(f) - 0.5);
            float fleck = step(0.80, hash3(vec3(px, 5.0 + kind * 9.0)));
            vec3 stone;
            if (den) {
                stone = vec3(0.155, 0.125, 0.150) * g;
                if (vein < 0.26) {                              // le magma : des plaques sombres, des joints qui brulent
                    float crack = smoothstep(0.42, 0.66, textureLod(uNoise, vec3(px / 16.0 * 0.23, kind), 0.0).b + 0.25 * fleck);
                    stone = vec3(0.27, 0.085, 0.045) * g;
                    shine = vec3(1.90, 0.55, 0.10) * crack * beat;
                } else if (ground && vein < 0.62) {             // l'obsidienne qui pleure
                    shine = vec3(0.60, 0.16, 1.10) * fleck * 0.8;
                    stone = vec3(0.10, 0.07, 0.17) * g;
                }
            } else {
                stone = (cell.y > 0.5 ? vec3(0.36, 0.36, 0.38) : vec3(0.25, 0.25, 0.28)) * g;
                if (ground) {
                    stone = vec3(0.36, 0.52, 0.27) * g;
                } else if (kind > 0.88) {                       // un filon : des eclats dans la pierre
                    float ore = fleck * step(max(mid.x, mid.y), 0.42);
                    vec3 hue = kind > 0.96 ? vec3(0.30, 1.20, 1.15) : kind > 0.92 ? 0.5 + 0.5 * cos(TAU * (kind * 40.0 + px.x * 0.05 + vec3(0.0, 0.33, 0.67))) : vec3(1.05, 0.62, 0.42);
                    stone = mix(stone, hue * 0.75, ore);
                    shine = hue * ore * 0.45;
                }
            }
            // l'ombre au creux des blocs, comme dans le jeu
            vec3 u1 = abs(n.x) > 0.5 ? vec3(0.0, 0.0, 1.0) : vec3(1.0, 0.0, 0.0);
            vec3 v1 = abs(n.y) > 0.5 ? vec3(0.0, 0.0, 1.0) : vec3(0.0, 1.0, 0.0);
            vec2 s = fract(vec2(dot(at, u1), dot(at, v1)));
            vec3 front = cell + n;
            float ao = 1.0;
            if (rock(front + u1)) ao *= 1.0 - 0.45 * smoothstep(0.35, 1.0, s.x);
            if (rock(front - u1)) ao *= 1.0 - 0.45 * smoothstep(0.65, 0.0, s.x);
            if (rock(front + v1)) ao *= 1.0 - 0.45 * smoothstep(0.35, 1.0, s.y);
            if (rock(front - v1)) ao *= 1.0 - 0.45 * smoothstep(0.65, 0.0, s.y);
            // deux lumieres : une au coeur de la salle, une au fond
            vec3 lamp = vec3(0.6, 2.4, 0.4) - at;
            float d = length(lamp);
            float hit = max(0.0, dot(n, lamp / d)) * 0.80 + 0.20;
            vec3 c1 = stone * ao * (warm * beat * hit * 13.0 / (5.0 + d * d) + (den ? vec3(0.10, 0.035, 0.06) : vec3(0.15, 0.20, 0.25)));
            return c1 + shine + glow;
        }
        // de l'air : la lumiere y flotte
        vec3 near = o + dir * t - vec3(0.6, 2.4, 0.4);
        glow += warm * beat * 0.016 / (0.5 + dot(near, near) * 0.6);
        n = vec3(0.0);
        if (next.x < next.y && next.x < next.z) {
            t = next.x;
            next.x += slope.x;
            cell.x += way.x;
            n.x = -way.x;
        } else if (next.y < next.z) {
            t = next.y;
            next.y += slope.y;
            cell.y += way.y;
            n.y = -way.y;
        } else {
            t = next.z;
            next.z += slope.z;
            cell.z += way.z;
            n.z = -way.z;
        }
    }
    return warm * 0.05 + glow;
}

vec3 airOf(vec3 d) {
    float up = d.y;
    return mix(uAirIs, uTopIs, smoothstep(0.0, 0.55, up)) * mix(1.0, 0.45, smoothstep(0.0, -0.35, up));
}

/** L'image d'une face, a l'endroit du regard. « far » : de plus loin, une image plus petite. */
vec4 skin(int id, int face, vec2 f, float far) {
    vec4 r = texelFetch(uKinds, ivec2(id, face), 0);
    float level = clamp(log2(max(1.0, 16.0 * far * uPixel.y / uScale.y)), 0.0, 4.0);
    float in1 = 0.012 + 0.03 * level;
    return textureLod(uAtlas, mix(r.xy, r.zw, clamp(f, in1, 1.0 - in1)), level);
}

/** Un coffre : son couvercle, sa caisse, son cadenas, dans l'image du jeu (soixante-quatre pixels de cote, rangee la tete en bas). */
vec4 chest(int id, int facing, vec3 p, vec3 n) {
    // on le tourne : sa face regarde le sud
    vec2 c = p.xz - 0.5;
    vec2 m = n.xz;
    for (int i = 0; i < facing; i++) {
        c = vec2(c.y, -c.x);
        m = vec2(m.y, -m.x);
    }
    vec3 q = vec3(c.x + 0.5, p.y, c.y + 0.5) * 16.0;
    vec2 at;
    if (abs(n.y) > 0.5) {
        at = vec2(28.0 + clamp(q.x - 1.0, 0.0, 13.99), 14.0 - clamp(q.z - 1.0, 0.01, 14.0));
    } else {
        bool front = m.y > 0.5;
        float side = front ? 56.0 - clamp(q.x - 1.0, 0.01, 14.0) : m.y < -0.5 ? 14.0 + clamp(q.x - 1.0, 0.0, 13.99)
                : m.x < 0.0 ? clamp(q.z - 1.0, 0.0, 13.99) : 42.0 - clamp(q.z - 1.0, 0.01, 14.0);
        at = vec2(side, q.y >= 9.0 ? 14.0 + min(q.y - 9.0, 4.99) : 33.0 + clamp(q.y, 0.0, 9.99));
        if (front && abs(q.x - 8.0) < 1.0 && q.y > 7.0 && q.y < 11.0) at = vec2(6.0 - (q.x - 7.0), 1.0 + q.y - 7.0);
    }
    vec4 r = texelFetch(uKinds, ivec2(id, 0), 0);
    return textureLod(uChests, mix(r.xy, r.zw, (floor(at) + 0.5) / 64.0), 0.0);
}

float bright(float l) {
    return l / (4.0 - 3.0 * l);
}

/**
 * LE VRAI LIEU D'ARRIVEE. Le regard passe la vitre et avance de bloc en bloc dans la photo ; il peint le premier qu'il touche avec
 * la texture du jeu, sa teinte, sa lumiere, et l'ombre des faces comme Minecraft la fait.
 */
vec3 place(vec3 from, vec3 dir) {
    vec3 d = vec3(dir.x * uTurn.x - dir.z * uTurn.y, dir.y, dir.x * uTurn.y + dir.z * uTurn.x);
    vec3 o = vec3(from.x * uTurn.x - from.z * uTurn.y, from.y + 2.12 * uTall, from.x * uTurn.y + from.z * uTurn.x) + uFoot;
    d += vec3(1.0e-5) * (1.0 - step(1.0e-5, abs(d)));
    vec3 inv = 1.0 / d;
    vec3 way = sign(d);
    vec3 cell = floor(o);
    vec3 slope = abs(inv);
    vec3 next = (way * (cell - o) + way * 0.5 + 0.5) * slope;
    float before = length(vRay);
    vec3 air = airOf(d) * uGain.y;
    float t = 0.0;
    vec3 veil = vec3(0.0);
    float left = 1.0;
    for (int i = 0; i < 96; i++) {
        if (any(lessThan(cell, vec3(0.0))) || any(greaterThanEqual(cell, uBox))) break;
        int id = int(texelFetch(uPlace, ivec3(cell.xzy), 0).r * 255.0 + 0.5);
        if (id > 0) {
            vec4 lo = texelFetch(uKinds, ivec2(id, 7), 0);
            vec4 hi = texelFetch(uKinds, ivec2(id, 8), 0);
            vec4 tint = texelFetch(uKinds, ivec2(id, 6), 0);
            vec4 c = vec4(0.0);
            vec3 n = vec3(0.0);
            float at = 0.0;
            float shade = 1.0;
            int face = 0;
            if (lo.w > 0.5 && lo.w < 1.5) {
                // une plante : deux plans en croix
                for (int k = 0; k < 2; k++) {
                    float w = k == 0 ? ((cell.x - cell.z) - (o.x - o.z)) / (d.x - d.z) : ((cell.x + cell.z + 1.0) - (o.x + o.z)) / (d.x + d.z);
                    vec3 p = o + d * w - cell;
                    if (w < 0.05 || c.a > 0.3 && w > at || any(lessThan(p, vec3(0.0))) || any(greaterThan(p, vec3(1.0)))) continue;
                    vec4 s = skin(id, 2, vec2(p.x, 1.0 - p.y), before + w);
                    if (s.a > 0.3) {
                        c = s;
                        at = w;
                        face = 2;
                    }
                }
            } else {
                vec3 a = (cell + lo.xyz - o) * inv;
                vec3 b = (cell + hi.xyz - o) * inv;
                vec3 in1 = min(a, b);
                vec3 out1 = max(a, b);
                at = max(in1.x, max(in1.y, in1.z));
                if (at > 0.02 && at <= min(out1.x, min(out1.y, out1.z))) {
                    vec3 p = o + d * at - cell;
                    vec2 f;
                    if (at == in1.y) {
                        n = vec3(0.0, -way.y, 0.0);
                        face = way.y < 0.0 ? 0 : 1;
                        f = p.xz;
                        shade = way.y < 0.0 ? 1.0 : 0.55;
                    } else if (at == in1.z) {
                        n = vec3(0.0, 0.0, -way.z);
                        face = way.z > 0.0 ? 2 : 3;
                        f = vec2(way.z > 0.0 ? 1.0 - p.x : p.x, 1.0 - p.y);
                        shade = 0.82;
                    } else {
                        n = vec3(-way.x, 0.0, 0.0);
                        face = way.x > 0.0 ? 4 : 5;
                        f = vec2(way.x > 0.0 ? p.z : 1.0 - p.z, 1.0 - p.y);
                        shade = 0.66;
                    }
                    c = lo.w > 2.5 ? chest(id, int(lo.w - 2.5), p, n) : skin(id, face, f, before + at);
                }
            }
            if (c.a > 0.3) {
                if (mod(floor(hi.w / pow(2.0, float(face))), 2.0) > 0.5) c.rgb *= tint.rgb;
                vec3 p = o + d * at;
                vec2 l = textureLod(uShine, ((p + n * 0.5) / uBox).xzy, 0.0).rg;
                vec2 l1 = texelFetch(uShine, ivec3(clamp(floor(p + n * 0.02), vec3(0.0), uBox - 1.0).xzy), 0).rg;
                l = max(l, l1 * 0.62);
                vec3 lit = (uDayIs * bright(l.r) + vec3(1.18, 0.98, 0.74) * bright(l.g) + vec3(0.050, 0.050, 0.070)) * uGain.x;
                vec3 s = c.rgb * (lit * shade + tint.w * tint.w * 0.9);
                s = mix(s, air, smoothstep(17.0, 34.0, at) * uGain.y);
                if (lo.w > 1.5 && lo.w < 2.5) {         // de l'eau : on voit un peu le fond
                    veil += left * 0.62 * (s + air * 0.18);
                    left *= 0.38;
                    if (left < 0.2) return veil + left * s;
                } else {
                    return veil + left * s;
                }
            }
        }
        if (next.x < next.y && next.x < next.z) {
            t = next.x;
            next.x += slope.x;
            cell.x += way.x;
        } else if (next.y < next.z) {
            t = next.y;
            next.y += slope.y;
            cell.y += way.y;
        } else {
            t = next.z;
            next.z += slope.z;
            cell.z += way.z;
        }
    }
    return veil + left * air;
}

/** AU-DESSUS DES NUAGES : en bas le pays est deja dans l'ombre ; ici le soleil eclaire encore une mer de nuages. */
vec3 heights(vec3 dir) {
    float up = dir.y;
    // le soleil se montre dans le cadre, ou qu'on se tienne
    vec3 sun = normalize(vec3(uAt.x, 0.0, uAt.z) / max(length(uAt.xz), 0.01) + vec3(-uAt.z, 0.0, uAt.x) / max(length(uAt.xz), 0.01) * 0.22 + vec3(0.0, 0.17, 0.0));
    float s = max(0.0, dot(dir, sun));
    vec3 c = mix(vec3(0.27, 0.47, 0.84), vec3(0.026, 0.12, 0.46), smoothstep(-0.02, 0.46, up));
    c = mix(c, vec3(0.98, 0.66, 0.42), 0.62 * pow(s, 16.0) * smoothstep(0.30, 0.0, abs(up)));
    c += vec3(1.0, 0.78, 0.48) * (smoothstep(0.99935, 0.99970, s) * 3.0 + pow(s, 420.0) * 0.55 + pow(s, 60.0) * 0.14);
    // de hauts nuages fins
    if (up > 0.02) {
        vec2 p = dir.xz / (up + 0.10);
        float n = fog3(vec3(p * vec2(0.09, 0.20) + uSeed, uTime * 0.004));
        c = mix(c, mix(vec3(0.74, 0.80, 0.95), vec3(1.0, 0.86, 0.72), s), 0.42 * smoothstep(0.50, 0.72, n) * smoothstep(0.02, 0.18, up));
    }
    // la mer de nuages : on avance dans son epaisseur
    if (up < 0.03) {
        float left = 1.0;
        vec3 sum = vec3(0.0);
        float deep = max(-up, 0.012);
        for (int i = 0; i < 16; i++) {
            float k0 = float(i) / 15.0;
            float t = (0.42 + 0.50 * k0) / deep;                // sous l'oeil, en centaines de blocs
            if (t > 22.0) continue;
            vec2 p = dir.xz * t + vec2(uSeed * 5.0, uTime * 0.016);
            float n = textureLod(uNoise, vec3(p * 0.052, 0.31), 0.0).a * 0.60 + textureLod(uNoise, vec3(p * 0.170, k0 * 0.10), 0.0).a * 0.28
                    + textureLod(uNoise, vec3(p * 0.560, k0 * 0.30), 0.0).a * 0.12;
            float rise = 0.660 - 0.215 * k0;                    // les bosses d'abord, puis la nappe
            float k = smoothstep(rise, rise + 0.035, n);
            if (k > 0.0) {
                vec2 q = p + sun.xz * 0.34;
                float ahead = textureLod(uNoise, vec3(q * 0.052, 0.31), 0.0).a * 0.60 + textureLod(uNoise, vec3(q * 0.170, k0 * 0.10), 0.0).a * 0.28 + n * 0.12;
                float lit = clamp(0.62 - 0.40 * k0 + (n - ahead) * 7.5, 0.0, 1.0);
                vec3 cloud = mix(vec3(0.105, 0.170, 0.400), mix(vec3(0.66, 0.74, 0.95), vec3(1.06, 0.76, 0.56), 0.30 + 0.70 * s), lit);
                cloud = mix(cloud, c, 0.85 * smoothstep(3.0, 22.0, t));
                float a = 1.0 - exp(-k * 2.4);
                sum += cloud * a * left;
                left *= 1.0 - a;
                if (left < 0.04) break;
            }
        }
        // entre les nuages, le pays, tres loin
        vec3 land = mix(vec3(0.030, 0.062, 0.115), c, smoothstep(0.32, 0.03, deep));
        c = mix(c, land * left + sum, smoothstep(0.03, -0.01, up));
    }
    return c;
}

/** La lumiere du retour : un tourbillon pale. */
vec3 home(vec2 q) {
    float r = length(q * vec2(1.0, 0.55));
    float a = atan(q.y * 0.55, q.x) + 1.5 * log(r + 0.12) - uTime * 0.7;
    float n = fog3(vec3(cos(a) * 0.30, sin(a) * 0.30, log(r + 0.12) * 0.32 - uTime * 0.10));
    vec3 c = mix(vec3(0.20, 0.12, 0.36), vec3(0.86, 0.74, 1.12), smoothstep(0.36, 0.68, n));
    return c + vec3(1.15, 1.00, 1.35) * exp(-r * 3.2) * 1.2;
}

/** Des points de lumiere qui derivent de l'autre cote : poussiere d'or, braises. */
vec3 motes(vec3 from, vec3 dir) {
    vec3 sum = vec3(0.0);
    if (uKind > 1.5) return sum;
    for (int i = 0; i < 3; i++) {
        float t = 1.0 + 1.3 * float(i);
        vec3 p = from + dir * t;
        vec2 f = vec2(atan(p.z, p.x) * (2.6 + 1.2 * float(i)), p.y * 1.5 - uTime * (uKind > 0.5 ? 0.9 : 0.22) * (0.7 + 0.3 * float(i))) * 1.7;
        vec2 c = floor(f);
        float h = rnd(c.x + float(i) * 17.0, c.y);
        float d = length(fract(f) - 0.5 - (vec2(rnd(c.x, c.y + 40.0), rnd(c.x, c.y + 80.0)) - 0.5) * 0.6);
        float on = step(0.80, h) * (0.5 + 0.5 * sin(uTime * (2.0 + 4.0 * h) + h * 50.0));
        sum += (uKind > 0.5 ? vec3(2.4, 0.75, 0.16) : vec3(1.5, 1.35, 0.65)) * on * smoothstep(0.055, 0.0, d);
    }
    return sum;
}

vec3 beyond(vec2 q) {
    vec3 dir = normalize(vRay);
    vec3 from = vRay - uAt;
    if (uSight > 0.5) {
        vec3 c = place(from, dir);
        // l'air d'un repaire est rouge, celui d'un lieu utile est clair : la couleur du bord entre un peu dans l'image
        c *= uKind < 0.5 ? vec3(1.10, 1.14, 1.04) : uKind < 1.5 ? vec3(1.28, 0.94, 0.88) : vec3(1.10, 1.05, 1.16);
        return c + motes(from, dir) * 0.6;
    }
    vec3 c = uKind < 0.5 ? cavern(from, dir, false) : uKind < 1.5 ? cavern(from, dir, true) : uKind < 2.5 ? heights(dir) : home(q);
    return c + motes(from, dir);
}

// ---------------------------------------------------------------- les eclats qui flottent

/** Ce que le verre renvoie du ciel : une bande claire qui glisse quand on bouge. */
float sheen(vec2 tilt, vec2 p) {
    vec3 d = normalize(vRay);
    float s = dot(tilt, vec2(d.x * uRight.x + d.z * uRight.z, d.y)) * 5.0 + dot(p, tilt) * 1.6 + tilt.x * 9.0;
    float b = 0.5 + 0.5 * sin(s * 2.2);
    return b * b * b * b;
}

/**
 * Onze eclats de verre, chacun a sa place autour du trou : devant, derriere, a cote. « shift » : de combien ils decalent ce
 * qu'on voit au travers. « a » : leur opacite.
 */
vec4 shards(vec2 q, bool inside, out vec2 shift) {
    vec4 sum = vec4(0.0);
    shift = vec2(0.0);
    float out1 = 1.0 - exp(-max(0.0, uAge) * 2.6);
    float show = smoothstep(0.05, 0.5, uOpen);
    if (show <= 0.0) return sum;
    for (int i = 0; i < 11; i++) {
        float k = float(i);
        float a = rnd(k, 21.0) * TAU + uTime * 0.05 * (0.5 + rnd(k, 22.0));
        float r = (0.80 + 0.75 * rnd(k, 23.0)) * (0.45 + 0.55 * out1);
        vec3 p = vec3(cos(a) * r, (k + rnd(k, 24.0)) / 11.0 * 4.3 - 2.2 + 0.11 * sin(uTime * 0.8 + k * 2.4), sin(a) * r);
        // ou il tombe dans le plan de la faille, vu d'ici
        float side = dot(p.xz, uRight.xz);
        float deep = dot(p.xz, vec2(uRight.z, -uRight.x)) * sign(dot(uAt.xz, vec2(uRight.z, -uRight.x)));
        if (inside && deep > 0.0) continue;
        float grow = vAway / max(vAway + deep * uTall, 0.3);
        vec2 at = vec2(side, p.y + (uAt.y / uTall) * (1.0 / grow - 1.0) * 0.0) * mix(1.0, grow, 1.0);
        float size = (0.085 + 0.17 * rnd(k, 25.0) * rnd(k, 26.0) + 0.05) * grow;
        vec2 d = q - at;
        if (dot(d, d) > size * size * 7.0) continue;
        float spin = rnd(k, 27.0) * TAU + uTime * (0.15 + 0.35 * rnd(k, 28.0)) * (rnd(k, 29.0) > 0.5 ? 1.0 : -1.0);
        float tip = uTime * (0.25 + 0.45 * rnd(k, 30.0)) + k * 1.7;
        float flat1 = 0.30 + 0.70 * abs(cos(tip));
        d = mat2(cos(spin), sin(spin), -sin(spin), cos(spin)) * d;
        d.x /= flat1;
        // une pointe de verre : quatre cotes, un angle aigu
        float e = -1.0e9;
        float lit = 0.0;
        for (int j = 0; j < 4; j++) {
            float b = (float(j) + 0.85 * rnd(k, 31.0 + float(j))) / 4.0 * TAU;
            vec2 n = vec2(cos(b), sin(b));
            float l = dot(d, n) - size * (0.50 + 0.75 * rnd(k, 36.0 + float(j)));
            if (l > e) {
                e = l;
                lit = 0.5 + 0.5 * cos(b + spin - 2.1);
            }
        }
        float w = max(fwidth(e), 0.002) + 0.002;
        float in1 = smoothstep(w, -w, e);
        if (in1 <= 0.0) continue;
        vec2 tilt = vec2(sin(tip) * 0.8, rnd(k, 41.0) - 0.5);
        float bevel = smoothstep(-0.034 * grow - w, -0.006, e);
        float s = sheen(tilt + 0.3, d * 3.0);
        vec3 c = mix(vec3(0.55, 0.66, 0.80), rim(), 0.35) * (0.10 + 0.85 * s) + mix(vec3(0.9), rim(), 0.55) * bevel * (0.10 + 1.15 * lit * lit);
        float alpha = in1 * (0.16 + 0.34 * s + 0.30 * bevel) * show;
        sum.rgb += c * in1 * show * (0.55 + 0.45 * s) * (1.0 - sum.a);
        sum.a += alpha * (1.0 - sum.a);
        shift = tilt * 0.16 * in1 * show;
    }
    return sum;
}

void main() {
    vec2 p = gl_FragCoord.xy * uPixel;
    float room = clamp((texture(uAway, p).r - vAway) / 0.22, 0.0, 1.0);
    if (room <= 0.0) discard;
    vec2 q = vAt / uTall;
    // elle penche un peu, chacune a sa facon
    float lean = (rnd(3.0, 50.0) - 0.5) * 0.34;
    q = mat2(cos(lean), sin(lean), -sin(lean), cos(lean)) * q;
    half2 = vec2(max(1.24 * uOpen, 0.03), 2.16 * (0.45 + 0.55 * uOpen));
    Glass g = glass(q);
    if (!g.inside && g.out1 > 1.9) discard;
    float near = exp(-max(0.0, g.out1) * 1.25) * uCrack * smoothstep(1.75, 1.0, g.out1);
    vec2 shift;
    vec4 f = shards(q, g.inside, shift);

#ifdef BEND
    vec2 tilt = vec2(rnd(g.plate, 60.0), rnd(g.plate, 61.0)) - 0.5;
    vec2 slip = g.inside ? vec2(0.0) : tilt * 0.75 * near;
    slip = (slip + shift) * uTall * uScale / max(vAway, 0.4) * room;
    if (dot(slip, slip) < 1.0e-9) discard;
    oColour = vec4(slip, 0.0, 0.0);
#else
    float beat = 1.0 + 0.14 * sin(uTime * 2.1 + uSeed * 30.0) + 3.0 * uFlash;
    // un trait garde une largeur visible de loin
    float thin = max(0.0075, vAway * 0.00085) / uTall;
    vec3 r = rim();
    // la lumiere accroche la tranche par endroits : le reste est sombre, comme du vrai verre
    float catch1 = 0.5 + 0.5 * dot(g.rimWay, vec2(-0.45, 0.89));
    float vary = textureLod(uNoise, vec3(q * 0.32, uSeed + uTime * 0.02), 0.0).a;
    float gleam = (0.18 + 0.82 * catch1 * catch1) * (0.45 + 1.1 * smoothstep(0.35, 0.7, vary));
    vec4 o;
    if (g.inside && uOpen > 0.02) {
        vec3 c = beyond(q);
        // l'epaisseur de l'air casse
        float bevel = smoothstep(0.075, 0.055, g.rimAt);
        c *= 0.55 + 0.45 * smoothstep(0.05, 0.34, g.rimAt);
        c = mix(c, c * 0.62 + r * (0.03 + 0.24 * gleam), bevel);
        c += r * beat * 0.20 * gleam * smoothstep(thin * 1.4, 0.0, abs(g.rimAt - 0.065));
        c += (r * 0.75 + 0.35) * beat * 1.45 * (0.16 + 0.84 * gleam) * smoothstep(thin * 1.6, thin * 0.4, g.rimAt);
        o = vec4(c + r * uFlash * 1.5, 1.0);
    } else {
        float id = rnd(g.plate, 70.0);
        float line = smoothstep(thin * 1.5, thin * 0.35, g.crack) * smoothstep(0.02, 0.55, g.force) * near;
        float s = sheen(vec2(id, rnd(g.plate, 71.0)) - 0.5, q);
        float along = smoothstep(0.30, 0.72, textureLod(uNoise, vec3(q * 0.21 + 0.4, uSeed), 0.0).b + 0.25);
        vec3 c = (r * 0.6 + 0.45) * line * (0.30 + 1.15 * along * near) * beat;
        c += mix(vec3(0.6, 0.7, 0.85), r, 0.6) * near * near * (0.015 + 0.17 * s) * (0.6 + 0.4 * beat);
        // contre le trou, une lueur courte
        c += r * exp(-g.rimAt * 5.5) * 0.24 * uOpen * beat * (0.5 + 0.5 * gleam);
        c += (r * 0.8 + 0.35) * beat * 0.9 * gleam * smoothstep(thin * 1.8, thin * 0.4, g.rimAt) * uOpen;
        // un trait d'ombre suit chaque fissure
        float dark = smoothstep(thin * 5.0, thin * 1.5, g.crack) * smoothstep(0.02, 0.55, g.force) * near;
        o = vec4(c, clamp(0.30 * dark * (1.0 - line) + 0.12 * near * s + 0.10 * line, 0.0, 1.0));
    }
    o = vec4(o.rgb * (1.0 - f.a) + f.rgb * (0.6 + 0.4 * beat), o.a * (1.0 - f.a) + f.a);
    oColour = o * room;
#endif
}
