package com.emerald.game;

import com.emerald.jak.JakVolume;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.BitSet;
import java.util.Random;

/**
 * LA PEAU DE L'ARENE (cahier §133) : le volume de Spargus dans la matiere du theme, ses coulees et ses chutes de lave.
 *
 * UNE COULEE EST UN CHEMIN D'EAU : partie d'une cime, elle suit la pente la plus forte du relief et peint ce qu'elle
 * touche -- le dessus des marches, puis toute la hauteur de chaque falaise. Un semis au hasard aurait fait des taches.
 */
final class ArenaSkin implements com.emerald.jak.JakBuilder.Skin {

    private static final int FLOOR = 1;
    private static final int LAVA = 4;

    private final BlockState[] palette;
    private final int w;
    private final int h;
    private final int d;
    private final BitSet veins = new BitSet();

    private ArenaSkin(ArenaTheme theme, JakVolume volume) {
        this.palette = theme.palette();
        this.w = volume.width();
        this.h = volume.height();
        this.d = volume.depth();
    }

    static ArenaSkin of(ArenaTheme theme, JakVolume volume, long seed) {
        ArenaSkin skin = new ArenaSkin(theme, volume);
        if (skin.palette[5] != null) {
            skin.flow(volume, new Random(seed));
        }
        return skin;
    }

    private int index(int x, int y, int z) {
        return (y * this.d + z) * this.w + x;
    }

    @Override
    public BlockState at(int block, int x, int y, int z) {
        if (block != FLOOR && block != LAVA && this.veins.get(index(x, y, z))) {
            return this.palette[5];
        }
        return this.palette[Math.min(block, LAVA)];
    }

    int veinCount() {
        return this.veins.cardinality();
    }

    // ---------------------------------------------------------------- les coulees

    /** Le relief : la plus haute cellule pleine de chaque colonne, ou -1. */
    private static int[] relief(JakVolume volume) {
        int w = volume.width();
        int d = volume.depth();
        int[] top = new int[w * d];
        java.util.Arrays.fill(top, -1);
        int[] row = new int[w];
        for (int y = 0; y < volume.height(); y++) {
            for (int z = 0; z < d; z++) {
                volume.row(y, z, 0, w, row);
                for (int x = 0; x < w; x++) {
                    if (row[x] != 0) {
                        top[z * w + x] = y;
                    }
                }
            }
        }
        return top;
    }

    private void flow(JakVolume volume, Random random) {
        int[] top = relief(volume);
        int springs = 26;
        for (int i = 0; i < springs; i++) {
            // une source par secteur, sur ce que la cime a de plus haut
            double a = Math.PI * 2 * (i + random.nextDouble() * 0.8) / springs;
            int best = -1;
            for (int r = 48; r < 84; r++) {
                int x = Mth.floor(this.w / 2.0 + Math.cos(a) * r);
                int z = Mth.floor(this.d / 2.0 + Math.sin(a) * r);
                if (x < 2 || z < 2 || x >= this.w - 2 || z >= this.d - 2) {
                    break;
                }
                int at = z * this.w + x;
                if (top[at] >= 34 && (best < 0 || top[at] > top[best] + random.nextInt(5))) {
                    best = at;
                }
            }
            if (best >= 0) {
                run(top, best % this.w, best / this.w, 1.1 + random.nextDouble() * 1.5, random);
            }
        }
    }

