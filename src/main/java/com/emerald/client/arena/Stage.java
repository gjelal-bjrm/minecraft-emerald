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
 * LES METEOS (cahier §134) y ajoutent un ciel PEINT par la carte graphique, point par point : des nuages en volume, une
 * dechirure, une aurore. Il se calcule a mi-taille puis se lisse, et se pose derriere le decor.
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

        /** Lie une image en volume a une unite, sans toucher a l'image plate qu'elle porte. */
        void volume(int unit, int id);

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
        /** Les deux planches, et celle des blocs du jeu. */
        public int mass;
        public int light;
        public int blocks;
        /** La planche des coffres, pour celui qu'on voit au fond d'une salle. */
        public int chests;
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
    private Program noise;
    private Program blur;
    private Program sparkle;
    private Program shafts;
    private Program rain;
    /** Les failles du sol : leur dessin, et de combien elles decalent le paysage. */
    private Program portal;
    private Program bend;
    /** Les fentes du sol, peintes sur le relief. */
    private Program cleft;
    /** Le passage d'une faille : la derniere image d'avant, en eclats. */
    private Program brise;
    private final Target before = new Target(GL_RGBA8, true);
    /** Les ciels peints, compiles une fois : « dechirure », « dechirure+ » sa seconde passe ; null : refuse. */
    private final Map<String, Program> paints = new HashMap<>();
    /** Le grain des nuages, un cube de 128. */
    private int grain;
    /** Le releve des toits, tel que la carte graphique l'a recu pour la derniere fois. */
    private int roof;
    private Roof roofFrom;
    private int roofStamp;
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
    /** Le ciel peint : a mi-taille, lisse, puis ses aretes a pleine taille ; et les rayons qui en tombent. */
    private final Target rough;
    private final Target heaven;
    private final Target crisp;
    private final Target rays;
    private final Target beams;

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
        this.rough = new Target(GL_RGBA16F, true);
        this.heaven = new Target(GL_RGBA16F, true);
        this.crisp = new Target(GL_RGBA16F, true);
        this.rays = new Target(GL_R11F_G11F_B10F, true);
        this.beams = new Target(GL_R11F_G11F_B10F, true);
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
        this.noise = link("screen.vsh", "noise.fsh");
        this.blur = link("screen.vsh", "blur.fsh");
        this.sparkle = link("screen.vsh", "sparkle.fsh");
        this.shafts = link("screen.vsh", "shafts.fsh");
        this.rain = link("screen.vsh", "rain.fsh");
        this.portal = link("portal.vsh", "portal.fsh");
        this.bend = join("portal.vsh", compile(GL_VERTEX_SHADER, "portal.vsh"), "portal.fsh BEND", source(GL_FRAGMENT_SHADER, "portal.fsh BEND",
                this.host.text("portal.fsh").replaceFirst("#version 150 core", "#version 150 core\n#define BEND")));
        this.brise = link("brise.vsh", "brise.fsh");
        this.cleft = link("cleft.vsh", "cleft.fsh");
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
        seed();
    }

    private static final int GRAIN = 128;

    /** Le grain des nuages : 128 tranches dessinees une fois. */
    private void seed() {
        this.grain = glGenTextures();
        this.host.volume(6, this.grain);
        glTexImage3D(GL_TEXTURE_3D, 0, GL_RGBA8, GRAIN, GRAIN, GRAIN, 0, GL_RGBA, GL_UNSIGNED_BYTE, (ByteBuffer) null);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_WRAP_S, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_WRAP_T, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_WRAP_R, GL_REPEAT);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_MAX_LEVEL, 0);
        this.host.volume(6, 0);
        int frame = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, frame);
        glViewport(0, 0, GRAIN, GRAIN);
        this.host.blend(false, false);
        glBindVertexArray(this.screenVao);
        glUseProgram(this.noise.id);
        for (int i = 0; i < GRAIN; i++) {
            glFramebufferTextureLayer(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, this.grain, 0, i);
            glUniform1f(this.noise.at("uSlice"), (i + 0.5F) / GRAIN);
            glDrawArrays(GL_TRIANGLES, 0, 3);
        }
        glDeleteFramebuffers(frame);
        glBindVertexArray(0);
        glUseProgram(0);
    }

    /**
     * Prepare un ciel peint avant qu'on en ait besoin : la carte met parfois une demi-seconde a compiler un programme, et ce serait
     * en plein milieu de la meteo.
     */
    public boolean warm(String paint, boolean fine) {
        return paint(paint, false) != null && (!fine || paint(paint, true) != null);
    }

    private Program paint(String name, boolean fine) {
        String key = fine ? name + "+" : name;
        if (!this.paints.containsKey(key)) {
            Program p = null;
            try {
                String head = this.host.text("sky.glsl");
                if (fine) {
                    head = head.replaceFirst("#version 150 core", "#version 150 core\n#define FINE");
                }
                p = join("screen.vsh", compile(GL_VERTEX_SHADER, "screen.vsh"), name, source(GL_FRAGMENT_SHADER, name, head + "\n#line 1\n" + this.host.text(name + ".fsh")));
            } catch (IOException e) {
                // un ciel refuse par la carte : les autres vivent, celui-ci garde le degrade simple
                System.err.println("[emeraldweapons] ciel « " + key + " » : " + e.getMessage());
            }
            this.paints.put(key, p);
        }
        return this.paints.get(key);
    }

    private Program link(String vertex, String fragment) throws IOException {
        return join(vertex, compile(GL_VERTEX_SHADER, vertex), fragment, compile(GL_FRAGMENT_SHADER, fragment));
    }

    private Program join(String vertex, int v, String fragment, int f) throws IOException {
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
        return source(type, name, this.host.text(name));
    }

    private int source(int type, String name, String text) throws IOException {
        int id = glCreateShader(type);
        glShaderSource(id, text);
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

        Target air = heaven(c, f, seconds);
        load(c);
        int bends = c.count(Canvas.WARP);
        int images = c.count(Canvas.VEIL) + c.count(Canvas.BACK) + c.count(Canvas.MASS) + c.count(Canvas.FRONT);

        // ce qui courbe l'image
        boolean bent1 = bends > 0 || c.gateCount > 0;
        if (bent1) {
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
            if (bends > 0) {
                glDrawElements(GL_TRIANGLES, bends * 6, GL_UNSIGNED_INT, (long) images * 24);
            }
            gates(this.bend, c, f, this.bent, seconds);
        }

        // le phenomene
        this.layer.fit(Math.round(f.width * this.scale), Math.round(f.height * this.scale)).open();
        glClearColor(0, 0, 0, 0);
        glClear(GL_COLOR_BUFFER_BIT);
        this.host.blend(true, false);
        clefts(c, f, seconds);
        gates(this.portal, c, f, this.layer, seconds);
        if (images > 0) {
            glBindVertexArray(this.vao);
            glUseProgram(this.image.id);
            glUniformMatrix4fv(this.image.at("uSee"), false, f.see);
            sampler(this.image, "uAway", 0, this.world.texture);
            sampler(this.image, "uMass", 1, f.mass);
            sampler(this.image, "uLight", 2, f.light);
            glUniform2f(this.image.at("uPixel"), 1F / this.layer.w, 1F / this.layer.h);
            glDrawElements(GL_TRIANGLES, images * 6, GL_UNSIGNED_INT, 0L);
        }
        if (c.mood.rain > 0.004F) {
            shower(c, seconds);
        }

        halo(f, c.mood.inside > 0.004 ? air : null, c);
        boolean beaming = air != null && beam(c, f, air);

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
        sampler(p, "uWarp", 4, bent1 ? this.bent.texture : 0);
        sampler(p, "uBroad", 5, this.bloom[BLOOMS - 1].texture);
        glUniform1f(p.at("uHasWarp"), bent1 ? 1 : 0);
        glUniformMatrix3fv(p.at("uBack"), false, this.back);
        glUniform3f(p.at("uEye"), (float) c.ex, (float) c.ey, (float) c.ez);
        glUniform2f(p.at("uPixel"), 1F / f.width, 1F / f.height);
        glUniform1f(p.at("uTime"), seconds);
        glUniform1f(p.at("uGlare"), 1);
        Mood m = c.mood;
        sampler(p, "uHeaven", 6, air == null ? 0 : air.texture);
        sampler(p, "uBeams", 7, beaming ? this.beams.texture : 0);
        glUniform2f(p.at("uPainted"), air == null ? 0 : 1, beaming ? 1 : 0);
        glUniform3f(p.at("uShaftIs"), m.shaft[0], m.shaft[1], m.shaft[2]);
        glUniform3f(p.at("uHaze"), m.hazeFrom, m.skyFrom, m.skyTo);
        glUniform3f(p.at("uShut"), m.shutFrom, m.shutTo, m.shut);
        glUniform1f(p.at("uMistBase"), m.mistBase);
        glUniform3f(p.at("uKeyAt"), m.keyAt[0], m.keyAt[1], m.keyAt[2]);
        glUniform3f(p.at("uKeyIs"), m.key[0], m.key[1], m.key[2]);
        glUniform1f(p.at("uLampReach"), m.lampReach);
        glUniform1f(p.at("uInside"), (float) m.inside);
        glUniform1f(p.at("uHome"), (float) m.home);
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
        lamps(p, c);
        glDrawArrays(GL_TRIANGLES, 0, 3);

        this.host.volume(6, 0);
        this.host.volume(4, 0);
        this.host.volume(3, 0);
        for (int i = 7; i >= 0; i--) {
            this.host.texture(i, 0);
        }
        glBindVertexArray(0);
        glBindBuffer(GL_ARRAY_BUFFER, 0);
        glUseProgram(0);
    }

    private void lamps(Program p, Canvas c) {
        glUniform1i(p.at("uLamps"), c.lampCount);
        for (int i = 0; i < c.lampCount; i++) {
            int o = i * 8;
            glUniform4f(p.at("uLampAt[" + i + "]"), c.lamps[o], c.lamps[o + 1], c.lamps[o + 2], c.lamps[o + 3]);
            glUniform4f(p.at("uLampIs[" + i + "]"), c.lamps[o + 4], c.lamps[o + 5], c.lamps[o + 6], 0);
        }
    }

    /** Le ciel peint du moment, ou null. */
    private Target heaven(Canvas c, Frame f, float seconds) {
        Mood m = c.mood;
        if (m.paint == null || m.inside < 0.004) {
            return null;
        }
        Program p = paint(m.paint, false);
        if (p == null) {
            return null;
        }
        this.host.blend(false, false);
        glBindVertexArray(this.screenVao);
        this.rough.fit(f.width / 2, f.height / 2).open();
        brush(p, c, this.rough, seconds);
        glDrawArrays(GL_TRIANGLES, 0, 3);
        this.heaven.fit(f.width / 2, f.height / 2).open();
        glUseProgram(this.blur.id);
        sampler(this.blur, "uFrom", 0, this.rough.texture);
        glUniform2f(this.blur.at("uPixel"), 1F / this.rough.w, 1F / this.rough.h);
        glDrawArrays(GL_TRIANGLES, 0, 3);
        Program more = m.fine ? paint(m.paint, true) : null;
        if (more == null) {
            return this.heaven;
        }
        this.crisp.fit(f.width, f.height).open();
        brush(more, c, this.crisp, seconds);
        sampler(more, "uSoft", 1, this.heaven.texture);
        glDrawArrays(GL_TRIANGLES, 0, 3);
        return this.crisp;
    }

    private void brush(Program p, Canvas c, Target on, float seconds) {
        glUseProgram(p.id);
        this.host.volume(6, this.grain);
        glUniform1i(p.at("uNoise"), 6);
        sampler(p, "uAway", 0, this.world.texture);
        glUniformMatrix3fv(p.at("uBack"), false, this.back);
        glUniform3f(p.at("uEye"), (float) c.ex, (float) c.ey, (float) c.ez);
        glUniform2f(p.at("uPixel"), 1F / on.w, 1F / on.h);
        glUniform1f(p.at("uTime"), seconds);
        glUniform3f(p.at("uSunAt"), (float) c.sunX, (float) c.sunY, (float) c.sunZ);
        glUniform3f(p.at("uSunIs"), c.sun[0], c.sun[1], c.sun[2]);
        glUniform3f(p.at("uSkyIs"), c.sky[0], c.sky[1], c.sky[2]);
        glUniform4fv(p.at("uKnob"), c.mood.knobs);
        lamps(p, c);
    }

    /** Les failles, de la plus lointaine a la plus proche, chacune tournee vers l'oeil autour de la verticale. */
    private void gates(Program p, Canvas c, Frame f, Target on, float seconds) {
        if (c.gateCount == 0) {
            return;
        }
        glBindVertexArray(this.screenVao);
        glUseProgram(p.id);
        this.host.volume(6, this.grain);
        glUniform1i(p.at("uNoise"), 6);
        sampler(p, "uAway", 0, this.world.texture);
        glUniformMatrix4fv(p.at("uSee"), false, f.see);
        glUniform2f(p.at("uPixel"), 1F / on.w, 1F / on.h);
        glUniform2f(p.at("uScale"), 0.5F * row(f.see, 0), 0.5F * row(f.see, 1));
        glUniform1f(p.at("uTime"), seconds);
        // chaque sorte de texture a son numero, meme vide : deux sortes sur le meme, et la carte refuse de dessiner
        sampler(p, "uAtlas", 1, f.blocks);
        glUniform1i(p.at("uKinds"), 2);
        glUniform1i(p.at("uPlace"), 3);
        glUniform1i(p.at("uShine"), 4);
        sampler(p, "uChests", 5, f.chests);
        glUniform3f(p.at("uDayIs"), c.placeLight[0], c.placeLight[1], c.placeLight[2]);
        glUniform3f(p.at("uAirIs"), c.placeAir[0], c.placeAir[1], c.placeAir[2]);
        glUniform3f(p.at("uTopIs"), c.placeTop[0], c.placeTop[1], c.placeTop[2]);
        for (int i = 0; i < c.gateCount; i++) {
            Sight sight = f.blocks == 0 ? null : c.sights[i];
            glUniform1f(p.at("uSight"), sight == null ? 0 : 1);
            if (sight != null) {
                sight.open(this.host);
                this.host.texture(2, sight.table);
                this.host.volume(3, sight.place);
                this.host.volume(4, sight.shine);
                glUniform3f(p.at("uFoot"), sight.x, sight.y, sight.z);
                glUniform2f(p.at("uTurn"), (float) Math.cos(sight.turn), (float) Math.sin(sight.turn));
                glUniform3f(p.at("uBox"), sight.wide, sight.tall, sight.wide);
                glUniform2f(p.at("uGain"), sight.gain, sight.outside ? 1 : 0);
            }
            int o = i * Canvas.GATE;
            float[] d = c.gates;
            float n = (float) Math.max(1.0e-3, Math.sqrt(d[o] * d[o] + d[o + 2] * d[o + 2]));
            glUniform3f(p.at("uAt"), d[o], d[o + 1], d[o + 2]);
            glUniform3f(p.at("uRight"), -d[o + 2] / n, 0, d[o] / n);
            glUniform1f(p.at("uKind"), d[o + 3]);
            glUniform1f(p.at("uOpen"), d[o + 4]);
            glUniform1f(p.at("uCrack"), d[o + 5]);
            glUniform1f(p.at("uAge"), d[o + 6]);
            glUniform1f(p.at("uSeed"), d[o + 7]);
            glUniform1f(p.at("uTall"), d[o + 8]);
            glUniform1f(p.at("uFlash"), d[o + 9]);
            glUniform1f(p.at("uHalf"), 3.9F * d[o + 8]);
            glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
        }
    }

    /** Les fentes du sol, sous tout le reste : elles sont dans la terre. */
    private void clefts(Canvas c, Frame f, float seconds) {
        if (c.cleftCount == 0) {
            return;
        }
        Program p = this.cleft;
        glBindVertexArray(this.screenVao);
        glUseProgram(p.id);
        sampler(p, "uAway", 0, this.world.texture);
        glUniformMatrix4fv(p.at("uSee"), false, f.see);
        glUniformMatrix3fv(p.at("uBack"), false, this.back);
        glUniform2f(p.at("uPixel"), 1F / this.layer.w, 1F / this.layer.h);
        glUniform1f(p.at("uFine"), 2 / (row(f.see, 1) * this.layer.h));
        glUniform1f(p.at("uTime"), seconds);
        // l'oeil dans la grille des blocs : loin de l'origine du monde, un nombre a virgule perdrait le seizieme
        glUniform3f(p.at("uRoot"), (float) (c.ex - Math.floor(c.ex / 64) * 64), (float) (c.ey - Math.floor(c.ey / 64) * 64), (float) (c.ez - Math.floor(c.ez / 64) * 64));
        for (int i = 0; i < c.cleftCount; i++) {
            float[] at = c.cleftAt[i];
            float[] is = c.cleftIs[i];
            int n = c.cleftPoints[i];
            float[] low = {1.0e9F, 1.0e9F, 1.0e9F};
            float[] high = {-1.0e9F, -1.0e9F, -1.0e9F};
            for (int k = 0; k < n * 4; k++) {
                if ((k & 3) < 3) {
                    low[k & 3] = Math.min(low[k & 3], at[k]);
                    high[k & 3] = Math.max(high[k & 3], at[k]);
                }
            }
            glUniform3f(p.at("uLow"), low[0] - 2.4F, low[1] - is[5] - 2, low[2] - 2.4F);
            glUniform3f(p.at("uHigh"), high[0] + 2.4F, high[1] + 1.2F, high[2] + 2.4F);
            glUniform1i(p.at("uPoints"), n);
            glUniform4fv(p.at("uAt"), at);
            glUniform2fv(p.at("uWhen"), c.cleftWhen[i]);
            glUniform4f(p.at("uIs"), is[0], is[1], is[2], is[3]);
            glUniform4f(p.at("uAlso"), is[4], is[5], is[6], 0);
            glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
        }
    }

    /** Garde l'image finie : si l'on passe la faille maintenant, c'est elle qui se brisera. */
    public void keep(Frame f) {
        this.before.fit(f.width, f.height);
        glBindFramebuffer(GL_READ_FRAMEBUFFER, f.target);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, this.before.frame);
        glBlitFramebuffer(0, 0, f.width, f.height, 0, 0, f.width, f.height, GL_COLOR_BUFFER_BIT, GL_NEAREST);
        this.host.texture(0, 0);
    }

    /** L'image gardee se brise par-dessus la nouvelle ; « gone » : de 0 a 1. */
    public void shatter(Frame f, float gone, float r, float g, float b) {
        if (this.before.frame == 0) {
            return;
        }
        glBindSampler(0, 0);
        glBindFramebuffer(GL_FRAMEBUFFER, f.target);
        glViewport(0, 0, f.width, f.height);
        this.host.blend(true, false);
        glBindVertexArray(this.screenVao);
        Program p = this.brise;
        glUseProgram(p.id);
        sampler(p, "uScene", 0, this.before.texture);
        glUniform1f(p.at("uGone"), gone);
        glUniform1f(p.at("uWide"), f.width / (float) f.height);
        glUniform3f(p.at("uTint"), r, g, b);
        glDrawArrays(GL_TRIANGLES, 0, 17 * 10 * 6);
        this.host.texture(0, 0);
        glBindVertexArray(0);
        glUseProgram(0);
    }

    /** La pluie, devant tout ce qui est plus loin qu'elle. */
    private void shower(Canvas c, float seconds) {
        Mood m = c.mood;
        Program p = this.rain;
        this.host.blend(true, false);
        glBindVertexArray(this.screenVao);
        glUseProgram(p.id);
        sampler(p, "uAway", 0, this.world.texture);
        glUniformMatrix3fv(p.at("uBack"), false, this.back);
        glUniform3f(p.at("uEye"), (float) c.ex, (float) c.ey, (float) c.ez);
        glUniform1f(p.at("uTime"), seconds);
        glUniform1f(p.at("uRain"), m.rain);
        glUniform4f(p.at("uFall"), m.rainX, -m.rainFall, m.rainZ, m.rainPrism);
        glUniform3f(p.at("uTint"), m.rainTint[0], m.rainTint[1], m.rainTint[2]);
        glUniform3f(p.at("uFlash"), m.flash[0], m.flash[1], m.flash[2]);
        boolean roofs = c.roof != null && c.roof.stamp > 0;
        if (roofs) {
            roofs(c.roof);
        }
        sampler(p, "uRoof", 1, roofs ? this.roof : 0);
        // d'ou part le regard dans le releve : loin de l'origine du monde, un nombre a virgule perdrait la case
        glUniform4f(p.at("uFrom"), (float) (c.ex - Math.floor(c.ex / Roof.SIDE) * Roof.SIDE), (float) c.ey,
                (float) (c.ez - Math.floor(c.ez / Roof.SIDE) * Roof.SIDE), roofs ? 1 : 0);
        glDrawArrays(GL_TRIANGLES, 0, 3);
    }

    /** Donne a la carte graphique la hauteur ou la pluie s'arrete, quand elle a change. */
    private void roofs(Roof from) {
        if (this.roof != 0 && this.roofFrom == from && this.roofStamp == from.stamp) {
            return;
        }
        boolean first = this.roof == 0;
        if (first) {
            this.roof = glGenTextures();
        }
        this.host.texture(1, this.roof);
        if (first) {
            glTexImage2D(GL_TEXTURE_2D, 0, GL_R32F, Roof.SIDE, Roof.SIDE, 0, GL_RED, GL_FLOAT, (ByteBuffer) null);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, 0);
        }
        // le jeu laisse parfois d'autres reglages de lecture derriere lui
        glPixelStorei(GL_UNPACK_ROW_LENGTH, 0);
        glPixelStorei(GL_UNPACK_SKIP_ROWS, 0);
        glPixelStorei(GL_UNPACK_SKIP_PIXELS, 0);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
        glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, Roof.SIDE, Roof.SIDE, GL_RED, GL_FLOAT, from.rain);
        this.roofFrom = from;
        this.roofStamp = from.stamp;
    }

    /** Des rayons coulent d'un point du ciel entre les cimes : vrai s'il est assez pres de l'image pour qu'on les voie. */
    private boolean beam(Canvas c, Frame f, Target air) {
        Mood m = c.mood;
        if (m.shaft[0] + m.shaft[1] + m.shaft[2] < 0.004F) {
            return false;
        }
        float[] s = f.see;
        float x = s[0] * m.shaftAt[0] + s[4] * m.shaftAt[1] + s[8] * m.shaftAt[2];
        float y = s[1] * m.shaftAt[0] + s[5] * m.shaftAt[1] + s[9] * m.shaftAt[2];
        float w = s[3] * m.shaftAt[0] + s[7] * m.shaftAt[1] + s[11] * m.shaftAt[2];
        if (w <= 0.05F) {
            return false;
        }
        float u = x / w * 0.5F + 0.5F;
        float v = y / w * 0.5F + 0.5F;
        double out = Math.max(Math.abs(u - 0.5), Math.abs(v - 0.5));
        float shown = (float) (Canvas.smooth(1.9, 0.75, out) * Canvas.smooth(0.05, 0.35, w));
        if (shown < 0.01F) {
            return false;
        }
        this.host.blend(false, false);
        glBindVertexArray(this.screenVao);
        this.rays.fit(f.width / 4, f.height / 4).open();
        glUseProgram(this.shafts.id);
        sampler(this.shafts, "uAway", 0, this.world.texture);
        sampler(this.shafts, "uHeaven", 1, air.texture);
        glUniform2f(this.shafts.at("uFrom"), u, v);
        glUniform1f(this.shafts.at("uForce"), shown);
        glUniform1f(this.shafts.at("uWide"), (float) f.width / f.height);
        glDrawArrays(GL_TRIANGLES, 0, 3);
        this.beams.fit(f.width / 4, f.height / 4).open();
        glUseProgram(this.blur.id);
        sampler(this.blur, "uFrom", 0, this.rays.texture);
        glUniform2f(this.blur.at("uPixel"), 1F / this.rays.w, 1F / this.rays.h);
        glDrawArrays(GL_TRIANGLES, 0, 3);
        return true;
    }

    private void halo(Frame f, Target air, Canvas c) {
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
            if (i == 1 && air != null) {
                // ce qui eblouit dans le ciel peint fait un halo, lui aussi
                this.bloom[0].open();
                this.host.blend(false, true);
                glUseProgram(this.sparkle.id);
                sampler(this.sparkle, "uHeaven", 0, air.texture);
                sampler(this.sparkle, "uAway", 1, this.world.texture);
                glUniform2f(this.sparkle.at("uPixel"), 1F / this.world.w, 1F / this.world.h);
                glUniform1f(this.sparkle.at("uInside"), (float) c.mood.inside);
                glDrawArrays(GL_TRIANGLES, 0, 3);
                this.host.blend(false, false);
                glUseProgram(this.down.id);
                this.bloom[1].open();
            }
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
        for (Target t : new Target[]{this.rough, this.heaven, this.crisp, this.rays, this.beams}) {
            t.free();
        }
        for (Program p : new Program[]{this.image, this.warp, this.away, this.down, this.up, this.compose, this.noise, this.blur, this.sparkle, this.shafts, this.rain, this.portal, this.bend, this.brise, this.cleft}) {
            if (p != null) {
                glDeleteProgram(p.id);
            }
        }
        for (Program p : this.paints.values()) {
            if (p != null) {
                glDeleteProgram(p.id);
            }
        }
        this.paints.clear();
        glDeleteTextures(this.grain);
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
