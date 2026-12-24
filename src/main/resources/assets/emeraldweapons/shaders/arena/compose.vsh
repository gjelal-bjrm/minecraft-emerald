#version 150 core
// Un triangle qui couvre l'ecran, et la part de lumiere qui remplit la vue : au coeur d'une explosion, l'oeil se ferme
// un peu -- on est ebloui, on n'est pas aveugle.
uniform sampler2D uBroad;
out vec2 vUv;
flat out float vDazzle;

void main() {
    vUv = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
    gl_Position = vec4(vUv * 2.0 - 1.0, 0.0, 1.0);
    float sum = 0.0;
    for (int j = 0; j < 4; j++) {
        for (int i = 0; i < 6; i++) {
            vec3 c = textureLod(uBroad, vec2((float(i) + 0.5) / 6.0, (float(j) + 0.5) / 4.0), 0.0).rgb;
            sum += min(max(c.r, max(c.g, c.b)), 3.0);
        }
    }
    vDazzle = 1.0 / (1.0 + 1.7 * max(0.0, sum / 24.0 - 0.22));
}
