// L'ORAGE (cahier §134) : une seule tempete, geante, qui tourne sur elle-meme. Son dessous descend en marches, comme une vis, vers
// un coeur bas d'ou il pleut ; son plafond couvre tout le pays, et un jour vert et malade passe encore dessous, a l'horizon.
//
// uKnob[0] : ou est son coeur (x et z, en blocs autour de l'oeil), son rayon, la hauteur du plafond au-dessus de l'oeil
// uKnob[1] : de combien elle a tourne, la lueur verte, jusqu'ou elle couvre le ciel, d'ou vient le vent (un angle)

const float ROUND = 90000.0;

float high(vec3 p) {
    return p.y + dot(p.xz, p.xz) / ROUND;
}

vec2 turned(vec2 q) {
    float a = uKnob[1].x;
    return vec2(q.x * cos(a) - q.y * sin(a), q.x * sin(a) + q.y * cos(a));
}

/** Le dessous du nuage au-dessus de « p », en blocs plus haut que l'oeil ; « r » : a combien de rayons du coeur. */
float under(vec2 p, int fine, out float r) {
    vec2 q = (p - uKnob[0].xy) / uKnob[0].z;
    r = length(q);
    float s = atan(q.y, q.x) + uKnob[1].x + 1.7 * log(r + 0.12);
    vec2 o = vec2(cos(s), sin(s));
    float in1 = smoothstep(1.75, 1.05, r);
    float wob = vol(vec3(o * 0.21, r * 0.24)).a - 0.5;
    float x = clamp((r - 0.17) / 0.83, 0.0, 1.0) * 4.0 + wob * 1.5 * in1;
    float f = floor(x);
    float t = clamp((f + smoothstep(0.34, 0.90, x - f)) / 4.0, 0.0, 1.0);
    float b = mix(0.33, 1.0, t);
    vec2 m = turned(q);
    // le coeur, bas et bosselle ; au-dela du bord, le plafond et ses poches
    b -= 0.12 * smoothstep(0.26, 0.0, r);
    vec2 drift = p + vec2(uTime * 9.0, uTime * 3.0);
    float bag = vol(vec3(drift / 1900.0, 0.35)).g;
    b += 0.16 * smoothstep(0.95, 2.6, r) - 0.24 * smoothstep(0.25, 0.95, bag) * smoothstep(0.95, 1.7, r);
    if (fine > 0) {
        // les volutes : etirees dans le sens ou elle tourne
        b += (vol(vec3(o * 0.44, r * 1.25 + 0.4)).a - 0.5) * 0.17 * in1;
        vec2 w = mix(drift / uKnob[0].z, m, in1);
        b += (vol(vec3(w * 1.45, 0.3)).a - 0.5) * 0.16;
        if (fine > 1) b += (vol(vec3(w * 4.3, 0.7)).a - 0.5) * 0.085 + (vol(vec3(w * 11.0, 0.1)).a - 0.5) * 0.034;
    }
    return b * uKnob[0].w;
}

vec3 gap(vec3 dir) {
    float up = max(dir.y, 0.0);
    vec2 to = normalize(uKnob[0].xy);
    float side = 0.5 + 0.5 * dot(normalize(dir.xz + 1.0e-4), to);
    vec3 low = mix(vec3(0.36, 0.44, 0.52), vec3(0.68, 0.72, 0.47), side * side * uKnob[1].y);
    vec3 top = mix(vec3(0.10, 0.13, 0.19), vec3(0.10, 0.19, 0.18), side * side);
    vec3 c = mix(low, top, smoothstep(0.0, 0.19, up));
    float veil = vol(vec3(dir.xz * 0.9, up * 3.0 + 0.2)).a;
    return c * (0.72 + 0.56 * veil);
}

