// LA NUIT D'ARCENCIUM (cahier §134) : le ciel s'ouvre sur une voie lactee ou brulent cinq couleurs ; tout autour du pays se dressent
// des orages hauts comme des montagnes, chacun eclaire de l'interieur par la sienne.
//
// uKnob[0] a [4] : un orage -- son axe (x, z, en blocs autour de l'oeil), son rayon, son sommet au-dessus de l'oeil ; du plus proche
// au plus lointain. uKnob[5] : la braise qui couve dans les quatre premiers ; uKnob[6] : leur pied, la force de la voie lactee, la
// braise du cinquieme ; uKnob[7] : le pole de la voie lactee, et ou est son coeur.

vec3 hue(int i) {
    return i == 0 ? vec3(1.00, 0.24, 0.80) : i == 1 ? vec3(0.18, 0.46, 1.15) : i == 2 ? vec3(1.10, 0.66, 0.16) : i == 3 ? vec3(0.16, 0.95, 0.42) : vec3(1.10, 0.16, 0.20);
}

#ifndef FINE

const vec3 KEY = vec3(0.36, 0.78, 0.51);

float storm(vec4 t, vec3 p, float seed, int fine) {
    float h = p.y + dot(p.xz, p.xz) / 90000.0;
    float up = (h - uKnob[6].x) / (t.w - uKnob[6].x);
    if (up <= 0.0 || up >= 1.0) return 0.0;
    // un tronc large, resserre aux deux tiers ; l'enclume s'etale en nappe, et un dome la creve au-dessus du tronc
    float anvil = smoothstep(0.74, 0.86, up);
    float wide = 1.02 - 0.24 * smoothstep(0.05, 0.60, up) + 0.78 * anvil - 0.85 * smoothstep(0.90, 0.97, up);
    vec2 q = (p.xz - t.xy) / t.z - vec2(0.42, 0.16) * anvil * smoothstep(1.0, 0.92, up);
    float c = (1.0 - length(q) / wide) * smoothstep(0.0, 0.07, up) * smoothstep(1.0, 0.95, up);
    if (c < -0.42) return 0.0;
    vec3 w = vec3(p.x, h * 1.1 - uTime * 4.0, p.z);
    vec4 n = vol(w / 1040.0 + seed * 0.37);
    // l'enclume s'effiloche : le vent d'en haut l'etire et la dechire
    float torn = vol(vec3(p.x * 0.30 + p.z * 0.95, h * 1.6, p.x * 0.95 - p.z * 0.30) * vec3(1.0, 1.0, 0.34) / 1500.0 + seed * 0.21).a;
    float b = c * mix(2.15, 1.35, anvil) + mix((n.r - 0.60) * 1.25, (torn - 0.57) * 2.2 + (n.r - 0.60) * 0.7, anvil);
    if (b <= 0.0 || fine == 0) return clamp(b, 0.0, 1.0);
    vec4 m = vol(w / 330.0 + seed * 0.11);
    b -= (0.62 * m.g + 0.38 * m.b - 0.10) * 0.62 * (1.0 - 0.6 * b);
    return clamp(b, 0.0, 1.0);
}

vec3 galaxy(vec3 dir) {
    vec3 G = normalize(uKnob[7].xyz);
    float b = dot(dir, G);
    vec3 X = normalize(cross(G, vec3(0.0, 1.0, 0.0)));
    vec3 Y = cross(X, G);
    float l = atan(dot(dir, Y), dot(dir, X)) - uKnob[7].w;
    float heart = 0.5 + 0.5 * cos(l);
    heart *= heart;
    float n = fog3(dir * 0.70 + 0.13);
    float fine = fog3(dir * 2.3 + 0.51);
    float wide = 0.085 + 0.090 * heart;
    float y = b + (n - 0.5) * 0.13;
    float band = exp(-y * y / (wide * wide));
    float halo = exp(-y * y / (wide * wide * 6.0));
    // les bras de poussiere : le long du milieu, avec des branches
    float dust = fog3(dir * 1.35 + vec3(0.2, 0.7, 0.4));
    float mid = y + (fog3(dir * 0.95 + 0.77) - 0.5) * 0.16;
    float lane = smoothstep(0.46, 0.70, dust * 0.80 + 0.20 * exp(-pow(mid / (wide * 0.55), 2.0)) + 0.16 * (fine - 0.5));
    vec3 c = mix(vec3(0.24, 0.33, 0.70), vec3(1.05, 0.80, 0.62), heart * 0.85) * (band * (0.42 + 0.85 * smoothstep(0.38, 0.66, fine)) + 0.22 * halo);
    c *= 1.0 - 0.86 * lane * smoothstep(0.05, 0.6, band);
    // des nuees qui brillent d'elles-memes : les cinq couleurs
    for (int i = 0; i < 9; i++) {
        float f = float(i);
        vec2 at = vec2(-2.75 + 0.69 * f + 0.22 * sin(f * 2.4), 0.105 * sin(f * 2.1 + 0.8));
        vec2 q = vec2(mod(l - at.x + 3.14159, TAU) - 3.14159, b - at.y);
        float r = length(q) + (fine - 0.5) * 0.17 + (n - 0.5) * 0.12;
        float s = 0.060 + 0.045 * fract(f * 0.618);
        float cloud = smoothstep(s * 1.9, s * 0.1, r);
        c += hue(int(mod(f * 2.0, 5.0))) * cloud * cloud * (0.35 + 1.5 * smoothstep(0.42, 0.72, fine)) * 0.75;
    }
    return c;
}

