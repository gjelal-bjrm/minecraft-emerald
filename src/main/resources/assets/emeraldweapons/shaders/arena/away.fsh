#version 150 core
// A combien de blocs est chaque point de l'image : le monde du jeu, et derriere lui celui de Distant Horizons.
uniform sampler2D uDepth;
uniform sampler2D uFar;
uniform vec4 uPlanes;
uniform float uHasFar;
uniform float uVeil;
uniform vec2 uSpread;
in vec2 vUv;
out float oAway;

float blocks(float d, vec2 p) {
    return p.x * p.y / (p.y - d * (p.y - p.x));
}

void main() {
    float d = texture(uDepth, vUv).r;
    float z = d < 1.0 ? blocks(d, uPlanes.xy) : 1.0e9;
    if (d >= 1.0 && uHasFar > 0.5) {
        float e = texture(uFar, vUv).r;
        if (e < 1.0 && e > 0.0) z = blocks(e, uPlanes.zw);
    }
    // un voile de meteo ecrit sa profondeur : lui et ce qu'il cache sont du ciel
    if (z * length(vec3((vUv * 2.0 - 1.0) * uSpread, 1.0)) > uVeil) z = 1.0e9;
    oAway = z;
}
