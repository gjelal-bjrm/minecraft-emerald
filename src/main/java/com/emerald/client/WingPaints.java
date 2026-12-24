package com.emerald.client;

import com.emerald.main.EmeraldWeaponsMod;
import com.emerald.specialization.WingSkin;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.InputStream;
import java.util.EnumMap;
import java.util.Map;

/**
 * LA PEINTURE D'UNE AILE, PRETE POUR LE VOLUME (cahier §123). La peinture elle-meme ne change pas. On en tire :
 *
 *   - une texture LISSEE, avec ses reductions (mipmaps : la meme image en plus petit, que la carte graphique
 *     prend de loin). Sans elles, le jeu prenait un pixel sur deux au hasard : bord de papier decoupe, et
 *     peinture qui fourmille au moindre mouvement ;
 *   - une GRILLE : quelles cases ont de la matiere, l'epaisseur de l'aile (nulle au bord, pleine au coeur) et le
 *     relief des plumes, lu dans leurs ombres peintes.
 */
public final class WingPaints implements ResourceManagerReloadListener {

    public static final WingPaints INSTANCE = new WingPaints();
    private static final Logger LOGGER = LoggerFactory.getLogger(EmeraldWeaponsMod.MODID);
    /** Les cases de la grille, par cote. */
    static final int GRID = 28;
    private static final int LEVELS = 4;
    private static final Map<WingSkin, Paint> PAINTS = new EnumMap<>(WingSkin.class);

    private static final java.util.List<ResourceLocation> EXTRA = new java.util.ArrayList<>();

    /** thick et relief : un par sommet, de 0 a 1 et de -1 a 1 ; solid : une case a-t-elle de la matiere ;
     * used : un sommet sert-il ; far et spread : sa distance a l'omoplate, et son angle depuis l'axe de l'aile. */
    record Paint(ResourceLocation id, float[][] thick, float[][] relief, boolean[][] solid, boolean[][] used, float[][] far, float[][] spread) {
    }

    private WingPaints() {
    }

    @Override
    public void onResourceManagerReload(ResourceManager manager) {
        for (Paint paint : PAINTS.values()) {
            Minecraft.getInstance().getTextureManager().release(paint.id());
        }
        PAINTS.clear();
        for (ResourceLocation id : EXTRA) {
            Minecraft.getInstance().getTextureManager().release(id);
        }
        EXTRA.clear();
        WingPieces.clear();
        WingAura.clear();
    }