void main() {
    vec3 dir = look();
    float up = max(dir.y, 0.0);
    vec3 back = mix(vec3(0.125, 0.165, 0.330), vec3(0.018, 0.022, 0.066), smoothstep(0.0, 0.46, up));
    if (beyond() < 40.0) {
        oColour = vec4(back, 0.0);
        return;
    }
    vec3 c = back;
    float clear = smoothstep(0.0, 0.22, up);
    c += galaxy(dir) * uKnob[6].y * (0.30 + 0.70 * clear);
    float left = 1.0;
    vec3 sum = vec3(0.0);
    float flatK = max(dot(dir.xz, dir.xz), 1.0e-5);
    for (int i = 0; i < 5 && left > 0.02; i++) {
        vec4 t = uKnob[i];
        float R = t.z * 2.3;
        float m = dot(t.xy, dir.xz) / flatK;
        vec2 off = dir.xz * m - t.xy;
        float s = R * R - dot(off, off);
        if (m < 0.0 || s <= 0.0 || t.z < 1.0) continue;
        float half1 = sqrt(s / flatK);
        float t0 = max(m - half1, 30.0);
        float t1 = m + half1;
        // et entre son pied et son sommet
        if (dir.y > 0.001) {
            t0 = max(t0, (uKnob[6].x - 60.0) / dir.y * 0.8);
            t1 = min(t1, t.w / dir.y);
        }
        if (t1 <= t0) continue;
        const int N = 48;
        float span = (t1 - t0) / float(N);
        float at = t0 + span * grain();
        float seed = float(i) * 1.7;
        vec3 ember = hue(i) * (i < 4 ? uKnob[5][i] : uKnob[6].z);
        for (int j = 0; j < N && left > 0.02; j++) {
            vec3 p = dir * at;
            float b = storm(t, p, seed, 1);
            if (b > 0.0) {
                float hh = clamp((p.y - uKnob[6].x) / (t.w - uKnob[6].x), 0.0, 1.0);
                float k = 1.0 - exp(-smoothstep(0.0, 0.26, b) * span * mix(0.046, 0.012, smoothstep(0.74, 0.84, hh)));
                // la lumiere du ciel, d'en haut et de cote : elle sculpte les bourgeons
                float near = b - storm(t, p + KEY * 38.0, seed, 1);
                float far = b - storm(t, p + KEY * 150.0, seed, 0);
                float open = clamp(0.26 + near * 2.6 + far * 0.70, 0.0, 1.0);
                vec3 star = mix(vec3(0.022, 0.027, 0.062), vec3(0.42, 0.50, 0.82), open * open * (0.22 + 0.78 * hh));
                vec2 q = (p.xz - t.xy) / t.z;
                float core = exp(-dot(q, q) * 1.7) * smoothstep(1.05, 0.15, hh);
                // la lueur du dedans passe par les creux, et laisse les bourgeons sombres
                float thin = 0.16 + 1.25 * pow(clamp(0.72 - near * 2.2 - b * 0.35, 0.0, 1.0), 1.5);
                vec3 lit = star + (inner(p) + ember * core) * thin;
                sum += lit * k * left;
                left *= 1.0 - k;
            }
            at += span;
        }
    }
    c = c * left + sum;
    // tout au bord, l'air du pays
    c = mix(c, vec3(0.110, 0.146, 0.290) + inner(dir * 1500.0) * 0.12, exp(-up * 24.0) * 0.70);
    oColour = vec4(c, left * clear);
}

#else

void main() {
    vec4 soft = texture(uSoft, vUv);
    if (texture(uAway, vUv).r < 1.0e8 || soft.a < 0.004) {
        oColour = vec4(soft.rgb, 0.0);
        return;
    }
    vec3 dir = look();
    float thick = clamp(dot(soft.rgb, vec3(0.3, 0.5, 0.2)) * 1.5 - 0.08, 0.0, 1.0);
    oColour = vec4(soft.rgb + suns(dir, thick) * soft.a * uKnob[6].y, 0.0);
}

#endif
