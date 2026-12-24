#version 150 core
// L'image finie du jeu, l'air de l'arene, puis le phenomene et son halo.
uniform sampler2D uScene;
uniform sampler2D uAway;
uniform sampler2D uLayer;
uniform sampler2D uBloom;
uniform sampler2D uWarp;
uniform mat3 uBack;
uniform vec3 uEye;
uniform vec2 uPixel;
uniform float uTime;
uniform float uHasWarp;
uniform float uGlare;

uniform float uInside;
uniform float uHome;        // 1 dehors ; sous un toit, les tons lachent ce qui est pres
uniform vec4 uFog;          // couleur, epaisseur
uniform vec4 uMist;         // couleur, force
uniform float uMistTop;
uniform vec3 uLow;
uniform vec3 uHigh;
uniform vec3 uDark;
uniform vec3 uLit;
uniform vec3 uCloud;        // part des nuages, allure, etoiles
uniform vec4 uTone;         // clarte, saturation, contraste, ombre des bords
uniform vec3 uTint;
uniform vec3 uShade;        // la teinte des ombres
uniform vec3 uFlash;
// le pays ouvert (les meteos)
uniform sampler2D uHeaven;  // le ciel peint : sa couleur, et ce qu'il laisse voir des etoiles
uniform sampler2D uBeams;
uniform vec2 uPainted;      // y a-t-il un ciel peint, des rayons
uniform vec3 uShaftIs;
uniform vec3 uHaze;         // la brume commence, prend la couleur du ciel de tant a tant
uniform vec3 uShut;         // elle ferme la vue de tant a tant, et a quel point
uniform float uMistBase;
uniform vec3 uKeyAt;        // une lumiere du ciel tout entier : d'ou, sa couleur
uniform vec3 uKeyIs;
uniform float uLampReach;
uniform int uLamps;
uniform vec4 uLampAt[8];
uniform vec4 uLampIs[8];

in vec2 vUv;
flat in float vDazzle;      // l'oeil se ferme un peu quand la lumiere remplit la vue
out vec4 oColour;

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

float cloud(vec2 p) {
    float s = 0.0;
    float k = 0.5;
    mat2 turn = mat2(0.80, 0.60, -0.60, 0.80) * 2.03;
    for (int i = 0; i < 5; i++) {
        s += k * noise(p);
        p = turn * p + 3.7;
        k *= 0.5;
    }
    return s;
}

/** Le ciel de l'arene : un degrade, et des nuages qui en prennent la clarte. */
vec3 sky(vec3 dir) {
    // sous l'horizon aussi : qui vole au-dessus de l'arene voit une mer de nuages, pas un aplat
    float up = abs(dir.y);
    vec3 c = mix(uLow, uHigh, smoothstep(0.0, 0.62, pow(up, 0.72)));
    if (uCloud.z > 0.001) {
        vec2 q = dir.xz / (abs(dir.y) + 0.35) * 90.0;
        vec2 cell = floor(q);
        float n = hash(cell);
        float spark = step(0.965, n) * smoothstep(0.42, 0.05, length(fract(q) - 0.5)) * (0.55 + 0.45 * sin(uTime * (1.0 + 3.0 * n) + n * 60.0));
        c += vec3(0.85, 0.80, 1.05) * spark * uCloud.z;
    }
    if (uCloud.x > 0.001) {
        vec2 p = dir.xz / (up + 0.11) * 0.80 + (dir.y < 0.0 ? 31.7 : 0.0) + vec2(uTime * 0.012, uTime * 0.007) * uCloud.y;
        float a = cloud(p * 1.4 + cloud(p * 0.7 + uTime * 0.004 * uCloud.y) * 1.3);
        float b = cloud(p * 1.4 + 0.16 + cloud(p * 0.7 + uTime * 0.004 * uCloud.y) * 1.3);
        float body = smoothstep(0.62 - 0.45 * uCloud.x, 0.95 - 0.40 * uCloud.x, a);
        float shine = clamp(0.45 + (a - b) * 5.0, 0.0, 1.0);
        c = mix(c, mix(uDark, uLit, shine * shine), body * smoothstep(0.0, 0.085, up) * min(1.0, uCloud.x * 1.6));
    }
    return c;
}