    /** Une autre image des ailes (textures/wings/...), lissee de meme. */
    static ResourceLocation register(String path, String name) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(EmeraldWeaponsMod.MODID, name);
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(
                ResourceLocation.fromNamespaceAndPath(EmeraldWeaponsMod.MODID, "textures/wings/" + path + ".png"));
             NativeImage image = NativeImage.read(NativeImage.Format.RGBA, in)) {
            Minecraft.getInstance().getTextureManager().register(id, new Mipped(mips(image), image.getWidth(), image.getHeight()));
            EXTRA.add(id);
        } catch (IOException e) {
            LOGGER.warn("ailes : image illisible, {} ({})", path, e.toString());
        }
        return id;
    }

    /** Chargee a la premiere apparition ; null si la peinture est illisible. */
    @Nullable
    static Paint of(WingSkin skin) {
        if (PAINTS.containsKey(skin)) {
            return PAINTS.get(skin);
        }
        Paint paint = null;
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(WingPieces.of(skin) == null ? skin.texture()
                : ResourceLocation.fromNamespaceAndPath(EmeraldWeaponsMod.MODID, "textures/wings/pieces/" + skin.id() + "_base.png"));
             NativeImage image = NativeImage.read(NativeImage.Format.RGBA, in)) {
            paint = read(skin, image);
        } catch (IOException e) {
            LOGGER.warn("ailes : peinture illisible pour {} ({})", skin.id(), e.toString());
        }
        PAINTS.put(skin, paint);
        return paint;
    }

    private static int[][] mips(NativeImage image) {
        int w = image.getWidth();
        int h = image.getHeight();
        // les reductions, ponderees par l'opacite : le noir des pixels vides ne bave pas sur le bord
        int[][] mips = new int[LEVELS + 1][];
        mips[0] = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                mips[0][y * w + x] = image.getPixelRGBA(x, y);
            }
        }
        for (int l = 1; l <= LEVELS; l++) {
            int pw = Math.max(1, w >> (l - 1));
            int ph = Math.max(1, h >> (l - 1));
            int mw = Math.max(1, w >> l);
            int mh = Math.max(1, h >> l);
            mips[l] = new int[mw * mh];
            for (int y = 0; y < mh; y++) {
                for (int x = 0; x < mw; x++) {
                    long a = 0;
                    long r = 0;
                    long g = 0;
                    long b = 0;
                    for (int k = 0; k < 4; k++) {
                        int c = mips[l - 1][Math.min(ph - 1, y * 2 + (k >> 1)) * pw + Math.min(pw - 1, x * 2 + (k & 1))];
                        int ca = c >>> 24;
                        a += ca;
                        r += (long) (c & 0xFF) * ca;
                        g += (long) (c >> 8 & 0xFF) * ca;
                        b += (long) (c >> 16 & 0xFF) * ca;
                    }
                    mips[l][y * mw + x] = a == 0 ? 0 : (int) (a / 4 << 24 | b / a << 16 | g / a << 8 | r / a);
                }
            }
        }
        // un pixel vide prend la couleur de ses voisins, lue dans les reductions
        for (int l = LEVELS - 1; l >= 0; l--) {
            int mw = Math.max(1, w >> l);
            int mh = Math.max(1, h >> l);
            int uw = Math.max(1, w >> (l + 1));
            int uh = Math.max(1, h >> (l + 1));
            for (int y = 0; y < mh; y++) {
                for (int x = 0; x < mw; x++) {
                    if (mips[l][y * mw + x] >>> 24 == 0) {
                        mips[l][y * mw + x] = mips[l + 1][Math.min(uh - 1, y / 2) * uw + Math.min(uw - 1, x / 2)] & 0xFFFFFF;
                    }
                }
            }
        }
        return mips;
    }

    private static Paint read(WingSkin skin, NativeImage image) {
        int w = image.getWidth();
        int h = image.getHeight();
        int[][] mips = mips(image);
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(EmeraldWeaponsMod.MODID, "wing_paint/" + skin.id());
        Minecraft.getInstance().getTextureManager().register(id, new Mipped(mips, w, h));

        int n = GRID;
        float[][] cover = new float[n + 1][n + 1];
        float[][] light = new float[n + 1][n + 1];
        boolean[][] solid = new boolean[n][n];
        int l = 2;                                                  // un quart de la taille : bien assez fin
        int mw = Math.max(1, w >> l);
        int mh = Math.max(1, h >> l);
        for (int y = 0; y < mh; y++) {
            for (int x = 0; x < mw; x++) {
                if (mips[l][y * mw + x] >>> 24 > 8) {
                    solid[Math.min(n - 1, x * n / mw)][Math.min(n - 1, y * n / mh)] = true;
                }
            }
        }
        int reach = Math.max(1, mw / n / 2);
        for (int i = 0; i <= n; i++) {
            for (int j = 0; j <= n; j++) {
                int cx = i * mw / n;
                int cy = j * mh / n;
                float a = 0;
                float lum = 0;
                int count = 0;
                for (int y = cy - reach; y <= cy + reach; y++) {
                    for (int x = cx - reach; x <= cx + reach; x++) {
                        count++;
                        if (x < 0 || y < 0 || x >= mw || y >= mh) {
                            continue;
                        }
                        int c = mips[l][y * mw + x];
                        float ca = (c >>> 24) / 255.0F;
                        a += ca;
                        lum += ca * ((c & 0xFF) * 0.30F + (c >> 8 & 0xFF) * 0.59F + (c >> 16 & 0xFF) * 0.11F) / 255.0F;
                    }
                }
                cover[i][j] = a / count;
                light[i][j] = a < 1.0e-3F ? 0 : lum / a;
            }
        }
        // l'epaisseur : la matiere floutee, au carre ; nulle au bord, pleine au coeur
        float[][] soft = blur(blur(cover));
        float[][] mean = blur(blur(light));
        float[][] thick = new float[n + 1][n + 1];
        float[][] relief = new float[n + 1][n + 1];
        for (int i = 0; i <= n; i++) {
            for (int j = 0; j <= n; j++) {
                float t = Mth.clamp((Math.min(cover[i][j], soft[i][j]) - 0.35F) / 0.6F, 0, 1);
                thick[i][j] = Mth.sqrt(t);
                // la nacre du Papillon est lisse : ses reflets peints ne sont pas des creux
                relief[i][j] = skin == WingSkin.PAPILLON ? 0 : t * Mth.clamp((light[i][j] - mean[i][j]) * 5.0F, -1, 1);
            }
        }
        boolean[][] used = new boolean[n + 1][n + 1];
        float[][] far = new float[n + 1][n + 1];
        float[][] spread = new float[n + 1][n + 1];
        for (int i = 0; i <= n; i++) {
            for (int j = 0; j <= n; j++) {
                float du = i / (float) n - skin.rootU;
                float dv = skin.rootV - j / (float) n;
                far[i][j] = Mth.sqrt(du * du + dv * dv);
                float a = (float) Math.atan2(dv, du) - WingsLayer.AXIS;
                spread[i][j] = a < -Mth.PI ? a + Mth.TWO_PI : a;
                // les cases d'un rang se prennent deux par deux : un sommet de plus autour de la matiere
                for (int x = Math.max(0, i - 2); x <= Math.min(n - 1, i + 1); x++) {
                    for (int y = Math.max(0, j - 2); y <= Math.min(n - 1, j + 1); y++) {
                        used[i][j] |= solid[x][y];
                    }
                }
            }
        }
        return new Paint(id, thick, relief, solid, used, far, spread);
    }

    private static float[][] blur(float[][] in) {
        int n = in.length;
        float[][] out = new float[n][n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                float sum = 0;
                for (int k = 0; k < 9; k++) {
                    int x = i + k % 3 - 1;
                    int y = j + k / 3 - 1;
                    sum += x < 0 || y < 0 || x >= n || y >= n ? 0 : in[x][y];
                }
                out[i][j] = sum / 9;
            }
        }
        return out;
    }

    /** Une texture et ses reductions, que le jeu ne fait que pour ses propres atlas. */
    private static final class Mipped extends AbstractTexture {
        Mipped(int[][] mips, int w, int h) {
            TextureUtil.prepareImage(this.getId(), LEVELS, w, h);
            for (int l = 0; l <= LEVELS; l++) {
                int mw = Math.max(1, w >> l);
                int mh = Math.max(1, h >> l);
                try (NativeImage image = new NativeImage(mw, mh, false)) {
                    for (int y = 0; y < mh; y++) {
                        for (int x = 0; x < mw; x++) {
                            image.setPixelRGBA(x, y, mips[l][y * mw + x]);
                        }
                    }
                    image.upload(l, 0, 0, 0, 0, mw, mh, true, true, true, false);
                }
            }
            this.setFilter(true, true);
        }

        @Override
        public void load(ResourceManager manager) {
        }
    }
}
