#version 150 core
#extension GL_ARB_texture_gather : enable
// Une bouffee, une flamme, un eclair : l'image de la planche, sa couleur, effacee en douceur la ou le decor passe devant.
uniform sampler2D uMass;
uniform sampler2D uLight;
uniform sampler2D uAway;
uniform vec2 uPixel;
in vec2 vUv;
in vec4 vTint;
in float vAway;
flat in vec3 vMore;
out vec4 oColour;

void main() {
    vec2 dx = dFdx(vUv);
    vec2 dy = dFdy(vUv);
    vec4 t = vMore.z < 0.5 ? textureGrad(uMass, vUv, dx, dy) : textureGrad(uLight, vUv, dx, dy);
    float a = t.a * vTint.a;
    if (a < 0.0015) discard;
    vec2 p = gl_FragCoord.xy * uPixel;
#ifdef GL_ARB_texture_gather
    vec4 z = textureGather(uAway, p);
#else
    vec2 h = uPixel * 0.5;
    vec4 z = vec4(texture(uAway, p - h).r, texture(uAway, p + h).r, texture(uAway, p + vec2(h.x, -h.y)).r, texture(uAway, p + vec2(-h.x, h.y)).r);
#endif
    a *= dot(clamp((z - vec4(vAway)) / vMore.x, 0.0, 1.0), vec4(0.25));
    if (a < 0.0015) discard;
    oColour = vec4(t.rgb * vTint.rgb * a, a * vMore.y);
}
