#version 150 core
// LA PLUIE : six rideaux de gouttes, du nez a cinquante blocs, qui fuient tous vers le point d'ou elle tombe. Rien par goutte a
// calculer pour le processeur, et aucune ne passe devant plus proche qu'elle.
uniform sampler2D uAway;
uniform mat3 uBack;
uniform vec3 uEye;
uniform float uTime;
uniform float uRain;
uniform vec4 uFall;         // la chute, en blocs par seconde ; ce qu'elle a d'irise
uniform vec3 uTint;
uniform vec3 uFlash;
uniform sampler2D uRoof;    // autour de l'oeil, colonne par colonne, la hauteur ou la pluie s'arrete
uniform vec4 uFrom;         // l'oeil dans ce releve ; 1 : il y en a un
in vec2 vUv;
out vec4 oColour;

vec3 dice(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    q += dot(q, q.yzx + 33.33);
    return fract((q.xxy + q.yzz) * q.zyx);
}

/** Sous un toit, sous un arbre, sous la terre ; « p » par rapport a l'oeil. */
bool dry(vec3 p) {
    if (uFrom.w < 0.5 || max(abs(p.x), abs(p.z)) > 31.0) return false;
    return uFrom.y + p.y < texelFetch(uRoof, ivec2(floor(uFrom.xz + p.xz)) & 63, 0).r;
}

void main() {
    vec3 ray = uBack * vec3(vUv * 2.0 - 1.0, 1.0);
    vec3 dir = normalize(ray);
    float away = texture(uAway, vUv).r * length(ray);
    vec3 down = normalize(uFall.xyz);
    // un repere debout sur la chute : autour d'elle, l'angle ; le long d'elle, la hauteur
    vec3 side = normalize(cross(down, abs(down.x) < 0.9 ? vec3(1, 0, 0) : vec3(0, 0, 1)));
    vec3 other = cross(down, side);
    float along = dot(dir, down);
    vec2 flat2 = vec2(dot(dir, side), dot(dir, other));
    float round1 = max(length(flat2), 0.02);
    float turn = atan(flat2.y, flat2.x) / 6.2831853;
    float speed = length(uFall.xyz);
    vec3 sum = vec3(0.0);
    float cover = 0.0;
    float far = 2.6;
    for (int i = 0; i < 6; i++) {
        float reach = far / round1;                        // le regard touche ce rideau a cette distance
        float n = floor(6.2831853 * far / 0.42);           // une goutte tous les quarante-deux centimetres
        float u = turn * n;
        float col = floor(u);
        vec3 c = dice(vec2(mod(col, n), float(i) * 17.0));
        float len = 1.7 + 1.6 * c.y;                       // la case d'une goutte, en blocs
        float v = (along / round1 * far - uTime * speed * (0.86 + 0.28 * c.x)) / len + c.z * 9.0;
        float row = floor(v);
        vec3 d = dice(vec2(mod(col, n) + 3.0, row + float(i) * 31.0));
        if (d.x < uRain && !dry(dir * reach)) {
            float x = (fract(u) - 0.5 - (d.y - 0.5) * 0.7) * 0.42;
            float y = fract(v);
            float wide = 0.006 + 0.0016 * far;
            float k = smoothstep(wide, wide * 0.25, abs(x)) * smoothstep(0.02, 0.30, y) * smoothstep(0.62, 0.50, y);
            k *= smoothstep(reach * 0.96, reach * 1.02, away) * smoothstep(1.4, 3.2, reach) * smoothstep(70.0, 34.0, reach);
            // quelques gouttes portent une des cinq couleurs de l'Arcencium
            float gem = step(1.0 - uFall.w * 0.45, d.y);
            float which = floor(c.z * 5.0);
            vec3 hue = which < 1.0 ? vec3(1.0, 0.34, 0.38) : which < 2.0 ? vec3(0.36, 0.68, 1.0) : which < 3.0 ? vec3(1.0, 0.86, 0.36) : which < 4.0 ? vec3(1.0, 0.46, 0.86) : vec3(0.42, 1.0, 0.60);
            vec3 t = mix(uTint, hue, gem);
            float a = k * (0.13 + 0.12 * d.z + 0.26 * gem);
            sum += t * (1.0 + uFlash * 6.0) * a * (1.0 - cover);
            cover += a * 0.8 * (1.0 - cover);
        }
        far *= 1.72;
    }
    if (cover < 0.002) discard;
    oColour = vec4(sum, cover);
}
