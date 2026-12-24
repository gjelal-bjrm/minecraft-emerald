#version 150 core
// CE QUE TOUS LES CIELS DE METEO PARTAGENT (cahier §134) : l'oeil, le bruit, les nuages en volume. Le programme d'un ciel vient a la
// suite. Il rend la couleur du ciel telle qu'on veut la VOIR, et dans « a » ce qu'il laisse paraitre des etoiles.
//
// Deux passes : la premiere, a mi-taille, pour ce qui se traverse (nuages, voiles) ; la seconde (FINE), a pleine taille, pour les
// aretes. La seconde lit la premiere dans uSoft.
uniform sampler2D uAway;
uniform sampler2D uSoft;
uniform sampler3D uNoise;
uniform mat3 uBack;
uniform vec3 uEye;
uniform vec2 uPixel;
uniform float uTime;
uniform vec3 uSunAt;
uniform vec3 uSunIs;
uniform vec3 uSkyIs;
uniform vec4 uKnob[8];
uniform int uLamps;
uniform vec4 uLampAt[8];
uniform vec4 uLampIs[8];
in vec2 vUv;
out vec4 oColour;

const float TAU = 6.2831853;

float hash1(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

vec2 hash2(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    q += dot(q, q.yzx + 33.33);
    return fract((q.xx + q.yz) * q.zy);
}

/** Un decalage different pour chacun des seize pixels d'un carre de quatre : le flou qui suit les fond ensemble. */
float grain() {
    ivec2 p = ivec2(gl_FragCoord.xy) & 3;
    int m[16] = int[16](0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5);
    return (float(m[p.x + p.y * 4]) + 0.5) / 16.0;
}

vec4 vol(vec3 p) {
    return textureLod(uNoise, p, 0.0);
}

/** Un bruit lisse et riche, de zero a un. */
float fog3(vec3 p) {
    return vol(p).a * 0.62 + vol(p * 2.63 + 0.31).a * 0.27 + vol(p * 6.71 + 0.77).a * 0.11;
}

vec3 look() {
    return normalize(uBack * vec3(vUv * 2.0 - 1.0, 1.0));
}

/** A combien de blocs est le decor, au plus loin autour de ce point. */
float beyond() {
    vec2 h = uPixel * 3.0;
    float a = max(texture(uAway, vUv + h).r, texture(uAway, vUv - h).r);
    return max(max(a, texture(uAway, vUv).r), max(texture(uAway, vUv + vec2(h.x, -h.y)).r, texture(uAway, vUv + vec2(-h.x, h.y)).r));
}

float remap(float x, float a, float b) {
    return clamp((x - a) / (b - a), 0.0, 1.0);
}

/** La lumiere renvoyee vers l'avant par une goutte ou un grain (g : de 0, partout, a 1, droit devant). */
float forward(float c, float g) {
    float k = 1.0 + g * g - 2.0 * g * c;
    return (1.0 - g * g) / (4.0 * k * sqrt(k)) ;
}

/** Des etoiles nettes (a pleine taille) ; « thick » : la foule d'une voie lactee, de 0 a 1. */
vec3 suns(vec3 dir, float thick) {
    vec3 sum = vec3(0.0);
    float size = 60.0;
    for (int i = 0; i < 4; i++) {
        vec3 q = dir * size;
        vec3 cell = floor(q);
        vec3 h = fract((cell + vec3(171.0, 233.0, 397.0)) * vec3(0.1031, 0.1030, 0.0973));   // decale : une case a zero alignait les etoiles
        h += dot(h, h.yxz + 33.33);
        h = fract((h.xxy + h.yxx) * h.zyx);
        float many = (i < 2 ? 0.05 : 0.03) + thick * (i < 2 ? 0.03 : 0.34);
        if (h.x < many) {
            float bright = pow(h.y, 6.0);
            float d = length(fract(q) - 0.5 - (h.yzx - 0.5) * 0.5) / size;
            float wide = uPixel.y * (0.78 + 1.7 * bright);
            float beat = 0.75 + 0.25 * sin(uTime * (0.9 + 2.6 * h.z) + h.y * 60.0);
            vec3 tone = mix(vec3(1.05, 0.84, 0.66), vec3(0.70, 0.84, 1.15), h.z);
            sum += tone * exp(-d * d / (wide * wide)) * (0.10 + 0.17 * h.y + 2.2 * bright) * beat;
        }
        size *= 1.9;
    }
    return sum;
}

// ---------------------------------------------------------------- des nuages en volume

/** Une couche : son bas, son haut (en blocs au-dessus de la mer), sa part du ciel (0 a 1), sa matiere par bloc. */
struct Deck {
    float low;
    float high;
    float cover;
    float thick;
    float grainSize;        // la taille d'une volute, en blocs
    vec2 wind;              // blocs par seconde
    float tower;            // 0 : une nappe ; 1 : des tours
    vec3 shade;             // son ombre
    vec3 light;             // ce que le soleil y met
    vec3 under;             // la lumiere d'en bas (le sol, l'horizon)
};

/** Le monde est rond, un peu : une couche de nuages descend vers l'horizon au lieu de s'aplatir en trait. */
float height(vec3 p) {
    return uEye.y + p.y + dot(p.xz, p.xz) / 90000.0;
}

float body(Deck d, vec3 p, float h, bool fine) {
    vec3 q = vec3(uEye.x + p.x + d.wind.x * uTime, h, uEye.z + p.z + d.wind.y * uTime) / d.grainSize;
    vec4 n = vol(q * vec3(1.0, 1.35, 1.0));
    float part = vol(vec3(q.xz * 0.23, 0.13)).a;
    float cover = clamp(d.cover + (part - 0.5) * 1.5, 0.0, 1.0);
    float up = (h - d.low) / (d.high - d.low);
    // une nappe s'arrondit en haut ; une tour garde sa base plate et bourgeonne
    float shape = smoothstep(0.0, 0.09, up) * mix(smoothstep(1.0, 0.45, up), smoothstep(1.02, 0.30 + 0.55 * part, up), d.tower);
    float b = remap(n.r * shape, 1.0 - cover, 1.0) * cover;
    if (b <= 0.0) return 0.0;
    if (fine) {
        vec4 m = vol(q * 4.3 + vec3(0.0, uTime * 0.004, 0.0));
        b = remap(b, (0.62 * m.g + 0.38 * m.b) * 0.42 * (1.0 - 0.6 * b), 1.0);
    }
    return b * d.thick;
}

/** Ce que les lampes de la scene (des eclairs) mettent dans un nuage. */
vec3 inner(vec3 p) {
    vec3 s = vec3(0.0);
    for (int i = 0; i < uLamps; i++) {
        vec3 d = uLampAt[i].xyz - p;
        float k = dot(d, d) / (uLampAt[i].w * uLampAt[i].w);
        s += uLampIs[i].rgb / (1.0 + 9.0 * k) * exp(-1.4 * k);
    }
    return s;
}

/**
 * Le regard traverse la couche. Rend la couleur ramassee et, dans « a », ce qui passe encore au travers.
 * « sun » : d'ou vient la lumiere.
 */
vec4 march(Deck d, vec3 dir, vec3 sun, int steps, float reach, float jitter, out float first) {
    first = 1.0e9;
    // ou le regard entre dans la couche et en sort, le monde etant rond
    float a = (dir.x * dir.x + dir.z * dir.z) / 90000.0;
    float below = d.low - uEye.y;
    float above = d.high - uEye.y;
    float t0;
    float t1;
    if (a < 1.0e-9) {
        t0 = below / max(dir.y, 0.001);
        t1 = above / max(dir.y, 0.001);
    } else {
        float s0 = dir.y * dir.y + 4.0 * a * below;
        float s1 = dir.y * dir.y + 4.0 * a * above;
        if (s1 < 0.0) return vec4(0.0, 0.0, 0.0, 1.0);
        t1 = (-dir.y + sqrt(s1)) / (2.0 * a);
        t0 = s0 < 0.0 ? 0.0 : (-dir.y + sqrt(s0)) / (2.0 * a);
    }
    t0 = max(t0, 0.0);
    t1 = min(t1, reach);
    if (t1 <= t0) return vec4(0.0, 0.0, 0.0, 1.0);
    float span = (t1 - t0) / float(steps);
    float left = 1.0;
    vec3 sum = vec3(0.0);
    float c = dot(dir, sun);
    float phase = 0.55 + 0.85 * forward(c, 0.55) + 0.55 * forward(c, 0.86);
    float t = t0 + span * jitter;
    for (int i = 0; i < steps && left > 0.03; i++) {
        vec3 p = dir * t;
        float h = height(p);
        float b = body(d, p, h, true);
        if (b > 0.0) {
            first = min(first, t);
            // la lumiere qui a traverse le nuage jusqu'ici
            float deep = 0.0;
            float s = d.grainSize * 0.035;
            float at = 0.0;
            for (int j = 0; j < 4; j++) {
                at += s;
                vec3 l = p + sun * at;
                deep += body(d, l, height(l), false) * s;
                s *= 1.9;
            }
            float thru = exp(-deep) * 0.78 + exp(-deep * 0.22) * 0.22;
            float powder = 1.0 - 0.55 * exp(-b * span * 2.0);
            float up = clamp((h - d.low) / (d.high - d.low), 0.0, 1.0);
            vec3 lit = d.light * thru * powder * phase + mix(d.under, d.shade, smoothstep(0.0, 0.55, up)) + inner(p);
            float gone = exp(-b * span);
            sum += lit * (left * (1.0 - gone));
            left *= gone;
        }
        t += span;
    }
    return vec4(sum, left);
}

// ---------------------------------------------------------------- des montagnes de nuages

/** Des cumulus qui montent haut : le pied plat, les flancs en chou-fleur. */
struct Peaks {
    float low;              // leur pied, le sommet des plus hautes (en blocs au-dessus de la mer)
    float high;
    float cover;            // -1 : aucune ; 0 : quelques-unes ; 1 : partout
    float size;             // la largeur d'un banc, en blocs
    vec2 wind;
    vec4 wall;              // un mur en plus : vers ou (x, z), a combien de blocs, son epaisseur (0 : pas de mur)
    float wide;             // la demi-largeur de ce mur
    float open;             // une clairiere au-dessus de l'oeil, en blocs : un ventre de nuage au zenith ferait un ciel gris
    float gloom;            // jusqu'ou, de bas en haut, le soleil n'entre pas (0 : il eclaire tout)
    vec3 shade;             // leur ombre, en haut ; la lumiere d'en bas ; ce que le soleil y met
    vec3 under;
    vec3 light;
};

/** De pres (1) les bourgeons ont leurs propres bourgeons ; de loin (0) un pixel les avalerait. */
float gNear = 0.0;
/** Ce que les bourgeons ont creuse la ou l'on vient de regarder : 0 une bosse, 1 un creux. */
float gLace = 0.0;

/** Ce qu'il y a de matiere en « p » : rien sous zero. */
float peak(Peaks d, vec3 p, float h, bool fine) {
    float up = (h - d.low) / (d.high - d.low);
    if (up <= 0.0 || up >= 1.0) return -1.0;
    vec2 w = vec2(uEye.x + p.x + d.wind.x * uTime, uEye.z + p.z + d.wind.y * uTime) / d.size;
    vec4 far = vol(vec3(w * 0.31, 0.21));
    float bank = (far.a - 0.5) * 2.3 + d.cover;
    float core = 0.0;
    float slope = 1.0;
    if (d.wall.w > 0.0) {
        vec2 q = vec2((dot(p.xz, d.wall.xy) - d.wall.z) / d.wall.w, dot(p.xz, vec2(-d.wall.y, d.wall.x)) / d.wide);
        // ses bouts s'effilochent : un bord net en ferait un cylindre
        core = smoothstep(1.22, 0.30, length(q) + (far.g - 0.5) * 0.9 * smoothstep(0.45, 0.9, abs(q.y)));
        bank += 2.2 * core;
        slope = 1.0 - 0.50 * smoothstep(0.30, 1.0, abs(q.y));                // et ils descendent : une falaise de nuage ne finit pas a pic
    }
    if (d.open > 0.0) bank -= 1.7 * smoothstep(d.open, d.open * 0.40, length(p.xz + (far.gb - 0.5) * d.open * 0.9));
    if (bank < -0.85) return -1.0;
    vec4 heap = vol(vec3(w * 0.93, 0.63));
    float tall = bank + (heap.a - 0.5) * 1.5;
    if (tall <= -0.35) return -1.0;
    // des flancs raides et des tetes rondes, jamais des cones ; et seul le coeur d'un banc monte haut : un petit nuage reste bas
    float dome = 1.0 - clamp(tall * 1.75, 0.0, 1.0);
    float top = tall < 0.0 ? tall : (1.0 - dome * dome) * mix(0.24, 0.62 + 0.62 * far.g, smoothstep(-0.45, 0.60, bank)) * slope;
    float c = min(top - up, up * 7.0);
    if (c < -0.24) return -1.0;
    vec3 q3 = vec3(w.x, h / d.size - uTime * 0.0006, w.y);
    // le relief creuse plus qu'il ne pousse : autant des deux cotes, il ferait des filets au-dessus des tetes
    float knot = (vol(q3 * 1.7 + 0.13).r - 0.52) * 0.95;
    if (knot > 0.0) knot /= 1.0 + 1.7 * knot;
    else knot *= 1.0 - 0.55 * core * smoothstep(0.0, 0.14, c);             // un mur n'a pas de trous : on y verrait le bleu
    float b = c * 1.25 + knot + 0.02;
    if (b <= 0.0 || !fine) return b;
    vec4 m = vol(q3 * 6.1 + 0.4);
    float lace = 0.52 * m.g + 0.30 * m.b + 0.18 * vol(q3 * 17.3 + 0.8).g;
    if (gNear > 0.02) {
        vec4 bud = vol(q3 * 21.0 + 0.3);
        lace += gNear * ((bud.g - 0.5) * 0.34 + (vol(q3 * 57.0 + 0.7).g - 0.5) * 0.20);
    }
    gLace = lace;
    return b - lace * 0.36 * (1.0 - 0.5 * min(b, 1.0));
}

/** Le regard avance a grands pas dans le vide, a petits pas dans le nuage. Rend la couleur ramassee et, dans « a », ce qui passe encore. */
vec4 climb(Peaks d, vec3 dir, vec3 sun, float reach, float jitter, out float first) {
    first = 1.0e9;
    float a = max((dir.x * dir.x + dir.z * dir.z) / 90000.0, 1.0e-9);
    float below = d.low - uEye.y;
    float above = d.high - uEye.y;
    float s1 = dir.y * dir.y + 4.0 * a * above;
    if (s1 < 0.0) return vec4(0.0, 0.0, 0.0, 1.0);
    float s0 = dir.y * dir.y + 4.0 * a * below;
    float t0 = s0 < 0.0 ? 0.0 : max((-dir.y + sqrt(s0)) / (2.0 * a), 0.0);
    float t1 = min((-dir.y + sqrt(s1)) / (2.0 * a), reach);
    if (d.wall.w > 0.0 && d.cover < -0.9) {
        // rien que le mur : on va droit a lui
        float k = dot(dir.xz, d.wall.xy);
        if (k < 0.02) return vec4(0.0, 0.0, 0.0, 1.0);
        t0 = max(t0, (d.wall.z - d.wall.w * 1.35) / k);
        t1 = min(t1, (d.wall.z + d.wall.w * 1.35) / k);
    }
    if (t1 <= t0) return vec4(0.0, 0.0, 0.0, 1.0);
    float left = 1.0;
    vec3 sum = vec3(0.0);
    float c = dot(dir, sun);
    float glow1 = min(forward(c, 0.60) * 0.50 + forward(c, 0.86) * 0.32, 3.2);
    float big = clamp(t0 * 0.045, 55.0, 260.0);
    float small = big * 0.19;
    float t = t0 + big * jitter;
    int empty = -1;
    for (int i = 0; i < 72 && t < t1 && left > 0.03; i++) {
        vec3 p = dir * t;
        float h = height(p);
        if (empty < 0) {
            if (peak(d, p, h, false) > 0.0) {
                empty = 0;
                small = big * 0.19;
                t = max(t - big, t0) + small * jitter;
            } else {
                big = clamp(t * 0.045, 55.0, 260.0);
                t += big;
            }
            continue;
        }
        gNear = smoothstep(5200.0, 1300.0, t);
        float b = peak(d, p, h, true);
        float dent = gLace;
        if (b > 0.0) {
            empty = 0;
            first = min(first, t);
            float dense = smoothstep(0.0, mix(0.16, 0.09, gNear), b);
            float k = 1.0 - exp(-dense * small * 0.045);
            float up = clamp((h - d.low) / (d.high - d.low), 0.0, 1.0);
            // vers le soleil, de tout pres a loin : le relief, puis les grandes ombres
            float b1 = peak(d, p + sun * d.size * 0.010, h + sun.y * d.size * 0.010, true);
            float b2 = peak(d, p + sun * d.size * 0.045, h + sun.y * d.size * 0.045, false);
            float b3 = peak(d, p + sun * d.size * 0.170, h + sun.y * d.size * 0.170, false);
            float open = 0.50 + (b - b1) * 2.4 + (b - b2) * 0.85 - 0.42 * smoothstep(-0.05, 0.45, b3);
            // jamais blanche a plat : meme en plein soleil, la matiere garde ses bosses
            float shape = 1.0 - exp(-1.35 * max(open, 0.0));
            open = shape * mix(0.16, 1.0, smoothstep(d.gloom * 0.70 - 0.01, d.gloom * 1.35, up));
            vec3 dark = mix(d.under, d.shade, smoothstep(0.0, 0.42, up));
            vec3 lit = dark * (0.66 + 0.52 * shape) + d.light * open * open * (1.10 + glow1 * 0.62);
            // un creux garde son ombre meme en plein soleil : c'est elle qui dessine le chou-fleur (a l'ombre, il ferait des taches)
            lit *= 1.0 + (0.14 - 0.46 * smoothstep(0.30, 0.74, dent)) * smoothstep(0.16, 0.46, open);
            // le bord mince, devant le soleil, prend feu
            lit += d.light * glow1 * (1.0 - dense) * 1.7;
            sum += (lit + inner(p)) * (left * k);
            left *= 1.0 - k;
        } else if (++empty > 6) {
            empty = -1;
        }
        t += small;
    }
    return vec4(sum, left);
}
