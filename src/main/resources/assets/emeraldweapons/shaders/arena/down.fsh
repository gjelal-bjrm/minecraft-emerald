#version 150 core
// Le halo, premiere moitie : l'image reduite de moitie, sans scintiller (treize lectures).
uniform sampler2D uFrom;
uniform vec2 uPixel;
uniform float uFirst;
in vec2 vUv;
out vec3 oColour;

vec3 at(float x, float y) {
    vec3 c = min(texture(uFrom, vUv + vec2(x, y) * uPixel).rgb, vec3(12.0));
    if (uFirst > 0.5) c *= smoothstep(0.35, 1.5, max(c.r, max(c.g, c.b)));
    return c;
}

void main() {
    vec3 mid = at(-1.0, -1.0) + at(1.0, -1.0) + at(-1.0, 1.0) + at(1.0, 1.0);
    vec3 cross4 = at(0.0, -2.0) + at(-2.0, 0.0) + at(2.0, 0.0) + at(0.0, 2.0);
    vec3 corner = at(-2.0, -2.0) + at(2.0, -2.0) + at(-2.0, 2.0) + at(2.0, 2.0);
    oColour = at(0.0, 0.0) * 0.125 + mid * 0.125 + cross4 * 0.0625 + corner * 0.03125;
}
