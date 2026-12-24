package com.emerald.game;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.List;

/**
 * L'etat d'une partie, sauvegarde avec le monde.
 *
 * Une SavedData plutot que des champs statiques : une partie doit survivre a un
 * arret du serveur, et un monde ne doit rien savoir de l'etat d'un autre.
 *
 * Le temps est compte en TICKS DE MONDE et non en horloge reelle, pour que la
 * partie se fige avec le serveur au lieu d'expirer pendant qu'il est eteint.
 */
public class GameState extends SavedData {

    public static final String KEY = "emeraldweapons_game";

    /** Duree d'une partie, du retrait de la lame a la defaite par le temps. */
    /**
     * QUATRE-VINGT-DIX MINUTES, ET NON SOIXANTE.
     *
     * A l'essai, quarante minutes ne suffisaient pas a tenir le PREMIER
     * sanctuaire : le temps d'equiper, de miner de quoi payer une ancre et de
     * traverser 450 blocs, la moitie de la partie etait passee. Les phases
     * gardent leurs proportions (voir GamePhase).
     */
    public static final long GAME_MINUTES = 90L;
    public static final long GAME_TICKS = GAME_MINUTES * 60L * 20L;

    /**
     * Rayon de la zone de jeu, en blocs : c'est de la que part la Maree.
     *
     * Suit la distance des ancres. A 750 pour des ancres a 450, le sanctuaire
     * le plus loin (1 000 avec le jeu, plus 96 de demi-site) serait ne hors de
     * la zone. A 1 400, il en sort onze minutes apres le debut de la Maree,
     * comme avant a peu de chose pres : la Maree descend plus vite, pas plus
     * tot.
     */
    public static final int PLAY_RADIUS = 1400;

    public enum Status { LOBBY, PROLOGUE, RUNNING, WON, LOST }

    /**
     * LES DEUX FACONS DE JOUER LE MODE.
     *
     * DEFI est le mode d'origine : quatre-vingt-dix minutes, la Maree qui
     * referme la carte, et une defaite si le temps passe. C'est une partie, avec
     * un debut et une fin.
     *
     * LIBRE est le meme monde SANS L'HORLOGE. Les trois sanctuaires se dressent,
     * la meteo tourne, le boss vient quand les trois ancres sont tenues -- mais
     * rien ne presse et rien ne se referme. Le boss abattu, le CYCLE RECOMMENCE :
     * trois nouveaux sanctuaires ailleurs, et l'on garde tout ce qu'on a bati.
     *
     * Le choix appartient au monde, pas au joueur ni au serveur : deux mondes
     * peuvent donc se jouer differemment, et un monde ne change pas de nature
     * entre deux connexions.
     */
    public enum Mode { DEFI, LIBRE }

    /**
     * Distance entre le village et chaque ancre, et le jeu autour.
     *
     * NEUF CENTS, ET NON QUATRE CENT CINQUANTE. « Il me suffit de regarder
     * autour de moi et je les vois presque tous, depuis le village de
     * depart. » Avec Distant Horizons a 256 chunks, on voit a quatre mille
     * blocs : un sanctuaire de 193 de cote et 42 de haut, a 450, est a un
     * dixieme de la portee de vue. A 900 ils restent visibles au loin, mais
     * plus d'un seul regard, et les trois sont a quinze cents les uns des
     * autres, non sept cent quatre-vingts.
     *
     * L'ensemble tourne au hasard et chaque ancre glisse de cent blocs au
     * plus : le meme triangle exact a chaque partie, c'est une carte apprise
     * par coeur des la deuxieme.
     */
    public static final int ANCHOR_DISTANCE = 900;
    public static final int ANCHOR_JITTER = 100;

