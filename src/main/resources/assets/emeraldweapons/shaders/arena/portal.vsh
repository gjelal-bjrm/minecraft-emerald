#version 150 core
// Une faille : un carre debout, tourne vers l'oeil autour de la verticale. Quatre coins, comptes par la carte.
uniform mat4 uSee;
uniform vec3 uAt;           // son centre, depuis l'oeil
uniform vec3 uRight;
uniform float uHalf;
out vec2 vAt;               // en blocs, depuis son centre
out vec3 vRay;              // depuis l'oeil
out float vAway;

void main() {
    vAt = (vec2(float(gl_VertexID & 1), float(gl_VertexID >> 1)) * 2.0 - 1.0) * uHalf;
    vRay = uAt + uRight * vAt.x + vec3(0.0, vAt.y, 0.0);
    vec4 p = uSee * vec4(vRay, 1.0);
    vAway = p.w;
    gl_Position = vec4(p.xy, 0.0, p.w);
}
