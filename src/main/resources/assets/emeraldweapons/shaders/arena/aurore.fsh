// L'AURORE (cahier §134) : de grands rideaux de lumiere, dresses dans le ciel. Chacun est une nappe debout, plissee par le vent
// d'en haut : une frange rose a son pied, le vert, puis le violet qui se perd parmi les etoiles.
//
// uKnob[0] : leur force, l'eveil (une vague qui court dans les plis), la part du ciel qu'ils couvrent, leur derive ; uKnob[1] : ou est
// la lune, et sa clarte.

#ifndef FINE

const int STEPS = 26;

/** Ce que porte la colonne d'air plantee en « p » : les plis d'un rideau, ses rayons, et jusqu'ou elle monte. */
vec3 column(vec2 p) {
    float t = uTime;
    vec2 w = vec2(vol(vec3(p * 0.050, 0.15 + t * 0.0016)).a, vol(vec3(p * 0.050 + 0.43, 0.65 + t * 0.0016)).a) - 0.5;
    vec2 q = p + w * 7.0 + vec2(t * 0.012, t * 0.005) * uKnob[0].w;
    float n = vol(vec3(q.x * 0.034, q.y * 0.085, 0.31 + t * 0.0011)).a;
    float fold = abs(n - 0.50);
    float sheet = exp(-fold * 62.0) + 0.16 * exp(-fold * 15.0);
    // un second rideau, plus mince, au large du premier
    float m = vol(vec3(q.x * 0.040 + 0.5, q.y * 0.090 + 0.2, 0.77 + t * 0.0013)).a;
    sheet += 0.62 * exp(-abs(m - 0.52) * 75.0);
    float where = smoothstep(0.30, 0.62, vol(vec3(p * 0.020 + 0.2, 0.5 + t * 0.0010)).a + uKnob[0].z);
    float ray = vol(vec3(q * 0.62, t * 0.010)).a * 0.6 + vol(vec3(q * 1.9, t * 0.022)).a * 0.4;
    // l'eveil : une vague de lumiere qui remonte les plis
    float wave = pow(0.5 + 0.5 * sin(q.x * 1.25 + q.y * 0.6 - t * 2.3), 5.0) * uKnob[0].y;
    float k = sheet * where * (0.30 + 1.9 * smoothstep(0.36, 0.74, ray)) * (1.0 + 2.2 * wave);
    return vec3(k, 0.30 + 1.05 * smoothstep(0.34, 0.76, ray) + 0.35 * wave, wave);
}

void main() {
    vec3 dir = look();
    float up = max(dir.y, 0.0);
    vec3 back = mix(vec3(0.075, 0.150, 0.250), vec3(0.010, 0.020, 0.058), smoothstep(0.0, 0.45, up));
    if (beyond() < 40.0) {
        oColour = vec4(back, 0.0);
        return;
    }
    vec3 c = back;
    vec3 sum = vec3(0.0);
    if (dir.y > 0.035) {
        float jitter = grain();
        vec2 way = dir.xz / dir.y;
        float dim = smoothstep(0.035, 0.16, dir.y);
        for (int i = 0; i < STEPS; i++) {
            float s = (float(i) + jitter) / float(STEPS);
            float h = 1.0 + 1.55 * s * s;                          // serre au pied, ou tout se joue
            vec3 col = column(way * h * 3.0);
            float tall = col.y;
            float y = (h - 1.0) / tall;
            float body = smoothstep(0.0, 0.035, y) * exp(-y * 3.4) * smoothstep(1.35, 0.6, y);
            vec3 hue = mix(vec3(0.16, 1.05, 0.52), vec3(0.12, 0.70, 0.86), smoothstep(0.05, 0.42, y));
            hue = mix(hue, vec3(0.62, 0.22, 1.05), smoothstep(0.26, 0.85, y));
            hue = mix(vec3(1.15, 0.30, 0.72), hue, smoothstep(0.0, 0.075 + 0.05 * col.z, y));
            sum += hue * (col.x * body * (0.35 + 1.9 * s) * dim);
        }
        sum *= 5.2 / float(STEPS) * uKnob[0].x;
    }
    c += sum;
    // l'air glace luit d'en dessous
    c += vec3(0.05, 0.16, 0.14) * exp(-up * 5.5) * uKnob[0].x * (0.8 + 0.5 * uKnob[0].y);
    // la lune, et son halo de glace
    float m = acos(clamp(dot(dir, uKnob[1].xyz), -1.0, 1.0));
    c += vec3(0.50, 0.62, 0.82) * uKnob[1].w * (0.30 * exp(-m * 7.5) + 0.055 * exp(-m * 1.7));
    float halo = m - 0.384;
    c += mix(vec3(0.62, 0.50, 0.44), vec3(0.42, 0.56, 0.78), smoothstep(-0.02, 0.03, halo)) * uKnob[1].w * 0.15 * exp(-halo * halo / (halo < 0.0 ? 0.00012 : 0.0022));
    float bright = dot(sum, vec3(0.3, 0.5, 0.2));
    oColour = vec4(c, clamp(1.0 - bright * 0.9, 0.15, 1.0) * smoothstep(0.0, 0.16, up));
}

#else

void main() {
    vec4 soft = texture(uSoft, vUv);
    vec3 dir = look();
    // la lune du jeu : carree, claire, ses taches en gros pixels
    vec3 T = uKnob[1].xyz;
    vec3 X = normalize(cross(vec3(0.0, 1.0, 0.0), T));
    vec2 q = vec2(dot(dir, X), dot(dir, cross(T, X))) / max(dot(dir, T), 0.05) / 0.052;
    float pix = min(length(fwidth(q)), 0.2);         // avant tout retour : au bord d'une feuille, la carte n'en saurait rien
    if (texture(uAway, vUv).r < 1.0e8) {
        oColour = vec4(soft.rgb, 0.0);
        return;
    }
    vec3 c = soft.rgb + suns(dir, 0.05) * soft.a * uKnob[0].x;
    float in1 = smoothstep(1.0 + pix, 1.0 - pix, max(abs(q.x), abs(q.y))) * step(0.5, dot(dir, T));
    vec2 cell = floor((q + 1.0) * 4.0);
    float sea = hash1(floor(cell / 2.0) + 5.0) * 0.55 + hash1(cell + 11.0) * 0.45;
    vec3 face = mix(vec3(0.98, 1.00, 1.04), vec3(0.66, 0.74, 0.88), step(0.56, sea));
    oColour = vec4(mix(c, face * 1.12, in1 * uKnob[1].w), 0.0);
}

#endif
