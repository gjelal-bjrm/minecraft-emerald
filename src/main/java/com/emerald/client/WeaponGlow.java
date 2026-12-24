package com.emerald.client;

import com.emerald.item.GearRarity;
import com.emerald.item.UpgradeGlow;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * LA LUEUR DE L'ARME (cahier §116), dessinee a partir de sa vraie silhouette.
 *
 * L'arme n'est plus redessinee en plus grand : on lit l'image de l'objet, on sait donc quels pixels sont la
 * lame, lesquels la bordent, a quelle distance et a quelle hauteur est chacun ; et l'on allume des pixels
 * AUTOUR d'elle. Ses propres pixels ne recoivent qu'un reflet.
 *
 * L'appel vient de ItemRendererMixin, dans le rendu meme de l'objet : la lueur est donc toujours sur l'arme,
 * quelle que soit l'animation, a la premiere comme a la troisieme personne, arc bande compris.
 */
public final class WeaponGlow {

    /** Le grain de la lueur : trente-deux cases par cote d'objet. */
    private static final int N = 32;
    private static final int MARGIN = 7;
    private static final int SIZE = N + 2 * MARGIN;
    private static final float CELL = 1.0F / N;
    /** Juste devant les faces de l'objet, epais d'un seizieme. */
    private static final float FACE = 1.0F / 32.0F + 0.006F;
    private static final float DIAGONAL = Mth.sqrt(2.0F);

    /** Une case hors de la silhouette (distance au bord) ou dessus (distance nulle). */
    private record Cell(float x, float y, float along, float distance, int ix, int iy) {
    }

    /** Ce qu'on sait d'un modele ; « flat » : on a sa silhouette ; « z » : le plan ou la lueur se dessine. */
    private record Shape(boolean flat, List<Cell> outside, List<Cell> edge, List<Cell> inside,
                         Vector3f foot, Vector3f axis, float radius, float z) {
    }

    private static final Map<BakedModel, Shape> SHAPES = new WeakHashMap<>();

    private WeaponGlow() {
    }

    /** L'objet est place : la matrice va de zero a un dans le cube de l'objet. */
    public static void render(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffer,
                              BakedModel model) {
        if (context != ItemDisplayContext.FIRST_PERSON_LEFT_HAND && context != ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                && context != ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                && context != ItemDisplayContext.THIRD_PERSON_RIGHT_HAND) {
            return;
        }
        if (stack.getItem() instanceof ArmorItem) {
            return;
        }
        UpgradeGlow.Aura aura = UpgradeGlow.of(stack);
        int rank = GearRarity.of(stack).rank();
        Minecraft mc = Minecraft.getInstance();
        if (aura.tier() == 0 && rank < 7 || mc.level == null) {
            return;
        }
        Shape shape = SHAPES.computeIfAbsent(model, m -> read(m, stack));
        float time = mc.level.getGameTime() % 24000 + mc.getTimer().getGameTimeDeltaPartialTick(true);
        GlowPixels px = new GlowPixels(pose.last(), buffer, false);
        if (aura.tier() > 0 && shape.flat()) {
            around(px, shape, aura, time);
            reflections(new GlowPixels(pose.last(), buffer, true), shape, aura, time);
        }
        if (rank >= 7) {
            px.spiral(shape.foot(), shape.axis(), shape.radius(), CELL * 0.95F, 2.0F, Math.min(8, rank), time);
        }
    }

    // ------------------------------------------------------------ autour de la lame

