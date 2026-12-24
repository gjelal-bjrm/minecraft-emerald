package com.emerald.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Les particules d'ambiance du 23 decembre (cahier §115) : une seule mecanique, sept natures. Chacune
 * derive, se balance, tourne et scintille a sa maniere ; tout tient dans {@link Kind}.
 */
public final class DriftParticle extends TextureSheetParticle {

    /**
     * Une nature : duree, taille, chute (blocs par tique, negative = monte), balancement, rotation,
     * couleur de depart et d'arrivee, opacite, scintillement (0 = aucun), croissance, si elle luit, et
     * si elle est posee a plat.
     */
    public record Kind(int life, int lifeSpan, float size, float sizeSpan, float fall, float sway, float spin,
                       int from, int to, float alpha, float twinkle, float grow, boolean bright, boolean flat,
                       boolean ground) {
    }

    /** Le givre en suspension : il etincelle, il tombe a peine. */
    public static final Kind FROST_GLINT = new Kind(70, 60, 0.05F, 0.06F, 0.012F, 0.006F, 0.02F,
            0xDDF6FF, 0xA8D8FF, 0.95F, 0.85F, 0.0F, true, false, false);
    /** Le grain de lumiere : il flotte dans le soleil. */
    public static final Kind GOLD_MOTE = new Kind(130, 90, 0.035F, 0.05F, -0.004F, 0.008F, 0.0F,
            0xFFE9A8, 0xFFB84A, 0.90F, 0.45F, 0.0F, true, false, false);
    /** La feuille doree : elle tombe en se balancant. */
    public static final Kind GOLD_LEAF = new Kind(200, 80, 0.09F, 0.05F, 0.030F, 0.032F, 0.07F,
            0xFFC24A, 0xD97A20, 1.0F, 0.0F, 0.0F, false, false, true);
    /** La plume de corbeau : lente, noire, qui tourne sur elle-meme. */
    public static final Kind BLACK_FEATHER = new Kind(260, 100, 0.13F, 0.07F, 0.036F, 0.036F, 0.035F,
            0x2A2C38, 0x14151C, 1.0F, 0.0F, 0.0F, false, false, true);
    /** L'empreinte de la Proie : posee, doree, dix secondes. */
    public static final Kind HOOFPRINT = new Kind(200, 20, 0.24F, 0.0F, 0.0F, 0.0F, 0.0F,
            0xFFD766, 0xE08A1E, 0.90F, 0.12F, 0.0F, true, true, false);
    /** La fumee : elle monte, grossit et noircit. */
    public static final Kind CRATER_SMOKE = new Kind(70, 50, 0.55F, 0.5F, -0.045F, 0.006F, 0.012F,
            0x6B4433, 0x1E1B1D, 0.55F, 0.0F, 0.022F, false, false, false);
    /** La cendre de l'Eclipse : rouge sombre, elle REMONTE. */
    public static final Kind BLOOD_ASH = new Kind(150, 90, 0.025F, 0.04F, -0.022F, 0.012F, 0.05F,
            0xC0202C, 0x2A0206, 0.95F, 0.25F, 0.0F, true, false, false);

    private final Kind kind;
    private final float phase;
    private final float spin;
    private final float peak;
    /** Sa taille entiere : une feuille, une plume parait et disparait en taille -- a demi transparente, elle laisserait voir l'ancien ciel. */
    private float whole;

    private DriftParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz,
                          Kind kind, SpriteSet sprites) {
        super(level, x, y, z);
        this.kind = kind;
        this.gravity = 0.0F;
        this.friction = 0.97F;
        this.hasPhysics = kind.ground();
        this.xd = dx;
        this.yd = dy - kind.fall();
        this.zd = dz;
        this.lifetime = kind.life() + this.random.nextInt(kind.lifeSpan() + 1);
        this.quadSize = kind.size() + this.random.nextFloat() * kind.sizeSpan();
        this.phase = this.random.nextFloat() * Mth.TWO_PI;
        this.spin = kind.spin() * (this.random.nextFloat() * 2.0F - 1.0F);
        this.roll = this.oRoll = kind.flat() ? 0.0F : this.random.nextFloat() * Mth.TWO_PI;
        this.peak = kind.alpha() * (0.7F + 0.3F * this.random.nextFloat());
        this.whole = this.quadSize;
        this.alpha = 0.0F;
        paint(0.0F);
        this.pickSprite(sprites);
    }

    private void paint(float t) {
        this.setColor(Mth.lerp(t, (this.kind.from() >> 16 & 255) / 255F, (this.kind.to() >> 16 & 255) / 255F),
                Mth.lerp(t, (this.kind.from() >> 8 & 255) / 255F, (this.kind.to() >> 8 & 255) / 255F),
                Mth.lerp(t, (this.kind.from() & 255) / 255F, (this.kind.to() & 255) / 255F));
    }

    @Override
    public void tick() {
        super.tick();
        float t = (float) this.age / this.lifetime;
        if (this.onGround && this.kind.ground()) {
            this.xd = this.zd = 0.0;               // posee : elle ne tourne plus, elle s'efface
        } else {
            this.yd += (-this.kind.fall() - this.yd) * 0.08;
            this.xd += Mth.sin(this.age * 0.07F + this.phase) * this.kind.sway() * 0.12;
            this.zd += Mth.cos(this.age * 0.05F + this.phase * 1.7F) * this.kind.sway() * 0.12;
            this.oRoll = this.roll;
            this.roll += this.spin;
        }
        this.whole += this.kind.grow();
        this.quadSize = this.whole;
        paint(t);
        float life = t < 0.12F ? t / 0.12F : t > 0.65F ? (1.0F - t) / 0.35F : 1.0F;
        float wink = 1.0F - this.kind.twinkle() * (0.5F + 0.5F * Mth.sin(this.age * 0.45F + this.phase));
        if (this.kind.ground()) {
            this.quadSize = this.whole * life;
            this.alpha = 1.0F;
        } else {
            this.alpha = Mth.clamp(this.peak * life * wink, 0.0F, 1.0F);
        }
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partial) {
        if (!this.kind.flat()) {
            super.render(buffer, camera, partial);
            return;
        }
        Vec3 cam = camera.getPosition();
        float px = (float) (this.x - cam.x);
        float py = (float) (this.y - cam.y);
        float pz = (float) (this.z - cam.z);
        float s = getQuadSize(partial);
        int light = getLightColor(partial);
        float[][] corners = {{-s, s, getU0(), getV1()}, {s, s, getU1(), getV1()}, {s, -s, getU1(), getV0()},
                {-s, -s, getU0(), getV0()}};
        for (float[] c : corners) {
            buffer.addVertex(px + c[0], py, pz + c[1]).setUv(c[2], c[3])
                    .setColor(this.rCol, this.gCol, this.bCol, this.alpha).setLight(light);
        }
    }

    @Override
    public int getLightColor(float partial) {
        return this.kind.bright() ? 0xF000F0 : super.getLightColor(partial);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public record Provider(SpriteSet sprites, Kind kind) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
                                       double dx, double dy, double dz) {
            return new DriftParticle(level, x, y, z, dx, dy, dz, this.kind, this.sprites);
        }
    }
}
