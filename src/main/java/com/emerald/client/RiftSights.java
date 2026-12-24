package com.emerald.client;

import com.emerald.client.arena.Sight;
import com.emerald.network.RiftSightPayload;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.AbstractChestBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.util.List;

/**
 * LA PHOTO D'UN LIEU, AVEC LES IMAGES DU JEU (cahier §134) : le serveur a dit quels blocs (weather/RiftSight) ; ici, on cherche dans
 * leurs modeles quelle image couvre chaque face, leur teinte, leur boite. Un pack de textures ou un bloc d'un autre mod se voit
 * donc tel quel au travers de la faille.
 */
final class RiftSights {

    /** Le banc d'images travaille sur de vrais lieux : on les ecrit au passage (tools/ArenaBench). */
    private static final boolean SAVE = System.getenv("EMERALDWEAPONS_LIEUX") != null;
    private static int saved;

    private RiftSights() {
    }

    static Sight build(RiftSightPayload p) {
        Minecraft mc = Minecraft.getInstance();
        float[] kinds = new float[Sight.KINDS * Sight.ROWS * 4];
        Biome biome = mc.level.registryAccess().registryOrThrow(Registries.BIOME).byId(p.biome());
        Land land = new Land(biome, mc.level.getLightEngine());
        RandomSource random = RandomSource.create();
        for (int i = 0; i < p.states().size(); i++) {
            BlockState state = Block.stateById(p.states().get(i));
            try {
                describe(mc, kinds, i + 1, state, land, random);
            } catch (RuntimeException e) {
                LogUtils.getLogger().debug("un bloc sans image dans une faille : {}", state, e);
            }
        }
        Sight sight = new Sight(p.wide(), p.tall(), p.x(), p.y(), p.z(), p.turn(), p.cells(), p.light(), kinds);
        if (SAVE) {
            save(sight);
        }
        return sight;
    }

    private static void put(float[] out, int rank, int row, float a, float b, float c, float d) {
        int i = (row * Sight.KINDS + rank) * 4;
        out[i] = a;
        out[i + 1] = b;
        out[i + 2] = c;
        out[i + 3] = d;
    }

    private static void describe(Minecraft mc, float[] out, int rank, BlockState state, Land land, RandomSource random) {
        int tint = 0xFFFFFF;
        int tinted = 0;
        float glow = state.getLightEmission(land, BlockPos.ZERO) / 15.0F;
        AABB box = new AABB(0, 0, 0, 1, 1, 1);
        int shape = 0;
        if (state.getBlock() instanceof LiquidBlock) {
            FluidState fluid = state.getFluidState();
            IClientFluidTypeExtensions look = IClientFluidTypeExtensions.of(fluid);
            TextureAtlasSprite still = mc.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(look.getStillTexture(fluid, land, BlockPos.ZERO));
            for (int face = 0; face < 6; face++) {
                put(out, rank, face, still.getU0(), still.getV0(), still.getU1(), still.getV1());
            }
            tint = look.getTintColor(fluid, land, BlockPos.ZERO);
            tinted = 63;
            box = new AABB(0, 0, 0, 1, 0.89, 1);
            shape = glow > 0.2F ? 0 : 2;                      // la lave est pleine, l'eau se traverse
        } else if (state.getBlock() instanceof AbstractChestBlock<?> && state.hasProperty(HorizontalDirectionalBlock.FACING)) {
            // LE COFFRE : c'est lui qu'on cherche des yeux. Son image n'est pas dans la planche des blocs ; trois a six : sa face
            TextureAtlasSprite chest = Sheets.chooseMaterial(null, ChestType.SINGLE, holiday()).sprite();
            for (int face = 0; face < 6; face++) {
                put(out, rank, face, chest.getU0(), chest.getV0(), chest.getU1(), chest.getV1());
            }
            box = new AABB(0.0625, 0, 0.0625, 0.9375, 0.875, 0.9375);
            shape = 3 + state.getValue(HorizontalDirectionalBlock.FACING).get2DDataValue();
        } else {
            BakedModel model = mc.getBlockRenderer().getBlockModel(state);
            List<BakedQuad> loose = model.getQuads(state, null, seeded(random), ModelData.EMPTY, null);
            TextureAtlasSprite any = model.getParticleIcon(ModelData.EMPTY);
            boolean straight = false;
            int index = -1;
            for (Direction side : Direction.values()) {
                BakedQuad quad = pick(model.getQuads(state, side, seeded(random), ModelData.EMPTY, null), null);
                quad = quad == null ? pick(loose, side) : quad;
                straight |= quad != null && !slanted(quad);
                TextureAtlasSprite sprite = quad == null ? any : quad.getSprite();
                put(out, rank, side.get3DDataValue(), sprite.getU0(), sprite.getV0(), sprite.getU1(), sprite.getV1());
                if (quad != null && quad.getTintIndex() >= 0) {
                    tinted |= 1 << side.get3DDataValue();
                    index = quad.getTintIndex();
                }
            }
            if (!straight && !loose.isEmpty()) {
                BakedQuad quad = loose.get(0);
                TextureAtlasSprite sprite = quad.getSprite();
                put(out, rank, 2, sprite.getU0(), sprite.getV0(), sprite.getU1(), sprite.getV1());
                shape = 1;
                index = quad.getTintIndex();
                tinted = index >= 0 ? 63 : 0;
            } else {
                VoxelShape outline = state.getShape(land, BlockPos.ZERO);
                box = outline.isEmpty() ? box : outline.bounds();
            }
            if (index >= 0) {
                tint = mc.getBlockColors().getColor(state, land, BlockPos.ZERO, index);
            }
        }
        // les faces du jeu : 0 dessous, 1 dessus, 2 nord, 3 sud, 4 ouest, 5 est ; le dessin compte le dessus d'abord
        for (int k = 0; k < 4; k++) {
            int a = rank * 4 + k;
            int b = (Sight.KINDS + rank) * 4 + k;
            float swap = out[a];
            out[a] = out[b];
            out[b] = swap;
        }
        tinted = tinted & 60 | (tinted & 1) << 1 | (tinted & 2) >> 1;
        put(out, rank, Sight.TINT, (tint >> 16 & 255) / 255.0F, (tint >> 8 & 255) / 255.0F, (tint & 255) / 255.0F, glow);
        put(out, rank, Sight.LOW, (float) Math.max(0, box.minX), (float) Math.max(0, box.minY), (float) Math.max(0, box.minZ), shape);
        put(out, rank, Sight.HIGH, (float) Math.min(1, box.maxX), (float) Math.min(1, box.maxY), (float) Math.min(1, box.maxZ), tinted);
    }