    /** Palier 1 : un filet d'une case. Palier 2 : une aura de deux ou trois. Palier 3 et +10 : des flammes. */
    private static void around(GlowPixels px, Shape shape, UpgradeGlow.Aura aura, float time) {
        float step = aura.step();
        float reach = switch (aura.tier()) {
            case 1 -> 1.1F + 0.5F * step;
            case 2 -> 1.5F + 1.6F * step;
            case 3 -> 2.7F + 2.2F * step;
            default -> 5.6F;
        };
        float strength = switch (aura.tier()) {
            case 1 -> 0.75F + 0.20F * step;
            case 2 -> 0.75F;
            default -> 1.15F;                                  // presque plein : de jour, le ciel la delavait
        };
        float speed = aura.tier() >= 3 ? 0.13F : 0.06F;
        for (Cell cell : shape.outside()) {
            if (cell.distance() > reach) {
                continue;
            }
            // le bruit glisse de la garde vers la pointe : la lueur coule le long de la lame
            float n = GlowPixels.noise(cell.ix() * 0.34F - time * speed, cell.iy() * 0.34F - time * speed);
            float grip = Mth.clamp((cell.along() - 0.16F) * 5.0F, 0.0F, 1.0F);
            float limit = aura.tier() == 1 ? reach : reach * (aura.tier() == 2 ? 0.55F + 0.6F * n : 0.12F + 1.15F * n);
            if (cell.distance() > limit * (0.45F + 0.55F * grip)) {
                continue;
            }
            float near = 1.0F - (cell.distance() - 1.0F) / (reach + 0.6F);
            // quatre forces, pas un degrade lisse : le grain du jeu
            float alpha = Math.round(near * (0.62F + 0.38F * n) * 5.0F) / 5.0F * strength * (0.4F + 0.6F * grip);
            int rgb = aura.at(cell.along(), time);
            if (aura.tier() >= 3 && cell.distance() < 1.5F) {
                rgb = GlowPixels.mix(rgb, 0xFFFFFF, 0.10F);    // le coeur de la flamme est clair
            }
            px.quad(cell.x(), cell.y(), shape.z(), CELL * 0.5F, 0, 0, 0, CELL * 0.5F, 0, 0, 0, 1, rgb, alpha);
        }
    }

    /** Sur la lame : un reflet qui la parcourt ; des le palier 2, son bord reste teinte. */
    private static void reflections(GlowPixels px, Shape shape, UpgradeGlow.Aura aura, float time) {
        if (aura.tier() >= 2) {
            float base = aura.tier() == 2 ? 0.40F : 0.55F;
            for (Cell cell : shape.edge()) {
                float n = GlowPixels.noise(cell.ix() * 0.3F - time * 0.07F, cell.iy() * 0.3F - time * 0.07F);
                both(px, cell, aura.at(cell.along(), time), base * (0.45F + 0.55F * n) * Mth.clamp(cell.along() * 3.0F, 0.0F, 1.0F));
            }
        }
        float band = time / (aura.tier() >= 3 ? 34.0F : 52.0F) % 1.7F - 0.2F;
        for (Cell cell : shape.inside()) {
            float d = cell.along() - band;
            float w = 1.0F - Math.abs(d) / 0.07F;
            if (w > 0.0F && cell.along() > 0.28F) {
                both(px, cell, GlowPixels.mix(aura.at(cell.along(), time), 0xFFFFFF, 0.55F), Math.round(w * 4.0F) / 4.0F * 0.42F);
            }
        }
    }

    private static void both(GlowPixels px, Cell cell, int rgb, float alpha) {
        // exactement une case : le moindre recouvrement dessinait un quadrillage
        float h = CELL * 0.5F;
        px.quad(cell.x(), cell.y(), 0.5F + FACE, h, 0, 0, 0, h, 0, 0, 0, 1, rgb, alpha);
        px.quad(cell.x(), cell.y(), 0.5F - FACE, -h, 0, 0, 0, h, 0, 0, 0, -1, rgb, alpha);
    }

    // ------------------------------------------------------------ lire la silhouette

