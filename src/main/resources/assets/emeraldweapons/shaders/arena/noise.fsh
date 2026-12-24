#version 150 core
// LE GRAIN DES NUAGES (cahier §134) : quatre bruits dans un cube de 128 qui se repete sans couture. La carte le calcule une
// fois, tranche par tranche. r : des volutes ; v : des bulles ; b : des bulles plus fines ; a : un bruit lisse.
uniform float uSlice;
in vec2 vUv;
out vec4 oColour;

uvec3 stir(uvec3 v) {
    v = v * 1664525u + 1013904223u;
    v.x += v.y * v.z;
    v.y += v.z * v.x;
    v.z += v.x * v.y;
    v ^= v >> 16u;
    v.x += v.y * v.z;
    v.y += v.z * v.x;
    v.z += v.x * v.y;
    return v;
}

vec3 dice(ivec3 c, int f) {
    ivec3 q = ((c % f) + f) % f;
    return vec3(stir(uvec3(q) + uint(f) * uvec3(101u, 211u, 307u)) >> 8u) / 16777215.0;
}

/** Des bulles serrees : 1 en leur coeur, 0 entre elles. */
float cells(vec3 p, int f) {
    p *= float(f);
    ivec3 c = ivec3(floor(p));
    vec3 u = fract(p);
    float d = 1.0;
    for (int z = -1; z <= 1; z++) for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) {
        ivec3 o = ivec3(x, y, z);
        vec3 e = vec3(o) + dice(c + o, f) - u;
        d = min(d, dot(e, e));
    }
    return 1.0 - sqrt(d);
}

float foam(vec3 p, int f) {
    return max(0.0, cells(p, f) * 0.625 + cells(p, f * 2) * 0.25 + cells(p, f * 4) * 0.125);
}

float slope(ivec3 c, vec3 d, int f) {
    return dot(dice(c, f) * 2.0 - 1.0, d);
}

float smoothNoise(vec3 p, int f) {
    p *= float(f);
    ivec3 c = ivec3(floor(p));
    vec3 u = fract(p);
    vec3 w = u * u * u * (u * (u * 6.0 - 15.0) + 10.0);
    float a = mix(slope(c, u, f), slope(c + ivec3(1, 0, 0), u - vec3(1, 0, 0), f), w.x);
    float b = mix(slope(c + ivec3(0, 1, 0), u - vec3(0, 1, 0), f), slope(c + ivec3(1, 1, 0), u - vec3(1, 1, 0), f), w.x);
    float g = mix(slope(c + ivec3(0, 0, 1), u - vec3(0, 0, 1), f), slope(c + ivec3(1, 0, 1), u - vec3(1, 0, 1), f), w.x);
    float h = mix(slope(c + ivec3(0, 1, 1), u - vec3(0, 1, 1), f), slope(c + ivec3(1, 1, 1), u - vec3(1, 1, 1), f), w.x);
    return mix(mix(a, b, w.y), mix(g, h, w.y), w.z);
}

float layers(vec3 p, int f, int n) {
    float s = 0.0;
    float k = 0.5;
    for (int i = 0; i < n; i++) {
        s += k * smoothNoise(p, f);
        f *= 2;
        k *= 0.5;
    }
    return clamp(0.5 + s * 1.15, 0.0, 1.0);
}

void main() {
    vec3 p = vec3(vUv, uSlice);
    float soft = layers(p, 4, 5);
    float big = foam(p, 4);
    // des volutes : le bruit lisse, gonfle par les bulles
    float body = big + soft * (1.0 - big);
    oColour = vec4(clamp((body - 0.42) / 0.50, 0.0, 1.0), foam(p, 6), foam(p, 14), layers(p + 0.37, 5, 5));
}
