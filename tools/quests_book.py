"""
Le Carnet dans le livre de FTB Quests.

« Quand je parlais de systeme de quete, c'etait ici » -- le livre d'ATM10, et
« on s'en fiche de tous les autres chapitres, sauf ceux des artefacts et de
l'amelioration des armes ». Cet outil ecrit notre chapitre « Mode Arcencium »
(dix quetes, une par succes cache que le mod accorde -- voir quest/Quests) et
taille le livre du profil : tout ce qui n'est pas Artefacts, Reliques ou
Enchantement d'Apotheose disparait, avec une sauvegarde zip dans dist/.

Un second chapitre, « Haven », suit le parcours du joueur dans la ville (cahier
§79) : cinq etapes, cochees par les succes caches carnet/haven_* que le mod
accorde (haven/journey/HavenJourney et HavenRack) -- les trois du lot 1, puis
l'arme du QG et la reprise des rues au retour du Defi (lot 2, §81). Sa premiere
page est le livre que le joueur voulait : « Vous aviez rendez-vous au quartier
general ».

Le texte est ecrit EN LIGNE dans le chapitre et dans les tables de langue
(fr_fr, en_us) : FTB Quests 2101 lit d'abord les tables, mais le joueur joue
en fr_fr et l'on ne veut pas dependre de ce que la table prefere.

    python tools/quests_book.py              # regenere, puis installe dans le profil (jeu ferme)
    python tools/quests_book.py --dev        # installe dans run/config pour le banc
    python tools/quests_book.py --generate   # ne fait que regenerer modpack/config/ftbquests/
    python tools/quests_book.py --instance "<chemin d'instance>"
"""
import datetime
import hashlib
import os
import re
import shutil
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "tools"))
from deploy_jar import running_java  # noqa: E402  (la meme garde : jamais dans un jeu ouvert)

DEFAULT_INSTANCE = Path(os.environ.get("USERPROFILE", "")) / "curseforge" / "minecraft" \
    / "Instances" / "Mode Arcencium"
SOURCE = ROOT / "modpack" / "config" / "ftbquests" / "quests"
DEV = ROOT / "run" / "config" / "ftbquests" / "quests"

# Les chapitres que le livre garde (noms de fichier, sans .snbt) : les notres et trois d'ATM10.
KEEP = {"arcencium", "haven", "artifacts", "relics", "apothic_enchanting"}
BOOK_ICON = "emeraldweapons:arcencium_ingot"


def ident(name):
    """Un identifiant FTB (16 hex), le meme a chaque generation : les
    progressions sauvegardees s'y rattachent."""
    # LE BIT HAUT DOIT ETRE A ZERO. FTB lit l'identifiant comme un long
    # signe : un hexa qui commence par 8 a F ne se lit pas, et le livre lui en
    # attribue un autre au chargement -- la quete perd ses dependances et sa
    # progression sauvegardee. Le banc a vu quatre quetes sur dix changer d'id.
    digest = int(hashlib.sha1(("emeraldweapons/carnet/" + name).encode()).hexdigest()[:16], 16)
    return "%016X" % (digest & 0x7FFFFFFFFFFFFFFF)


CHAPTER_ID = ident("chapter")
HAVEN_CHAPTER_ID = ident("chapter/haven")
HAVEN_TITLE = "Haven"
HAVEN_SUBTITLE = "Le parcours dans la ville de Jak 3. Chaque étape se coche toute seule."
HAVEN_ICON = "emeraldweapons:morph_gun"
CHAPTER_TITLE = "Mode Arcencium"
CHAPTER_SUBTITLE = "Le carnet du mode : dix étapes, dans l'ordre d'une partie. Chacune se coche toute seule."

