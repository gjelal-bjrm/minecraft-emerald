// LES METEORES (cahier §134) : la lune s'est brisee. C'est la lune du jeu, faite de blocs ; un coin a eclate, son coeur est en fusion,
// et ses morceaux tombent sur le pays. Le ciel est de cendre, eclaire d'en bas par ce qui brule.
//
// uKnob[0] : vers ou est la lune, et sa demi-taille (tangente d'un angle) ; uKnob[1] : a quel point elle est brisee, son battement, ce
// qui brule a l'horizon, ou en est la cendre ; uKnob[2] : vers ou ses debris s'en vont.

#ifndef FINE

void main() {
    vec3 dir = look();
    float up = max(dir.y, 0.0);
    vec3 M = uKnob[0].xyz;
    float near = dot(dir, M);
    float turn = atan(dir.z, dir.x);
    vec3 ring = vec3(cos(turn) * 1.5, sin(turn) * 1.5, uTime * 0.012 + up * 2.4);
    // le pays brule : des foyers, a l'horizon
    float burn = smoothstep(0.40, 0.72, fog3(ring)) * uKnob[1].z;
    vec3 low = mix(vec3(0.50, 0.185, 0.085), vec3(1.25, 0.52, 0.16), burn * burn);
    vec3 mid = vec3(0.260, 0.095, 0.075);
    vec3 high = vec3(0.075, 0.036, 0.062);
    vec3 c = mix(mix(low, mid, smoothstep(0.0, 0.16, up)), high, smoothstep(0.10, 0.62, up));
    if (beyond() < 40.0) {
        oColour = vec4(c, 0.0);
        return;
    }
    // la lune ouverte eclaire l'air autour d'elle
    float ang = acos(clamp(near, -1.0, 1.0));
    float s = uKnob[0].w;
    c += vec3(0.80, 0.30, 0.12) * exp(-ang / (s * 1.15)) * 0.62 * uKnob[1].x;
    Deck d;
    d.low = 250.0;
    d.high = 560.0;
    d.cover = mix(0.56, 0.20, smoothstep(s * 3.6, s * 1.5, ang)) * uKnob[1].w;
    d.thick = 0.020;
    d.grainSize = 760.0;
    d.wind = vec2(13.0, 6.0);
    d.tower = 0.25;
    d.shade = vec3(0.040, 0.020, 0.026);
    d.light = vec3(0.62, 0.25, 0.13);
    d.under = vec3(0.50, 0.165, 0.060) * (0.75 + 0.5 * burn);
    float first;
    float left = 1.0;
    if (dir.y > 0.004) {
        vec4 cloud = march(d, dir, normalize(M + vec3(0.0, -0.25, 0.0)), 20, 5200.0, grain(), first);
        float air = exp(-first / 3600.0);
        c = mix(c, cloud.rgb + c * cloud.a, air);
        left = mix(1.0, cloud.a, air);
    }
    // la fumee du pays : des colonnes couchees par le vent, noires sur la braise
    float col = fog3(vec3(cos(turn + up * 0.9) * 3.2, sin(turn + up * 0.9) * 3.2, up * 4.2 - uTime * 0.022));
    float smoke = smoothstep(0.52, 0.74, col) * exp(-up * 5.2) * smoothstep(0.0, 0.05, up);
    c = mix(c, vec3(0.055, 0.026, 0.026) + low * 0.12, smoke * 0.80 * uKnob[1].z);
    left *= 1.0 - smoke * 0.8 * uKnob[1].z;
    oColour = vec4(c, left);
}

#else

const float SIDE = 14.0;            // la lune fait quatorze blocs de cote
const float HALF = 7.0;
const vec3 WOUND = vec3(-0.80, -0.62, -0.92);     // le coin qui a eclate, tourne vers nous

float h31(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1137, 0.0973));
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}

