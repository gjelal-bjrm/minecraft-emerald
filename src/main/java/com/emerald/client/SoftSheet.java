package com.emerald.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.io.InputStream;
import java.util.stream.IntStream;

/**
 * UNE IMAGE DOUCE, ET SES REDUCTIONS (cahier §133) : le jeu n'en fait pas pour les images hors des blocs, et son calcul
 * coupe ce qui est transparent a plus de deux tiers -- une fumee lointaine se reduisait a des points qui scintillent.
 * Ici chaque reduction est la moyenne juste, ponderee par l'opacite.
 */
final class SoftSheet extends AbstractTexture {

    private static final int LEVELS = 6;

    private final ResourceLocation location;

    SoftSheet(ResourceLocation location) {
        this.location = location;
    }

    @Override
    public void load(ResourceManager manager) throws IOException {
        int w;
        int h;
        int[] pixels;
        try (InputStream in = manager.open(this.location); NativeImage image = NativeImage.read(in)) {
            w = image.getWidth();
            h = image.getHeight();
            pixels = image.getPixelsRGBA();
        }
        TextureUtil.prepareImage(getId(), LEVELS, w, h);
        for (int level = 0; level <= LEVELS; level++) {
            NativeImage out = new NativeImage(w, h, false);
            final int[] from = pixels;
            final int width = w;
            IntStream.range(0, h).parallel().forEach(y -> {
                for (int x = 0; x < width; x++) {
                    out.setPixelRGBA(x, y, from[y * width + x]);
                }
            });
            out.upload(level, 0, 0, 0, 0, w, h, true, true, true, true);
            pixels = halve(pixels, w, h);
            w /= 2;
            h /= 2;
        }
    }

    private static int[] halve(int[] from, int w, int h) {
        int hw = w / 2;
        int[] out = new int[hw * (h / 2)];
        IntStream.range(0, h / 2).parallel().forEach(y -> {
            for (int x = 0; x < hw; x++) {
                int a = 0;
                int r = 0;
                int g = 0;
                int b = 0;
                for (int k = 0; k < 4; k++) {
                    int c = from[(y * 2 + (k >> 1)) * w + x * 2 + (k & 1)];
                    int q = c >>> 24;
                    a += q;
                    r += q * (c & 255);
                    g += q * (c >> 8 & 255);
                    b += q * (c >> 16 & 255);
                }
                out[y * hw + x] = a == 0 ? from[y * 2 * w + x * 2] & 0xFFFFFF
                        : (a + 2) / 4 << 24 | b / a << 16 | g / a << 8 | r / a;
            }
        });
        return out;
    }
}