# clef, titre, icone, description (une entree par ligne ; "" = ligne vide), recompenses
QUESTS = [
    ("arcencium", "Le premier Arcencium", "emeraldweapons:raw_arcencium", [
        "Descendez sous le niveau zéro, plus profond que le diamant. Une pioche en diamant en tire le brut ; une pioche en fer n'en tire que des éclats, et quatre éclats font un brut.",
        "",
        "Attendez l'&bAurore&r : elle montre les filons à travers la roche. Dehors, c'est le Grand Froid : on y gèle, descendez.",
        "",
        "&7Se coche avec un brut, un lingot ou quatre éclats dans le sac.",
    ], [("emeraldweapons:fate_shard", 2)]),
    ("lingot", "Trois lingots", "emeraldweapons:arcencium_ingot", [
        "Fondez le brut dans un four ordinaire, un pour un (le minerai donne deux bruts). Tout l'équipement du mode se fabrique en lingots d'Arcencium.",
        "",
        "&7Se coche avec trois lingots dans le sac.",
    ], [("emeraldweapons:forge_stone", 3)]),
    ("prisme", "Le bois de Prisme", "emeraldweapons:prism_branch", [
        "Chaque arme demande une &dbranche&r, chaque armure une &dfibre&r. L'Arbre de Prisme pousse en bosquets dans les plaines et les forêts ; la défense du village vous en a donné, et les coffres des sanctuaires en portent.",
        "",
        "Bûche → 4 planches de cristal · 2 planches → 4 branches · 3 feuilles → 1 fibre",
        "",
        "&7Se coche avec une branche ou une fibre dans le sac.",
    ], [("minecraft:emerald", 4)]),
    ("arme", "Votre première arme", "emeraldweapons:emerald_sword", [
        "Sur un établi ordinaire, avec les lingots, des émeraudes et du prisme. Quatre armes, chacune avec sa mécanique. Grilles lues ligne par ligne :",
        "",
        "&bÉpée d'émeraude&r   E N E / A A A / B . B",
        "&bGlaive&r   A E A / A F A / E B E",
        "&bSceptre&r   A E A / . A . / . B .",
        "&bArc&r   E A . / A R B / E A .",
        "&bBouclier&r   A F A / A S A / . A .",
        "",
        "&7A lingot d'Arcencium · E émeraude · B branche de Prisme · F fibre de Prisme · N épée en diamant · R arc ordinaire · S bouclier ordinaire · . vide",
        "",
        "&7Se coche avec une arme du mode portée ou dans le sac.",
    ], [("emeraldweapons:forge_stone", 6), ("minecraft:iron_ingot", 8)]),
    ("forge", "La Forge : +1", "emeraldweapons:forge_stone", [
        "À la &6Forge d'Arcencium&r du village : posez la pièce, ayez une Pierre de Forge et le métal du cran (4 fer pour +1).",
        "",
        "Un échec ne fait jamais redescendre. Jusqu'à +7, il vous rend le métal et ne coûte que la Pierre ; vers +8, +9 et +10, le métal est perdu aussi.",
        "",
        "&7Se coche avec une pièce à +1 ou plus.",
    ], [("emeraldweapons:fate_shard", 3)]),
    ("rune", "Une rune gravée", "emeraldweapons:rune", [
        "À l'&6Établi à sertir&r : posez la pièce, posez une rune à côté, reprenez la pièce.",
        "",
        "Une rune d'arme va sur l'arme ou le casque ; une rune d'armure sur une armure. Son rang ne peut pas dépasser la rareté de la pièce.",
        "",
        "&7Se coche avec une pièce qui porte une rune.",
    ], [("emeraldweapons:arcencium_feather", 3)]),
    ("rarete", "Monter la rareté", "emeraldweapons:fate_shard", [
        "À l'&6Établi à sertir&r : posez la pièce, posez des Éclats du Destin à côté, reprenez la pièce. Le dé est lancé à la reprise.",
        "",
        "Plus d'Éclats, plus de chances ; et ce que vous avez déjà dépensé sur cette pièce vous reste acquis.",
        "",
        "&7Se coche avec une pièce de rang 2 ou plus.",
    ], [("emeraldweapons:arcencium_feather", 4)]),
    ("specialisation", "La spécialisation", "emeraldweapons:arcencium_feather", [
        "À l'&6Autel de spécialisation&r du village, avec des plumes d'Arcencium : +1 coûte trois plumes et réussit toujours.",
        "",
        "Vos ailes apparaissent, et la progression survit à la partie.",
        "",
        "&7Se coche au premier palier.",
    ], [("emeraldweapons:fate_shard", 2), ("minecraft:gold_ingot", 6)]),
    ("tombeau", "Éveiller un sceau", "emeraldweapons:tomb_seal", [
        "Dans un sanctuaire, cinq sceaux dorment dans la pyramide et les ailes. Cliquez-en un pour l'éveiller.",
        "",
        "Tous éveillés, l'ancre du sommet accepte l'Arcencium.",
        "",
        "&7Se coche au premier sceau éveillé, n'importe où.",
    ], [("emeraldweapons:arcencium_ingot", 8)]),
    ("ancre", "Tenir une ancre", "emeraldweapons:prismatic_anchor", [
        "Au sommet du sanctuaire, alimentez l'ancre en lingots d'Arcencium (8 pour la première) et tenez le siège.",
        "",
        "Trois ancres tenues lèvent l'&dArc-en-ciel&r et son boss.",
        "",
        "&7Se coche à la première ancre tenue.",
    ], [("emeraldweapons:forge_stone", 12)]),
]