    private Status status = Status.LOBBY;
    private Mode mode = Mode.DEFI;
    /** Vrai des que quelqu'un a tranche : sinon on repose la question. */
    private boolean modeChosen;
    /** Le tour de piste, en mode LIBRE : il commence a un et ne s'arrete pas. */
    private int cycle = 1;
    /**
     * LA PAUSE, et pourquoi elle vit dans la sauvegarde.
     *
     * « Parfois je dois m'absenter temporairement. » Une partie de quatre-vingt
     * -dix minutes qui continue de courir pendant qu'on repond a la porte est
     * une partie perdue pour une raison qui n'a rien a voir avec le jeu.
     *
     * On ne peut pas arreter l'horloge du monde -- elle fait pousser le ble et
     * tourner les fours. On note donc l'instant ou l'on s'arrete, et au retour
     * on DECALE le depart d'autant : le temps ecoule est le meme qu'a la
     * seconde ou l'on est parti. Sauvegardee, parce qu'une pause doit survivre
     * a une fermeture du jeu -- c'est meme le cas le plus courant.
     */
    private boolean paused;
    private long pausedAt;
    private long startTick;
    private int anchorsActive;
    private int opening;
    /** Combien de fois chaque meteo est tombee dans cette partie : le tirage favorise les inedites. */
    private final java.util.Map<String, Integer> weathers = new java.util.HashMap<>();
    private int anchorsInProgress;
    private BlockPos village = BlockPos.ZERO;
    /** Le centre de l'atelier : ses trois etablis en dependent (voir FirstForge). */
    private BlockPos workshop = BlockPos.ZERO;
    /** Vrai des que le monde a ete prepare : la mise en place ne se joue qu'une fois. */
    private boolean prepared;
    private final List<BlockPos> anchors = new ArrayList<>();
    /**
     * LE THEME DE CHAQUE ANCRE, dans l'ordre des ancres (cahier §90) : Sables, Givre, Braises,
     * tires au sort a chaque partie. Suit l'INDICE de l'ancre, qui ne change pas quand
     * l'ancre monte coiffer sa pyramide.
     */
    private final List<String> themes = new ArrayList<>();
    /** Le palier auquel chaque sanctuaire est garni : 1 au chantier, releve par les renforts. */
    private final List<Integer> garrisonRanks = new ArrayList<>();
    private final List<BlockPos> activated = new ArrayList<>();
    /**
     * Les sites DEJA DRESSES, qu'on ne rebatira pas.
     *
     * La reprise regardait le bloc d'ancre : absent, elle remettait le
     * chantier en file. Trois choses lui echappaient. Une ancre activee n'est
     * plus une ancre ; une ancre cassee par un joueur n'en est plus une ; et
     * surtout, quand la pose de l'ancre echoue -- elle coiffe le faite de la
     * pyramide, et la position enregistree est CELLE DU FAITE -- le prochain
     * demarrage rebatit un sanctuaire entier en prenant cet ancien faite pour
     * sol. Le monde d'essai en portait la trace : trois sanctuaires empiles a
     * y = 322, 335 et 342, au-dessus du plafond du monde, refaits a CHAQUE
     * ouverture, sans un coffre qui tienne. Un chantier de huit secondes de
     * fil serveur a chaque connexion, pour rien.
     *
     * On retient donc ce qu'on a bati, et non ce qu'on croit lire du terrain.
     */
    private final List<BlockPos> built = new ArrayList<>();
    /**
     * LES SCEAUX DE CHAQUE TOMBEAU, par ancre.
     *
     * Ils vivaient dans un registre VOLATIL de SanctuarySeals -- « cela se
     * rebatit, cela ne se sauve pas ». Faux depuis que la reprise ne rebatit
     * plus ce qui existe : un sanctuaire bati dans une session precedente
     * n'avait plus aucun sceau inscrit, et le clic sur un tombeau ne trouvait
     * rien. « Je n'arrive pas a activer les tombeaux, rien ne se passe. »
     */
    private final java.util.Map<BlockPos, List<BlockPos>> vaults = new java.util.LinkedHashMap<>();
    /** L'arene finale : ZERO tant que l'Arc-en-ciel n'est pas leve. */
    private BlockPos finale = BlockPos.ZERO;
    private String finaleBoss = "";
    /**
     * CE QUI SURVIT D'UNE PARTIE A L'AUTRE (cahier §127) : combien de Defis ont ete joues, le palier du prochain (il monte a
     * chaque victoire), le meilleur temps. reset() n'y touche pas.
     */
    private int attempts;
    private int defiRank = 1;
    private long bestTicks;
    /** Le bilan de la partie en cours : toute l'equipe. */
    private int kills;
    private int deaths;
    /** Le contrat en cours et le compte des contrats remplis (Contracts, cahier §131). */
    private CompoundTag contract = new CompoundTag();
    private long finaleTick;
    /** Quand le boss est tombe, ou 0 : son phenomene s'effondre depuis (cahier §133). */
    private long finaleWon;

