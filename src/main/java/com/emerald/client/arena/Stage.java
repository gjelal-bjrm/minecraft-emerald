package com.emerald.client.arena;

import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.HashMap;
import java.util.Map;

import static org.lwjgl.opengl.GL33C.*;

/**
 * LE MOTEUR DU CIEL DE L'ARENE (cahier §133). Il travaille sur l'image FINIE du jeu, apres le pack de shaders : ce qu'il
 * dessine garde ses couleurs quel que soit le pack, ou sans pack. La profondeur du monde est encore la : il sait ou est
 * chaque rocher, le contourne, l'eclaire et met de l'air devant.
 *
 * Cinq temps : ou est chaque chose ; ce qui courbe l'image ; le phenomene, dans une image a part qui depasse le blanc ;
 * son halo ; et tout compose sur l'image du jeu.
 *
 * AUCUNE CLASSE DE MINECRAFT : le banc d'essai (tools/ArenaBench.java) fait tourner ce moteur-ci, hors du jeu, sur des images
 * relevees dans le jeu. Ce que le jeu garde en memoire (textures, melange) passe par « Host ».
 */
public final class Stage {

    /** Ce que le moteur demande a qui le fait tourner. */
    public interface Host {
        /** Le texte d'un programme : « image.fsh ». */
        String text(String name) throws IOException;

        /** Lie une texture a une unite, en tenant a jour les notes du jeu. */
        void texture(int unit, int id);

        /** Le melange : (un, un moins l'opacite), (un, un), ou aucun. */
        void blend(boolean over, boolean add);
    }

    /** Une image du jeu : ses textures et d'ou elle est vue. */
    public static final class Frame {
        public int width;
        public int height;
        /** L'image ou dessiner, et ses deux textures. */
        public int target;
        public int depth;
        /** La profondeur de Distant Horizons, ou 0. */
        public int farDepth;
        public float near;
        public float far;
        public float farNear;
        public float farFar;
        /** A quelle distance un voile de meteo ferme le ciel ; tres grand : aucun. */
        public float veil = 1.0e9F;
        /** Du monde (par rapport a l'oeil) a l'ecran, en colonnes. */
        public final float[] see = new float[16];
        /** Les deux planches. */
        public int mass;
        public int light;
    }

    private static final class Program {
        final int id;
        private final Map<String, Integer> places = new HashMap<>();

        Program(int id) {
            this.id = id;
        }

        int at(String name) {
            return this.places.computeIfAbsent(name, n -> glGetUniformLocation(this.id, n));
        }
    }

    private final class Target {
        private final int format;
        private final boolean smooth;
        int frame;
        int texture;
        int w;
        int h;

        Target(int format, boolean smooth) {
            this.format = format;
            this.smooth = smooth;
        }