# Le parcours de Haven (cahier §79), lot 1 : l'arrivee, le QG, le depart. Pas de
# recompense : la ville guide, elle ne paie pas (les quetes des heros le feront).
HAVEN_QUESTS = [
    ("haven_arrivee", "Vous aviez rendez-vous au quartier général", "minecraft:red_bed", [
        "Vous vous réveillez dans votre appartement, au port de &bHaven&r. La ville est calme : ses habitants et ses voitures volantes vont et viennent. Votre but : partir par le &6portail&r du quartier général. Ce que la ville propose d'autre est au choix.",
        "",
        "Le quartier général, c'est le &6bar du Hip Hog&r. Votre &6agenda&r (clic droit) donne le prochain rendez-vous ; la première barre en haut de l'écran, la distance et la direction. Une voiture vous attend devant l'appartement.",
        "",
        "&7Se coche à la première arrivée.",
    ], []),
    ("haven_qg", "Le quartier général", "minecraft:bell", [
        "Le bar du Hip Hog, où l'équipe se retrouve. Au bout du comptoir, la &cborne&r lance la partie : choisissez ensemble, la vitre bleue pour le Monde ouvert, la rouge pour le Défi.",
        "",
        "Le bouton, près de la borne, fait passer toute la ville de paisible à envahie. Il n'obéit qu'à ceux qui ont débloqué les douze armes du Morph Gun.",
        "",
        "&7Se coche au premier pas dans le bar.",
    ], []),
    ("haven_depart", "Le départ", "emeraldweapons:emerald_sword", [
        "Votez à la borne : quand tout le monde a voté, un &cportail&r s'ouvre dans le bar, rouge pour le Défi, bleu pour le Monde ouvert. Passez-le quand vous êtes prêts : il mène au village. Les armes de Jak restent dans Haven.",
        "",
        "La fin du &cDéfi&r ramène à Haven : après une défaite, tout le monde rentre ; après une victoire, une &bporte précurseur&r s'ouvre là où le boss est tombé.",
        "",
        "&7Se coche au premier départ.",
    ], []),
    ("haven_arme", "Ton arme au QG", "emeraldweapons:morph_gun", [
        "&7Au choix.&r Au QG, sur le râtelier derrière le comptoir, le Morph Gun vous attend avec sa première forme : le &cPulvérisator&r. Un clic droit, et il est à vous, de partie en partie.",
        "",
        "Il ne sert que dans Haven. Les quêtes de combat et le stand de tir le demandent.",
        "",
        "&7Se coche quand vous prenez l'arme.",
    ], []),
    ("haven_reprise", "Reprendre les rues", "minecraft:iron_sword", [
        "&7Au choix.&r À votre premier retour, &cHaven a été envahie&r. Chaque monstre abattu compte, pour toute l'équipe. À &c25&r, les rues sont à vous : la ville redevient paisible, et ses habitants reviennent.",
        "",
        "La deuxième barre en haut de l'écran tient le compte.",
        "",
        "&7Se coche quand les rues sont reprises.",
    ], []),
    ("haven_heros", "Les héros de Haven", "minecraft:villager_spawn_egg", [
        "&7Au choix, dès la première arrivée.&r &6Six héros&r ont des quêtes : &cTorn&r au comptoir du QG, &dTess&r à la salle des armes, &6Sig&r sur la place du bras ouest, &bKeira&r dans la cour du bras central, &aSamos&r en haut de la tour ouest, et &3le Pêcheur&r sur son bateau, dans le port.",
        "",
        "Votre &6agenda&r a une page par héros : son bouton &3[Y aller]&r vous guide jusqu'à lui. Clic droit pour lui parler : ses quêtes s'écrivent dans le chat, avec un bouton &a[Accepter]&r. Dans l'ordre que vous voulez, une à la fois ; la réussite paie toute l'équipe.",
        "",
        "Les quêtes de combat &cenvahissent la ville&r le temps de la faire.",
        "",
        "&7Se coche à votre première quête.",
    ], []),
    ("haven_orbe", "Les orbes précurseurs", "minecraft:gold_nugget", [
        "La monnaie de Haven. Les quêtes en donnent (30 à 80), et &6cent quatre-vingts&r sont cachés dans la ville : dans les rues, sur les toits, autour des tours, au fond du bassin et au large.",
        "",
        "Le compteur est en bas à droite ; votre &6agenda&r a une page « ta bourse ». Chacun a les siens, et ils vous suivent de partie en partie.",
        "",
        "&7Se coche au premier orbe caché ramassé.",
    ], []),
    ("haven_boutique", "La boutique de Tess", "emeraldweapons:morph_gun", [
        "À la salle des armes, &dTess&r vend : les &6onze armes&r du Morph Gun au prix de leur couleur (rouge 40, jaune 80, bleue 120, sombre 200), l'&eéco illimité&r d'une couleur, et les &dbonus du Défi&r — provisions, rune garantie, sceau de forge, sceau de rareté, sceau de Spécialisation.",
        "",
        "Les sceaux ne partent que quand ils servent : ils changent un échec en réussite.",
        "",
        "&7Se coche à votre premier achat.",
    ], []),
    ("haven_maitrise", "La maîtrise", "minecraft:nether_star", [
        "Les &6douze armes&r et les &6dix-sept quêtes&r des héros : le bouton du QG vous obéit, et Haven passe de paisible à envahie quand vous le voulez.",
        "",
        "Le contrat du port, qui se refait, n'en fait pas partie.",
        "",
        "&7Se coche quand tout est fait.",
    ], []),
]