    /** Le jeu habille ses coffres pour Noel, du 24 au 26 decembre. */
    private static boolean holiday() {
        LocalDate today = LocalDate.now();
        return today.getMonthValue() == 12 && today.getDayOfMonth() >= 24 && today.getDayOfMonth() <= 26;
    }

    private static RandomSource seeded(RandomSource random) {
        random.setSeed(42L);
        return random;
    }

    /** La premiere image de ce cote ; sans cote, la premiere tout court. */
    @Nullable
    private static BakedQuad pick(List<BakedQuad> quads, @Nullable Direction side) {
        for (BakedQuad quad : quads) {
            if (side == null || quad.getDirection() == side && !slanted(quad)) {
                return quad;
            }
        }
        return null;
    }

    /** Une image en biais : une plante en croix. */
    private static boolean slanted(BakedQuad quad) {
        int[] v = quad.getVertices();
        int step = v.length / 4;
        float ax = Float.intBitsToFloat(v[step]) - Float.intBitsToFloat(v[0]);
        float ay = Float.intBitsToFloat(v[step + 1]) - Float.intBitsToFloat(v[1]);
        float az = Float.intBitsToFloat(v[step + 2]) - Float.intBitsToFloat(v[2]);
        float bx = Float.intBitsToFloat(v[step * 2]) - Float.intBitsToFloat(v[0]);
        float by = Float.intBitsToFloat(v[step * 2 + 1]) - Float.intBitsToFloat(v[1]);
        float bz = Float.intBitsToFloat(v[step * 2 + 2]) - Float.intBitsToFloat(v[2]);
        float nx = Math.abs(ay * bz - az * by);
        float ny = Math.abs(az * bx - ax * bz);
        float nz = Math.abs(ax * by - ay * bx);
        float most = Math.max(nx, Math.max(ny, nz));
        return (nx > 0.3F * most ? 1 : 0) + (ny > 0.3F * most ? 1 : 0) + (nz > 0.3F * most ? 1 : 0) > 1;
    }

    /** Un pays sans rien, qui ne connait que son climat : la couleur de l'herbe, des feuilles, de l'eau. */
    private record Land(@Nullable Biome biome, LevelLightEngine engine) implements BlockAndTintGetter {

        @Override
        public float getShade(Direction side, boolean shade) {
            return 1.0F;
        }

        @Override
        public LevelLightEngine getLightEngine() {
            return this.engine;
        }

        @Override
        public int getBlockTint(BlockPos pos, ColorResolver resolver) {
            return this.biome == null ? 0x79C05A : resolver.getColor(this.biome, pos.getX(), pos.getZ());
        }

        @Nullable
        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return null;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return Blocks.AIR.defaultBlockState();
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return Fluids.EMPTY.defaultFluidState();
        }

        @Override
        public int getHeight() {
            return 384;
        }

        @Override
        public int getMinBuildHeight() {
            return -64;
        }
    }

    private static void save(Sight s) {
        try {
            Path folder = Path.of("arene");
            Files.createDirectories(folder);
            ByteBuffer b = ByteBuffer.allocate(24 + s.cells.length * 2 + s.kinds.length * 4).order(ByteOrder.LITTLE_ENDIAN);
            b.putInt(s.wide).putInt(s.tall).putFloat(s.x).putFloat(s.y).putFloat(s.z).putFloat(s.turn).put(s.cells).put(s.light);
            for (float v : s.kinds) {
                b.putFloat(v);
            }
            Files.write(folder.resolve("lieu_" + saved++ + ".bin"), b.array());
            if (saved > 1) {
                return;
            }
            sheet(TextureAtlas.LOCATION_BLOCKS, folder.resolve("planche.bin"));
            sheet(Sheets.CHEST_SHEET, folder.resolve("coffres.bin"));
        } catch (IOException e) {
            LogUtils.getLogger().warn("le lieu n'a pas pu s'ecrire", e);
        }
    }

    private static void sheet(ResourceLocation id, Path file) throws IOException {
        Minecraft.getInstance().getTextureManager().getTexture(id).bind();
        int w = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
        int h = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
        ByteBuffer px = MemoryUtil.memAlloc(8 + w * h * 4).order(ByteOrder.LITTLE_ENDIAN);
        px.putInt(w).putInt(h);
        GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 1);
        GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL12.GL_RGBA, GL11.GL_UNSIGNED_BYTE, px);
        px.position(0);
        try (FileChannel out = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
            while (px.hasRemaining()) {
                out.write(px);
            }
        }
        MemoryUtil.memFree(px);
    }
}