mat3 spin(vec3 a, float t) {
    float s = sin(t);
    float c = cos(t);
    float o = 1.0 - c;
    return mat3(o * a.x * a.x + c, o * a.x * a.y - a.z * s, o * a.z * a.x + a.y * s, o * a.x * a.y + a.z * s, o * a.y * a.y + c,
            o * a.y * a.z - a.x * s, o * a.z * a.x - a.y * s, o * a.y * a.z + a.x * s, o * a.z * a.z + c);
}

/** A combien ce bloc est du coeur de la plaie. */
float ache(vec3 cell) {
    return length((cell + 0.5) / HALF - WOUND);
}

bool there(vec3 cell) {
    if (any(lessThan(cell, vec3(-HALF))) || any(greaterThanEqual(cell, vec3(HALF)))) return false;
    float far = ache(cell) + (h31(cell) - 0.5) * 0.36;
    if (far < 1.20 * uKnob[1].x) return false;
    // et des blocs manquent, ca et la
    return h31(cell + 40.0) > 0.075 * uKnob[1].x;
}

/** De quelle plaque est ce bloc : les fissures courent entre elles. */
float plate(vec3 cell) {
    float best = 1.0e9;
    float who = 0.0;
    for (int i = 0; i < 9; i++) {
        vec3 s = (vec3(h31(vec3(i, 1.0, 3.0)), h31(vec3(i, 5.0, 7.0)), h31(vec3(i, 9.0, 2.0))) - 0.5) * SIDE;
        vec3 d = cell + 0.5 - s;
        float l = dot(d, d);
        if (l < best) {
            best = l;
            who = float(i);
        }
    }
    return who;
}

vec3 magma(vec3 p, float hot) {
    float n = h31(floor(p * 4.0) + floor(uTime * 0.7 + h31(floor(p * 4.0) + 9.0)) * 3.0);
    vec3 c = mix(vec3(0.85, 0.16, 0.03), vec3(1.9, 0.92, 0.24), n * n);
    return mix(c * 0.55, c * 1.25 + vec3(0.35, 0.22, 0.10), hot);
}

vec3 stone(vec3 cell, vec3 p, vec3 n, vec3 toSun, vec3 low, float glow) {
    // ses taches sombres, en gros carres, et le grain de quatre pixels d'un bloc
    vec3 big = floor(cell / 2.0);
    float sea = h31(big + 3.0) * 0.6 + h31(floor(cell / 4.0) + 8.0) * 0.4;
    float tone = sea > 0.56 ? 0.40 : sea > 0.44 ? 0.62 : 0.84;
    float g = h31(floor(p * 4.0 + n * 0.01) + 17.0);
    tone *= 0.86 + 0.20 * g;
    vec3 c = vec3(0.96, 0.93, 0.88) * tone;
    float sun = max(dot(n, toSun), 0.0);
    return c * (vec3(0.055, 0.045, 0.070) + vec3(1.05, 0.80, 0.62) * sun + vec3(0.46, 0.17, 0.075) * max(dot(n, low), 0.0) + vec3(1.35, 0.42, 0.11) * glow);
}