# Une quete a part, hors chaine : l'atelier d'Apotheose, que le joueur voulait
# garder du livre d'ATM10 -- le chapitre des gemmes n'y est plus, on le dit ici.
GEMS = ("gemmes", "Les gemmes d'Apothéose", "apotheosis:gem", [
    "Nos armes et armures acceptent les &dgemmes&r et les affixes d'Apothéose comme n'importe quelle pièce.",
    "",
    "Dans l'atelier du village, à côté de la Forge : la &6Table de taille&r pour sertir une gemme, la &6Table de récupération&r pour la reprendre, la &6Table de reforge&r pour retirer les affixes.",
    "",
    "Les chapitres &eArtefacts&r, &eReliques&r et &eEnchantement d'Apothéose&r du livre d'ATM10 sont gardés plus bas.",
    "",
    "&7Cochez quand c'est lu.",
])


def q(s):
    return '"' + s.replace("\\", "\\\\").replace('"', '\\"') + '"'


def chapter_snbt(filename=None, chapter_id=None, title_=None, subtitle=None, icon_=None,
                 quests=None, order=0, gems=True):
    """Un chapitre du livre : par defaut le Mode Arcencium (et sa quete des gemmes)."""
    filename = filename or "arcencium"
    chapter_id = chapter_id or CHAPTER_ID
    quests = QUESTS if quests is None else quests
    out = ["{",
           "\tdefault_hide_dependency_lines: false",
           '\tdefault_quest_shape: ""',
           '\tfilename: %s' % q(filename),
           '\tgroup: ""',
           "\ticon: {",
           "\t\tid: %s" % q(icon_ or BOOK_ICON),
           "\t}",
           "\tid: %s" % q(chapter_id),
           "\timages: [ ]",
           "\torder_index: %d" % order,
           '\tprogression_mode: "flexible"',
           "\tquest_links: [ ]",
           "\tquests: ["]
    prev = None
    for i, (key, title, icon, desc, rewards) in enumerate(quests):
        qid = ident(key)
        out.append("\t\t{")
        if prev:
            out.append("\t\t\tdependencies: [%s]" % q(prev))
        out.append("\t\t\tdescription: [")
        for line in desc:
            out.append("\t\t\t\t%s" % q(line))
        out.append("\t\t\t]")
        out.append("\t\t\ticon: {")
        out.append("\t\t\t\tid: %s" % q(icon))
        out.append("\t\t\t}")
        out.append("\t\t\tid: %s" % q(qid))
        out.append("\t\t\trewards: [")
        for j, (item, count) in enumerate(rewards):
            out.append("\t\t\t\t{")
            out.append("\t\t\t\t\tcount: %d" % count)
            out.append("\t\t\t\t\tid: %s" % q(ident(key + "/reward" + str(j))))
            out.append("\t\t\t\t\titem: {")
            out.append("\t\t\t\t\t\tcount: 1")
            out.append("\t\t\t\t\t\tid: %s" % q(item))
            out.append("\t\t\t\t\t}")
            out.append('\t\t\t\t\ttype: "item"')
            out.append("\t\t\t\t}")
        out.append("\t\t\t]")
        out.append("\t\t\tsize: 1.25d")
        out.append("\t\t\ttasks: [{")
        out.append("\t\t\t\tadvancement: %s" % q("emeraldweapons:carnet/" + key))
        out.append('\t\t\t\tcriterion: ""')
        out.append("\t\t\t\tid: %s" % q(ident(key + "/task")))
        out.append('\t\t\t\ttype: "advancement"')
        out.append("\t\t\t}]")
        out.append("\t\t\ttitle: %s" % q(title))
        out.append("\t\t\tx: %.1fd" % (i * 2.0))
        out.append("\t\t\ty: 0.0d")
        out.append("\t\t}")
        prev = qid
    if not gems:
        out += ["\t]",
                "\tsubtitle: [%s]" % q(subtitle),
                "\ttitle: %s" % q(title_),
                "}", ""]
        return "\n".join(out)
    key, title, icon, desc = GEMS
    out += ["\t\t{",
            "\t\t\tdescription: ["] + ["\t\t\t\t%s" % q(l) for l in desc] + [
            "\t\t\t]",
            "\t\t\ticon: {", "\t\t\t\tid: %s" % q(icon), "\t\t\t}",
            "\t\t\tid: %s" % q(ident(key)),
            "\t\t\toptional: true",
            '\t\t\tshape: "rsquare"',
            "\t\t\ttasks: [{",
            "\t\t\t\tid: %s" % q(ident(key + "/task")),
            '\t\t\t\ttype: "checkmark"',
            "\t\t\t}]",
            "\t\t\ttitle: %s" % q(title),
            "\t\t\tx: 0.0d",
            "\t\t\ty: 3.0d",
            "\t\t}"]
    out += ["\t]",
            "\tsubtitle: [%s]" % q(CHAPTER_SUBTITLE),
            "\ttitle: %s" % q(CHAPTER_TITLE),
            "}", ""]
    return "\n".join(out)


