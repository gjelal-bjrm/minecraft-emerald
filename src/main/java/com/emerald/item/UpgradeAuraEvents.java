package com.emerald.item;

import com.emerald.main.EmeraldWeaponsMod;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.joml.Vector3f;

/** L'onde du coup, au +8 et au-dela. Ce qui epouse la piece se dessine au rendu : WeaponGlow, UpgradeArmorLayer. */
@EventBusSubscriber(modid = EmeraldWeaponsMod.MODID)
public final class UpgradeAuraEvents {


    private UpgradeAuraEvents() {
    }

    // ------------------------------------------------------------- l'onde

    /**
     * L'ONDE du coup : au +8 et au-dela, chaque coup porte fait partir un
     * anneau de la lame vers l'exterieur.
     *
     * C'est le moment qu'on retient. Le halo est la tout le temps et finit par
     * se fondre dans le paysage ; l'onde n'existe qu'un instant et rappelle, a
     * chaque coup, ce qu'on tient. Douze particules
     * lancees vers l'exterieur, dans le plan perpendiculaire au coup : elles
     * s'ecartent puis s'eteignent, et la cible est au centre.
     */
    @SubscribeEvent
    public static void onHit(LivingIncomingDamageEvent event) {
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker)
                || !(attacker.level() instanceof ServerLevel level)) {
            return;
        }
        UpgradeGlow.Aura aura = UpgradeGlow.of(attacker.getMainHandItem());
        if (!aura.large()) {
            return;
        }
        LivingEntity victim = event.getEntity();
        Vec3 centre = victim.position().add(0, victim.getBbHeight() * 0.55, 0);
        Vec3 axis = attacker.getLookAngle().normalize();
        Vec3 up = Math.abs(axis.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 u = axis.cross(up).normalize();
        Vec3 v = axis.cross(u).normalize();

        DustParticleOptions dust = new DustParticleOptions(
                new Vector3f(aura.red(), aura.green(), aura.blue()), 0.8F);
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6.0;
            Vec3 dir = u.scale(Math.cos(a)).add(v.scale(Math.sin(a)));
            Vec3 at = centre.add(dir.scale(0.35));
            // la vitesse est portee par le decalage : la poussiere ne bouge pas
            // d'elle-meme, on la pose deja en chemin sur trois rayons
            for (int r = 0; r < 3; r++) {
                Vec3 p = at.add(dir.scale(r * 0.22));
                level.sendParticles(dust, p.x, p.y, p.z, 1, 0.0, 0.0, 0.0, 0.0);
            }
        }
    }
}
