package com.emerald.client.arena;

import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;

import static org.lwjgl.opengl.GL33C.*;

/**
 * UN LIEU EN BLOCS, VU AU TRAVERS D'UNE FAILLE (cahier §134). Trois textures : le rang de chaque bloc, sa lumiere, et la table des
 * blocs (leurs images dans la planche du jeu, leur teinte, leur boite). portal.fsh avance de bloc en bloc et peint ce qu'il touche.
 */
public final class Sight {

    /** La table : un bloc par colonne ; en lignes, ses six faces (dessus, dessous, nord, sud, ouest, est), sa teinte, sa boite. */
    public static final int KINDS = 256;
    public static final int ROWS = 9;
    public static final int TINT = 6;
    public static final int LOW = 7;
    public static final int HIGH = 8;

    public final int wide;
    public final int tall;
    /** Le pied de la fenetre dans le lieu, et de combien le regard y tourne. */
    public final float x;
    public final float y;
    public final float z;
    public final float turn;
    public final byte[] cells;
    public final byte[] light;
    public final float[] kinds;

    /** Sous terre, rien ne vient du ciel ; et de combien ouvrir l'oeil : on doit voir une salle sombre d'un coup d'oeil. */
    final boolean outside;
    final float gain;

    int place;
    int shine;
    int table;

    public Sight(int wide, int tall, float x, float y, float z, float turn, byte[] cells, byte[] light, float[] kinds) {
        this.wide = wide;
        this.tall = tall;
        this.x = x;
        this.y = y;
        this.z = z;
        this.turn = turn;
        this.cells = cells;
        this.light = light;
        this.kinds = kinds;
        double sum = 0;
        double open = 0;
        int n = 0;
        for (int dy = 0; dy < 6; dy++) {
            for (int dz = -11; dz <= 11; dz++) {
                for (int dx = -11; dx <= 11; dx++) {
                    int px = (int) x + dx;
                    int py = (int) y + dy;
                    int pz = (int) z + dz;
                    int i = (py * wide + pz) * wide + px;
                    if (px < 0 || py < 0 || pz < 0 || px >= wide || py >= tall || pz >= wide || cells[i] != 0) {
                        continue;
                    }
                    double sky = (light[i] >> 4 & 15) / 15.0;
                    double lamp = (light[i] & 15) / 15.0;
                    sum += Math.min(1, 0.6 * sky / (4 - 3 * sky) + lamp / (4 - 3 * lamp));
                    open += sky;
                    n++;
                }
            }
        }
        this.outside = n > 0 && open / n > 0.12;
        this.gain = (float) Canvas.lerp(0.75, 1, Math.max(0.9, Math.min(4.2, 0.60 / Math.max(0.05, n == 0 ? 0.3 : sum / n))));
    }

    /** A la premiere image ou l'on en a besoin. */
    void open(Stage.Host host) {
        if (this.place != 0) {
            return;
        }
        glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
        glPixelStorei(GL_UNPACK_ROW_LENGTH, 0);
        glPixelStorei(GL_UNPACK_SKIP_ROWS, 0);
        glPixelStorei(GL_UNPACK_SKIP_PIXELS, 0);
        glPixelStorei(GL_UNPACK_IMAGE_HEIGHT, 0);
        glPixelStorei(GL_UNPACK_SKIP_IMAGES, 0);
        int n = this.cells.length;
        ByteBuffer b = MemoryUtil.memAlloc(n * 2);
        b.put(this.cells).flip();
        this.place = solid(host, 3, GL_R8, GL_RED, b, GL_NEAREST);
        b.clear();
        for (byte v : this.light) {
            b.put((byte) ((v >> 4 & 15) * 17)).put((byte) ((v & 15) * 17));
        }
        b.flip();
        this.shine = solid(host, 4, GL_RG8, GL_RG, b, GL_LINEAR);
        MemoryUtil.memFree(b);
        FloatBuffer f = MemoryUtil.memAllocFloat(this.kinds.length);
        f.put(this.kinds).flip();
        this.table = glGenTextures();
        host.texture(2, this.table);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, KINDS, ROWS, 0, GL_RGBA, GL_FLOAT, f);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, 0);
        MemoryUtil.memFree(f);
        glPixelStorei(GL_UNPACK_ALIGNMENT, 4);
    }

    private int solid(Stage.Host host, int unit, int inside, int format, ByteBuffer b, int filter) {
        int id = glGenTextures();
        host.volume(unit, id);
        glTexImage3D(GL_TEXTURE_3D, 0, inside, this.wide, this.wide, this.tall, 0, format, GL_UNSIGNED_BYTE, b);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_MIN_FILTER, filter);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_MAG_FILTER, filter);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_WRAP_R, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_MAX_LEVEL, 0);
        return id;
    }

    /** A appeler la ou l'on dessine. */
    public void close() {
        if (this.place != 0) {
            glDeleteTextures(this.place);
            glDeleteTextures(this.shine);
            glDeleteTextures(this.table);
            this.place = this.shine = this.table = 0;
        }
    }
}