void main() {
    vec3 dir = look();
    vec3 back = gap(dir);
    if (beyond() < 40.0) {
        oColour = vec4(back, 0.0);
        return;
    }
    float H = uKnob[0].w;
    float A = max(dot(dir.xz, dir.xz) / ROUND, 1.0e-9);
    float t0 = (-dir.y + sqrt(max(dir.y * dir.y + 4.0 * A * H * 0.18, 0.0))) / (2.0 * A);
    float t1 = min((-dir.y + sqrt(max(dir.y * dir.y + 4.0 * A * H * 1.36, 0.0))) / (2.0 * A), 3800.0);
    vec3 c = back;
    float hit = -1.0;
    float r;
    if (t1 > t0) {
        const int N = 40;
        float span = (t1 - t0) / float(N);
        float t = t0 + span * grain();
        float was = 1.0;
        for (int i = 0; i < N; i++) {
            vec3 p = dir * t;
            float d = under(p.xz, 1, r) - high(p);
            if (d < 0.0) {
                // le point exact, en quatre pas : trouve a peu pres, il laisserait la trame du tirage au sort dans les creux
                float a0 = t - span;
                float a1 = t;
                float d0 = was;
                float d1 = d;
                for (int j = 0; j < 4; j++) {
                    float m = mix(a0, a1, clamp(d0 / max(d0 - d1, 0.001), 0.12, 0.88));
                    vec3 q = dir * m;
                    float dm = under(q.xz, 1, r) - high(q);
                    if (dm < 0.0) { a1 = m; d1 = dm; }
                    else { a0 = m; d0 = dm; }
                }
                hit = mix(a0, a1, clamp(d0 / max(d0 - d1, 0.001), 0.0, 1.0));
                break;
            }
            was = d;
            t += span;
        }
    }
    float cover = 0.0;
    if (hit > 0.0) {
        vec3 p = dir * hit;
        float r2;
        float b = under(p.xz, 2, r);
        vec2 out1 = normalize(p.xz - uKnob[0].xy);
        // LE JOUR QUI RESTE VIENT DE L'HORIZON : il entre la ou le nuage remonte vers le bord du ciel -- le flanc des etages -- et
        // laisse leurs dessous dans l'ombre. Regarde a trois distances, il fait de grandes masses, puis des volutes.
        float e = 10.0 + hit * 0.006;
        float near = clamp((under(p.xz + out1 * e, 2, r2) - b) / e * 0.95, -0.6, 1.0);
        float mid = clamp((under(p.xz + out1 * 62.0, 1, r2) - b) / 62.0 * 1.25, -0.5, 1.0);
        float wide1 = clamp((under(p.xz + out1 * 210.0, 0, r2) - b) / 210.0 * 1.9, 0.0, 1.0);
        float low = smoothstep(1.02, 0.30, b / H);
        float lit = max(0.0, 0.10 + 0.30 * near + 0.52 * mid + 0.42 * wide1);
        lit = lit * lit * 0.9 + lit * 0.35;
        // au-dela du bord, les poches : claires en bas, noires dans les creux
        lit = mix(lit, 0.14 + 0.55 * smoothstep(1.10, 0.86, b / H), smoothstep(1.0, 1.6, r));
        vec3 dark = vec3(0.022, 0.027, 0.046);
        vec3 day = mix(vec3(0.28, 0.325, 0.385), vec3(0.345, 0.415, 0.325), uKnob[1].y * smoothstep(1.3, 0.2, r));
        c = dark + day * (lit + 0.06 * low);
        float any = clamp(abs(near) + 0.5 * mid, 0.0, 1.0);
        // les eclairs, dans la masse
        vec3 q = p + vec3(0.0, 26.0, 0.0);
        c += inner(q) * (0.45 + 0.9 * any);
        cover = smoothstep(uKnob[1].z, uKnob[1].z * 0.72, length(p.xz - uKnob[0].xy)) * smoothstep(3800.0, 2100.0, hit);
        c = mix(back, mix(c, back * 0.8, 0.62 * (1.0 - exp(-hit / 2700.0))), cover);
    }
    // la pluie, sous le coeur : un rideau sombre qu'on voit de loin
    vec2 way = dir.xz / max(length(dir.xz), 1.0e-4);
    vec2 core = uKnob[0].xy + vec2(cos(uKnob[1].w), sin(uKnob[1].w)) * uKnob[0].z * 0.10;
    float along = dot(core, way);
    float wide = uKnob[0].z * 0.44;
    float miss = (core.x * way.y - core.y * way.x) / wide;
    if (along > 0.0 && abs(miss) < 1.0) {
        float y = dir.y / max(length(dir.xz), 1.0e-4) * along;
        float chord = sqrt(1.0 - miss * miss);
        float lean = miss + y / H * 0.34;
        float streak = vol(vec3(lean * 0.9, y / H * 0.06 - uTime * 0.020, 0.4)).a * 0.6 + vol(vec3(lean * 3.1, y / H * 0.16 - uTime * 0.045, 0.8)).a * 0.4;
        float k = (1.0 - exp(-3.6 * chord * smoothstep(0.22, 0.66, streak))) * smoothstep(0.44, 0.24, y / H) * smoothstep(0.0, 0.35, chord);
        k *= hit > 0.0 && hit < along - wide * 0.8 ? 0.0 : 1.0;
        vec3 water = mix(vec3(0.040, 0.055, 0.066), vec3(0.085, 0.125, 0.112), streak) + inner(vec3(way.x * along, y, way.y * along)) * 0.55;
        c = mix(c, water, k * 0.90 * smoothstep(0.3, 1.0, uKnob[1].z / 2400.0));
    }
    // des lambeaux bas, vite emportes vers elle
    if (dir.y > 0.02) {
        vec2 q = dir.xz * (H * 0.46 / dir.y);
        float far = length(q);
        vec2 to = vec2(cos(uKnob[1].w), sin(uKnob[1].w));
        vec2 w = q - to * uTime * 34.0;
        float a = vol(vec3(dot(w, to) / 1700.0, dot(w, vec2(-to.y, to.x)) / 700.0, 0.15)).a;
        a = smoothstep(0.56, 0.80, a + 0.26 * (vol(vec3(w / 300.0, 0.6)).a - 0.5)) * smoothstep(1500.0, 400.0, far) * cover;
        c = mix(c, vec3(0.050, 0.060, 0.082) + inner(vec3(q.x, H * 0.5, q.y)) * 0.4, a * 0.80);
    }
    oColour = vec4(c, 0.0);
}
