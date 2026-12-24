// LA DECHIRURE (cahier §134) : le ciel s'est brise comme une vitre. Un trou aux bords coupants, des eclats qui flottent encore
// devant, des fissures qui courent autour ; derriere, un autre ciel. Tout ce qui reste de nuages s'y laisse aspirer.
//
// uKnob[0] : ou est son coeur, et de combien elle est ouverte ; uKnob[1] : sa taille, ses fissures, son battement, la tension d'un
// choc de gravite ; uKnob[2] : l'axe le long duquel elle court.

vec2 onSky(vec3 dir) {
    vec3 T = uKnob[0].xyz;
    vec3 X = normalize(uKnob[2].xyz - T * dot(uKnob[2].xyz, T));
    vec3 Y = cross(T, X);
    return vec2(dot(dir, X), dot(dir, Y)) * 2.0 / (1.02 + dot(dir, T));
}

#ifndef FINE

void main() {
    vec3 dir = look();
    float up = max(dir.y, 0.0);
    vec2 q = onSky(dir);
    float r = length(q);
    // deux lumieres s'affrontent : le violet du trou, et ce qui reste du soir a l'oppose
    float side = clamp(0.5 - 0.5 * dot(normalize(dir.xz + 1.0e-4), normalize(uKnob[0].xz)), 0.0, 1.0);
    vec3 low = mix(vec3(0.40, 0.17, 0.56), vec3(0.16, 0.25, 0.42), side * side);
    vec3 high = vec3(0.050, 0.022, 0.120);
    vec3 c = mix(low, high, smoothstep(0.0, 0.55, pow(up, 0.75)));
    if (beyond() < 40.0) {
        oColour = vec4(c, 0.0);
        return;
    }
    // les nuages tournent autour du trou et s'y etirent : une spirale, sans couture
    float lr = log(r + 0.06);
    float a = atan(q.y, q.x) + 1.25 * lr - uTime * 0.016;
    vec3 p = vec3(cos(a) * 0.46, sin(a) * 0.46, lr * 0.30 + uTime * 0.0085);
    vec3 warp = vec3(vol(p * 1.7 + 0.2).a, vol(p * 1.7 + 0.6).a, 0.5) - 0.5;
    p += warp * 0.10;
    float n = fog3(p);
    float near = fog3(p + vec3(0.0, 0.0, -0.045));
    float fine = vol(p * 4.1).g;
    float bodyK = smoothstep(0.40, 0.66, n + 0.16 * (fine - 0.5));
    float shine = clamp(0.42 + (n - near) * 5.5, 0.0, 1.0);
    float glow = exp(-r * 1.05) * uKnob[0].w;
    vec3 shade = mix(vec3(0.075, 0.034, 0.150), low * 0.55, exp(-up * 5.0));
    vec3 light = mix(vec3(0.22, 0.11, 0.36), vec3(1.10, 0.62, 1.55), clamp(glow * 1.5, 0.0, 1.0));
    vec3 cloud = mix(shade, light, shine * shine * (0.35 + 0.65 * glow)) + light * 0.10 * glow;
    float k = bodyK * smoothstep(0.0, 0.10, up) * 0.94;
    c = mix(c, cloud, k);
    c += vec3(0.42, 0.20, 0.72) * glow * glow * 0.55 * (1.0 + 0.5 * uKnob[1].z);
    // au ras de la terre, la poussiere monte en voiles
    float az = atan(dir.z, dir.x);
    float veil = fog3(vec3(cos(az) * 1.9, sin(az) * 1.9, up * 0.55 - uTime * 0.018));
    c += vec3(0.30, 0.16, 0.46) * smoothstep(0.50, 0.80, veil) * exp(-up * 6.5) * 0.55;
    // les eclairs de la scene, dans les nuages
    c += inner(dir * 900.0) * (0.25 + 0.75 * k);
    oColour = vec4(c, (1.0 - k) * smoothstep(0.10, 0.45, up));
}

#else

/** Combien un point est dans le trou (positif dedans), en radians. */
float hole(vec2 q) {
    float open = uKnob[0].w;
    float far = uKnob[1].x * (0.35 + 0.65 * open);
    float u = q.x / far;
    float spine = 0.11 * sin(3.1 * u + 0.6) + 0.05 * sin(7.7 * u + 2.0);
    float w = 0.27 * uKnob[1].x * open * pow(max(0.0, 1.0 - u * u), 0.72) * (0.82 + 0.30 * sin(4.3 * u + 1.1));
    return (abs(u) < 1.0 ? w : -(abs(u) - 1.0) * far) - abs(q.y - spine * uKnob[1].x);
}

vec2 centre(vec2 cell) {
    return cell + 0.12 + 0.76 * hash2(cell + 7.0);
}

const float PANES = 8.5;

bool gone(vec2 cell) {
    vec2 c = centre(cell) / PANES;
    return hole(c) + (hash1(cell) - 0.5) * 0.055 > 0.0;
}

