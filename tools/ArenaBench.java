import com.emerald.client.arena.*;
import com.emerald.client.arena.Canvas;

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
        int[] px = i.getRGB(0, 0, w, h, null, 0, w);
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

    /** La lumiere du moment : la meme formule que client/ArenaSky. */
    static void daylight(Canvas c, float angle, float wind) { Daylight.set(c, angle, 0, wind); }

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
            public void blend(boolean over, boolean add) {
                if (over || add) { glEnable(GL_BLEND); glBlendFunc(GL_ONE, over ? GL_ONE_MINUS_SRC_ALPHA : GL_ONE); } else glDisable(GL_BLEND);
            }
        });
        stage.open();
        if (System.getenv("ECHELLE") != null) stage.scale = Float.parseFloat(System.getenv("ECHELLE"));
        Map<String, Phenomenon> scenes = new HashMap<>();
        scenes.put("eruption", new Eruption()); scenes.put("abime", new Abyss()); scenes.put("forge", new Foundry()); scenes.put("cyclone", new Cyclone());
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
                Phenomenon scene = scenes.get(s[1]);
                double cpu = 0;
                for (int warm = 0; warm < 12; warm++) {
                    long t0 = System.nanoTime();
                    daylight(c, shot.sun, shot.wind);
                    c.begin(shot.ex, shot.ey, shot.ez);
                    c.mood.inside = 1 - Canvas.smooth(76, 186, Math.hypot(shot.ex, shot.ez));
                    if (scene != null) scene.draw(c, time, grow, rage, fall);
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
