import com.emerald.client.arena.*;
import com.emerald.client.arena.Canvas;
import com.emerald.client.meteo.*;
import com.emerald.game.ArenaPaths;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryUtil;

import static org.lwjgl.opengl.GL33C.*;

/**
 * LE BANC D'ESSAI DU CIEL DE L'ARENE (cahier §133) : le vrai moteur (client/arena/Stage) sur des images relevees dans le jeu
 * (run/arene/*.bin, client/ArenaDump). Une seconde par planche au lieu de deux minutes de jeu.
 *
 *   bash tools/arena_bench.sh sortie.png colonnes largeur releve@scene@temps@croissance@colere@chute ...
 *   scenes : eruption abime forge cyclone rien ; temps en secondes, ou « t0:t1:n » pour n images de suite
 */
public class ArenaBench {

    static int mass, light;

    static ByteBuffer read(Path p) throws IOException {
        try (FileChannel in = FileChannel.open(p)) {
            ByteBuffer b = MemoryUtil.memAlloc((int) in.size()).order(ByteOrder.LITTLE_ENDIAN);
            while (b.hasRemaining() && in.read(b) >= 0) { }
            b.flip();
            return b;
        }
    }

    static int texture(int w, int h, int internal, int format, int type, ByteBuffer data) {
        int id = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, id);
        glTexImage2D(GL_TEXTURE_2D, 0, internal, w, h, 0, format, type, data);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        return id;
    }

    /** Une planche et ses reductions, comme SoftSheet. */
    static int sheet(String file) throws IOException {
        BufferedImage i = ImageIO.read(new File(file));
        int w = i.getWidth(), h = i.getHeight();
        return levels(i.getRGB(0, 0, w, h, null, 0, w), w, h);
    }

    static int levels(int[] px, int w, int h) {
        int id = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, id);
        for (int level = 0; level <= 6; level++) {
            ByteBuffer b = MemoryUtil.memAlloc(w * h * 4);
            for (int c : px) b.put((byte) (c >> 16)).put((byte) (c >> 8)).put((byte) c).put((byte) (c >>> 24));
            b.flip();
            glTexImage2D(GL_TEXTURE_2D, level, GL_RGBA8, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, b);
            MemoryUtil.memFree(b);
            int[] from = px; int fw = w;
            w /= 2; h /= 2;
            int[] out = new int[w * h];
            int hw = w;
            IntStream.range(0, h).parallel().forEach(y -> {
                for (int x = 0; x < hw; x++) {
                    int a = 0, r = 0, g = 0, bl = 0;
                    for (int k = 0; k < 4; k++) {
                        int c = from[(y * 2 + (k >> 1)) * fw + x * 2 + (k & 1)], q = c >>> 24;
                        a += q; r += q * (c >> 16 & 255); g += q * (c >> 8 & 255); bl += q * (c & 255);
                    }
                    out[y * hw + x] = a == 0 ? from[y * 2 * fw + x * 2] & 0xFFFFFF : (a + 2) / 4 << 24 | r / a << 16 | g / a << 8 | bl / a;
                }
            });
            px = out;
        }
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, 6);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        return id;
    }

    /** Un releve du jeu. */
    static final class Shot {
        final Stage.Frame f = new Stage.Frame();
        int colour, copy;
        double ex, ey, ez, time;
        float sun, rain, wind;

        Shot(String name) throws IOException {
            ByteBuffer b = read(Path.of("run/arene/" + name + ".bin"));
            f.width = b.getInt(); f.height = b.getInt();
            float[] p = new float[16], v = new float[16];
            for (int i = 0; i < 16; i++) p[i] = b.getFloat();
            for (int i = 0; i < 16; i++) v[i] = b.getFloat();
            for (int c = 0; c < 4; c++) for (int r = 0; r < 4; r++) for (int k = 0; k < 4; k++) f.see[c * 4 + r] += p[k * 4 + r] * v[c * 4 + k];
            f.near = b.getFloat(); f.far = b.getFloat(); f.farNear = b.getFloat(); f.farFar = b.getFloat();
            ex = b.getDouble(); ey = b.getDouble(); ez = b.getDouble();
            sun = b.getFloat(); rain = b.getFloat(); time = b.getDouble(); wind = b.getFloat();
            int dw = b.getInt(), dh = b.getInt();
            int n = f.width * f.height * 4;
            colour = texture(f.width, f.height, GL_RGBA8, GL_RGBA, GL_UNSIGNED_BYTE, b.slice(4096, n));
            f.depth = texture(f.width, f.height, GL_R32F, GL_RED, GL_FLOAT, b.slice(4096 + n, n));
            if (dw > 0) f.farDepth = texture(dw, dh, GL_R32F, GL_RED, GL_FLOAT, b.slice(4096 + 2 * n, dw * dh * 4));
            MemoryUtil.memFree(b);
            f.mass = mass; f.light = light;
        }
    }

    /** Un lieu releve : les memes nombres que dans le jeu. */
    static Sight sight(String path) throws IOException {
        ByteBuffer b = read(Path.of(path));
        int wide = b.getInt(), tall = b.getInt();
        float x = b.getFloat(), y = b.getFloat(), z = b.getFloat(), turn = b.getFloat();
        byte[] cells = new byte[wide * tall * wide], light = new byte[cells.length];
        b.get(cells).get(light);
        float[] kinds = new float[Sight.KINDS * Sight.ROWS * 4];
        for (int i = 0; i < kinds.length; i++) kinds[i] = b.getFloat();
        MemoryUtil.memFree(b);
        return new Sight(wide, tall, x, y, z, turn, cells, light, kinds);
    }

    /** La lumiere du moment : la meme formule que client/ArenaSky. */
    static void daylight(Canvas c, float angle, float wind) { Daylight.set(c, angle, 0, wind); Daylight.path(c, angle, -40); }

    /** « eruption+bombe~-0.6 » : une bombe aux six dixiemes de son annonce ; « bombe~0.3 » : trois dixiemes de seconde apres le coup. */
    static void dangers(Canvas c, String[] with, double time, double rage) {
        Strikes st = new Strikes();
        for (int i = 1; i < with.length; i++) {
            String[] q = with[i].split("~");
            double v = q.length > 1 ? Double.parseDouble(q[1]) : -0.6;
            switch (q[0]) {
                case "bombe" -> { double t = 38 / 20.0; at(st, ArenaPaths.BOMB, 1, 0, 7, ArenaPaths.BOMB_REACH, 2.2, 0, t, v, time, 5); at(st, ArenaPaths.BOMB, -11, 0, 3, ArenaPaths.BOMB_REACH, 0.6, 0, t, v, time, 9); }
                // au nez du joueur : a tant de blocs devant l'oeil, pour juger l'eblouissement
                case "bombepres" -> near(st, c, ArenaPaths.BOMB, ArenaPaths.BOMB_REACH, 38 / 20.0, v, time);
                case "fossepres" -> near(st, c, ArenaPaths.GEYSER, ArenaPaths.GEYSER_REACH, 2.2, v, time);
                case "troupres" -> near(st, c, ArenaPaths.HOLE, ArenaPaths.HOLE_REACH, 4.2, v, time);
                case "fosse" -> { for (int[] p : ArenaPaths.PITS) at(st, ArenaPaths.GEYSER, p[0], -1, p[1], ArenaPaths.GEYSER_REACH, 0, 0, 2.2, v, time, p[0]); }
                case "trou" -> { at(st, ArenaPaths.HOLE, 2, 2.6, 5, ArenaPaths.HOLE_REACH, 0, 2.6, 4.2, v, time, 3); at(st, ArenaPaths.HOLE, -14, 2.6, 0, ArenaPaths.HOLE_REACH, 0, 2.6, 4.2, v, time, 4); }
                case "fissure" -> { for (int k = 0; k < 5; k++) at(st, ArenaPaths.LINE, 0, 0, 0, 1, 0.2 + k * 0.75, 30, 1.7, v, time, k); }
                case "diables" -> Strikes.devils(c, time, 1, rage);
                case "fente" -> cleft(c, v, time);
                case "foudre" -> thunder(c, v);
                case "charge" -> thunder(c, -v);
                case "boss" -> at(st, ArenaPaths.ARRIVAL, 0, 0, 0, 1, 0, 0, 0.05, v, time, 2);
            }
        }
        st.draw(c, time, 1.0F, 0.45F, 0.16F);
    }

    /** Ou regarde l'oeil du releve. */
    static final double[] LOOK = new double[3];

    /** « meteores+fente~24 » : la terre fendue depuis vingt-quatre tiques. FENTE=taille:distance:graine:sol (le sol, sous l'oeil). */
    static void cleft(Canvas c, double life, double time) {
        String[] e = (System.getenv("FENTE") == null ? "3:9:1:1.62" : System.getenv("FENTE")).split(":");
        double width = Double.parseDouble(e[0]), far = Double.parseDouble(e[1]), under = Double.parseDouble(e[3]);
        long seed = Long.parseLong(e[2]);
        double n = Math.hypot(LOOK[0], LOOK[2]);
        double x = c.ex + LOOK[0] / n * far + seed * 1.0e-3, z = c.ez + LOOK[2] / n * far;
        float length = (float) (width < 1.4 ? 6 : width < 2.4 ? 11 : width < 3.5 ? 18 : 28);
        List<com.emerald.weather.FissureShape.Line> lines = com.emerald.weather.FissureShape.lines(x, z, (float) (Math.atan2(LOOK[2], LOOK[0]) + 0.9 + seed * 0.7), length, (float) width, 8);
        double[][] ground = new double[lines.size()][com.emerald.weather.FissureShape.POINTS];
        for (double[] g : ground) java.util.Arrays.fill(g, c.ey - under);
        Clefts.draw(c, lines, ground, width, 0, life, 600, time);
    }

    /** « orage+foudre~5 » : la foudre tombee il y a cinq tiques. FOUDRE=distance:couleur:graine:sol (couleur : 0 a 4 la Nuit, 5 l'Orage). */
    static void thunder(Canvas c, double ticks) {
        String[] e = (System.getenv("FOUDRE") == null ? "12:5:1:1.62" : System.getenv("FOUDRE")).split(":");
        double far = Double.parseDouble(e[0]), under = Double.parseDouble(e[3]);
        int kind = Integer.parseInt(e[1]);
        int rgb = new int[]{0xFF616B, 0x61C4FF, 0xFFF06B, 0xFF7DD6, 0x78E8AE, 0xB98CFF}[kind];
        double n = Math.hypot(LOOK[0], LOOK[2]);
        double x = c.ex + LOOK[0] / n * far, z = c.ez + LOOK[2] / n * far;
        long seed = Long.parseLong(e[2]) * 7919;
        if (ticks < 0) {                                       // « orage+charge~40 » : quarante tiques d'annonce sur cinquante
            com.emerald.client.meteo.Thunder.charge(c, seed, -ticks / 50, x, c.ey - under, z, 3.5, -ticks / 20, 0.73F, 0.55F, 1, (px, pz) -> c.ey - under);
            return;
        }
        com.emerald.client.meteo.Thunder.draw(c, seed, ticks / 20, x, c.ey - under, z, kind == 5, kind == 5 ? 1.7 : 1, (rgb >> 16 & 255) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F, (px, pz) -> c.ey - under);
        if (kind == 2) com.emerald.client.meteo.Thunder.wave(c, seed, ticks / 20, x, c.ey - under, z, 1, 0.94F, 0.42F, (px, pz) -> c.ey - under);
    }

    static void near(Strikes st, Canvas c, int kind, double reach, double span, double v, double time) {
        double far = System.getenv("PRES") == null ? 5 : Double.parseDouble(System.getenv("PRES"));
        double k = Math.max(1.0e-6, Math.hypot(c.ex, c.ez));
        at(st, kind, c.ex - c.ex / k * far, c.ey - 1.6 + (kind == ArenaPaths.HOLE ? 2.6 : 0), c.ez - c.ez / k * far, reach, 0.6, kind == ArenaPaths.HOLE ? 2.6 : 0, span, v, time, 5);
    }

    static void at(Strikes st, int kind, double x, double y, double z, double size, double angle, double length, double span, double v, double time, long seed) {
        double hit = v < 0 ? time + (1 + v) * span : time - v;
        st.add(new Strikes.Strike(kind, x, y, z, size, angle, length, hit - span, hit, Math.abs(seed)));
    }

    /** TOIT=4 : un toit de neuf blocs de cote, deux blocs au-dessus de l'oeil. */
    static Roof hut(Canvas c) {
        Roof r = new Roof();
        int half = Integer.parseInt(System.getenv("TOIT"));
        java.util.Arrays.fill(r.rain, -64); java.util.Arrays.fill(r.solid, -64);
        for (int x = -half; x <= half; x++) for (int z = -half; z <= half; z++) {
            int i = Roof.at((int) Math.floor(c.ex) + x, (int) Math.floor(c.ez) + z);
            r.rain[i] = r.solid[i] = (float) c.ey + 2;
        }
        r.stamp = 1;
        return r;
    }

    /** Le jeu refait ce calcul a chaque image : on le mesure chaud (CHAUFFE=400). */
    static final int WARM = System.getenv("CHAUFFE") == null ? 12 : Integer.parseInt(System.getenv("CHAUFFE"));

    public static void main(String[] args) throws Exception {
        GLFW.glfwInit();
        GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, 0);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 3);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 2);
        GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_FORWARD_COMPAT, 1);
        GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_PROFILE, GLFW.GLFW_OPENGL_CORE_PROFILE);
        long win = GLFW.glfwCreateWindow(64, 64, "banc", 0, 0);
        GLFW.glfwMakeContextCurrent(win);
        GL.createCapabilities();
        String res = "src/main/resources/assets/emeraldweapons/";
        mass = sheet(res + "textures/fx/arena_mass.png");
        light = sheet(res + "textures/fx/arena_light.png");
        Stage stage = new Stage(new Stage.Host() {
            public String text(String name) throws IOException { return Files.readString(Path.of(res + "shaders/arena/" + name)); }
            public void texture(int unit, int id) { glActiveTexture(GL_TEXTURE0 + unit); glBindTexture(GL_TEXTURE_2D, id); }
            public void volume(int unit, int id) { glActiveTexture(GL_TEXTURE0 + unit); glBindTexture(GL_TEXTURE_3D, id); }
            public void blend(boolean over, boolean add) {
                if (over || add) { glEnable(GL_BLEND); glBlendFunc(GL_ONE, over ? GL_ONE_MINUS_SRC_ALPHA : GL_ONE); } else glDisable(GL_BLEND);
            }
        });
        stage.open();
        if (System.getenv("ECHELLE") != null) stage.scale = Float.parseFloat(System.getenv("ECHELLE"));
        // les lieux vus au travers des failles, releves par le jeu (EMERALDWEAPONS_LIEUX=1) ; LIEUX=a,b,c choisit lesquels
        List<Sight> places = new ArrayList<>();
        int[] blocks = {0, 0};
        if (System.getenv("LIEUX") != null) {
            for (String name : System.getenv("LIEUX").split(",")) places.add(name.equals("-") ? null : sight("run/arene/" + name + ".bin"));
            for (int k = 0; k < 2; k++) {
                Path file = Path.of("run/arene/" + (k == 0 ? "planche" : "coffres") + ".bin");
                if (!java.nio.file.Files.exists(file)) continue;
                ByteBuffer b = read(file);
                int w = b.getInt(), h = b.getInt();
                int[] px = new int[w * h];
                for (int i = 0; i < px.length; i++) { int r = b.get() & 255, g = b.get() & 255, bl = b.get() & 255, a = b.get() & 255; px[i] = a << 24 | r << 16 | g << 8 | bl; }
                MemoryUtil.memFree(b);
                blocks[k] = levels(px, w, h);
            }
        }
        Map<String, Phenomenon> scenes = new HashMap<>();
        scenes.put("eruption", new Eruption()); scenes.put("abime", new Abyss()); scenes.put("forge", new Foundry()); scenes.put("cyclone", new Cyclone());
        Map<String, Phenomenon> skies = new HashMap<>();
        skies.put("dechirure", new Tear()); skies.put("orage", new Storm()); skies.put("nuit", new Night()); skies.put("meteores", new Moonfall()); skies.put("eclipse", new Blackout()); skies.put("aurore", new Aurora()); skies.put("battue", new Hunt()); skies.put("doree", new Golden()); skies.put("embellie", new Clearing());
        // quatre failles devant l'oeil, a six, dix, seize et vingt-six blocs ; « croissance » : leur age en part de deux secondes
        skies.put("failles", (c, time, grow, rage, fall) -> {
            double[] look = {c.mood.key[0], c.mood.key[1], c.mood.key[2]};
            c.mood.key[0] = c.mood.key[1] = c.mood.key[2] = 0;
            c.mood.inside = 0;
            double[][] at = {{26, 5}, {16, -5.5}, {11, 3.2}, {6.5, -1.9}};
            int[] kind = {3, 2, 1, 0};
            for (int i = 0; i < 4; i++) {
                double x = c.ex + look[0] * at[i][0] - look[2] * at[i][1];
                double z = c.ez + look[2] * at[i][0] + look[0] * at[i][1];
                double age = grow * 2 + (grow >= 1 ? time % 40 + 3 : 0);
                Gates.draw(c, kind[i], x, c.ey + look[1] - 1.75, z, age, age - 0.6, fall > 0 ? 1 - fall : 99, 0.137 * (i + 1), 1, places.isEmpty() ? null : places.get(i % places.size()));
            }
        });
        // une seule, tout pres : « colere » choisit le lieu, « chute » a combien de blocs
        skies.put("lieu", (c, time, grow, rage, fall) -> {
            double[] look = {c.mood.key[0], c.mood.key[1], c.mood.key[2]};
            c.mood.key[0] = c.mood.key[1] = c.mood.key[2] = 0;
            c.mood.inside = 0;
            double far = fall <= 0 ? 2.6 : fall;
            int kind = (int) rage % 10;
            Gates.draw(c, kind, c.ex + look[0] * far, c.ey - 1.75, c.ez + look[2] * far, 20, 20, 99, 0.137 * (kind + 1), 1, places.isEmpty() ? null : places.get((int) rage / 10));
        });
        scenes.putAll(skies);
        String out = args[0];
        int cols = Integer.parseInt(args[1]), width = Integer.parseInt(args[2]);
        List<BufferedImage> cells = new ArrayList<>();
        Map<String, Shot> shots = new HashMap<>();
        Canvas c = new Canvas();
        for (int a = 3; a < args.length; a++) {
            String[] s = args[a].split("@");
            Shot shot = shots.computeIfAbsent(s[0], k -> { try { return new Shot(k); } catch (IOException e) { throw new UncheckedIOException(e); } });
            String[] span = s.length > 2 ? s[2].split(":") : new String[]{"100"};
            int n = span.length > 2 ? Integer.parseInt(span[2]) : 1;
            for (int k = 0; k < n; k++) {
                double time = Double.parseDouble(span[0]) + (n > 1 ? (Double.parseDouble(span[1]) - Double.parseDouble(span[0])) * k / (n - 1) : 0);
                double grow = s.length > 3 ? Double.parseDouble(s[3]) : 1, rage = s.length > 4 ? Double.parseDouble(s[4]) : 0, fall = s.length > 5 ? Double.parseDouble(s[5]) : 0;
                int colour = glGenTextures();
                glActiveTexture(GL_TEXTURE0);
                glBindTexture(GL_TEXTURE_2D, colour);
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, shot.f.width, shot.f.height, 0, GL_RGBA, GL_UNSIGNED_BYTE, (ByteBuffer) null);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
                int from = glGenFramebuffers(), to = glGenFramebuffers();
                glBindFramebuffer(GL_READ_FRAMEBUFFER, from);
                glFramebufferTexture2D(GL_READ_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, shot.colour, 0);
                glBindFramebuffer(GL_DRAW_FRAMEBUFFER, to);
                glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, colour, 0);
                glBlitFramebuffer(0, 0, shot.f.width, shot.f.height, 0, 0, shot.f.width, shot.f.height, GL_COLOR_BUFFER_BIT, GL_NEAREST);
                shot.f.target = to;
                shot.f.blocks = blocks[0];
                shot.f.chests = blocks[1];
                String[] with = s[1].split("\\+");
                Phenomenon scene = scenes.get(with[0]);
                double cpu = 0;
                for (int warm = 0; warm < WARM; warm++) {
                    long t0 = System.nanoTime();
                    daylight(c, shot.sun, shot.wind);
                    // les meteos comptent les hauteurs depuis le bas du monde ; les premiers releves (« f_ »), depuis le sol de l'arene
                    boolean open = skies.containsKey(with[0]);
                    c.begin(shot.ex, shot.ey + (open && s[0].startsWith("f_") ? 66 : 0), shot.ez);
                    if (open) c.ground = c.ey - 1.7;
                    if (System.getenv("TOIT") != null) c.roof = hut(c);
                    c.mood.inside = open ? 1 : 1 - Canvas.smooth(76, 186, Math.hypot(shot.ex, shot.ez));
                    for (int i = 0; i < 3; i++) LOOK[i] = shot.f.see[3 + 4 * i];
                    if (with[0].equals("failles") || with[0].equals("lieu")) for (int i = 0; i < 3; i++) c.mood.key[i] = shot.f.see[3 + 4 * i];
                    if (scene != null) scene.draw(c, time, grow, rage, fall);
                    if (with.length > 1) dangers(c, with, time, rage);
                    cpu = (System.nanoTime() - t0) / 1.0e6;
                }
                int quads = 0; for (int l = 0; l < 5; l++) quads += c.count(l);
                if (scene != null) stage.draw(c, shot.f, time);
                glFinish();
                // la mesure, sur une image jetee
                int junk = shot.f.target;
                long best = Long.MAX_VALUE;
                if (scene != null) {
                    int q = glGenQueries();
                    for (int m = 0; m < 3; m++) {
                        glBeginQuery(GL_TIME_ELAPSED, q);
                        // la seconde pose se fait sur une copie : le resultat garde la premiere
                        int tmpT = glGenTextures(); glBindTexture(GL_TEXTURE_2D, tmpT);
                        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, shot.f.width, shot.f.height, 0, GL_RGBA, GL_UNSIGNED_BYTE, (ByteBuffer) null);
                        int tmpF = glGenFramebuffers(); glBindFramebuffer(GL_FRAMEBUFFER, tmpF);
                        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, tmpT, 0);
                        shot.f.target = tmpF;
                        stage.draw(c, shot.f, time);
                        glEndQuery(GL_TIME_ELAPSED);
                        best = Math.min(best, glGetQueryObjecti64(q, GL_QUERY_RESULT));
                        glDeleteFramebuffers(tmpF); glDeleteTextures(tmpT);
                    }
                    shot.f.target = junk;
                }
                // BRISE=releve:part : l'image de ce releve se brise par-dessus, a cette part du passage
                if (System.getenv("BRISE") != null) {
                    String[] b = System.getenv("BRISE").split(":");
                    Shot old = shots.computeIfAbsent(b[0], q -> { try { return new Shot(q); } catch (IOException e) { throw new UncheckedIOException(e); } });
                    int of = glGenFramebuffers();
                    glBindFramebuffer(GL_FRAMEBUFFER, of);
                    glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, old.colour, 0);
                    int now = shot.f.target;
                    shot.f.target = of;
                    stage.keep(shot.f);
                    shot.f.target = now;
                    stage.shatter(shot.f, n > 1 ? Float.parseFloat(b[1]) + (Float.parseFloat(b[2]) - Float.parseFloat(b[1])) * k / (n - 1) : Float.parseFloat(b[1]), 0.42F, 1.0F, 0.52F);
                    glDeleteFramebuffers(of);
                }
                int err = glGetError();
                System.out.printf(Locale.ROOT, "%s : %d images, calcul %.1f ms, carte graphique %.2f ms%s%n", args[a], quads, cpu, best == Long.MAX_VALUE ? 0 : best / 1.0e6, err == 0 ? "" : "  ERREUR GL " + err);
                cells.add(grab(to, shot.f.width, shot.f.height, width, args[a]));
                glDeleteFramebuffers(from); glDeleteFramebuffers(to); glDeleteTextures(colour);
            }
        }
        int ch = cells.stream().mapToInt(BufferedImage::getHeight).max().orElse(1);
        int rows = (cells.size() + cols - 1) / cols;
        BufferedImage page = new BufferedImage(Math.min(cols, cells.size()) * width, rows * ch, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = page.createGraphics();
        for (int i = 0; i < cells.size(); i++) g.drawImage(cells.get(i), i % cols * width, i / cols * ch, null);
        new File(out).getAbsoluteFile().getParentFile().mkdirs();
        ImageIO.write(page, "png", new File(out));
        GLFW.glfwTerminate();
        System.exit(0);
    }

    static BufferedImage grab(int fbo, int w, int h, int width, String label) {
        glBindFramebuffer(GL_READ_FRAMEBUFFER, fbo);
        ByteBuffer b = MemoryUtil.memAlloc(w * h * 4);
        glPixelStorei(GL_PACK_ALIGNMENT, 1);
        glReadPixels(0, 0, w, h, GL_RGBA, GL_UNSIGNED_BYTE, b);
        BufferedImage full = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        int[] row = new int[w];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) { int o = ((h - 1 - y) * w + x) * 4; row[x] = (b.get(o) & 255) << 16 | (b.get(o + 1) & 255) << 8 | b.get(o + 2) & 255; }
            full.setRGB(0, y, w, 1, row, 0, w);
        }
        MemoryUtil.memFree(b);
        int height = Math.round((float) width * h / w);
        BufferedImage out = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        if (width == w) g.drawImage(full, 0, 0, null);
        else g.drawImage(full.getScaledInstance(width, height, Image.SCALE_AREA_AVERAGING), 0, 0, null);
        g.setFont(new Font("SansSerif", Font.PLAIN, 12));
        g.setColor(Color.BLACK); g.drawString(label, 6, 15);
        g.setColor(Color.WHITE); g.drawString(label, 5, 14);
        g.dispose();
        return out;
    }
}
