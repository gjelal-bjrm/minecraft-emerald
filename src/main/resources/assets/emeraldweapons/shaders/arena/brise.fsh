#version 150 core
uniform sampler2D uScene;
uniform float uGone;
uniform vec3 uTint;
in vec2 vUv;
in vec3 vEdge;
flat in float vLit;
flat in float vLeft;
flat in float vGlint;
out vec4 oColour;

void main() {
    vec3 w = fwidth(vEdge);
    vec3 e = vEdge / max(w, vec3(1.0e-5));
    float d = min(e.x, min(e.y, e.z));
    float crack = smoothstep(0.0, 0.09, uGone);
    float line = (1.0 - smoothstep(0.6, 2.2, d)) * crack;
    float soft = exp(-d * 0.10) * crack;
    vec3 c = texture(uScene, vUv).rgb * mix(1.0, vLit, crack);
    // toutes les fissures ne prennent pas la lumiere : une trame egale ferait un filet
    float shine = 0.16 + 0.95 * vLit * vLit * vGlint;
    c += (uTint * 0.9 + 0.35) * line * shine + uTint * soft * 0.22 * vGlint;
    oColour = vec4(c * vLeft, vLeft);
}
