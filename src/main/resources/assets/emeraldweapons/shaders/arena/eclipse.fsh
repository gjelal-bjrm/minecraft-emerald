// L'ECLIPSE (cahier §134) : la lune du jeu, carree, s'est posee devant le soleil. Il n'en reste qu'un trou noir borde de feu, et une
// couronne de sang ; le jour s'est retire tout autour, au ras de l'horizon.
//
// uKnob[0] : vers ou est le soleil noir, et sa demi-taille ; uKnob[1] : de combien la lune le couvre, le battement, le danger (0 a 1),
// sa clarte ; uKnob[2] : l'axe de la couronne.

vec2 onSky(vec3 dir) {
    vec3 T = uKnob[0].xyz;
    vec3 X = normalize(cross(vec3(0.0, 1.0, 0.0), T));
    vec3 Y = cross(T, X);
    vec2 q = vec2(dot(dir, X), dot(dir, Y)) / max(dot(dir, T), 0.05);
    float a = 0.16;
    return vec2(q.x * cos(a) - q.y * sin(a), q.x * sin(a) + q.y * cos(a)) / uKnob[0].w;
}

#ifndef FINE

/** La couronne : des filaments qui partent du bord et s'etirent. « q » : en demi-tailles du soleil noir. */
vec3 crown(vec2 q) {
    float r = length(q);
    // autour du carre, puis de plus en plus ronde
    float sq = max(abs(q.x), abs(q.y));
    float d = mix(sq, r / 1.18, smoothstep(1.0, 2.6, r));
    float a = atan(q.y, q.x);
    vec2 o = vec2(cos(a), sin(a));
    float lr = log(max(d, 0.6));
    float bend = 0.10 * sin(a * 2.0 + 0.7) * lr;
    vec2 p = vec2(cos(a + bend), sin(a + bend));
    float n = vol(vec3(p * 0.75, lr * 0.16 - uTime * 0.0065)).a;
    float f = vol(vec3(p * 2.9, lr * 0.30 - uTime * 0.011)).a;
    float s = vol(vec3(p * 8.3, lr * 0.42 - uTime * 0.017)).a;
    // les grands jets : quatre ou cinq, inegaux, un le long de l'axe
    float jet = smoothstep(0.40, 0.74, n);
    float axis = pow(abs(dot(o, normalize(uKnob[2].xy))), 6.0);
    float hair = smoothstep(0.30, 0.78, f * 0.62 + s * 0.38);
    float long1 = (0.30 + 1.25 * jet + 0.75 * axis) * (0.35 + 1.1 * hair);
    float x = max(d - 1.0, 0.0);
    float body = long1 * exp(-x / (0.34 + 0.95 * jet + 0.55 * axis)) * smoothstep(-0.02, 0.05, d - 1.0);
    float near = exp(-x * 5.5);
    vec3 c = mix(vec3(0.62, 0.020, 0.030), vec3(1.55, 0.26, 0.10), clamp(body * 0.55 + near * 0.5, 0.0, 1.0)) * body;
    c += vec3(1.7, 0.52, 0.22) * near * (0.55 + 0.6 * hair);
    return c;
}