    private static Shape read(BakedModel model, ItemStack stack) {
        if (!model.isCustomRenderer() && model.isGui3d()) {
            Shape solid = volume(model, stack);
            if (solid != null) {
                return solid;
            }
        }
        boolean[][] on = new boolean[SIZE][SIZE];
        boolean flat = !model.isCustomRenderer() && !model.isGui3d() && fill(model, stack, on);
        if (!flat) {
            // un modele dessine par du code : pas de silhouette, l'axe du cube
            return new Shape(false, List.of(), List.of(), List.of(), new Vector3f(0.25F, 0.25F, 0.5F),
                    new Vector3f(0.7F, 0.7F, 0.0F), 0.22F, 0.5F);
        }
        dropSparks(on);
        float low = Float.MAX_VALUE;
        float high = -Float.MAX_VALUE;
        double lean = 0;
        int count = 0;
        List<int[]> solid = new ArrayList<>();
        for (int x = 0; x < SIZE; x++) {
            for (int y = 0; y < SIZE; y++) {
                if (on[x][y]) {
                    low = Math.min(low, x + y);
                    high = Math.max(high, x + y);
                    lean += y - x;
                    count++;
                    if (border(on, x, y)) {
                        solid.add(new int[]{x, y});
                    }
                }
            }
        }
        float middle = (float) (lean / count);                 // l'ecart moyen a la diagonale
        boolean[][] open = open(on);
        List<Cell> outside = new ArrayList<>();
        List<Cell> edge = new ArrayList<>();
        List<Cell> inside = new ArrayList<>();
        for (int x = 0; x < SIZE; x++) {
            for (int y = 0; y < SIZE; y++) {
                float along = Mth.clamp((x + y - low) / Math.max(1.0F, high - low), 0.0F, 1.0F);
                float best = 0.0F;
                if (!on[x][y]) {
                    best = Float.MAX_VALUE;
                    for (int[] s : solid) {
                        best = Math.min(best, Mth.sqrt((s[0] - x) * (s[0] - x) + (s[1] - y) * (s[1] - y)));
                    }
                    // entre la corde et le bois : un lisere, pas un aplat qui bouche l'arc
                    if (best > (open[x][y] ? MARGIN - 0.5F : 1.5F)) {
                        continue;
                    }
                }
                Cell cell = new Cell(at(x), at(y), along, best, x, y);
                if (best > 0.0F) {
                    outside.add(cell);
                } else {
                    inside.add(cell);
                    if (border(on, x, y)) {
                        edge.add(cell);
                    }
                }
            }
        }
        // la demi-largeur de la lame, dans sa moitie haute : la spirale la contourne
        float wide = 0.0F;
        for (Cell cell : edge) {
            if (cell.along() > 0.42F) {
                wide = Math.max(wide, Math.abs(cell.iy() - cell.ix() - middle) / DIAGONAL);
            }
        }
        float start = low + (high - low) * 0.24F;
        float end = low + (high - low) * 1.02F;
        Vector3f foot = new Vector3f(at((start - middle) / 2.0F), at((start + middle) / 2.0F), 0.5F);
        float length = (end - start) / 2.0F * CELL;
        return new Shape(true, outside, edge, inside, foot, new Vector3f(length, length, 0.0F),
                Math.min(9.0F, wide + 2.2F) * CELL, 0.5F);
    }

