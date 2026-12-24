// LA BATTUE (cahier §134) : l'aube d'une chasse. Le soleil sort a peine de terre et met le feu, par-dessous, a un ciel de nuages en
// rangs que le vent emporte ; en face, la lune pale n'est pas encore couchee.
//
// uKnob[0] : ou est le soleil, et sa force ; uKnob[1] : ou est la lune, et sa clarte ; uKnob[2] : d'ou vient le vent (x, z), la
// bourrasque, la part du ciel que les nuages prennent.

#ifndef FINE

const float HIGH = 1250.0;

/** Les nuages en rangs, au-dessus de « p » (en blocs) : de 0, rien, a 1. */
float rows(vec2 p, bool fine) {
    vec2 w = uKnob[2].xy;
    vec2 q = p - w * uTime * 42.0;
    vec2 a = vec2(dot(q, w), dot(q, vec2(-w.y, w.x)));
    float big = vol(vec3(a.x / 7200.0, a.y / 4200.0, 0.21)).a;
    vec2 bend = vec2(vol(vec3(a / 5200.0, 0.63)).a - 0.5, vol(vec3(a / 5200.0 + 0.4, 0.13)).a - 0.5) * 900.0;
    // en travers du vent, des rides serrees ; dans son sens, elles s'allongent
    float wave = vol(vec3((a.x + bend.x) / 1300.0, (a.y + bend.y) / 3400.0, 0.44)).a;
    float cell = vol(vec3((a.x + bend.x * 0.4) / 1500.0, (a.y + bend.y * 0.4) / 2300.0, 0.77)).g;
    float d = (big - 0.5) * 1.7 + (wave - 0.5) * 1.5 + (cell - 0.45) * 0.62 + (uKnob[2].w - 0.5);
    if (fine) d += (vol(vec3(a / 520.0, 0.3)).a - 0.5) * 0.42 + (vol(vec3(a / 210.0, 0.6)).a - 0.5) * 0.18;
    return smoothstep(0.02, 0.46, d);
}