def haven_snbt():
    return chapter_snbt("haven", HAVEN_CHAPTER_ID, HAVEN_TITLE, HAVEN_SUBTITLE, HAVEN_ICON,
                        HAVEN_QUESTS, order=-1, gems=False)


def lang_entries():
    lines = ["\tchapter.%s.title: %s" % (CHAPTER_ID, q(CHAPTER_TITLE)),
             "\tchapter.%s.chapter_subtitle: [%s]" % (CHAPTER_ID, q(CHAPTER_SUBTITLE)),
             "\tchapter.%s.title: %s" % (HAVEN_CHAPTER_ID, q(HAVEN_TITLE)),
             "\tchapter.%s.chapter_subtitle: [%s]" % (HAVEN_CHAPTER_ID, q(HAVEN_SUBTITLE))]
    for key, title, icon, desc in [(k, t, i, d) for k, t, i, d, r in QUESTS + HAVEN_QUESTS] + [GEMS]:
        qid = ident(key)
        lines.append("\tquest.%s.title: %s" % (qid, q(title)))
        lines.append("\tquest.%s.quest_desc: [%s]" % (qid, ", ".join(q(l) for l in desc)))
    return lines


def merge_lang(path):
    """Ajoute nos clefs a une table de langue FTB, en remplacant les notres."""
    ours = {CHAPTER_ID, HAVEN_CHAPTER_ID} | {ident(k[0]) for k in QUESTS + HAVEN_QUESTS} | {ident(GEMS[0])}
    body = []
    if path.exists():
        # FTB reecrit les tables a sa facon, les listes sur plusieurs lignes :
        # quand on retire une de nos entrees, on retire aussi ses lignes de
        # suite, jusqu'a ce que les crochets se referment. Sinon il reste des
        # lignes orphelines et la table entiere ne se lit plus.
        skip = 0
        for line in path.read_text(encoding="utf-8").splitlines():
            if skip > 0:
                skip += line.count("[") - line.count("]")
                continue
            m = re.match(r"\s*(chapter|quest)\.([0-9A-F]{16})\.", line)
            if m and m.group(2) in ours:
                skip = line.count("[") - line.count("]")
                continue
            if line.strip() in ("{", "}"):
                continue
            body.append(line)
    text = "{\n" + "\n".join(body + lang_entries()) + "\n}\n"
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text, encoding="utf-8", newline="\n")