    private void run(int[] top, int x, int z, double width, Random random) {
        double hx = x - this.w / 2.0;
        double hz = z - this.d / 2.0;
        BitSet seen = new BitSet();
        for (int step = 0; step < 220; step++) {
            int here = z * this.w + x;
            seen.set(here);
            // la plus forte descente ; a plat, on continue tout droit
            int bx = -1;
            int bz = -1;
            double best = -1.0e9;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int nx = x + dx;
                    int nz = z + dz;
                    if (dx == 0 && dz == 0 || nx < 0 || nz < 0 || nx >= this.w || nz >= this.d || seen.get(nz * this.w + nx)) {
                        continue;
                    }
                    int to = top[nz * this.w + nx];
                    double score = (top[here] - to) * 2.0 / Math.hypot(dx, dz) + (dx * hx + dz * hz) / Math.max(1, Math.hypot(hx, hz)) * 0.8 + random.nextDouble();
                    if (to <= top[here] + 1 && score > best) {
                        best = score;
                        bx = nx;
                        bz = nz;
                    }
                }
            }
            int low = bx < 0 ? 0 : Math.max(0, top[bz * this.w + bx]);
            paint(top, x, z, low, width);
            if (bx < 0 || top[bz * this.w + bx] <= 5) {
                return;                                      // elle a touche le sol
            }
            hx = hx * 0.8 + (bx - x);
            hz = hz * 0.8 + (bz - z);
            x = bx;
            z = bz;
            width = Mth.clamp(width + (random.nextDouble() - 0.48) * 0.35, 0.8, 2.9);
        }
    }

    /** Peint un rond de la largeur de la coulee : le dessus, et la falaise jusqu'au pied de la marche. */
    private void paint(int[] top, int x, int z, int low, double width) {
        int r = (int) Math.ceil(width);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                int nx = x + dx;
                int nz = z + dz;
                if (dx * dx + dz * dz > width * width || nx < 0 || nz < 0 || nx >= this.w || nz >= this.d) {
                    continue;
                }
                int y1 = top[nz * this.w + nx];
                int y0 = Math.max(5, Math.min(y1, low));
                if (Math.abs(y1 - top[z * this.w + x]) > 14) {
                    continue;                                // une autre marche : elle a sa propre coulee
                }
                for (int y = y0; y <= y1; y++) {
                    this.veins.set(index(nx, y, nz));
                }
            }
        }
    }

    // ---------------------------------------------------------------- les chutes de lave

    /** Une colonne de lave qui tombe : ou, du plafond (compris) au bas. */
    record Fall(int x, int z, int top, int bottom) {
    }

    /** Les fosses dont le plafond est assez haut recoivent une chute, au plus pres de leur milieu. */
    static java.util.List<Fall> falls(JakVolume volume, int floor) {
        int w = volume.width();
        int d = volume.depth();
        java.util.List<Fall> out = new java.util.ArrayList<>();
        java.util.List<int[]> found = new java.util.ArrayList<>();
        for (int z = 1; z < d - 1; z++) {
            for (int x = 1; x < w - 1; x++) {
                // au milieu d'une fosse : de la lave a deux cellules a la ronde
                boolean lava = true;
                for (int k = 0; k < 9 && lava; k++) {
                    lava = pit(volume, x + (k % 3 - 1) * 2, z + (k / 3 - 1) * 2 , floor) >= 0 || k % 2 == 0 && k != 4;
                }
                if (!lava) {
                    continue;
                }
                int bottom = pit(volume, x, z, floor);
                int roof = -1;
                for (int y = floor + 3; y < volume.height(); y++) {
                    if (volume.blockAt(x, y, z) != 0) {
                        roof = y;
                        break;
                    }
                }
                if (roof < floor + 14) {
                    continue;
                }
                final int px = x;
                final int pz = z;
                if (found.stream().anyMatch(o -> Math.hypot(o[0] - px, o[1] - pz) < 9)) {
                    continue;
                }
                found.add(new int[]{x, z});
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (Math.abs(dx) + Math.abs(dz) <= 1 && volume.blockAt(x + dx, roof, z + dz) != 0) {
                            out.add(new Fall(x + dx, z + dz, roof, bottom + 1));
                        }
                    }
                }
            }
        }
        return out;
    }

    /** La surface d'une fosse de lave dans cette colonne, ou -1. */
    private static int pit(JakVolume volume, int x, int z, int floor) {
        if (x < 0 || z < 0 || x >= volume.width() || z >= volume.depth()) {
            return -1;
        }
        for (int y = floor + 1; y >= 0; y--) {
            int block = volume.blockAt(x, y, z);
            if (block == LAVA) {
                return y;
            }
            if (block != 0) {
                return -1;
            }
        }
        return -1;
    }

    /** La lave qui tombe : une source prise dans le plafond, puis la colonne deja formee. */
    static BlockState falling(boolean source) {
        return source ? Blocks.LAVA.defaultBlockState() : Blocks.LAVA.defaultBlockState().setValue(LiquidBlock.LEVEL, 8);
    }
}
