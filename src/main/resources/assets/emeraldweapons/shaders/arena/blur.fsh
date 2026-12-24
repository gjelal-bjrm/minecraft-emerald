#version 150 core
// Le lissage du ciel peint : la moyenne de seize pixels, exactement ceux dont le decalage differe (sky.glsl, grain). Quatre
// lectures entre les pixels suffisent.
uniform sampler2D uFrom;
uniform vec2 uPixel;
in vec2 vUv;
out vec4 oColour;

void main() {
    oColour = 0.25 * (texture(uFrom, vUv + uPixel * vec2(-1.0, -1.0)) + texture(uFrom, vUv + uPixel * vec2(1.0, -1.0))
            + texture(uFrom, vUv + uPixel * vec2(-1.0, 1.0)) + texture(uFrom, vUv + uPixel * vec2(1.0, 1.0)));
}
