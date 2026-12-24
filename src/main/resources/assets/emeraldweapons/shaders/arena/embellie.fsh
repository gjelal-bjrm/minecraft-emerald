// L'EMBELLIE (cahier §134) : la tempete s'en va. On la voit encore, a l'oppose du soleil : un mur d'ardoise au sommet blanc, et sa
// pluie dessous ; devant elle, l'arc-en-ciel -- le vrai : le rouge dehors, un second plus pale et a l'envers, et entre les deux un
// ciel plus sombre.
//
// uKnob[0] : ou est le soleil, et sa force ; uKnob[1] : le point oppose au soleil, et la force de l'arc ; uKnob[2] : vers ou est
// l'averse (x, z), a combien de blocs, son epaisseur ; uKnob[3] : la part du ciel des petits nuages, le pied de l'averse, son
// sommet, sa demi-largeur.

#ifndef FINE

/** Les couleurs d'une goutte : « x » de 0 (le violet) a 1 (le rouge). */
vec3 prism(float x) {
    vec3 c = exp(-pow((vec3(x) - vec3(0.86, 0.52, 0.20)) / vec3(0.27, 0.22, 0.19), vec3(2.0)));
    c.r += 0.34 * exp(-pow((x - 0.02) / 0.13, 2.0));
    return c * smoothstep(-0.12, 0.08, x) * smoothstep(1.18, 0.94, x);
}