void main() {
    vec3 dir = look();
    float up = max(dir.y, 0.0);
    float danger = uKnob[1].z;
    float turn = atan(dir.z, dir.x);
    vec2 o = vec2(cos(turn), sin(turn));
    vec2 q = onSky(dir);
    bool front = dot(dir, uKnob[0].xyz) > 0.05;
    float r = front ? length(q) : 30.0;
    // le jour s'est retire : un anneau de sang tout autour du pays, plus vif sous le soleil noir
    float side = 0.5 + 0.5 * dot(normalize(dir.xz + 1.0e-4), normalize(uKnob[0].xz));
    float veil = fog3(vec3(o * 1.3, up * 2.2 + uTime * 0.004));
    float ring = exp(-up * mix(11.0, 7.0, side)) * (0.55 + 0.75 * veil) * (0.55 + 0.45 * side);
    vec3 c = mix(vec3(0.016, 0.008, 0.015), vec3(0.030, 0.007, 0.014), exp(-up * 2.4));
    c += vec3(0.78, 0.075, 0.050) * ring * (1.0 - 0.62 * danger);
    c += vec3(0.95, 0.30, 0.13) * exp(-up * 34.0) * (0.35 + 0.85 * veil) * (0.40 + 0.60 * side) * (1.0 - 0.75 * danger);
    if (beyond() < 40.0) {
        oColour = vec4(c, 0.0);
        return;
    }
    if (front) {
        c += crown(q) * uKnob[1].w * (1.0 - 0.45 * danger) * (1.0 + 0.16 * uKnob[1].y);
        c += vec3(0.42, 0.022, 0.030) * exp(-r * 0.42) * 0.55 * uKnob[1].w * (1.0 - 0.4 * danger);
    }
    // des nuees noires, dechirees, qui tournent autour de lui ; leur bord prend la lumiere
    float lr = log(r + 0.8);
    float a = front ? atan(q.y, q.x) : turn;
    vec3 p = front && r < 26.0 ? vec3(cos(a + 0.5 * lr) * 0.50, sin(a + 0.5 * lr) * 0.50, lr * 0.55 + uTime * 0.0040) : vec3(o * 0.50, up * 1.1 + uTime * 0.0040);
    float n = fog3(p);
    float m = fog3(vec3(dir.xz / (up + 0.16) * 0.20 + vec2(uTime * 0.0018, 0.0), 0.3));
    float k = smoothstep(0.50, 0.72, m + 0.22 * (n - 0.5));
    float edge = k * (1.0 - k) * 4.0;
    float shine = front ? exp(-r * 0.30) : 0.0;
    k *= smoothstep(0.02, 0.14, up) * (front ? smoothstep(1.3, 3.4, r) : 1.0);
    c = mix(c, vec3(0.010, 0.004, 0.008) + vec3(0.62, 0.075, 0.055) * edge * (shine * 0.9 + 0.10 * exp(-up * 4.0)), k * 0.90);
    oColour = vec4(c, 0.0);
}

#else

float h2(vec2 p) {
    return hash1(p + 0.37);
}

void main() {
    vec4 soft = texture(uSoft, vUv);
    vec3 dir = look();
    oColour = vec4(soft.rgb, 0.0);
    vec2 q = onSky(dir);
    float pix = min(length(fwidth(q)), 0.1) * 0.75;
    if (texture(uAway, vUv).r < 1.0e8 || dot(dir, uKnob[0].xyz) < 0.7) return;
    // le bord de la lune est fait de blocs : par endroits il en manque, et la lumiere passe dans les creux
    const float TEETH = 11.0;
    vec2 w = abs(q);
    bool wide = w.x > w.y;
    float along = wide ? q.y : q.x;
    float which = floor((along + 1.0) * TEETH);
    float face = wide ? (q.x > 0.0 ? 1.0 : 2.0) : (q.y > 0.0 ? 3.0 : 4.0);
    float torn = h2(vec2(floor(which / 4.0), face * 11.0));
    float notch = h2(vec2(which, face * 7.0));
    float out1 = 1.0 - (torn > 0.50 && notch > 0.42 ? (0.22 + 0.62 * h2(vec2(which + 5.0, face * 3.0))) / TEETH : 0.0);
    float sq = max(w.x, w.y);
    // la lune glisse devant : au debut elle n'y est pas tout a fait
    vec2 slid = q - vec2(1.0, 0.55) * 2.6 * (1.0 - uKnob[1].x);
    float moon = max(abs(slid.x), abs(slid.y));
    float sun = smoothstep(pix, -pix, sq - 1.0);
    float cover = smoothstep(pix, -pix, moon - mix(1.045, out1, step(0.999, uKnob[1].x)));
    vec3 c = soft.rgb;
    vec3 fire = vec3(3.0, 1.45, 0.62);
    c = mix(c, fire, sun * (1.0 - cover));
    c = mix(c, vec3(0.0035, 0.0015, 0.003), cover);
    // le liseret : un trait net, plus vif la ou le bord est creuse
    float edge = abs(moon - 1.0);
    float rim = smoothstep(0.022 + pix, 0.004, edge) * uKnob[1].x;
    float pearl = pow(0.5 + 0.5 * sin(along * 2.2 + face * 1.9 + uTime * 0.05), 3.0);
    c += vec3(2.6, 0.80, 0.34) * rim * (0.20 + 1.1 * pearl) * uKnob[1].w * (1.0 + 0.25 * uKnob[1].y);
    // un seul eclat plus fort, comme la derniere perle du soleil
    vec2 gem = q - vec2(0.62, 1.0);
    float g = length(gem);
    c += (vec3(3.4, 1.9, 1.0) * exp(-g * 17.0) + vec3(1.5, 0.30, 0.13) * exp(-g * 4.2) * 0.55) * uKnob[1].w * (0.85 + 0.25 * uKnob[1].y);
    oColour = vec4(c, 0.0);
}

#endif
