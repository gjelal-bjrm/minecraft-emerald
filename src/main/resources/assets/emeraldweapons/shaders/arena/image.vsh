#version 150 core
// Une image posee dans le monde. Sa profondeur est comparee a celle du monde dans image.fsh : le plan lointain ne la coupe jamais.
in vec3 aPlace;
in vec2 aUv;
in vec4 aTint;
in vec3 aMore;
uniform mat4 uSee;
out vec2 vUv;
out vec4 vTint;
out float vAway;
flat out vec3 vMore;

void main() {
    vec4 p = uSee * vec4(aPlace, 1.0);
    vAway = p.w;
    vUv = aUv;
    vTint = aTint;
    vMore = aMore;
    gl_Position = vec4(p.xy, 0.0, p.w);
}