void main() {
    vec3 dir = look();
    float up = max(dir.y, 0.0);
    vec3 S = uKnob[0].xyz;
    float on = uKnob[0].w;
    float side = dot(normalize(dir.xz + 1.0e-4), normalize(S.xz));
    float to = 0.5 + 0.5 * side;
    float ang = acos(clamp(dot(dir, S), -1.0, 1.0));
    // cote soleil : l'or, le corail, le mauve ; en face : la bande rose, posee sur l'ombre bleue de la terre
    vec3 a0 = mix(vec3(0.255, 0.300, 0.430), vec3(1.30, 0.60, 0.20), to * to * to);
    vec3 a1 = mix(vec3(0.560, 0.380, 0.460), vec3(1.02, 0.430, 0.265), to * to);
    vec3 a2 = mix(vec3(0.235, 0.290, 0.460), vec3(0.500, 0.315, 0.430), to);
    vec3 a3 = vec3(0.072, 0.120, 0.265);
    vec3 c = mix(a0, a1, smoothstep(0.0, mix(0.17, 0.10, to), up));
    c = mix(c, a2, smoothstep(0.08, 0.34, up));
    c = mix(c, a3, smoothstep(0.26, 0.88, up));
    c += vec3(1.15, 0.52, 0.16) * (exp(-ang * 5.0) * 0.55 + exp(-ang * 1.7) * 0.16) * on;
    if (beyond() < 40.0) {
        oColour = vec4(c, 0.0);
        return;
    }
    // les rayons du soleil, en eventail
    vec3 X = normalize(cross(S, vec3(0.0, 1.0, 0.0)));
    vec3 Y = cross(X, S);
    float fan = atan(dot(dir, Y), dot(dir, X));
    float ray = vol(vec3(cos(fan) * 1.7, sin(fan) * 1.7, 0.3 + uTime * 0.004)).a;
    c += vec3(0.95, 0.46, 0.18) * smoothstep(0.50, 0.78, ray) * exp(-ang * 2.1) * 0.42 * on;
    float left = 1.0;
    if (dir.y > 0.012) {
        // le monde est rond : la nappe descend jusqu'a l'horizon
        float A = max(dot(dir.xz, dir.xz) / 2400000.0, 1.0e-9);
        float t = (-dir.y + sqrt(dir.y * dir.y + 4.0 * A * HIGH)) / (2.0 * A);
        vec2 p = dir.xz * t + uEye.xz;
        float d = rows(p, true);
        if (d > 0.002) {
            vec2 L = normalize(S.xz);
            // le soleil rase la nappe par-dessous : chaque ride qui le regarde s'allume
            float near = d - rows(p + L * 85.0, true);
            float far = d - rows(p + L * 330.0, false);
            float lit = clamp(0.30 + near * 0.95 + far * 0.80 - 0.18 * d, 0.0, 1.0);
            lit = lit * lit * 1.35 + 0.12 * lit;
            float warm = exp(-ang * 1.15);
            vec3 fire = mix(vec3(0.86, 0.300, 0.330), vec3(1.42, 0.460, 0.200), smoothstep(0.05, 0.45, warm));
            fire = mix(fire, vec3(2.30, 1.18, 0.42), smoothstep(0.42, 0.85, warm));
            vec3 dull = mix(vec3(0.150, 0.155, 0.250), vec3(0.310, 0.155, 0.205), smoothstep(0.05, 0.50, warm));
            vec3 cloud = mix(dull, fire, clamp(lit, 0.0, 1.25)) * (0.75 + 0.35 * on);
            float air = exp(-t / 15000.0);
            float k = d * (0.55 + 0.40 * d) * air * smoothstep(0.012, 0.05, dir.y);
            c = mix(c, cloud, k);
            left = 1.0 - k;
        }
    }
    oColour = vec4(c, left);
}

#else

/** Ou tombe « dir » sur le carre dresse face a « T » : son bord est a 1. */
vec2 plane(vec3 dir, vec3 T, float half1) {
    vec3 X = normalize(cross(vec3(0.0, 1.0, 0.0), T));
    return vec2(dot(dir, X), dot(dir, cross(T, X))) / max(dot(dir, T), 0.05) / half1;
}

float square(vec2 q, float ahead) {
    float pix = min(length(fwidth(q)), 0.2);
    return smoothstep(1.0 + pix, 1.0 - pix, max(abs(q.x), abs(q.y))) * step(0.5, ahead);
}

void main() {
    vec4 soft = texture(uSoft, vUv);
    vec3 dir = look();
    float open = step(1.0e8, texture(uAway, vUv).r);
    vec3 c = soft.rgb;
    // le soleil du jeu est carre ; celui-ci sort de terre, rouge en bas
    vec2 q = plane(dir, uKnob[0].xyz, 0.060);
    vec3 disc = mix(vec3(2.1, 0.62, 0.16), vec3(2.9, 1.75, 0.80), smoothstep(-1.0, 0.7, q.y));
    c = mix(c, disc, square(q, dot(dir, uKnob[0].xyz)) * (0.35 + 0.65 * soft.a) * uKnob[0].w * open);
    // et la lune, en face, pas encore couchee
    q = plane(dir, uKnob[1].xyz, 0.082);
    vec2 cell = floor((q + 1.0) * 4.0);
    float sea = hash1(floor(cell / 2.0) + 5.0) * 0.55 + hash1(cell + 11.0) * 0.45;
    vec3 face = mix(vec3(0.92, 0.90, 0.92), vec3(0.66, 0.68, 0.78), step(0.56, sea));
    c = mix(c, c * 0.30 + face * 0.78, square(q, dot(dir, uKnob[1].xyz)) * soft.a * uKnob[1].w * open);
    oColour = vec4(c, 0.0);
}

#endif