def generate():
    (SOURCE / "chapters").mkdir(parents=True, exist_ok=True)
    (SOURCE / "chapters" / "arcencium.snbt").write_text(chapter_snbt(), encoding="utf-8", newline="\n")
    (SOURCE / "chapters" / "haven.snbt").write_text(haven_snbt(), encoding="utf-8", newline="\n")
    (SOURCE / "lang").mkdir(exist_ok=True)
    for loc in ("fr_fr", "en_us"):
        p = SOURCE / "lang" / (loc + ".snbt")
        if p.exists():
            p.unlink()
        merge_lang(p)
    print("genere : %s et haven.snbt" % (SOURCE / "chapters" / "arcencium.snbt"))


def install(quests: Path, prune: bool):
    quests.mkdir(parents=True, exist_ok=True)
    (quests / "chapters").mkdir(exist_ok=True)
    (quests / "reward_tables").mkdir(exist_ok=True)
    shutil.copy(SOURCE / "chapters" / "arcencium.snbt", quests / "chapters" / "arcencium.snbt")
    shutil.copy(SOURCE / "chapters" / "haven.snbt", quests / "chapters" / "haven.snbt")
    for loc in ("fr_fr", "en_us"):
        merge_lang(quests / "lang" / (loc + ".snbt"))
    data = quests / "data.snbt"
    if data.exists():
        text = re.sub(r'(icon: \{\s*id: )"[^"]*"', r'\1"%s"' % BOOK_ICON, data.read_text(encoding="utf-8"))
        data.write_text(text, encoding="utf-8", newline="\n")
    else:
        data.write_text("{\n\tdefault_autoclaim_rewards: \"disabled\"\n\tdefault_consume_items: false\n"
                        "\tdefault_quest_shape: \"circle\"\n\tdetection_delay: 20\n"
                        "\ticon: {\n\t\tid: \"%s\"\n\t}\n\tprogression_mode: \"flexible\"\n"
                        "\tversion: 13\n}\n" % BOOK_ICON, encoding="utf-8", newline="\n")
    removed = 0
    if prune:
        keep_groups = set()
        for f in sorted((quests / "chapters").glob("*.snbt")):
            if f.stem not in KEEP:
                f.unlink()
                removed += 1
                continue
            m = re.search(r'^\s*group: "([0-9A-F]{16})"', f.read_text(encoding="utf-8"), re.M)
            if m:
                keep_groups.add(m.group(1))
        groups = quests / "chapter_groups.snbt"
        if groups.exists():
            ids = re.findall(r'\{ id: "([0-9A-F]{16})" \}', groups.read_text(encoding="utf-8"))
            kept = [i for i in ids if i in keep_groups]
            groups.write_text("{\n\tchapter_groups: [\n" + "".join('\t\t{ id: "%s" }\n' % i for i in kept)
                              + "\t]\n}\n", encoding="utf-8", newline="\n")
    if not (quests / "chapter_groups.snbt").exists():
        (quests / "chapter_groups.snbt").write_text("{\n\tchapter_groups: [ ]\n}\n", encoding="utf-8", newline="\n")
    left = sorted(f.stem for f in (quests / "chapters").glob("*.snbt"))
    print("  %s : %d chapitre(s) retire(s), restent %s" % (quests, removed, ", ".join(left)))


def main():
    args = sys.argv[1:]
    generate()
    if "--generate" in args:
        return
    if "--dev" in args:
        install(DEV, prune=False)
        return
    instance = DEFAULT_INSTANCE
    if "--instance" in args:
        instance = Path(args[args.index("--instance") + 1])
    quests = instance / "config" / "ftbquests" / "quests"
    if not quests.exists():
        sys.exit("pas de livre FTB Quests dans %s" % instance)
    wanted = str(instance).lower().replace("\\", "/")
    busy = [l for l in running_java() if wanted in l.lower().replace("\\", "/")]
    if busy:
        sys.exit("REFUS : un java tourne sur %s. On n'ecrit jamais dans une instance ouverte." % instance.name)
    stamp = datetime.datetime.now().strftime("%Y%m%d")
    backup = ROOT / "dist" / ("ftbquests_atm10_%s.zip" % stamp)
    if not backup.exists():
        backup.parent.mkdir(exist_ok=True)
        with zipfile.ZipFile(backup, "w", zipfile.ZIP_DEFLATED) as z:
            for f in quests.rglob("*"):
                if f.is_file():
                    z.write(f, f.relative_to(quests))
        print("  sauvegarde du livre ATM10 : %s" % backup)
    install(quests, prune=True)


if __name__ == "__main__":
    main()