/** Un autre ciel : des nuees qui brillent d'elles-memes, et une lumiere au fond. */
vec3 elsewhere(vec3 dir, vec2 q, out float star) {
    vec3 d = dir + vec3(0.0, uTime * 0.0006, 0.0);
    vec3 sum = vec3(0.0);
    float left = 1.0;
    for (int i = 0; i < 14; i++) {
        float t = 0.42 + 0.055 * float(i);
        vec3 p = d * t + vec3(0.13, 0.41, 0.27) + vec3(uTime * 0.0011, 0.0, uTime * 0.0007);
        float n = fog3(p * 1.15);
        float m = vol(p * 0.63 + 0.5).a;
        float k = smoothstep(0.50, 0.78, n);
        float dust = smoothstep(0.52, 0.74, vol(p * 1.9 + 0.7).a);
        vec3 hue = mix(vec3(1.25, 0.22, 0.95), vec3(0.18, 0.85, 1.35), smoothstep(0.40, 0.62, m));
        hue = mix(hue, vec3(1.5, 0.80, 0.42), smoothstep(0.62, 0.78, m));
        sum += hue * k * left * 0.34;
        left *= 1.0 - 0.20 * dust - 0.10 * k;
    }
    float r = length(q * vec2(0.62, 1.35));
    sum += vec3(1.05, 0.80, 1.50) * exp(-r * 6.5) * 0.90 + vec3(0.55, 0.25, 0.95) * exp(-r * 2.6) * 0.40;
    star = left;
    return vec3(0.018, 0.010, 0.050) + sum;
}

void main() {
    vec4 soft = texture(uSoft, vUv);
    vec3 dir = look();
    vec2 q = onSky(dir);
    float away = texture(uAway, vUv).r;
    float s = hole(q);
    if (away < 1.0e8 || s < -0.75 * uKnob[1].y - 0.12 || dot(dir, uKnob[0].xyz) < 0.05) {
        oColour = soft;
        return;
    }
    // la vitre : des carreaux au hasard ; le plus proche, puis la distance a son bord et qui est de l'autre cote
    vec2 g = q * PANES;
    vec2 cell = floor(g);
    vec2 mine = cell;
    vec2 at = vec2(0.0);
    float best = 1.0e9;
    for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) {
        vec2 o = cell + vec2(x, y);
        vec2 d = centre(o) - g;
        float l = dot(d, d);
        if (l < best) {
            best = l;
            mine = o;
            at = d;
        }
    }
    float edge = 1.0e9;
    vec2 other = mine;
    float solid = 1.0e9;                 // la distance au plus proche carreau encore en place
    for (int y = -2; y <= 2; y++) for (int x = -2; x <= 2; x++) {
        vec2 o = mine + vec2(x, y);
        if (o == mine) continue;
        vec2 d = centre(o) - g;
        float l = dot(0.5 * (at + d), normalize(d - at));
        if (l < edge) {
            edge = l;
            other = o;
        }
        if (l < solid && !gone(o)) solid = l;
    }
    edge /= PANES;
    solid /= PANES;
    float strain = uKnob[1].w;
    float hot = 1.0 + 0.55 * uKnob[1].z + 1.6 * strain;
    float id = hash1(mine + 3.0);
    if (gone(mine)) {
        float star;
        vec3 c = elsewhere(dir, q, star);
        // l'epaisseur du ciel casse : une tranche claire, puis son ombre violette
        c = mix(c, vec3(0.34, 0.16, 0.62) * (0.7 + 0.6 * vol(vec3(q * 3.0, 0.4)).g), smoothstep(0.030, 0.020, solid));
        c += vec3(2.6, 1.9, 3.3) * hot * smoothstep(0.0055, 0.0015, solid) + vec3(0.95, 0.38, 1.60) * hot * exp(-solid * 42.0) * 0.85;
        // les eclats qui flottent encore devant le trou : un reste du ciel d'avant
        float loose = hole(centre(mine) / PANES);
        float keep = step(0.40, id) * smoothstep(0.115, 0.02, loose) * smoothstep(0.02, 0.35, uKnob[0].w);
        float inset = 0.017 + 0.030 * hash1(mine + 9.0) + 0.05 * smoothstep(0.0, 0.11, loose);
        if (keep > 0.0 && solid > 0.012) {
            vec2 tilt = hash2(mine + 5.0) - 0.5;
            float k = smoothstep(inset, inset + 0.0022, edge) * keep;
            vec3 old = mix(vec3(0.30, 0.47, 0.86), vec3(0.78, 0.86, 1.05), smoothstep(0.35, 0.75, fog3(vec3(q * 0.9 + tilt, 0.2))));
            old *= 0.42 + 0.55 * clamp(0.5 + dot(tilt, at) * 1.8, 0.0, 1.0);
            c = mix(c, old * vec3(0.92, 0.80, 1.10), k * 0.88);
            star *= 1.0 - k;
            c += vec3(1.5, 1.2, 2.0) * smoothstep(0.0040, 0.0008, abs(edge - inset)) * keep * hot * 0.8;
        }
        oColour = vec4(c, star);
        return;
    }
    // un carreau encore en place : il a bouge, le ciel ne s'y raccorde plus
    float near = exp(-max(0.0, -s) * 3.6 / max(uKnob[1].y, 0.05));
    vec2 slip = (hash2(mine) - 0.5) * 0.075 * near * (1.0 + 0.7 * strain * sin(uTime * 41.0 + id * 40.0));
    vec4 c = texture(uSoft, clamp(vUv + slip, 0.002, 0.998));
    c.rgb *= 1.0 + (id - 0.5) * 0.55 * near;
    float line = smoothstep(0.0034, 0.0006, edge) * smoothstep(0.03, 0.55, near);
    float wide = exp(-edge * 90.0) * near * near;
    c.rgb += (vec3(1.9, 1.25, 2.7) * line * near + vec3(0.60, 0.24, 1.05) * wide * 0.55) * hot;
    // contre le trou, la tranche s'allume
    if (gone(other)) c.rgb += vec3(2.2, 1.5, 3.0) * hot * smoothstep(0.0040, 0.0008, edge);
    oColour = c;
}

#endif
