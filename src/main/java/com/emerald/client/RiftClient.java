package com.emerald.client;

import com.emerald.client.arena.Canvas;
import com.emerald.client.arena.Sight;
import com.emerald.client.meteo.Gates;
import com.emerald.network.RiftSightPayload;
import com.emerald.network.RiftSyncPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * LES FAILLES CHEZ LE JOUEUR (cahier §134) : ou elles sont, ce qu'on voit au travers, et depuis quand. Le serveur envoie la liste une
 * fois par seconde (weather/Rifts) ; entre deux, chacune continue sa vie toute seule. Leur dessin : client/meteo/Gates.
 */
public final class RiftClient {

    private static final class View {
        int kind;
        Vec3 at = Vec3.ZERO;
        /** En tiques du monde : quand l'air s'est fendu, quand le trou s'est ouvert (tres loin : pas encore), quand tout finit. */
        double born;
        double opened = Double.MAX_VALUE;
        double ends;
        double away;
    }

    private static final double FAR = 140.0;

    private static final Map<Integer, View> VIEWS = new HashMap<>();
    private static final Map<Integer, Sight> SIGHTS = new HashMap<>();
    private static final List<Sight> GONE = new ArrayList<>();

    private RiftClient() {
    }

    public static void accept(RiftSyncPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        double now = mc.level.getGameTime();
        Set<Integer> here = new HashSet<>();
        for (RiftSyncPayload.Entry e : payload.rifts()) {
            here.add(e.id());
            View view = VIEWS.get(e.id());
            if (view == null) {
                view = new View();
                view.born = now - e.age();
                VIEWS.put(e.id(), view);
            }
            view.kind = e.kind();
            view.at = new Vec3(e.x(), e.y(), e.z());
            // une seule date par evenement : la suivante, a un tique pres, ferait trembler l'animation
            double opened = e.open() < 0 ? Double.MAX_VALUE : now - e.open();
            if (Math.abs(opened - view.opened) > 3) {
                view.opened = opened;
            }
            if (Math.abs(now + e.left() - view.ends) > 3) {
                view.ends = now + e.left();
            }
        }
        VIEWS.keySet().retainAll(here);
        Iterator<Map.Entry<Integer, Sight>> it = SIGHTS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Sight> entry = it.next();
            if (!here.contains(entry.getKey())) {
                GONE.add(entry.getValue());
                it.remove();
            }
        }
    }

    public static void sight(RiftSightPayload payload) {
        if (Minecraft.getInstance().level == null) {
            return;
        }
        Sight old = SIGHTS.put(payload.id(), RiftSights.build(payload));
        if (old != null) {
            GONE.add(old);
        }
    }

    /** On vient de passer : l'image d'avant se brise (WeatherSky). */
    static void jump(int kind) {
        WeatherSky.shatter(kind);
    }

    static void leave() {
        VIEWS.clear();
        GONE.addAll(SIGHTS.values());
        SIGHTS.clear();
    }

    static boolean any() {
        return !VIEWS.isEmpty();
    }

    /** A combien de blocs de l'oeil est la plus proche des failles ouvertes. */
    static double nearest(Vec3 eye) {
        double best = 1.0e9;
        for (View view : VIEWS.values()) {
            best = Math.min(best, view.at.add(0.0, 1.8, 0.0).distanceTo(eye));
        }
        return best;
    }

    /** La ou l'on dessine : la carte graphique rend ce qu'elle ne sert plus, puis chaque faille se pose, de loin en pres. */
    static void draw(Canvas c, Vec3 eye, double tick) {
        for (Sight sight : GONE) {
            sight.close();
        }
        GONE.clear();
        List<Map.Entry<Integer, View>> shown = new ArrayList<>();
        for (Map.Entry<Integer, View> entry : VIEWS.entrySet()) {
            View view = entry.getValue();
            view.away = view.at.distanceTo(eye);
            if (view.away < FAR && tick < view.ends) {
                shown.add(entry);
            }
        }
        shown.sort(Comparator.comparingDouble(e -> e.getValue().away));
        for (int i = Math.min(shown.size(), Canvas.GATES) - 1; i >= 0; i--) {
            View view = shown.get(i).getValue();
            int id = shown.get(i).getKey();
            Gates.draw(c, view.kind, view.at.x, view.at.y, view.at.z, (tick - view.born) / 20.0, (tick - view.opened) / 20.0,
                    (view.ends - tick) / 20.0, Canvas.hash(id, 7), 1.0, SIGHTS.get(id));
        }
    }
}
