// L'HEURE DOREE (cahier §134) : un grand soleil bas, des montagnes de nuages bordees d'or, et la lumiere qui tombe entre elles en
// longues colonnes sur le pays.
//
// uKnob[0] : ou est le soleil, et sa force ; uKnob[1] : la part du ciel que prennent les nuages, la force des colonnes.

#ifndef FINE

void main() {
    vec3 dir = look();
    float up = max(dir.y, 0.0);
    vec3 S = uKnob[0].xyz;
    float on = uKnob[0].w;
    float to = 0.5 + 0.5 * dot(normalize(dir.xz + 1.0e-4), normalize(S.xz));
    float ang = acos(clamp(dot(dir, S), -1.0, 1.0));
    vec3 low = mix(vec3(0.800, 0.600, 0.560), vec3(1.30, 0.80, 0.34), to * to);
    vec3 mid = mix(vec3(0.420, 0.480, 0.680), vec3(0.92, 0.66, 0.42), to * to * to);
    vec3 c = mix(low, mid, smoothstep(0.0, 0.21, up));
    c = mix(c, vec3(0.135, 0.265, 0.540), smoothstep(0.10, 0.80, up));
    c += vec3(1.30, 0.70, 0.22) * (exp(-ang * 9.0) * 0.55 + exp(-ang * 2.3) * 0.18) * on;
    if (beyond() < 40.0) {
        oColour = vec4(c, 0.0);
        return;
    }
    // tres haut, des cheveux de glace que le soleil dore
    if (dir.y > 0.02) {
        vec2 q = dir.xz * (3400.0 / (dir.y + 0.10)) + uEye.xz + uTime * vec2(16.0, 7.0);
        vec2 a = vec2(dot(q, vec2(0.86, 0.51)), dot(q, vec2(-0.51, 0.86)));
        a.y += (vol(vec3(a / 30000.0, 0.3)).a - 0.5) * 3800.0;
        float hair = vol(vec3(a.x / 44000.0, a.y / 9000.0, 0.55)).a * 0.62 + vol(vec3(a.x / 21000.0, a.y / 2600.0, 0.85)).a * 0.38;
        hair = smoothstep(0.47, 0.80, hair);
        c = mix(c, mix(vec3(1.02, 0.68, 0.56), vec3(1.50, 0.94, 0.42), to * to), hair * 0.46 * smoothstep(0.03, 0.26, dir.y));
    }
    Peaks d;
    d.low = 330.0;
    d.high = 1700.0;
    d.cover = uKnob[1].x;
    d.size = 4200.0;
    d.wind = vec2(4.0, 2.0);
    d.wall = vec4(0.0);
    d.wide = 1.0;
    d.gloom = 0.0;
    d.open = 2300.0;
    d.shade = mix(vec3(0.350, 0.300, 0.410), vec3(0.400, 0.290, 0.310), to * to);
    d.under = mix(vec3(0.490, 0.360, 0.400), vec3(0.600, 0.360, 0.240), to * to);
    // a l'oppose du soleil les nuages sont eclaires de face : plus forts, ils y perdraient leur or et deviendraient blancs
    d.light = mix(vec3(0.660, 0.310, 0.090), vec3(1.32, 0.730, 0.180), smoothstep(0.05, 0.85, to));
    float left = 1.0;
    float first = 1.0e9;
    if (dir.y > -0.01) {
        vec4 cloud = climb(d, dir, S, 11000.0, grain(), first);
        float air = exp(-max(first - 600.0, 0.0) / 9500.0);
        c = mix(c, cloud.rgb + c * cloud.a, air);
        left = mix(1.0, cloud.a, air);
    }
    // LES COLONNES DE LUMIERE : l'air est clair la ou aucun nuage ne le separe du soleil
    float beam = 0.0;
    float sum = 0.0;
    float g = grain();
    float reach = min(first, 3600.0);
    for (int i = 0; i < 7; i++) {
        float t = reach * pow((float(i) + g) / 7.0, 1.4) + 20.0;
        vec3 p = dir * t;
        float h = height(p);
        if (h > d.low) break;
        float rise = (d.low + 170.0 - h) / max(S.y, 0.12);
        vec3 q = p + S * rise;
        float w = exp(-t / 3000.0);
        beam += (1.0 - smoothstep(-0.10, 0.12, peak(d, q, d.low + 170.0, false))) * w;
        sum += w;
    }
    if (sum > 0.0) {
        float phase = 0.25 + 1.25 * exp(-ang * 1.6);
        c += vec3(1.05, 0.60, 0.22) * (beam / sum - 0.45) * phase * 0.42 * uKnob[1].y * smoothstep(0.70, 0.0, up);
    }
    oColour = vec4(max(c, 0.0), left);
}

#else

void main() {
    vec4 soft = texture(uSoft, vUv);
    vec3 dir = look();
    vec3 S = uKnob[0].xyz;
    vec3 X = normalize(cross(vec3(0.0, 1.0, 0.0), S));
    vec2 q = vec2(dot(dir, X), dot(dir, cross(S, X))) / max(dot(dir, S), 0.05) / 0.074;
    float pix = min(length(fwidth(q)), 0.2);
    float in1 = smoothstep(1.0 + pix, 1.0 - pix, max(abs(q.x), abs(q.y))) * step(0.5, dot(dir, S)) * step(1.0e8, texture(uAway, vUv).r);
    oColour = vec4(mix(soft.rgb, vec3(2.9, 1.95, 0.80), in1 * (0.10 + 0.90 * soft.a) * uKnob[0].w), 0.0);
}

#endif