/** La lune, au bout du regard : sa couleur, et dans « a » si elle le cache. */
vec4 moon(vec3 dir) {
    vec3 M = uKnob[0].xyz;
    float s = uKnob[0].w;
    if (dot(dir, M) < 0.55) return vec4(0.0);
    vec3 X = normalize(cross(vec3(0.0, 1.0, 0.0), M));
    vec3 Y = cross(M, X);
    // son repere : elle pend de travers, et tourne a peine
    mat3 R = spin(normalize(vec3(0.35, 0.86, 0.30)), 0.62 + uTime * 0.0035) * spin(vec3(1.0, 0.0, 0.0), 0.42);
    vec3 v = vec3(dot(dir, X), dot(dir, Y), dot(dir, M));
    vec3 o = R * vec3(0.0, 0.0, -HALF / s);
    vec3 d = normalize(R * v);
    vec3 sunV = normalize(R * vec3(dot(uKnob[3].xyz, X), dot(uKnob[3].xyz, Y), dot(uKnob[3].xyz, M)));
    vec3 lowV = normalize(R * vec3(-X.y, -Y.y, -M.y));
    vec4 hit = vec4(0.0);
    float best = 1.0e9;
    vec3 inv = 1.0 / d;
    // ---- le corps : bloc par bloc
    vec3 a = (-HALF - o) * inv;
    vec3 b = (HALF - o) * inv;
    vec3 lo = min(a, b);
    vec3 hi = max(a, b);
    float t0 = max(max(lo.x, lo.y), lo.z);
    float t1 = min(min(hi.x, hi.y), hi.z);
    if (t1 > t0) {
        vec3 st = sign(d);
        vec3 p = o + d * (t0 + 0.0005);
        vec3 cell = clamp(floor(p), vec3(-HALF), vec3(HALF - 1.0));
        vec3 side = ((cell + max(st, 0.0)) - o) * inv;
        vec3 dt = abs(inv);
        vec3 n = -st * vec3(equal(vec3(t0), lo));
        float t = t0;
        for (int i = 0; i < 44; i++) {
            if (there(cell)) {
                vec3 q = o + d * t;
                float far = ache(cell);
                float glow = 0.0;
                vec3 on = cell + n;
                if (!there(on)) glow = smoothstep(1.95, 1.05, far) * 0.75;
                vec3 c = stone(cell, q, n, sunV, lowV, glow * uKnob[1].x);
                // tout pres de la plaie, la roche est en fusion
                float melt = smoothstep(1.52, 1.12, far + (h31(cell + 5.0) - 0.5) * 0.30) * uKnob[1].x;
                bool skin = any(greaterThan(abs(cell + 0.5), vec3(HALF - 1.0))) && any(greaterThan(abs(on + 0.5), vec3(HALF)));
                if (skin) melt *= 0.35;
                c = mix(c, magma(q, melt), step(0.5, melt + (h31(floor(q * 4.0)) - 0.5) * 0.5));
                // les fissures : a la limite de deux plaques, dans les joints des blocs
                vec3 f = fract(q);
                float mine = plate(cell);
                float line = 0.0;
                for (int k = 0; k < 3; k++) {
                    if (abs(n[k]) > 0.5) continue;
                    vec3 e = vec3(0.0);
                    e[k] = f[k] < 0.5 ? -1.0 : 1.0;
                    float edge = min(f[k], 1.0 - f[k]);
                    if (edge < 0.25 && plate(cell + e) != mine) line = max(line, edge < 0.125 ? 1.0 : 0.42);
                }
                line *= smoothstep(2.75, 1.25, far) * uKnob[1].x;
                c = mix(c, vec3(1.75, 0.66, 0.16) * (0.75 + 0.35 * uKnob[1].y), line);
                hit = vec4(c, 1.0);
                best = t;
                break;
            }
            if (side.x < side.y && side.x < side.z) {
                t = side.x;
                side.x += dt.x;
                cell.x += st.x;
                n = vec3(-st.x, 0.0, 0.0);
            } else if (side.y < side.z) {
                t = side.y;
                side.y += dt.y;
                cell.y += st.y;
                n = vec3(0.0, -st.y, 0.0);
            } else {
                t = side.z;
                side.z += dt.z;
                cell.z += st.z;
                n = vec3(0.0, 0.0, -st.z);
            }
            if (t > t1) break;
        }
    }
    // ---- les debris : une case sur quelques-unes en tient un, qui tourne sur lui-meme
    vec3 F = normalize(R * vec3(dot(uKnob[2].xyz, X), dot(uKnob[2].xyz, Y), dot(uKnob[2].xyz, M)));
    vec3 from = WOUND * HALF * 0.9;
    const float GAP = 2.3;
    vec3 mid = from + F * 9.0;
    float reach = 17.0 * uKnob[1].x;
    float bb = dot(o - mid, d);
    float cc = dot(o - mid, o - mid) - reach * reach;
    float disc = bb * bb - cc;
    if (disc > 0.0) {
        float r0 = -bb - sqrt(disc);
        float r1 = min(-bb + sqrt(disc), best);
        vec3 st = sign(d);
        vec3 p = (o + d * r0) / GAP;
        vec3 cell = floor(p);
        vec3 side = ((cell + max(st, 0.0)) * GAP - o) * inv;
        vec3 dt = abs(inv) * GAP;
        float t = r0;
        for (int i = 0; i < 40 && t < r1; i++) {
            vec3 at = (cell + 0.5) * GAP;
            vec3 to = at - from;
            float along = dot(to, F);
            float off = length(to - F * along);
            float many = 0.62 * exp(-off * off / (18.0 + along * along * 0.10)) * smoothstep(-5.0, 1.0, along) * exp(-max(along, 0.0) * 0.050) * uKnob[1].x;
            if (h31(cell + 71.0) < many && any(greaterThan(abs(at), vec3(HALF + 0.9)))) {
                float half1 = 0.22 + 0.55 * h31(cell + 13.0) * h31(cell + 29.0) + 0.10;
                vec3 ax = normalize(vec3(h31(cell + 1.0), h31(cell + 2.0), h31(cell + 4.0)) - 0.5 + 0.001);
                mat3 T = spin(ax, h31(cell + 6.0) * 6.28 + uTime * (0.05 + 0.22 * h31(cell + 8.0)));
                vec3 bo = T * (o - at - (vec3(h31(cell + 15.0), h31(cell + 16.0), h31(cell + 18.0)) - 0.5) * 0.7);
                vec3 bd = T * d;
                vec3 bi = 1.0 / bd;
                vec3 l0 = (-half1 - bo) * bi;
                vec3 l1 = (half1 - bo) * bi;
                vec3 mn = min(l0, l1);
                vec3 mx = max(l0, l1);
                float e0 = max(max(mn.x, mn.y), mn.z);
                float e1 = min(min(mx.x, mx.y), mx.z);
                if (e1 > e0 && e0 < best) {
                    vec3 bn = -sign(bd) * vec3(equal(vec3(e0), mn));
                    vec3 q = bo + bd * e0;
                    float close = exp(-max(along, 0.0) * 0.13);
                    vec3 c = stone(cell * 3.0, q * 1.7 + cell, bn, normalize(T * sunV), normalize(T * lowV), 0.0);
                    // la face tournee vers la plaie rougeoie
                    float warm = max(dot(bn, normalize(T * (from - at))), 0.0) * close;
                    c += vec3(1.05, 0.34, 0.09) * warm * 0.9;
                    float melt = step(0.62, h31(floor(q * 3.4) + cell) * (0.55 + close * 0.6));
                    c = mix(c, magma(q + cell, close), melt * step(0.35, h31(cell + 33.0)));
                    hit = vec4(c, 1.0);
                    best = e0;
                    break;
                }
            }
            if (side.x < side.y && side.x < side.z) {
                t = side.x;
                side.x += dt.x;
                cell.x += st.x;
            } else if (side.y < side.z) {
                t = side.y;
                side.y += dt.y;
                cell.y += st.y;
            } else {
                t = side.z;
                side.z += dt.z;
                cell.z += st.z;
            }
        }
    }
    return hit;
}

void main() {
    vec4 soft = texture(uSoft, vUv);
    vec3 dir = look();
    // deux regards par pixel : ses aretes ne sont pas en escalier
    vec3 dx = dFdx(dir) * 0.25;
    vec3 dy = dFdy(dir) * 0.25;
    if (texture(uAway, vUv).r < 1.0e8) {
        oColour = vec4(soft.rgb, 0.0);
        return;
    }
    vec4 m = vec4(0.0);
    if (dot(dir, uKnob[0].xyz) > 0.72) m = 0.5 * (moon(normalize(dir + dx + dy)) + moon(normalize(dir - dx - dy)));
    // la cendre passe devant
    float seen = soft.a * soft.a * uKnob[3].w;
    vec3 c = mix(soft.rgb, m.rgb + soft.rgb * 0.10 * m.a, seen * min(m.a, 1.0));
    oColour = vec4(c, soft.a * (1.0 - m.a) * smoothstep(0.25, 0.75, dir.y) * 0.55);
}

#endif
