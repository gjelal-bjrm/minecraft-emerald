#version 150 core
// Le lissage du ciel peint et des rayons. Chaque pixel d'un carre de quatre a son propre decalage (sky.glsl, grain) : il faut la
// moyenne des seize, ni plus ni moins, sans quoi il en reste une trame. Poids 1 2 2 2 1 dans chaque sens : tout carre de quatre y
// pese pareil, et le centre reste au centre. Neuf lectures entre les pixels suffisent.
uniform sampler2D uFrom;
uniform vec2 uPixel;
in vec2 vUv;
out vec4 oColour;

void main() {
    vec2 o = uPixel * 4.0 / 3.0;
    vec4 cross1 = texture(uFrom, vUv + vec2(o.x, 0.0)) + texture(uFrom, vUv - vec2(o.x, 0.0))
            + texture(uFrom, vUv + vec2(0.0, o.y)) + texture(uFrom, vUv - vec2(0.0, o.y));
    vec4 corner = texture(uFrom, vUv + o) + texture(uFrom, vUv - o)
            + texture(uFrom, vUv + vec2(o.x, -o.y)) + texture(uFrom, vUv + vec2(-o.x, o.y));
    oColour = 0.0625 * texture(uFrom, vUv) + 0.09375 * cross1 + 0.140625 * corner;
}