/** Des etoiles nettes, chacune sa taille, sa teinte et son scintillement. */
vec3 stars(vec3 dir) {
    vec3 sum = vec3(0.0);
    float size = 95.0;
    for (int i = 0; i < 2; i++) {
        vec3 q = dir * size;
        vec3 cell = floor(q);
        vec3 h = fract(cell * vec3(0.1031, 0.1030, 0.0973));
        h += dot(h, h.yxz + 33.33);
        h = fract((h.xxy + h.yxx) * h.zyx);
        float on = step(0.955, h.x);
        float bright = pow(h.y, 5.0);
        float d = length(fract(q) - 0.5 - (h.yzx - 0.5) * 0.5);
        float beat = 0.72 + 0.28 * sin(uTime * (1.2 + 3.0 * h.z) + h.y * 60.0);
        vec3 hue = mix(vec3(1.0, 0.86, 0.72), vec3(0.74, 0.86, 1.10), h.z);
        sum += hue * on * smoothstep(0.10 + 0.16 * bright, 0.0, d) * (0.25 + 2.2 * bright) * beat;
        size *= 2.1;
    }
    return sum;
}

vec3 place(vec2 p) {
    return uBack * vec3(p * 2.0 - 1.0, 1.0) * texture(uAway, p).r;
}

/** Vers ou regarde la face touchee : ses deux voisins les plus proches en profondeur suffisent, tout est plat ici. */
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

/** Au-dela du blanc, une lumiere ne se coupe pas : elle blanchit en gardant sa teinte. */
vec3 shoulder(vec3 c) {
    float m = max(c.r, max(c.g, c.b));
    c = mix(c, vec3(dot(c, vec3(0.30, 0.55, 0.15))), 0.55 * smoothstep(1.1, 4.5, m));
    vec3 over = max(c - 0.62, 0.0);
    return min(c, 0.62) + 0.38 * (1.0 - exp(-over / 0.38));
}