        Target fit(int width, int height) {
            width = Math.max(1, width);
            height = Math.max(1, height);
            if (this.w == width && this.h == height) {
                return this;
            }
            free();
            this.w = width;
            this.h = height;
            this.texture = glGenTextures();
            Stage.this.host.texture(0, this.texture);
            boolean one = this.format == GL_R32F;
            boolean two = this.format == GL_RG16F;
            glTexImage2D(GL_TEXTURE_2D, 0, this.format, width, height, 0, one ? GL_RED : two ? GL_RG : this.format == GL_RGBA16F || this.format == GL_RGBA8 ? GL_RGBA : GL_RGB,
                    GL_FLOAT, (ByteBuffer) null);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, this.smooth ? GL_LINEAR : GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, this.smooth ? GL_LINEAR : GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, 0);
            this.frame = glGenFramebuffers();
            glBindFramebuffer(GL_FRAMEBUFFER, this.frame);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, this.texture, 0);
            if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
                throw new IllegalStateException("image " + this.format + " refusee par la carte graphique");
            }
            return this;
        }

        void open() {
            glBindFramebuffer(GL_FRAMEBUFFER, this.frame);
            glViewport(0, 0, this.w, this.h);
        }

        void free() {
            if (this.frame != 0) {
                glDeleteFramebuffers(this.frame);
                Stage.this.host.texture(0, 0);
                glDeleteTextures(this.texture);
                this.frame = 0;
                this.texture = 0;
                this.w = 0;
            }
        }
    }

    private static final int BLOOMS = 6;

    private final Host host;
    private Program image;
    private Program warp;
    private Program away;
    private Program down;
    private Program up;
    private Program compose;
    private int vao;
    private int screenVao;
    private int vertices;
    private int indices;
    private int indexed;
    private FloatBuffer floats;
    private final Target scene;
    private final Target world;
    private final Target bent;
    private final Target layer;
    private final Target[] bloom = new Target[BLOOMS];

    /** La taille de l'image du phenomene, en part de l'ecran. */
    public float scale = 1;

    public Stage(Host host) {
        this.host = host;
        this.scene = new Target(GL_RGBA8, true);
        this.world = new Target(GL_R32F, false);
        this.bent = new Target(GL_RG16F, true);
        this.layer = new Target(GL_RGBA16F, true);
        for (int i = 0; i < BLOOMS; i++) {
            this.bloom[i] = new Target(GL_R11F_G11F_B10F, true);
        }
    }

    // ---------------------------------------------------------------- les programmes

    /** A appeler une fois, sur le fil du rendu : leve une exception si la carte refuse un programme. */
    public void open() throws IOException {
        this.image = link("image.vsh", "image.fsh");
        this.warp = link("image.vsh", "warp.fsh");
        this.away = link("screen.vsh", "away.fsh");
        this.down = link("screen.vsh", "down.fsh");
        this.up = link("screen.vsh", "up.fsh");
        this.compose = link("compose.vsh", "compose.fsh");
        this.vao = glGenVertexArrays();
        this.screenVao = glGenVertexArrays();
        this.vertices = glGenBuffers();
        this.indices = glGenBuffers();
        glBindVertexArray(this.vao);
        glBindBuffer(GL_ARRAY_BUFFER, this.vertices);
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, this.indices);
        int step = Canvas.CORNER * 4;
        glEnableVertexAttribArray(0);
        glVertexAttribPointer(0, 3, GL_FLOAT, false, step, 0L);
        glEnableVertexAttribArray(1);
        glVertexAttribPointer(1, 2, GL_FLOAT, false, step, 12L);
        glEnableVertexAttribArray(2);
        glVertexAttribPointer(2, 4, GL_FLOAT, false, step, 20L);
        glEnableVertexAttribArray(3);
        glVertexAttribPointer(3, 3, GL_FLOAT, false, step, 36L);
        glBindVertexArray(0);
        glBindBuffer(GL_ARRAY_BUFFER, 0);
    }

    private Program link(String vertex, String fragment) throws IOException {
        int v = compile(GL_VERTEX_SHADER, vertex);
        int f = compile(GL_FRAGMENT_SHADER, fragment);
        int id = glCreateProgram();
        glAttachShader(id, v);
        glAttachShader(id, f);
        glBindAttribLocation(id, 0, "aPlace");
        glBindAttribLocation(id, 1, "aUv");
        glBindAttribLocation(id, 2, "aTint");
        glBindAttribLocation(id, 3, "aMore");
        glLinkProgram(id);
        glDeleteShader(v);
        glDeleteShader(f);
        if (glGetProgrami(id, GL_LINK_STATUS) == GL_FALSE) {
            throw new IOException(vertex + " + " + fragment + " : " + glGetProgramInfoLog(id));
        }
        return new Program(id);
    }

    private int compile(int type, String name) throws IOException {
        int id = glCreateShader(type);
        glShaderSource(id, this.host.text(name));
        glCompileShader(id);
        if (glGetShaderi(id, GL_COMPILE_STATUS) == GL_FALSE) {
            throw new IOException(name + " : " + glGetShaderInfoLog(id));
        }
        return id;
    }

    // ---------------------------------------------------------------- une image

    private final float[] back = new float[9];

    /**
     * Dessine la toile sur l'image. Qui appelle a deja coupe le test de profondeur, l'elimination des faces et les decoupes ;
     * il reprend la main sur son propre programme, ses tableaux et son image ensuite.
     */
    public void draw(Canvas c, Frame f, double time) {
        for (int i = 0; i < 8; i++) {
            glBindSampler(i, 0);
        }
        // assez pour le mouvement, sans perdre en precision apres des heures de jeu
        float seconds = (float) (time % 3600);
        invert(f.see);

        // l'image du jeu, mise de cote
        this.scene.fit(f.width, f.height);
        glBindFramebuffer(GL_READ_FRAMEBUFFER, f.target);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, this.scene.frame);
        glBlitFramebuffer(0, 0, f.width, f.height, 0, 0, f.width, f.height, GL_COLOR_BUFFER_BIT, GL_NEAREST);

        // ou est chaque chose
        this.world.fit(f.width, f.height).open();
        this.host.blend(false, false);
        glBindVertexArray(this.screenVao);
        glUseProgram(this.away.id);
        sampler(this.away, "uDepth", 0, f.depth);
        sampler(this.away, "uFar", 1, f.farDepth);
        glUniform4f(this.away.at("uPlanes"), f.near, f.far, f.farNear, f.farFar);
        glUniform1f(this.away.at("uHasFar"), f.farDepth > 0 ? 1 : 0);
        glUniform1f(this.away.at("uVeil"), f.veil);
        // l'ouverture de l'image : la longueur des deux premieres lignes de la matrice
        glUniform2f(this.away.at("uSpread"), 1 / row(f.see, 0), 1 / row(f.see, 1));
        glDrawArrays(GL_TRIANGLES, 0, 3);

        load(c);
        int bends = c.count(Canvas.WARP);
        int images = c.count(Canvas.VEIL) + c.count(Canvas.BACK) + c.count(Canvas.MASS) + c.count(Canvas.FRONT);

        // ce qui courbe l'image
        if (bends > 0) {
            this.bent.fit(f.width / 2, f.height / 2).open();
            glClearColor(0, 0, 0, 0);
            glClear(GL_COLOR_BUFFER_BIT);
            this.host.blend(false, true);
            glBindVertexArray(this.vao);
            glUseProgram(this.warp.id);
            glUniformMatrix4fv(this.warp.at("uSee"), false, f.see);
            sampler(this.warp, "uAway", 0, this.world.texture);
            glUniform2f(this.warp.at("uPixel"), 1F / this.bent.w, 1F / this.bent.h);
            glUniform1f(this.warp.at("uTime"), seconds);
            glDrawElements(GL_TRIANGLES, bends * 6, GL_UNSIGNED_INT, (long) images * 24);
        }

        // le phenomene
        this.layer.fit(Math.round(f.width * this.scale), Math.round(f.height * this.scale)).open();
        glClearColor(0, 0, 0, 0);
        glClear(GL_COLOR_BUFFER_BIT);
        if (images > 0) {
            this.host.blend(true, false);
            glBindVertexArray(this.vao);
            glUseProgram(this.image.id);
            glUniformMatrix4fv(this.image.at("uSee"), false, f.see);
            sampler(this.image, "uAway", 0, this.world.texture);
            sampler(this.image, "uMass", 1, f.mass);
            sampler(this.image, "uLight", 2, f.light);
            glUniform2f(this.image.at("uPixel"), 1F / this.layer.w, 1F / this.layer.h);
            glDrawElements(GL_TRIANGLES, images * 6, GL_UNSIGNED_INT, 0L);
        }

        halo(f);

        // le tout, sur l'image du jeu
        glBindFramebuffer(GL_FRAMEBUFFER, f.target);
        glViewport(0, 0, f.width, f.height);
        this.host.blend(false, false);
        glBindVertexArray(this.screenVao);
        Program p = this.compose;
        glUseProgram(p.id);
        sampler(p, "uScene", 0, this.scene.texture);
        sampler(p, "uAway", 1, this.world.texture);
        sampler(p, "uLayer", 2, this.layer.texture);
        sampler(p, "uBloom", 3, this.bloom[0].texture);
        sampler(p, "uWarp", 4, bends > 0 ? this.bent.texture : 0);
        sampler(p, "uBroad", 5, this.bloom[BLOOMS - 1].texture);
        glUniform1f(p.at("uHasWarp"), bends > 0 ? 1 : 0);
        glUniformMatrix3fv(p.at("uBack"), false, this.back);
        glUniform3f(p.at("uEye"), (float) c.ex, (float) c.ey, (float) c.ez);
        glUniform2f(p.at("uPixel"), 1F / f.width, 1F / f.height);
        glUniform1f(p.at("uTime"), seconds);
        glUniform1f(p.at("uGlare"), 1);
        Mood m = c.mood;
        glUniform1f(p.at("uInside"), (float) m.inside);
        glUniform4f(p.at("uFog"), m.fog[0], m.fog[1], m.fog[2], m.thick);
        glUniform4f(p.at("uMist"), m.mist[0], m.mist[1], m.mist[2], m.mistK);
        glUniform1f(p.at("uMistTop"), m.mistTop);
        glUniform3f(p.at("uLow"), m.low[0], m.low[1], m.low[2]);
        glUniform3f(p.at("uHigh"), m.high[0], m.high[1], m.high[2]);
        glUniform3f(p.at("uDark"), m.dark[0], m.dark[1], m.dark[2]);
        glUniform3f(p.at("uLit"), m.lit[0], m.lit[1], m.lit[2]);
        glUniform3f(p.at("uCloud"), m.clouds, m.speed, m.stars);
        glUniform4f(p.at("uTone"), m.exposure, m.saturation, m.contrast, m.vignette);
        glUniform3f(p.at("uTint"), m.tint[0], m.tint[1], m.tint[2]);
        glUniform3f(p.at("uShade"), m.shade[0], m.shade[1], m.shade[2]);
        glUniform3f(p.at("uFlash"), m.flash[0], m.flash[1], m.flash[2]);
        glUniform1i(p.at("uLamps"), c.lampCount);
        for (int i = 0; i < c.lampCount; i++) {
            int o = i * 8;
            glUniform4f(p.at("uLampAt[" + i + "]"), c.lamps[o], c.lamps[o + 1], c.lamps[o + 2], c.lamps[o + 3]);
            glUniform4f(p.at("uLampIs[" + i + "]"), c.lamps[o + 4], c.lamps[o + 5], c.lamps[o + 6], 0);
        }
        glDrawArrays(GL_TRIANGLES, 0, 3);

        for (int i = 5; i >= 0; i--) {
            this.host.texture(i, 0);
        }
        glBindVertexArray(0);
        glBindBuffer(GL_ARRAY_BUFFER, 0);
        glUseProgram(0);
    }

    private void halo(Frame f) {
        glBindVertexArray(this.screenVao);
        this.host.blend(false, false);
        glUseProgram(this.down.id);
        Target from = this.layer;
        int w = f.width;
        int h = f.height;
        for (int i = 0; i < BLOOMS; i++) {
            w /= 2;
            h /= 2;
            this.bloom[i].fit(w, h).open();
            sampler(this.down, "uFrom", 0, from.texture);
            glUniform2f(this.down.at("uPixel"), 1F / from.w, 1F / from.h);
            glUniform1f(this.down.at("uFirst"), i == 0 ? 1 : 0);
            glDrawArrays(GL_TRIANGLES, 0, 3);
            from = this.bloom[i];
        }
        this.host.blend(false, true);
        glUseProgram(this.up.id);
        for (int i = BLOOMS - 2; i >= 0; i--) {
            from = this.bloom[i + 1];
            this.bloom[i].open();
            sampler(this.up, "uFrom", 0, from.texture);
            glUniform2f(this.up.at("uPixel"), 1F / from.w, 1F / from.h);
            glUniform1f(this.up.at("uForce"), 0.62F);
            glDrawArrays(GL_TRIANGLES, 0, 3);
        }
    }

    private void sampler(Program p, String name, int unit, int texture) {
        this.host.texture(unit, texture);
        glUniform1i(p.at(name), unit);
    }

    /** Toutes les couches dans un tableau, dans leur ordre ; ce qui courbe l'image a la fin. */
    private void load(Canvas c) {
        int n = 0;
        for (int layer = 0; layer <= Canvas.WARP; layer++) {
            n += c.count(layer);
        }
        if (this.floats == null || this.floats.capacity() < n * Canvas.STRIDE) {
            if (this.floats != null) {
                MemoryUtil.memFree(this.floats);
            }
            this.floats = MemoryUtil.memAllocFloat(Math.max(4096, n * 3 / 2) * Canvas.STRIDE);
        }
        this.floats.clear();
        for (int layer = 0; layer <= Canvas.WARP; layer++) {
            float[] d = c.data(layer);
            int count = c.count(layer);
            if (layer != Canvas.MASS) {
                this.floats.put(d, 0, count * Canvas.STRIDE);
                continue;
            }
            long[] order = c.order(layer);
            for (int i = 0; i < count; i++) {
                this.floats.put(d, (int) order[i] * Canvas.STRIDE, Canvas.STRIDE);
            }
        }
        this.floats.flip();
        glBindVertexArray(this.vao);
        glBindBuffer(GL_ARRAY_BUFFER, this.vertices);
        glBufferData(GL_ARRAY_BUFFER, this.floats, GL_STREAM_DRAW);
        if (this.indexed < n) {
            this.indexed = Math.max(4096, n * 3 / 2);
            IntBuffer list = MemoryUtil.memAllocInt(this.indexed * 6);
            for (int i = 0; i < this.indexed; i++) {
                int v = i * 4;
                list.put(v).put(v + 1).put(v + 2).put(v + 2).put(v + 3).put(v);
            }
            list.flip();
            glBufferData(GL_ELEMENT_ARRAY_BUFFER, list, GL_STATIC_DRAW);
            MemoryUtil.memFree(list);
        }
    }

    private static float row(float[] m, int r) {
        return (float) Math.sqrt(m[r] * m[r] + m[4 + r] * m[4 + r] + m[8 + r] * m[8 + r]);
    }

    /** De l'ecran au monde : l'inverse des lignes x, y et w de la matrice. */
    private void invert(float[] m) {
        double a = m[0];
        double b = m[4];
        double c = m[8];
        double d = m[1];
        double e = m[5];
        double f = m[9];
        double g = m[3];
        double h = m[7];
        double i = m[11];
        double det = a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g);
        // rangees par colonnes pour OpenGL
        this.back[0] = (float) ((e * i - f * h) / det);
        this.back[1] = (float) ((f * g - d * i) / det);
        this.back[2] = (float) ((d * h - e * g) / det);
        this.back[3] = (float) ((c * h - b * i) / det);
        this.back[4] = (float) ((a * i - c * g) / det);
        this.back[5] = (float) ((b * g - a * h) / det);
        this.back[6] = (float) ((b * f - c * e) / det);
        this.back[7] = (float) ((c * d - a * f) / det);
        this.back[8] = (float) ((a * e - b * d) / det);
    }

    public void close() {
        this.scene.free();
        this.world.free();
        this.bent.free();
        this.layer.free();
        for (Target t : this.bloom) {
            t.free();
        }
        for (Program p : new Program[]{this.image, this.warp, this.away, this.down, this.up, this.compose}) {
            if (p != null) {
                glDeleteProgram(p.id);
            }
        }
        glDeleteVertexArrays(this.vao);
        glDeleteVertexArrays(this.screenVao);
        glDeleteBuffers(this.vertices);
        glDeleteBuffers(this.indices);
        if (this.floats != null) {
            MemoryUtil.memFree(this.floats);
            this.floats = null;
        }
    }
}