void main() {
    vec3 dir = look();
    float up = max(dir.y, 0.0);
    vec3 S = uKnob[0].xyz;
    float ang = acos(clamp(dot(dir, S), -1.0, 1.0));
    float to = 0.5 + 0.5 * dot(normalize(dir.xz + 1.0e-4), normalize(S.xz));
    vec3 low = mix(vec3(0.560, 0.690, 0.800), vec3(0.98, 0.90, 0.74), to * to);
    vec3 c = mix(low, vec3(0.290, 0.520, 0.840), smoothstep(0.0, 0.30, up));
    c = mix(c, vec3(0.095, 0.270, 0.640), smoothstep(0.20, 0.92, up));
    c += vec3(1.05, 0.86, 0.54) * (exp(-ang * 9.0) * 0.55 + exp(-ang * 2.4) * 0.14) * uKnob[0].w;
    if (beyond() < 40.0) {
        oColour = vec4(c, 0.0);
        return;
    }
    float g = grain();
    vec4 wall = uKnob[2];
    // l'averse qui s'en va
    Peaks d;
    d.low = uEye.y + uKnob[3].y;
    d.high = uEye.y + uKnob[3].z;
    d.cover = -1.25;
    d.size = 3400.0;
    d.wind = vec2(0.0);
    d.wall = wall;
    d.wide = uKnob[3].w;
    d.gloom = 0.56;
    d.open = 0.0;
    d.shade = vec3(0.265, 0.340, 0.480);
    d.under = vec3(0.105, 0.145, 0.215);
    d.light = vec3(1.12, 0.98, 0.80);
    float first = 1.0e9;
    float dark = 0.0;
    if (dir.y > -0.02) {
        vec4 cloud = climb(d, dir, S, 9000.0, g, first);
        c = mix(c, cloud.rgb + c * cloud.a, 0.90);
        dark = (1.0 - cloud.a) * smoothstep(0.62, 0.16, up);
        // sa pluie, sous elle : un rideau qui penche
        float k = dot(normalize(dir.xz + 1.0e-5), wall.xy);
        if (k > 0.05) {
            float y = dir.y / max(length(dir.xz), 1.0e-4) * wall.z / k;
            float x = dot(dir.xz, vec2(-wall.y, wall.x)) / max(dot(dir.xz, wall.xy), 1.0e-4) * wall.z / uKnob[3].w;
            float lean = x * 2.3 + y / 2600.0;
            float streak = vol(vec3(lean * 0.55, y / 6200.0 - uTime * 0.010, 0.4)).a * 0.6 + vol(vec3(lean * 2.2, y / 3400.0 - uTime * 0.022, 0.8)).a * 0.4;
            float foot = uKnob[3].y;
            float fall = (1.0 - exp(-3.0 * smoothstep(0.24, 0.64, streak))) * smoothstep(foot * 2.0, foot * 0.8, y) * smoothstep(1.0, 0.55, abs(x));
            c = mix(c, mix(vec3(0.150, 0.205, 0.290), vec3(0.330, 0.410, 0.490), streak), fall * 0.86);
            dark = max(dark, fall);
        }
    }
    // les petits nuages blancs du beau temps
    Peaks w;
    w.low = 285.0;
    w.high = 720.0;
    w.cover = uKnob[3].x - 0.35 * (1.0 - to);
    w.size = 1750.0;
    w.wind = vec2(9.0, 5.0);
    w.wall = vec4(0.0);
    w.wide = 1.0;
    w.gloom = 0.0;
    w.open = 0.0;
    w.shade = vec3(0.520, 0.620, 0.780);
    w.under = vec3(0.440, 0.520, 0.640);
    w.light = vec3(0.98, 0.88, 0.72);
    float left = 1.0;
    float near = 1.0e9;
    if (dir.y > -0.01) {
        vec4 cloud = climb(w, dir, S, 6500.0, g, near);
        float air = exp(-near / 7000.0);
        c = mix(c, cloud.rgb + c * cloud.a, air);
        left = mix(1.0, cloud.a, air);
    }
    // L'ARC : quarante-deux degres autour du point oppose au soleil ; il ne se voit bien que devant la pluie
    float r = degrees(acos(clamp(dot(dir, uKnob[1].xyz), -1.0, 1.0)));
    float wet = uKnob[1].w * (0.34 + 0.66 * dark) * smoothstep(-0.01, 0.03, dir.y) * (0.55 + 0.45 * left);
    // la lumiere que les gouttes renvoient : plus claire dedans, plus sombre entre les deux arcs
    c += vec3(0.070, 0.078, 0.086) * smoothstep(42.4, 38.5, r) * smoothstep(6.0, 38.0, r) * wet;
    c *= 1.0 - 0.15 * smoothstep(42.2, 43.6, r) * smoothstep(51.4, 50.0, r) * wet;
    vec3 bow = prism((r - 40.15) / 2.25);
    bow += 0.36 * prism((53.9 - r) / 3.5);
    // les arcs surnumeraires, sous le violet : a peine
    bow += vec3(0.20, 0.30, 0.17) * (0.5 + 0.5 * cos((40.0 - r) * 7.4)) * smoothstep(38.2, 40.0, r) * smoothstep(40.5, 39.9, r) * 0.40;
    float patchy = 0.74 + 0.42 * vol(vec3(dir * 1.3 + 0.2)).a;
    c += bow * vec3(0.86, 0.66, 0.72) * wet * patchy * (1.0 - 0.45 * clamp(dot(c, vec3(0.3333)), 0.0, 1.0));
    oColour = vec4(c, left * (1.0 - dark));
}

#else

void main() {
    vec4 soft = texture(uSoft, vUv);
    vec3 dir = look();
    vec3 S = uKnob[0].xyz;
    vec3 X = normalize(cross(vec3(0.0, 1.0, 0.0), S));
    vec2 q = vec2(dot(dir, X), dot(dir, cross(S, X))) / max(dot(dir, S), 0.05) / 0.050;
    float pix = min(length(fwidth(q)), 0.2);
    float in1 = smoothstep(1.0 + pix, 1.0 - pix, max(abs(q.x), abs(q.y))) * step(0.5, dot(dir, S)) * step(1.0e8, texture(uAway, vUv).r);
    oColour = vec4(mix(soft.rgb, vec3(3.0, 2.75, 2.10), in1 * (0.12 + 0.88 * soft.a) * uKnob[0].w), 0.0);
}

#endif