void main() {
    vec2 p = vUv;
    if (uHasWarp > 0.5) {
        vec2 w = texture(uWarp, vUv).rg;
        vec2 to = clamp(vUv + w, vec2(0.001), vec2(0.999));
        // ne pas aller chercher un rocher proche pour le poser dans le ciel
        if (texture(uAway, to).r > min(texture(uAway, vUv).r, 120.0) * 0.6) p = to;
    }
    vec3 c = texture(uScene, p).rgb;
    float away = texture(uAway, p).r;
    vec3 ray = uBack * vec3(p * 2.0 - 1.0, 1.0);
    vec3 dir = normalize(ray);
    float span = length(ray) * min(away, 1.0e6);
    float roof = mix(uHome, 1.0, smoothstep(14.0, 44.0, span));

    bool keyed = uKeyIs.r + uKeyIs.g + uKeyIs.b > 0.001;
    if (keyed && away < 1.0e8 || uLamps > 0 && away < uLampReach) {
        vec3 at = ray * away;
        vec3 n = facing(p, at);
        // de tres loin, la profondeur est trop grossiere pour dire ou regarde une face : c'est du sol
        if (uPainted.x > 0.5) n = normalize(mix(n, vec3(0.0, 1.0, 0.0), smoothstep(150.0, 420.0, away)));
        vec3 sum = keyed ? uKeyIs * roof * max(0.0, dot(n, uKeyAt) * 0.80 + 0.20) : vec3(0.0);
        for (int i = 0; i < uLamps; i++) {
            vec3 d = uLampAt[i].xyz - at;
            float q = length(d);
            float k = q / uLampAt[i].w;
            float hit = max(0.0, dot(n, d / max(q, 0.01)) * 0.85 + 0.15);
            sum += uLampIs[i].rgb * hit / (1.0 + 3.0 * k * k) * smoothstep(3.0, 1.0, k);
        }
        // de la lumiere sur de la matiere : elle multiplie, plus un rien pour que la nuit noire s'eclaire aussi.
        // Elle garde sa teinte et s'arrete avant le blanc ; ce qui brille deja -- la lave -- n'en prend pas : coupee
        // couleur par couleur, elle virait au vert.
        vec3 lin = c * c;
        vec3 more = lin * 5.0 * sum + sum * 0.022;
        float most = max(more.r, max(more.g, more.b));
        float room = max(0.0, 0.66 - max(lin.r, max(lin.g, lin.b)));
        if (most > 1.0e-5) c = sqrt(lin + more * (room * (1.0 - exp(-most / max(room, 1.0e-4))) / most));
    }

    if (uInside > 0.001) {
        float g = dot(c, vec3(0.30, 0.55, 0.15));
        float vivid = max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b));
        // la lave et les flammes gardent leur eclat quand le reste s'assombrit
        float keep = smoothstep(0.45, 0.80, vivid) * smoothstep(0.55, 0.90, max(c.r, c.b));
        vec3 t = mix(vec3(g), c, mix(uTone.y, 1.0, keep));
        t = max(vec3(0.0), (t - 0.35) * uTone.z + 0.35);
        t *= mix(uTone.x, 1.0, keep) * mix(uTint * mix(uShade, vec3(1.0), smoothstep(0.30, 0.78, g)), vec3(1.0), keep);
        c = mix(c, t, uInside * roof);
        c += (c * uFlash * 3.0 + uFlash * 0.05) * uInside * roof;

        vec3 air;
        if (uPainted.x > 0.5) {
            vec4 h = texture(uHeaven, p);
            air = shoulder(h.rgb);
            if (away > 1.0e8 && h.a > 0.004) air += stars(dir) * h.a;
        } else {
            air = sky(dir);
        }
        if (away < 1.0e8) {
            float f = 1.0 - exp(-max(0.0, span - uHaze.x) * uFog.a);
            f = max(f, smoothstep(uShut.x, uShut.y, span) * uShut.z);
            vec3 haze = mix(uFog.rgb, air, smoothstep(uHaze.y, uHaze.z, span));
            // la nappe au ras du sol : elle ondule, et se voit surtout de loin en rasant
            if (uMist.a > 0.001) {
                vec3 at = uEye + ray * away;
                float roll = cloud(at.xz * 0.055 + uTime * 0.05) + 0.5 * cloud(at.xz * 0.16 - uTime * 0.09);
                // ce que le regard traverse vraiment de la nappe, plus dense en bas : pas de ligne nette au pied des murs
                float y0 = max(uEye.y - uMistBase, 0.0) / uMistTop;
                float y1 = max(at.y - uMistBase, 0.0) / uMistTop;
                float dy = y1 - y0;
                float deep = abs(dy) < 0.02 ? exp(-y0) : (exp(-y0) - exp(-y1)) / dy;
                float low = 1.0 - exp(-max(0.0, span - 3.0) * deep * 0.17 * smoothstep(0.26, 1.0, roll));
                c = mix(c, uMist.rgb, uInside * roof * uMist.a * low);
            }
            c = mix(c, haze + haze * uFlash * 2.0, f * uInside);
        } else {
            c = mix(c, air + air * uFlash * 2.0 + uFlash * 0.10, uInside);
        }
        // un eclair trop clair blanchit en gardant sa teinte : coupe couleur par couleur, le sable virait au citron
        float peak = max(c.r, max(c.g, c.b));
        if (peak > 0.96) c = mix(c * (0.96 / peak), vec3(0.96), 0.40 * smoothstep(0.96, 2.4, peak));
    }

    // les rayons : ils passent devant le decor, et n'eclairent que ce qui n'est pas deja plus clair qu'eux
    if (uPainted.y > 0.5) c += (1.0 - min(c, 1.0)) * texture(uBeams, vUv).r * uShaftIs * uInside;

    vec4 layer = texture(uLayer, vUv);
    layer.rgb *= vDazzle;
    vec3 glare = texture(uBloom, vUv).rgb * uGlare * vDazzle;
    c = c * (1.0 - clamp(layer.a, 0.0, 1.0)) + shoulder(layer.rgb);
    c = 1.0 - (1.0 - min(c, 1.0)) * exp(-glare);
    if (uInside > 0.001) {
        vec2 q = vUv - 0.5;
        c *= 1.0 - uTone.w * uInside * uHome * smoothstep(0.12, 0.62, dot(q, q) * 1.35);
    }
    // un grain d'un demi-niveau : les grands degrades sombres ne font pas de marches
    c += (hash(gl_FragCoord.xy * 0.731 + fract(uTime) * 17.0) - 0.5) / 255.0;
    oColour = vec4(c, 1.0);
}