    /**
     * UN MODELE EN VOLUME (le bouclier, les armes d'autres mods) : on projette ses faces sur le plan de
     * l'objet, et la lueur entoure cette silhouette comme celle d'une lame. Son axe est sa plus grande
     * longueur. Null s'il est plus epais que large, ou demesure : la lueur n'aurait pas de sens.
     */
    private static Shape volume(BakedModel model, ItemStack stack) {
        List<float[]> quads = new ArrayList<>();
        float x0 = 9, y0 = 9, z0 = 9, x1 = -9, y1 = -9, z1 = -9;
        for (BakedModel pass : model.getRenderPasses(stack, true)) {
            for (int side = 0; side <= 6; side++) {
                Direction cull = side == 6 ? null : Direction.values()[side];
                for (BakedQuad quad : pass.getQuads(null, cull, RandomSource.create(42L))) {
                    int[] data = quad.getVertices();
                    int stride = data.length / 4;
                    float[] q = new float[8];
                    for (int v = 0; v < 4; v++) {
                        q[v * 2] = Float.intBitsToFloat(data[v * stride]);
                        q[v * 2 + 1] = Float.intBitsToFloat(data[v * stride + 1]);
                        float z = Float.intBitsToFloat(data[v * stride + 2]);
                        x0 = Math.min(x0, q[v * 2]);
                        x1 = Math.max(x1, q[v * 2]);
                        y0 = Math.min(y0, q[v * 2 + 1]);
                        y1 = Math.max(y1, q[v * 2 + 1]);
                        z0 = Math.min(z0, z);
                        z1 = Math.max(z1, z);
                    }
                    quads.add(q);
                }
            }
        }
        int w = Math.round((x1 - x0) / CELL) + 2 * MARGIN;
        int h = Math.round((y1 - y0) / CELL) + 2 * MARGIN;
        if (quads.isEmpty() || z1 - z0 > Math.max(x1 - x0, y1 - y0) || w > 110 || h > 110) {
            return null;
        }
        boolean[][] on = new boolean[w][h];
        for (float[] q : quads) {
            for (int x = 0; x < w; x++) {
                float cx = x0 + (x - MARGIN + 0.5F) * CELL;
                for (int y = 0; y < h; y++) {
                    on[x][y] |= holds(q, cx, y0 + (y - MARGIN + 0.5F) * CELL);
                }
            }
        }
        // l'axe : la direction ou la silhouette s'etend le plus, tournee vers le haut
        double sx = 0, sy = 0, xx = 0, yy = 0, xy = 0;
        int n = 0;
        List<int[]> solid = new ArrayList<>();
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                if (on[x][y]) {
                    n++;
                    sx += x;
                    sy += y;
                    xx += x * x;
                    yy += y * y;
                    xy += x * y;
                    if (border(on, x, y)) {
                        solid.add(new int[]{x, y});
                    }
                }
            }
        }
        if (n < 10) {
            return null;
        }
        sx /= n;
        sy /= n;
        double angle = 0.5 * Math.atan2(2 * (xy / n - sx * sy), xx / n - sx * sx - yy / n + sy * sy);
        float ax = (float) Math.cos(angle);
        float ay = (float) Math.sin(angle);
        if (ay < 0) {
            ax = -ax;
            ay = -ay;
        }
        float low = Float.MAX_VALUE;
        float high = -Float.MAX_VALUE;
        float wide = 0;
        for (int[] s : solid) {
            float along = (float) ((s[0] - sx) * ax + (s[1] - sy) * ay);
            low = Math.min(low, along);
            high = Math.max(high, along);
            wide = Math.max(wide, (float) Math.abs((s[1] - sy) * ax - (s[0] - sx) * ay));
        }
        float middle = (z0 + z1) / 2.0F;
        List<Cell> outside = new ArrayList<>();
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                if (on[x][y]) {
                    continue;
                }
                float best = Float.MAX_VALUE;
                for (int[] s : solid) {
                    best = Math.min(best, Mth.sqrt((s[0] - x) * (s[0] - x) + (s[1] - y) * (s[1] - y)));
                }
                if (best <= MARGIN - 0.5F) {
                    float along = (float) ((x - sx) * ax + (y - sy) * ay);
                    // jamais tout a fait le pied : sur un volume, il n'y a pas de poignee a epargner
                    outside.add(new Cell(x0 + (x - MARGIN + 0.5F) * CELL, y0 + (y - MARGIN + 0.5F) * CELL,
                            Mth.clamp(0.36F + 0.64F * (along - low) / Math.max(1.0F, high - low), 0.36F, 1.0F), best, x, y));
                }
            }
        }
        float length = (high - low) * CELL;
        Vector3f foot = new Vector3f(x0 + ((float) sx - MARGIN + 0.5F + ax * low) * CELL,
                y0 + ((float) sy - MARGIN + 0.5F + ay * low) * CELL, middle);
        return new Shape(true, outside, List.of(), List.of(), foot, new Vector3f(ax * length, ay * length, 0.0F),
                (wide + 2.0F) * CELL, middle);
    }

    /** Ce point est-il dans ce quadrilatere, vu de face ? (Une face vue par la tranche ne contient rien.) */
    private static boolean holds(float[] q, float x, float y) {
        boolean plus = false;
        boolean minus = false;
        for (int v = 0; v < 4; v++) {
            int next = (v + 1) % 4;
            float cross = (q[next * 2] - q[v * 2]) * (y - q[v * 2 + 1]) - (q[next * 2 + 1] - q[v * 2 + 1]) * (x - q[v * 2]);
            plus |= cross > 1.0e-7F;
            minus |= cross < -1.0e-7F;
        }
        return plus != minus;
    }

    /** Les etincelles peintes a cote de la lame ne sont pas la lame : on oublie les taches de moins de dix cases. */
    private static void dropSparks(boolean[][] on) {
        boolean[][] seen = new boolean[SIZE][SIZE];
        for (int x = 0; x < SIZE; x++) {
            for (int y = 0; y < SIZE; y++) {
                if (!on[x][y] || seen[x][y]) {
                    continue;
                }
                List<int[]> blob = new ArrayList<>();
                blob.add(new int[]{x, y});
                seen[x][y] = true;
                for (int i = 0; i < blob.size(); i++) {
                    int[] c = blob.get(i);
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dy = -1; dy <= 1; dy++) {
                            int nx = c[0] + dx;
                            int ny = c[1] + dy;
                            if (nx >= 0 && ny >= 0 && nx < SIZE && ny < SIZE && on[nx][ny] && !seen[nx][ny]) {
                                seen[nx][ny] = true;
                                blob.add(new int[]{nx, ny});
                            }
                        }
                    }
                }
                if (blob.size() < 10) {
                    blob.forEach(c -> on[c[0]][c[1]] = false);
                }
            }
        }
    }

    private static float at(float cell) {
        return (cell - MARGIN + 0.5F) * CELL;
    }

    /** Les cases vides que l'on atteint depuis le bord de la grille ; les autres sont enfermees dans l'objet. */
    private static boolean[][] open(boolean[][] on) {
        boolean[][] seen = new boolean[SIZE][SIZE];
        java.util.ArrayDeque<int[]> todo = new java.util.ArrayDeque<>();
        todo.add(new int[]{0, 0});
        seen[0][0] = true;
        while (!todo.isEmpty()) {
            int[] at = todo.poll();
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int x = at[0] + d.getStepX();
                int y = at[1] + d.getStepZ();
                if (x >= 0 && y >= 0 && x < SIZE && y < SIZE && !on[x][y] && !seen[x][y]) {
                    seen[x][y] = true;
                    todo.add(new int[]{x, y});
                }
            }
        }
        return seen;
    }

    private static boolean border(boolean[][] on, int x, int y) {
        return x == 0 || y == 0 || x == on.length - 1 || y == on[0].length - 1
                || !on[x - 1][y] || !on[x + 1][y] || !on[x][y - 1] || !on[x][y + 1];
    }

    /** Remplit la grille depuis l'image des faces avant ; faux si le modele n'est pas un objet a plat. */
    private static boolean fill(BakedModel model, ItemStack stack, boolean[][] on) {
        Set<TextureAtlasSprite> sprites = new HashSet<>();
        for (BakedModel pass : model.getRenderPasses(stack, true)) {
            for (BakedQuad quad : pass.getQuads(null, null, RandomSource.create(42L))) {
                if (quad.getDirection() == Direction.SOUTH) {
                    sprites.add(quad.getSprite());
                }
            }
        }
        boolean any = false;
        for (TextureAtlasSprite sprite : sprites) {
            NativeImage image = sprite.contents().getOriginalImage();
            int w = sprite.contents().width();
            int h = sprite.contents().height();
            for (int x = 0; x < N; x++) {
                for (int y = 0; y < N; y++) {
                    // toute la case, pas son seul milieu : l'arc a quarante-huit pixels de cote
                    boolean full = false;
                    for (int px = x * w / N; px < Math.max(x * w / N + 1, ((x + 1) * w + N - 1) / N) && px < w; px++) {
                        for (int py = y * h / N; py < Math.max(y * h / N + 1, ((y + 1) * h + N - 1) / N) && py < h; py++) {
                            full |= (image.getPixelRGBA(px, py) >>> 24) > 60;
                        }
                    }
                    if (full) {
                        on[x + MARGIN][MARGIN + N - 1 - y] = true;
                        any = true;
                    }
                }
            }
        }
        return any;
    }
}