    public static GameState get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                new Factory<>(GameState::new, GameState::load), KEY);
    }

    /** Relit une partie sauvegardee -- le banc s'en sert aussi, sur une partie a part (ArcenciumAutotest). */
    static GameState load(CompoundTag tag, HolderLookup.Provider registries) {
        GameState state = new GameState();
        state.status = Status.values()[Math.floorMod(tag.getInt("Status"), Status.values().length)];
        state.mode = Mode.values()[Math.floorMod(tag.getInt("Mode"), Mode.values().length)];
        state.modeChosen = tag.getBoolean("ModeChosen");
        state.cycle = Math.max(1, tag.getInt("Cycle"));
        state.paused = tag.getBoolean("Paused");
        state.pausedAt = tag.getLong("PausedAt");
        state.startTick = tag.getLong("StartTick");
        state.anchorsActive = tag.getInt("AnchorsActive");
        state.opening = tag.getInt("Opening");
        CompoundTag seen = tag.getCompound("Weathers");
        for (String id : seen.getAllKeys()) {
            state.weathers.put(id, seen.getInt(id));
        }
        state.anchorsInProgress = tag.getInt("AnchorsInProgress");
        state.village = BlockPos.of(tag.getLong("Village"));
        state.workshop = BlockPos.of(tag.getLong("Workshop"));
        state.prepared = tag.getBoolean("Prepared");
        state.finale = BlockPos.of(tag.getLong("Finale"));
        state.finaleBoss = tag.getString("FinaleBoss");
        state.finaleTick = tag.getLong("FinaleTick");
        state.finaleWon = tag.getLong("FinaleWon");
        state.attempts = tag.getInt("Attempts");
        state.defiRank = Math.max(1, Math.min(MAX_RANK, tag.getInt("DefiRank")));
        state.bestTicks = tag.getLong("BestTicks");
        state.kills = tag.getInt("Kills");
        state.deaths = tag.getInt("Deaths");
        state.contract = tag.getCompound("Contract").copy();
        for (long packed : tag.getLongArray("Anchors")) {
            state.anchors.add(BlockPos.of(packed));
        }
        for (long packed : tag.getLongArray("Activated")) {
            state.activated.add(BlockPos.of(packed));
        }
        for (long packed : tag.getLongArray("Built")) {
            state.built.add(BlockPos.of(packed));
        }
        for (var entry : tag.getList("AnchorThemes", net.minecraft.nbt.Tag.TAG_STRING)) {
            state.themes.add(entry.getAsString());
        }
        for (int rank : tag.getIntArray("GarrisonRanks")) {
            state.garrisonRanks.add(rank);
        }
        for (var entry : tag.getList("Vaults", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            CompoundTag vault = (CompoundTag) entry;
            List<BlockPos> seals = new ArrayList<>();
            for (long packed : vault.getLongArray("Seals")) {
                seals.add(BlockPos.of(packed));
            }
            state.vaults.put(BlockPos.of(vault.getLong("Anchor")), seals);
        }
        return state;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("Status", this.status.ordinal());
        tag.putInt("Mode", this.mode.ordinal());
        tag.putBoolean("ModeChosen", this.modeChosen);
        tag.putInt("Cycle", this.cycle);
        tag.putBoolean("Paused", this.paused);
        tag.putLong("PausedAt", this.pausedAt);
        tag.putLong("StartTick", this.startTick);
        tag.putInt("AnchorsActive", this.anchorsActive);
        tag.putInt("Opening", this.opening);
        CompoundTag seen = new CompoundTag();
        this.weathers.forEach(seen::putInt);
        tag.put("Weathers", seen);
        tag.putInt("AnchorsInProgress", this.anchorsInProgress);
        tag.putLong("Village", this.village.asLong());
        tag.putLong("Workshop", this.workshop.asLong());
        tag.putBoolean("Prepared", this.prepared);
        tag.putLong("Finale", this.finale.asLong());
        tag.putString("FinaleBoss", this.finaleBoss);
        tag.putLong("FinaleTick", this.finaleTick);
        tag.putLong("FinaleWon", this.finaleWon);
        tag.putInt("Attempts", this.attempts);
        tag.putInt("DefiRank", this.defiRank);
        tag.putLong("BestTicks", this.bestTicks);
        tag.putInt("Kills", this.kills);
        tag.putInt("Deaths", this.deaths);
        tag.put("Contract", this.contract.copy());
        tag.putLongArray("Anchors", this.anchors.stream().mapToLong(BlockPos::asLong).toArray());
        tag.putLongArray("Activated", this.activated.stream().mapToLong(BlockPos::asLong).toArray());
        tag.putLongArray("Built", this.built.stream().mapToLong(BlockPos::asLong).toArray());
        net.minecraft.nbt.ListTag vaultsTag = new net.minecraft.nbt.ListTag();
        for (var entry : this.vaults.entrySet()) {
            CompoundTag vault = new CompoundTag();
            vault.putLong("Anchor", entry.getKey().asLong());
            vault.putLongArray("Seals", entry.getValue().stream().mapToLong(BlockPos::asLong).toArray());
            vaultsTag.add(vault);
        }
        tag.put("Vaults", vaultsTag);
        net.minecraft.nbt.ListTag themesTag = new net.minecraft.nbt.ListTag();
        for (String theme : this.themes) {
            themesTag.add(net.minecraft.nbt.StringTag.valueOf(theme));
        }
        tag.put("AnchorThemes", themesTag);
        tag.putIntArray("GarrisonRanks", this.garrisonRanks.stream().mapToInt(Integer::intValue).toArray());
        return tag;
    }

    // ------------------------------------------------------------- lecture

    public Status status() {
        return this.status;
    }

    public Mode mode() {
        return this.mode;
    }

    /** Vrai quand l'horloge compte : le raccourci lu par la Maree et le HUD. */
    public boolean timed() {
        return this.mode == Mode.DEFI;
    }

    public boolean modeChosen() {
        return this.modeChosen;
    }

    /** Le palier le plus haut : au-dela, la difficulte ne monte plus. */
    public static final int MAX_RANK = 5;

    /** La difficulte de la partie, de 1 a 5 : le palier du Defi, ou le tour du Monde ouvert. */
    public int rank() {
        return this.mode == Mode.DEFI ? this.defiRank : Math.min(MAX_RANK, this.cycle);
    }

    /** Ce que ce palier ajoute aux monstres, en points de vie et en degats : +15 % par palier, +8 %. */
    public double toughness() {
        return 1.0 + 0.15 * (rank() - 1);
    }

    public double fury() {
        return 1.0 + 0.08 * (rank() - 1);
    }

    /** Un Defi de gagne : le suivant monte d'un palier. */
    public void raiseRank() {
        this.defiRank = Math.min(MAX_RANK, this.defiRank + 1);
        setDirty();
    }

    public int attempts() {
        return this.attempts;
    }

    /** Un Defi de plus : le prochain se joue sur une autre terre. */
    public int nextAttempt() {
        setDirty();
        return ++this.attempts;
    }

    public long bestTicks() {
        return this.bestTicks;
    }

    /** @return vrai si ce temps est le meilleur */
    public boolean record(long ticks) {
        if (ticks <= 0L || this.bestTicks > 0L && ticks >= this.bestTicks) {
            return false;
        }
        this.bestTicks = ticks;
        setDirty();
        return true;
    }

    public int kills() {
        return this.kills;
    }

    public int deaths() {
        return this.deaths;
    }

    public CompoundTag contract() {
        return this.contract;
    }

    public void countKill() {
        this.kills++;
        setDirty();
    }

    public void countDeath() {
        this.deaths++;
        setDirty();
    }

    public int cycle() {
        return this.cycle;
    }

    public boolean paused() {
        return this.paused;
    }

    /**
     * Met l'horloge en pause, ou la relance.
     *
     * @return vrai si l'etat a change
     */
    public boolean setPaused(ServerLevel level, boolean value) {
        if (this.paused == value || this.status != Status.RUNNING) {
            return false;
        }
        if (value) {
            this.pausedAt = level.getGameTime();
        } else {
            // le depart RECULE du temps passe en pause : tout ce qui se lit sur
            // l'ecoule -- la Maree, les phases, la defaite -- suit sans le savoir
            this.startTick += level.getGameTime() - this.pausedAt;
        }
        this.paused = value;
        setDirty();
        return true;
    }

    /**
     * Choisit le regime. Refuse une fois la partie ouverte : changer de nature
     * au milieu d'une course arreterait un chronometre deja lance, ou en
     * lancerait un sur un monde qu'on habite depuis trois heures.
     */
    public boolean chooseMode(Mode value) {
        if (this.status != Status.LOBBY) {
            return false;
        }
        this.mode = value;
        this.modeChosen = true;
        setDirty();
        return true;
    }

    /**
     * Le regime redevient a choisir : la reouverture du lobby de la ville.
     *
     * reset() le laisse survivre, a dessein. Mais une nouvelle partie qui passe
     * par le vote du QG doit le reposer : sinon la Lame, qui ne lit que ce
     * drapeau, se tirerait avant le vote, sur le regime de la partie d'avant.
     */
    public void forgetModeChoice() {
        if (this.modeChosen) {
            this.modeChosen = false;
            setDirty();
        }
    }

    /**
     * LE CYCLE SUIVANT, en monde ouvert.
     *
     * Le boss est tombe : on efface les objectifs, PAS le monde. Les
     * sanctuaires abattus restent debout ou ils sont -- ce sont des ruines
     * qu'on a prises -- et trois autres se dressent ailleurs. Le chronometre
     * n'est pas touche : il ne sert a rien ici, et le remettre a zero
     * fausserait les statistiques de partie.
     */
    public void nextCycle() {
        this.cycle++;
        this.kills = 0;
        this.deaths = 0;
        this.contract.remove("Done");
        this.anchorsActive = 0;
        this.anchorsInProgress = 0;
        this.garrisonRanks.clear();
        this.activated.clear();
        this.built.clear();
        this.vaults.clear();
        this.finale = BlockPos.ZERO;
        this.finaleBoss = "";
        this.finaleTick = 0L;
        this.finaleWon = 0L;
        setDirty();
    }

    public int anchorsActive() {
        return this.anchorsActive;
    }

    public BlockPos village() {
        return this.village;
    }

    /** Le centre de l'atelier, ou ZERO tant qu'il n'a pas ete pose. */
    public BlockPos workshop() {
        return this.workshop;
    }

    public void setWorkshop(BlockPos pos) {
        this.workshop = pos;
        setDirty();
    }

    public boolean isPrepared() {
        return this.prepared;
    }

    public void markPrepared() {
        this.prepared = true;
        setDirty();
    }

    /** Le centre de l'arene finale, ou ZERO tant qu'elle n'est pas levee. */
    public BlockPos finale() {
        return this.finale;
    }

    public String finaleBoss() {
        return this.finaleBoss;
    }

    public long finaleTick() {
        return this.finaleTick;
    }

    public void beginFinale(BlockPos pos, String boss, long tick) {
        this.finale = pos;
        this.finaleBoss = boss;
        this.finaleTick = tick;
        this.finaleWon = 0L;
        setDirty();
    }

    public long finaleWon() {
        return this.finaleWon;
    }

    /** Le boss est tombe : une seule fois, la premiere compte. */
    public void finaleFallen(long tick) {
        if (this.finaleWon == 0L && !this.finale.equals(BlockPos.ZERO)) {
            this.finaleWon = Math.max(1L, tick);
            setDirty();
        }
    }

    public List<BlockPos> anchors() {
        return List.copyOf(this.anchors);
    }

    public boolean isActivated(BlockPos pos) {
        return this.activated.contains(pos);
    }

    /** Les sceaux inscrits pour cette ancre, ou une liste vide. */
    public List<BlockPos> sealsOf(BlockPos anchor) {
        return List.copyOf(this.vaults.getOrDefault(anchor, List.of()));
    }

    /** Toutes les ancres qui ont un tombeau inscrit. */
    public List<BlockPos> vaultAnchors() {
        return List.copyOf(this.vaults.keySet());
    }

    /** Inscrit le tombeau d'une ancre : c'est ce que la reprise relira. */
    public void setSeals(BlockPos anchor, List<BlockPos> seals) {
        this.vaults.put(anchor.immutable(), seals.stream().map(BlockPos::immutable).toList());
        setDirty();
    }

    /** Ce site a-t-il deja porte son sanctuaire ? */
    public boolean wasBuilt(BlockPos pos) {
        return this.built.contains(pos);
    }

    /**
     * Le site est dresse : on le retient, au sol VISE comme au faite obtenu.
     *
     * Les deux, parce que la liste des ancres passe de l'un a l'autre une fois
     * le chantier fini, et que la reprise peut lire l'une ou l'autre selon le
     * moment ou la partie s'est arretee.
     */
    public void markBuilt(BlockPos asked, BlockPos raised) {
        boolean changed = false;
        for (BlockPos pos : new BlockPos[]{asked, raised}) {
            if (pos != null && !this.built.contains(pos)) {
                this.built.add(pos);
                changed = true;
            }
        }
        if (changed) {
            setDirty();
        }
    }

    /**
     * Le point de reapparition le plus proche : une ancre activee, ou le
     * village a defaut.
     *
     * Les ancres SONT les points de reapparition du mode : c'est ce qui lie
     * l'objectif principal a la penalite de mort, plutot que d'en faire deux
     * systemes independants.
     */
    public BlockPos respawnFor(BlockPos from) {
        BlockPos best = this.village;
        double bestDist = from.distSqr(this.village);
        for (BlockPos anchor : this.activated) {
            double dist = from.distSqr(anchor);
            if (dist < bestDist) {
                bestDist = dist;
                best = anchor;
            }
        }
        return best;
    }

    /**
     * Le palier du prochain siege : il depend du RANG d'activation, pas de
     * l'ancre choisie. Deux groupes qui lancent deux rituels en parallele
     * affrontent donc les paliers 1 et 2, dans l'ordre ou ils ont depose leur
     * Arcencium.
     */
    public int nextTier() {
        return Math.min(3, this.anchorsActive + this.anchorsInProgress + 1);
    }

    public long elapsed(ServerLevel level) {
        if (this.status != Status.RUNNING) {
            return 0L;
        }
        // en pause, l'heure est celle de l'instant ou l'on s'est arrete
        long now = this.paused ? this.pausedAt : level.getGameTime();
        return now - this.startTick;
    }

    public long remaining(ServerLevel level) {
        return Math.max(0L, GAME_TICKS - elapsed(level));
    }

    public GamePhase phase(ServerLevel level) {
        return switch (this.status) {
            case LOBBY -> GamePhase.LOBBY;
            case PROLOGUE -> GamePhase.PROLOGUE;
            // EN MONDE OUVERT, LA PHASE SUIT LES ANCRES ET NON L'HORLOGE.
            //
            // Les phases pilotent la meteo et l'equipement des monstres. Les
            // lire sur un chronometre qui ne compte plus donnerait l'Assaut
            // permanent au bout d'une heure et demie de jeu tranquille : le
            // monde durcirait tout seul pendant qu'on batit une maison.
            case RUNNING -> this.mode == Mode.LIBRE
                    ? GamePhase.forProgress(this.anchorsActive, !this.finale.equals(BlockPos.ZERO))
                    : GamePhase.forTicks(elapsed(level));
            case WON, LOST -> GamePhase.FIN;
        };
    }

    // ------------------------------------------------------------ ecriture

    /**
     * Le prologue commence au RETRAIT de la lame, pas a la mise en place.
     *
     * Tant que la lame est plantee, l'etat reste LOBBY : sinon l'interface
     * annonce « Defendez le village » alors que rien n'a encore commence.
     */
    public void beginPrologue() {
        this.status = Status.PROLOGUE;
        setDirty();
    }

    /** Retour a l'attente, sans toucher au village ni aux ancres deja poses. */
    public void returnToLobby() {
        this.status = Status.LOBBY;
        setDirty();
    }

    /** Appele au retrait de la Lame du Serment : c'est ici que le chrono part. */
    /**
     * Ou en est le CYCLE D'OUVERTURE des meteos : combien des quatre premieres
     * sont deja tombees (voir WeatherManager.OPENING).
     *
     * Sauvegarde avec la partie, et non plus en memoire : le drapeau d'avant
     * (« la premiere est l'Aurore ») repartait de zero a chaque relance du
     * serveur, si bien qu'une partie reprise rejouait l'Aurore. Avec quatre
     * meteos imposees, une reprise aurait rejoue tout le debut.
     */
    public int opening() {
        return this.opening;
    }

    /** Combien de fois cette meteo est tombee depuis le debut de la partie. */
    public int weatherCount(com.emerald.weather.Weather weather) {
        return this.weathers.getOrDefault(weather.id(), 0);
    }

    public void countWeather(com.emerald.weather.Weather weather) {
        this.weathers.merge(weather.id(), 1, Integer::sum);
        setDirty();
    }

    public void advanceOpening() {
        this.opening++;
        setDirty();
    }

    /** Pour le banc : le cycle repart de l'Aurore sans toucher au reste de la partie. */
    public void restartOpening() {
        this.opening = 0;
        this.weathers.clear();
        setDirty();
    }

    public void begin(ServerLevel level) {
        this.status = Status.RUNNING;
        this.contract = new CompoundTag();
        this.startTick = level.getGameTime();
        this.paused = false;
        this.pausedAt = 0L;
        this.opening = 0;
        this.weathers.clear();
        this.anchorsActive = 0;
        this.anchorsInProgress = 0;
        this.garrisonRanks.clear();
        this.activated.clear();
        this.built.clear();
        this.vaults.clear();
        this.finale = BlockPos.ZERO;
        this.finaleBoss = "";
        this.finaleTick = 0L;
        this.finaleWon = 0L;
        setDirty();
    }

    public void anchorStarted() {
        this.anchorsInProgress++;
        setDirty();
    }

    public void anchorFinished(BlockPos pos, boolean won) {
        this.anchorsInProgress = Math.max(0, this.anchorsInProgress - 1);
        if (won && !this.activated.contains(pos)) {
            this.activated.add(pos);
            this.anchorsActive = this.activated.size();
        }
        setDirty();
    }

    public void setVillage(BlockPos pos) {
        this.village = pos;
        setDirty();
    }

    public void setAnchors(List<BlockPos> positions) {
        this.anchors.clear();
        this.anchors.addAll(positions);
        setDirty();
    }

    /** Tire au sort le theme de chaque ancre : a chaque partie, et a chaque cycle du monde ouvert. */
    public void assignThemes(net.minecraft.util.RandomSource random) {
        this.themes.clear();
        this.garrisonRanks.clear();
        List<SanctuaryTheme> order = SanctuaryTheme.shuffled(random);
        for (int i = 0; i < this.anchors.size(); i++) {
            this.themes.add(order.get(i % order.size()).id);
        }
        setDirty();
    }

    /**
     * Le theme de l'ancre de cet indice. Une partie commencee avant les themes n'en a pas
     * retenu : l'ordre du tableau lui en donne un, toujours le meme.
     */
    public SanctuaryTheme themeAt(int index) {
        if (index >= 0 && index < this.themes.size()) {
            return SanctuaryTheme.byId(this.themes.get(index));
        }
        SanctuaryTheme[] all = SanctuaryTheme.values();
        return all[Math.floorMod(index, all.length)];
    }

    /** Le theme du sanctuaire de cette ancre. */
    public SanctuaryTheme themeOf(BlockPos anchor) {
        return themeAt(this.anchors.indexOf(anchor));
    }

    /** Le palier auquel ce sanctuaire est garni (1 tant qu'aucun renfort n'est venu). */
    public int garrisonRank(int index) {
        return index >= 0 && index < this.garrisonRanks.size() ? this.garrisonRanks.get(index) : 1;
    }

    public void setGarrisonRank(int index, int rank) {
        while (this.garrisonRanks.size() <= index) {
            this.garrisonRanks.add(1);
        }
        this.garrisonRanks.set(index, rank);
        setDirty();
    }

    /** Avance l'horloge de la partie : l'outil de test des phases et de la Maree. */
    public void skip(long ticks) {
        this.startTick -= ticks;
        setDirty();
    }

    public void finish(boolean won) {
        this.status = won ? Status.WON : Status.LOST;
        setDirty();
    }

    /**
     * Remet la partie a zero SANS toucher au village ni aux ancres deja places.
     *
     * Le regime, lui, SURVIT : c'est un choix qu'on a fait pour ce monde, pas
     * un etat de partie. Une nouvelle mise en place dans un monde ouvert doit
     * rester un monde ouvert.
     */
    public void reset() {
        this.status = Status.LOBBY;
        this.kills = 0;
        this.deaths = 0;
        this.contract = new CompoundTag();
        this.cycle = 1;
        this.paused = false;
        this.pausedAt = 0L;
        this.startTick = 0L;
        this.opening = 0;
        this.weathers.clear();
        this.anchorsActive = 0;
        this.anchorsInProgress = 0;
        this.anchors.clear();
        this.themes.clear();
        this.garrisonRanks.clear();
        this.activated.clear();
        this.built.clear();
        this.vaults.clear();
        this.finale = BlockPos.ZERO;
        this.finaleBoss = "";
        this.finaleTick = 0L;
        this.finaleWon = 0L;
        setDirty();
    }
}
