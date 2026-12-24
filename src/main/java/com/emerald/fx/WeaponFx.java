package com.emerald.fx;

import com.emerald.network.WeaponFxPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * LES EFFETS DES ARMES, cote serveur (cahier §120) : une arme dit CE QUI s'est passe et OU ; le client
 * dessine (client/ArcFx). Un seul petit paquet par effet, la ou l'on envoyait des dizaines de particules.
 */
public final class WeaponFx {

    public enum Kind {
        /** Sceptre : le sceau qui s'ouvre au bout, l'impact, le soin, l'Onde, l'allie couvert. */
        CAST(8), BOLT_HIT(15), HEAL(26), CONCORD(46), WARD(44),
        /** Epee : le croissant, l'eclat de cristal (six formes), la foudre d'arc-en-ciel. */
        SLASH(8), GEM(30), THUNDER(24),
        /** Glaive : le croissant de Rage, la Curee, la Ruee. */
        RAGE(10), CULL(20), DASH(16),
        /** Arc : la trainee d'une fleche, l'eclatement, le trait d'un eclat. */
        ARROW(110), BURST(24), BEAM(11), MARK(34),
        /** Morph Gun : l'eclair au canon, l'impact, l'explosion ; « colour » y est une vraie couleur. */
        MUZZLE(5), GUN_HIT(11), GUN_BLAST(26);

        public final int life;

        Kind(int life) {
            this.life = life;
        }
    }

    /** Les sept couleurs du prisme, du rouge au violet ; l'indice 7 est l'arc-en-ciel entier. */
    public static final int[] PRISM = {0xFF4358, 0xFF8A2B, 0xFFD93B, 0x4DEB82, 0x3BC4FF, 0x6E66FF, 0xE052FF};
    public static final int RAINBOW = 7;

    /** Photos : l'age auquel les effets restent figes ; -1 en jeu. */
    public static volatile int photoAge = -1;

    private static final double RANGE = 72.0;

    private WeaponFx() {
    }

    /** @param entity l'entite que l'effet suit, ou null */
    public static void send(ServerLevel level, Kind kind, Vec3 at, Vec3 dir, int colour, float scale, Entity entity) {
        PacketDistributor.sendToPlayersNear(level, null, at.x, at.y, at.z, RANGE,
                new WeaponFxPayload(kind.ordinal(), at, dir, colour, scale, entity == null ? -1 : entity.getId()));
    }

    public static void sound(ServerLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch);
    }

    public static Vec3 middle(Entity entity) {
        return entity.position().add(0.0, entity.getBbHeight() * 0.55, 0.0);
    }
}
