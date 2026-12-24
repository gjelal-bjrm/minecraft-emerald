#version 150 core
// Ce qui eblouit dans le ciel peint entre dans le halo, la ou rien ne le cache.
uniform sampler2D uHeaven;
uniform sampler2D uAway;
uniform vec2 uPixel;
uniform float uInside;
in vec2 vUv;
out vec3 oColour;

float open(vec2 p) {
    return step(1.0e8, texture(uAway, p).r);
}

void main() {
    vec2 h = uPixel;
    float seen = 0.25 * (open(vUv + h) + open(vUv - h) + open(vUv + vec2(h.x, -h.y)) + open(vUv + vec2(-h.x, h.y)));
    vec3 c = min(texture(uHeaven, vUv).rgb, vec3(12.0));
    float m = max(c.r, max(c.g, c.b));
    oColour = c * smoothstep(0.75, 1.8, m) * seen * uInside;
}
