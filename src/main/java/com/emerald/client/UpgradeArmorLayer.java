package com.emerald.client;

import com.emerald.item.GearRarity;
import com.emerald.item.ModArmorMaterials;
import com.emerald.item.UpgradeGlow;
import com.emerald.main.EmeraldWeaponsMod;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.ClientHooks;
import org.joml.Vector3f;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * LA LUEUR DE L'ARMURE (cahier §116), dessinee a partir de sa propre image.
 *
 * Trois versions ont echoue : une lueur posee sur la piece effacait son dessin, une coque gonflee faisait
 * cellophane, un contour de coque faisait neon et rayait le torse. Ici, comme pour l'arme, on LIT la
 * texture : ses bords (ourlets, manches, ouverture du casque) et ses creux sont connus pixel par pixel, et
 * ce sont eux qu'on allume. L'armure de n'importe quel mod a donc ses propres filets, sans une image de plus.
 *
 *    palier 1  les bords, en azur, et un reflet qui monte
 *    palier 2  les creux aussi, en violet
 *    palier 3  des flammes de pixels au casque, aux epaules et aux bottes
 *    +10       tout, en arc-en-ciel
 */
public class UpgradeArmorLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {

    private static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD};
    private static final ResourceLocation[] ENGRAVING = {
            ResourceLocation.fromNamespaceAndPath(EmeraldWeaponsMod.MODID, "textures/models/armor/arcencium_engraving_1.png"),
            ResourceLocation.fromNamespaceAndPath(EmeraldWeaponsMod.MODID, "textures/models/armor/arcencium_engraving_2.png")};

    private static final int HEAD = 0;
    private static final int BODY = 1;
    private static final int RIGHT_ARM = 2;
    private static final int LEFT_ARM = 3;
    private static final int RIGHT_LEG = 4;
    private static final int LEFT_LEG = 5;

    /** x, y, z, largeur, hauteur, profondeur, u, v, miroir, hauteur du membre dans le corps : les boites du jeu. */
    private static final int[][] BOXES = {
            {-4, -8, -4, 8, 8, 8, 0, 0, 0, 0},
            {-4, 0, -2, 8, 12, 4, 16, 16, 0, 0},
            {-3, -2, -2, 4, 12, 4, 40, 16, 0, 2},
            {-1, -2, -2, 4, 12, 4, 40, 16, 1, 2},
            {-2, 0, -2, 4, 12, 4, 0, 16, 0, 12},
            {-2, 0, -2, 4, 12, 4, 0, 16, 1, 12}};

    private enum Kind { TRIM, GROOVE, CROWN }

    /** Un pixel de la piece : son centre, ses deux demi-cotes, sa normale, dans le repere de son membre (en blocs). */
    private record Pixel(int part, Kind kind, Vector3f at, Vector3f u, Vector3f v, Vector3f n, float height, int seed) {
    }

    private record Key(ResourceLocation texture, EquipmentSlot slot) {
    }

    private static final Map<Key, List<Pixel>> PIECES = new HashMap<>();

    private final HumanoidModel<T> bones;

    public UpgradeArmorLayer(RenderLayerParent<T, M> parent, HumanoidModel<T> bones) {
        super(parent);
        this.bones = bones;
    }

    /** Les images ont pu changer (pack de ressources) : on relira. */
    static void forget() {
        PIECES.clear();
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffer, int light, T entity, float limbSwing,
                       float limbSwingAmount, float partialTick, float age, float yaw, float pitch) {
        if (entity.isInvisible() || entity.isBaby()) {
            return;
        }
        float time = entity.level().getGameTime() % 24000 + partialTick;
        boolean posed = false;
        for (EquipmentSlot slot : SLOTS) {
            ItemStack stack = entity.getItemBySlot(slot);
            if (!(stack.getItem() instanceof ArmorItem armor) || armor.getEquipmentSlot() != slot) {
                continue;
            }
            UpgradeGlow.Aura aura = UpgradeGlow.of(stack);
            int rank = GearRarity.of(stack).rank();
            if (aura.tier() == 0 && rank < 7) {
                continue;
            }
            if (!posed) {
                this.getParentModel().copyPropertiesTo(this.bones);
                posed = true;
            }
            if (aura.tier() > 0) {
                piece(pose, buffer, entity, stack, armor, slot, aura, time);
            }
            if (rank >= 7 && slot == EquipmentSlot.CHEST) {
                // le plastron porte la spirale de son rang, autour de tout le corps
                new GlowPixels(pose.last(), buffer, false).spiral(new Vector3f(0, 1.42F, 0), new Vector3f(0, -1.85F, 0),
                        0.74F, 0.036F, 2.0F, Math.min(8, rank), time);
            }
        }
    }

    private void piece(PoseStack pose, MultiBufferSource buffer, T entity, ItemStack stack, ArmorItem armor,
                       EquipmentSlot slot, UpgradeGlow.Aura aura, float time) {
        List<ArmorMaterial.Layer> layers = armor.getMaterial().value().layers();
        if (layers.isEmpty()) {
            return;
        }
        boolean inner = slot == EquipmentSlot.LEGS;
        ResourceLocation texture = ClientHooks.getArmorTexture(entity, stack, layers.get(0), inner, slot);
        ResourceLocation engraving = armor.getMaterial().equals(ModArmorMaterials.ARCENCIUM) ? ENGRAVING[inner ? 1 : 0] : null;
        List<Pixel> pixels = PIECES.computeIfAbsent(new Key(texture, slot), k -> read(texture, engraving, slot));

        float step = aura.step();
        float band = time / 46.0F % 1.8F - 0.2F;               // le reflet monte des pieds a la tete
        for (int part = 0; part < BOXES.length; part++) {
            if (!covers(slot, part)) {
                continue;
            }
            pose.pushPose();
            bone(part).translateAndRotate(pose);
            GlowPixels px = new GlowPixels(pose.last(), buffer, false);
            for (Pixel p : pixels) {
                if (p.part() == part) {
                    pixel(px, p, aura, step, band, time);
                }
            }
            pose.popPose();
        }
    }

    private static void pixel(GlowPixels px, Pixel p, UpgradeGlow.Aura aura, float step, float band, float time) {
        int rgb = aura.at(p.height(), time);
        float glint = Math.max(0.0F, 1.0F - Math.abs(p.height() - band) / 0.09F);
        if (p.kind() == Kind.CROWN) {
            if (aura.tier() < 3) {
                return;
            }
            // une flamme par colonne : sa hauteur vacille, ses pixels palissent en montant
            float reach = (aura.tier() == 4 ? 4.6F : 2.2F + 1.8F * step) * (p.part() >= RIGHT_LEG ? 0.55F : 1.0F);
            float tall = reach * (0.15F + 1.1F * GlowPixels.noise(p.seed() * 0.85F, time * 0.11F + (p.seed() >> 5)));
            float side = p.u().length();
            Vector3f up = new Vector3f(p.v()).normalize();
            for (int k = 0; k * side * 2 * 16 < tall; k++) {
                float t = k * side * 2 * 16 / reach;
                Vector3f c = new Vector3f(p.at()).add(new Vector3f(up).mul(side * (2 * k + 1)));
                px.quad(c.x, c.y, c.z, p.u().x, p.u().y, p.u().z, up.x * side, up.y * side, up.z * side,
                        p.n().x, p.n().y, p.n().z, k == 0 ? GlowPixels.mix(rgb, 0xFFFFFF, 0.4F) : rgb,
                        0.90F * (1.0F - 0.75F * t));
            }
            return;
        }
        float n = GlowPixels.noise((p.seed() & 31) * 0.4F, p.height() * 9.0F - time * 0.07F);
        float alpha = p.kind() == Kind.TRIM
                ? (aura.tier() == 1 ? 0.75F + 0.20F * step : 0.90F) * (0.70F + 0.30F * n)
                : aura.tier() < 2 ? 0.0F : (aura.tier() == 2 ? 0.40F + 0.30F * step : 0.80F) * (0.35F + 0.65F * n);
        if (glint > 0.0F) {
            rgb = GlowPixels.mix(rgb, 0xFFFFFF, glint * 0.7F);
            alpha = Math.max(alpha, p.kind() == Kind.TRIM ? glint : glint * 0.7F);
        }
        px.quad(p.at().x, p.at().y, p.at().z, p.u().x, p.u().y, p.u().z, p.v().x, p.v().y, p.v().z,
                p.n().x, p.n().y, p.n().z, rgb, alpha);
    }

    private ModelPart bone(int part) {
        return switch (part) {
            case HEAD -> this.bones.head;
            case BODY -> this.bones.body;
            case RIGHT_ARM -> this.bones.rightArm;
            case LEFT_ARM -> this.bones.leftArm;
            case RIGHT_LEG -> this.bones.rightLeg;
            default -> this.bones.leftLeg;
        };
    }

    private static boolean covers(EquipmentSlot slot, int part) {
        return switch (slot) {
            case HEAD -> part == HEAD;
            case CHEST -> part == BODY || part == RIGHT_ARM || part == LEFT_ARM;
            case LEGS -> part == BODY || part == RIGHT_LEG || part == LEFT_LEG;
            default -> part == RIGHT_LEG || part == LEFT_LEG;
        };
    }

    // ------------------------------------------------------------ lire l'image de l'armure

    private static List<Pixel> read(ResourceLocation texture, ResourceLocation engraving, EquipmentSlot slot) {
        List<Pixel> out = new ArrayList<>();
        try (NativeImage image = open(texture); NativeImage lines = engraving == null ? null : open(engraving)) {
            // une image fine (128 et plus) a des filets d'un demi-pixel
            int k = image.getWidth() >= 128 ? 2 : 1;
            for (int part = 0; part < BOXES.length; part++) {
                if (covers(slot, part)) {
                    box(out, image, lines, slot, part, k);
                }
            }
        } catch (Exception e) {
            // une armure sans image classique : elle ne brille pas
            com.mojang.logging.LogUtils.getLogger().debug("lueur d'armure : image illisible {}", texture);
        }
        return out;
    }

    private static NativeImage open(ResourceLocation texture) throws java.io.IOException {
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(texture)) {
            return NativeImage.read(in);
        }
    }

    private static void box(List<Pixel> out, NativeImage image, NativeImage lines, EquipmentSlot slot, int part, int k) {
        int[] b = BOXES[part];
        int w = b[3];
        int h = b[4];
        int d = b[5];
        float grow = (slot == EquipmentSlot.LEGS ? 0.5F : 1.0F) + 0.22F;
        boolean lidOpen = !filled(image, b[6] + d, b[7], w, d);
        // devant, droite, dos, gauche ; puis le dessus. Dans l'image, x va a l'envers sur deux faces.
        int[][] faces = {{d, d, w, h}, {0, d, d, h}, {2 * d + w, d, w, h}, {d + w, d, d, h}, {d, 0, w, d}};
        for (int f = 0; f < 5; f++) {
            int nu = faces[f][2] * k;
            int nv = faces[f][3] * k;
            int u0 = b[6] + faces[f][0];
            int v0 = b[7] + faces[f][1];
            boolean[][] on = new boolean[nu][nv];
            float[][] lum = new float[nu][nv];
            for (int i = 0; i < nu; i++) {
                for (int j = 0; j < nv; j++) {
                    int rgba = sample(image, u0 + (i + 0.5F) / k, v0 + (j + 0.5F) / k);
                    on[i][j] = (rgba >>> 24) > 60;
                    lum[i][j] = 0.3F * (rgba & 255) + 0.59F * (rgba >> 8 & 255) + 0.11F * (rgba >> 16 & 255);
                }
            }
            for (int i = 0; i < nu; i++) {
                for (int j = 0; j < nv; j++) {
                    if (!on[i][j]) {
                        continue;
                    }
                    boolean lid = f == 4;
                    boolean trim = i > 0 && !on[i - 1][j] || i < nu - 1 && !on[i + 1][j]
                            || j > 0 && !on[i][j - 1] || j < nv - 1 && !on[i][j + 1]
                            || !lid && j == nv - 1 || !lid && j == 0 && lidOpen;
                    boolean groove = !trim && (lines != null ? engraved(lines, u0 + (i + 0.5F) / k, v0 + (j + 0.5F) / k)
                            : hollow(lum, on, i, j));
                    if (trim || groove) {
                        out.add(pixel(b, part, f, i, j, nu, nv, grow, trim ? Kind.TRIM : Kind.GROOVE));
                    }
                    // les flammes : le haut du casque, le dehors des epaules (au-dedans, elles traversaient
                    // le visage), le bord haut des bottes
                    boolean top = j == 0 || !on[i][j - 1];
                    boolean burns = slot == EquipmentSlot.HEAD && j == 0
                            || slot == EquipmentSlot.CHEST && part != BODY && f == 1 && j == 0
                            || slot == EquipmentSlot.FEET && f != 3 && top;
                    if (!lid && burns) {
                        Pixel p = pixel(b, part, f, i, j, nu, nv, grow, Kind.CROWN);
                        // le pied de la flamme est au bord haut du pixel, et elle s'evase un peu
                        Vector3f up = new Vector3f(p.v()).negate().add(new Vector3f(p.n()).mul(0.25F * p.v().length()));
                        out.add(new Pixel(part, Kind.CROWN, new Vector3f(p.at()).sub(p.v()), p.u(), up, p.n(), p.height(), p.seed()));
                    }
                }
            }
        }
    }

    /** Un creux du dessin : nettement plus sombre que ses voisins. */
    private static boolean hollow(float[][] lum, boolean[][] on, int i, int j) {
        float sum = 0;
        int n = 0;
        for (int[] o : new int[][]{{-1, 0}, {1, 0}, {0, -1}, {0, 1}}) {
            int x = i + o[0];
            int y = j + o[1];
            if (x >= 0 && y >= 0 && x < lum.length && y < lum[0].length && on[x][y]) {
                sum += lum[x][y];
                n++;
            }
        }
        return n >= 2 && lum[i][j] < sum / n * 0.86F - 2.0F;
    }

    private static boolean engraved(NativeImage lines, float u, float v) {
        return (sample(lines, u, v) >>> 24) > 110;
    }

    private static boolean filled(NativeImage image, int u, int v, int w, int h) {
        return (sample(image, u + w / 2.0F, v + h / 2.0F) >>> 24) > 60;
    }

    private static int sample(NativeImage image, float u, float v) {
        float scale = image.getWidth() / 64.0F;
        return image.getPixelRGBA(Math.min(image.getWidth() - 1, (int) (u * scale)),
                Math.min(image.getHeight() - 1, (int) (v * scale)));
    }

    /** La place d'un pixel de l'image sur la boite gonflee, dans le repere du membre. */
    private static Pixel pixel(int[] b, int part, int face, int i, int j, int nu, int nv, float grow, Kind kind) {
        float x0 = b[0] - grow;
        float y0 = b[1] - grow;
        float z0 = b[2] - grow;
        float w = b[3] + 2 * grow;
        float h = b[4] + 2 * grow;
        float d = b[5] + 2 * grow;
        float s = (i + 0.5F) / nu;
        float t = (j + 0.5F) / nv;
        float x;
        float y = y0 + h * t;
        float z;
        Vector3f u;
        Vector3f v = new Vector3f(0, h / nv / 2, 0);
        Vector3f n;
        switch (face) {
            case 0 -> {
                x = x0 + w * s;
                z = z0;
                u = new Vector3f(w / nu / 2, 0, 0);
                n = new Vector3f(0, 0, -1);
            }
            case 1 -> {
                x = x0;
                z = z0 + d * (1 - s);
                u = new Vector3f(0, 0, d / nu / 2);
                n = new Vector3f(-1, 0, 0);
            }
            case 2 -> {
                x = x0 + w * (1 - s);
                z = z0 + d;
                u = new Vector3f(w / nu / 2, 0, 0);
                n = new Vector3f(0, 0, 1);
            }
            case 3 -> {
                x = x0 + w;
                z = z0 + d * s;
                u = new Vector3f(0, 0, d / nu / 2);
                n = new Vector3f(1, 0, 0);
            }
            default -> {
                x = x0 + w * s;
                y = y0;
                z = z0 + d * (1 - t);
                u = new Vector3f(w / nu / 2, 0, 0);
                v = new Vector3f(0, 0, d / nv / 2);
                n = new Vector3f(0, -1, 0);
            }
        }
        if (b[8] == 1) {                                        // le membre gauche est en miroir
            x = 2 * b[0] + b[3] - x;
            n.x = -n.x;
        }
        float height = Mth.clamp((24.0F - (y + b[9])) / 32.0F, 0.0F, 1.0F);
        return new Pixel(part, kind, new Vector3f(x, y, z).div(16), u.div(16), v.div(16), n, height,
                part * 211 + face * 37 + i);
    }
}
