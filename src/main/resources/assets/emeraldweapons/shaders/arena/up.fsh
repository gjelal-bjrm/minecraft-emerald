#version 150 core
// Le halo, seconde moitie : chaque reduction s'agrandit et s'ajoute a la precedente (neuf lectures en tente).
uniform sampler2D uFrom;
uniform vec2 uPixel;
uniform float uForce;
in vec2 vUv;
out vec3 oColour;

void main() {
    vec2 p = uPixel;
    vec3 c = texture(uFrom, vUv).rgb * 4.0;
    c += (texture(uFrom, vUv + vec2(p.x, 0)).rgb + texture(uFrom, vUv - vec2(p.x, 0)).rgb + texture(uFrom, vUv + vec2(0, p.y)).rgb + texture(uFrom, vUv - vec2(0, p.y)).rgb) * 2.0;
    c += texture(uFrom, vUv + p).rgb + texture(uFrom, vUv - p).rgb + texture(uFrom, vUv + vec2(p.x, -p.y)).rgb + texture(uFrom, vUv + vec2(-p.x, p.y)).rgb;
    oColour = c / 16.0 * uForce;
}
