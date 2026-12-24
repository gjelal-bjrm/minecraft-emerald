# Mode Arcencium — cahier de conception et d'implémentation

Document de travail. Il recense **tout** ce qui a ete decide pour le mode de jeu,
et sert de liste de taches. Rien ici n'est encore code sauf mention explicite.

Etat au 2026-08-25. Branche `feat/arcencium-bow`.

---

## 1. Le mode en une phrase

Un mode roguelite jouable en solo ou en multijoueur, sur un monde genere a neuf
a chaque partie, ou une equipe dispose de **60 minutes** pour activer trois
ancres, faire apparaitre l'Arc-en-ciel, et tuer le boss a son sommet — avant que
la Maree Prismatique ne referme la zone de jeu.

Principes directeurs, valides au fil de la discussion :

- **La meteo doit ouvrir une facon de jouer, pas seulement taxer la facon en cours.**
- **Trois activites complementaires** (mine, bois, tempete) dont aucune ne peut etre negligee.
- **La strategie prime sur l'equipement** : les monstres viennent en escouades avec des roles.
- **La vitesse se paie en difficulte** : se separer va plus vite mais affronte les paliers durs a effectif reduit.

---

## 2. Deroule d'une partie

| Phase | Minutes | Contenu |
|---|---|---|
| **Prologue** | avant le chrono | Defense du village. Le chrono ne demarre qu'a la fin. |
| **Exploration** | 0-18 | Brume Prismatique, Aurore. Mine, bois, premier equipement. |
| **Montee** | 18-36 | + Nuit d'Arcencium. Premiere fenetre a artefacts. |
| **Pression** | 36-48 | + Meteores, Tornade, Orage. La Maree commence a monter. |
| **Assaut** | 48-60 | Orage permanent. Arc-en-ciel et boss. |

- Monde **genere a neuf** a chaque partie.
- Zone de jeu : **rayon 1 400 blocs** (depart de la Maree). Ancres a **900 (±100)** du centre, a 120 deg, l'ensemble tourne au hasard.
- Mort d'un joueur : **reapparition + perte de l'equipement au sol**, comme en vanilla.
- Points de reapparition : le village, puis **chaque ancre activee**.

### Debut de partie : la ville de Haven *(implemente, a verifier en jeu)*

Avant le prologue, une nouvelle partie passe par la **ville de Haven** (le port
de Jak 3, dimension `emeraldweapons:haven`) : dans un monde neuf, ou apres
`/arcencium setup` dans un monde qui a deja sa ville. Un monde ancien sans
ville commence au village, comme avant.

- **Dans la ville** : mode aventure (rien ne se casse a la main), ni faim, ni
  combat entre joueurs, pas de sortie ; seuls les monstres de l'invasion
  blessent (decision du joueur, 13 sept.). L'inventaire n'est pas touche ; le
  mode de jeu d'origine est rendu au village.
- **Le port** (`tools/jak_voxelize.py`, lecons 1 a 12) : collision de CPO, HHG
  et GGA, dessous et corps des tours repris du decor, eau, rideau de barrieres.
  Cables rendus (13 sept., soir) : l'elagage des pieces detachees avait retire
  les cables des tours du large, les deux catenaires et les rails de glisse sous
  les arcades (285 pieces, 1 338 blocs, en pointille dans la collision), et le
  joueur y tenait. Ils sont repris du decor visuel en lignes continues de blocs
  de mur (85 tubes, 2 248 blocs, Y 85 a 126), hors de toute zone protegee et de
  toute cellule d'apparition au sol. La pointe de la tour du large ouest,
  l'applique du bras central et les 14 lampes du stand de tir (pendues a leur
  plafond par une tige) sont gardees nommement (`KEEP_DETACHED`). Plus aucune
  piece visible ne se retire sans rendu montre au joueur.
- **Appartements** : les 3 garages du bras ouest (`haven_rooms.json`). On
  remplit un appartement jusqu'a 3 joueurs, puis le suivant ; au-dela de 9, le
  moins rempli. Aucune place n'est liberee tant que le lobby est ouvert. Le
  joueur apparait sur le point de sa place, tourne vers la porte, et y
  reapparait apres une mort. L'operateur en chantier n'a pas d'appartement.
- **Vote au QG** (boite du Hip Hog, borne-ecran pres du comptoir : vitre bleue
  Monde ouvert, vitre rouge Defi, emblème du bar sur le pied) : Defi ou Monde
  ouvert. Il faut l'unanimite des joueurs en ligne dans la ville (hors
  operateur en chantier, inactifs compris), tous dans le bar. Changement
  d'avis permis ; un compte a rebours de 5 s est annule par tout changement.
- **Depart** : le regime vote s'applique, tout le monde passe au village avec
  le kit de depart et son mode de jeu d'origine, puis vient l'annonce du
  village. Un retardataire arrive directement au village.
- **Garde-fous** : le lobby n'existe que si la partie est en attente (LOBBY).
  Pendant le lobby, la Lame refuse de venir. Si la partie commence par un
  autre chemin (`/arcencium start`, `open`, un ancien monde), la ville passe a
  PARTI et ses joueurs partent au village.
- **Voitures** : cara, carb et carc devant les appartements 1, 2 et 3, solides,
  indestructibles, trois places, conduite a 40 m/s au plus comme dans Jak 3
  (`VehicleSpec.MAX_SPEED_MS`, choix du joueur). Espace : rase-sol ou voie
  haute, a la hauteur ou le jeu tient ses voitures : carte de trafic en
  cellule 75 (Y 80), neuf blocs au-dessus de la rue, plancher virtuel 1,5 bloc
  plus haut (loi de hvehicle-physics.gc reprise telle quelle). Une voiture
  tombee a l'eau ou sortie de la ville revient sur sa place ; toutes
  disparaissent au depart.
  Touche (13 sept.) : R2 dans le jeu ; R d'abord, abandonnee parce qu'elle
  recharge aussi les shaders d'Iris (le jeu figeait a chaque changement de
  zone) et sert a JEI, Iron's Spellbooks et au retour d'artefact. Espace, dans
  un contexte actif au volant seulement (`JakVehicleClient.AT_THE_WHEEL`) : a
  pied, Espace ne fait que sauter, et le menu des touches ne signale pas de
  conflit. Nouvel identifiant `key.emeraldweapons.vehicle_zone` : options.txt
  gardait R sous l'ancien.
  Arrets nets en pleine course (13 sept.) : le serveur rangeait le deplacement
  recu du conducteur dans getDeltaMovement, et ServerEntity le renvoyait tous
  les trois ticks a tous, conducteur compris (ClientboundSetEntityMotionPacket,
  applique sans garde par Entity.lerpMotion). Un tick du serveur sans paquet du
  conducteur -- horloges qui derivent, a-coup du client -- valait zero : la
  voiture s'arretait. Le serveur garde maintenant ce deplacement a part
  (vitesse nulle, comme Boat), et le client qui conduit ignore les paquets de
  vitesse (`JakVehicleEntity.lerpMotion`).
- **Motos monoplaces** (decision du joueur, 13 sept.) : bikea, bikeb et bikec a
  cote des voitures des appartements 1, 2 et 3, sur la place `bike` de
  `haven_rooms.json` (air 3 x 3 x 7 sur sol plein, du cote +z de la voiture, une
  cellule libre entre les deux, hors du passage de la porte ; le volume
  ctyport.jakv n'en change pas). Une seule place, le siege du pilote GOAL ; pas
  de passager. Constantes de bike.gc (sections des trois motos completes et de
  conduite identique) : masse 2, poussee 50, reponse 60, admission 1,5, frein
  3,5, gain 4, sonde 5 m, ressort 0,3, 40 m/s ; seuls la hauteur des propulseurs
  et le siege different. Memes lois de rase-sol et de voie haute que les
  voitures, meme touche Espace, sans le saut de Jak 3. Boites : trois carres au tiers
  de la longueur (1,77 a 1,94 bloc), sans vide entre eux. Registre et marque
  par place : `appartement_n` pour la voiture, `appartement_n_moto` pour la moto.
  Hauteur pilotee corrigee (13 sept.) : la moto pilotee restait vers 3,1 blocs
  au lieu des 2,5 calcules, parce que le portage amortissait la chute APRES la
  gravite, plafonne a 0,95. Le jeu amortit la vitesse du debut du pas (chaque
  propulseur retire f, la voie haute un quart, impulsions additionnees,
  hvehicle-physics.gc:164-212) et ajoute la gravite ensuite
  (`VehicleDynamics.verticalVelocity`). Banc hors jeu : motos 2,500 pilotees et
  3,333 a vide, voitures pilotees 3,270 / 3,224 / 3,285 comme avant, depassement
  de la voie haute de 1,43 a 1,26 bloc. L'autotest vehicules juge desormais la
  hauteur pilotee de cara et des trois motos, poids du pilote impose
  (`JakVehicleEntity.setAutotestDriver`).
- **Amenagement des appartements** : releve en jeu (`/arcencium haven salle
  <n> capture` ou la Sonde), copie dans le mod par
  `tools/jak_zone_apply.py`, rejoue a chaque pose de la ville.
- **Invasion** (`haven/invasion`, carte validee `data/emeraldweapons/jak/haven_invasion.json`) :
  zombies, villageois zombies, squelettes (casque de fer incassable) et phantoms
  (Y 100 a 155), jamais de robots KG. Apparitions autour des joueurs dans les
  tuiles au sol de la carte, a plus de 24 blocs des portes et de l'entree du bar,
  de 16 a 40 blocs du joueur, hors de sa vue a moins de 24 blocs (hors de vue
  jusqu'a 40, les places degagees du bar et du bras ouest ne se remplissaient
  pas : 3 et 4 monstres apres 20 s) ; plafonds 28 au sol + 4 phantoms
  par joueur, chaque monstre comptant pour le joueur le plus proche (compte dans un
  rayon, ceux qui flanaient au-dela laissaient leur place, puis revenaient tous en
  combat), 120 en tout, 6 apparitions par joueur et par seconde, retrait a 72 blocs
  (15 sept.). Le premier reglage (12 + 2 dans 64 blocs,
  56 en tout, apparitions de 24 a 56 blocs) a paru vide en jeu le 14 sept. : 27
  monstres, plantes hors de vue. Au soleil fige, noActionTime montait sans joueur a
  moins de 32 blocs, et RandomStrollGoal refusait de flaner ; `HavenInvasion.sweep`
  le remet a zero. Zones
  sures (appartements, Hip Hog) : aucun monstre n'y entre ni n'y blesse. Mort :
  reapparition dans l'appartement, poches et experience gardees (`HavenKeep`).
  Soleil fige sans brulure (`Level.isDay()` faux a heure fixe).
- **Bouton du QG** (bout du comptoir, cellule 333 69 167) : bascule toute la ville
  INVASION / PAISIBLE (villageois des 7 regions, invulnerables, sans metier, 24 par
  joueur et 96 en tout, comptes de meme, aux memes places hors de vue ; 10 par
  joueur et 40 en tout d'abord, 13 vus en jeu), 2 s de delai global ; retour en invasion a chaque
  reouverture. Commande `/arcencium haven invasion etat | invasion | paisible | reconstruire`.
- **Decor destructible** (`HavenDestruction`, `HavenProtection`) : seulement par les
  armes, sans butin, retour a l'identique (etat et NBT) apres 10 a 15 s (jamais sur
  quelqu'un : une case occupee attend qu'elle se libere, 16 sept.), 96 casses
  et 256 reconstructions par tique au plus. Jamais : appartements, bar et parvis,
  borne, bouton, places des vehicules, rideau, et toute cellule y <= 57 (sous l'eau).
- **Morph Gun, jalon A** (`jak/gun`, decisions du joueur du 13 sept.) : un seul
  objet dont la forme et les quatre reserves vivent dans son composant ; donne a
  l'arrivee, retire par tous les chemins de sortie (voyage de dimension, jet,
  menus, sacs, coffre de l'Ender, mort, deconnexion, lobby ferme), modele de Jak 3
  en main (1 m = 1 bloc en troisieme personne, 0,65 en premiere). Croix de Jak 3 sur
  les fleches, tir au clic gauche (`GunTriggerPayload`, redit toutes les 5 tiques,
  relachement perdu borne a 10 tiques). Quatre armes de base, chiffres de GOAL
  convertis (`GunSpec`) : Scatter Gun (appui, 22 tiques, 19 sondes de 15 blocs en
  3 tiques, une touche par cible), Blaster (appui avec attente de 2 tiques, 6,4
  tiques en moyenne par compteur, tir de 10 blocs/tique pendant 60 tiques), Vulcan
  Fury (canon tournant 800/600 degres/s2 jusqu'a 1200 degres/s, delai de 8 a 2
  tiques, rayon de 80 blocs, dispersion 1,1 degre ; rotation des cylindres deduite
  des tiques de gachette du composant), Peace Maker (charge au canon d'au moins 6
  tiques, eco rendue si interrompue, boule chercheuse de 5,4 blocs/tique, impact a
  30 tiques, 16 cibles dans 10 blocs, foudre toutes les 2 tiques). Regle des
  degats : 1 point de Jak = 4 PV (un grunt de Jak 3 a 5 points, un zombie 20 PV).
  Cibles : seulement les monstres de l'invasion ; ni joueur, ni habitant, ni
  explosion vanilla. Decor casse : Blaster 4 blocs dans 1,2, Vulcan le bloc touche,
  Scatter 6 par tir, Peace Maker 40 dans un rayon de 3. Reserves (rouge 100, jaune
  200, bleue 200, sombre 15, pleines a la reapparition) ; reserve vide : bascule
  jaune 1, rouge 1, bleu 1, sombre 1 (`target-gun.gc:585-631`), chargeur de la
  famille a l'echelle 0. Munitions d'eco (modeles gun-ammo, 10/5/10/1) aux 12
  points, de retour apres 30 s ; une lachee par monstre tue, couleur ponderee par
  la part manquante du tueur (regle ammo-random), 20 s de vie, retirees en
  paisible. HUD (`GunHud`) au-dessus des coeurs, masque en voiture. Particules :
  neuf types neufs (`tools/gun_particles.py`, planche `build/jak/gun/planche-tir.png`),
  sons de Minecraft. Banc : `EMERALDWEAPONS_AUTOTEST=armes`.

### Conditions de fin

- **Victoire** : le boss du sommet de l'Arc-en-ciel est tue.
- **Defaite** : la Maree Prismatique referme entierement la zone a la fin du temps.

---

## 3. Prologue — « La Nuit des Corrompus »

Apres le depart de la ville de Haven (voir 2, « Debut de partie »), tous les
joueurs arrivent **au meme endroit**, sur la place du village. Dans un monde
ancien sans ville, ils y apparaissent directement.

- Equipement de depart : **armure de fer complete + epee de fer + bouclier**,
  avec Protection I et Tranchant I. Rien de plus.

### 3.1 La Lame du Serment — le declencheur

**Mise en place automatique.** Aucune commande n'est necessaire. Au premier
chargement du monde, le mod cherche **le village d'Arcencium** (tag
`emeraldweapons:arcencium_village`, rayon 160 chunks) : le mode doit commencer
dans son propre decor. A defaut, il se rabat sur un village ordinaire (tag
`minecraft:village`, rayon 96 chunks), puis sur le point d'apparition.

Le village d'Arcencium apparait desormais dans **21 biomes** au lieu des quatre
taigas d'origine, ce qui garantit qu'il en existe un a portee dans presque tous
les mondes. Il rejoint aussi le tag vanilla des villages, si bien que les cartes
et boussoles d'exploration le trouvent comme n'importe quel autre.

Le mod y plante la lame, y fixe le point d'apparition, chasse les monstres
alentour et met le jour.

Chercher un village plutot qu'en improviser un : il existe forcement dans un
biome habitable, avec ses maisons et sa lumiere -- deux choses qu'on ne saurait
pas improviser aussi bien, et dont l'absence transforme le prologue en survie
dans le noir.

La lame est dessinee en **trois dimensions par un renderer dedie**, qui rend
l'objet lui-meme avec sa texture animee. Un modele de bloc ordinaire n'en
donnerait qu'une decalcomanie.

Au centre du village, **une epee de notre mode est plantee dans le sol**,
entouree de nombreux villageois. C'est l'appat : elle attire les joueurs vers
la place avant que quoi que ce soit ne commence.

**Tant que la lame n'est pas retiree, la partie n'a pas commence :**
- les joueurs **ne peuvent pas sortir du village** (barriere invisible ~40 blocs,
  le joueur est repousse avec un message),
- ils **ne peuvent pas casser de bloc** (`BlockEvent.BreakEvent` annule),
- aucun chronometre, aucune ancre, aucun monstre.

**Pendant le lobby de la ville, la lame refuse de venir**, meme si le regime a
deja ete fixe a la commande : il se vote au QG, et la tirer avant ouvrirait la
partie pendant que les joueurs attendent au bar.

**Retirer la lame declenche tout.** C'est une action volontaire, donc personne
ne peut rater l'annonce : un joueur qui rejoint en retard trouve la partie
encore en attente, ou deja lancee mais avec les autres au meme endroit.

**Les armes preteees.** Celui qui tire la lame porte l'epee ; chaque autre
defenseur recoit au hasard l'**Arc d'Arcencium** ou le **Sceptre d'Arcencium**,
L'arc porte **Infinite**, plutot qu'une reserve qui s'epuiserait au milieu du
siege ; quelques fleches l'accompagnent, l'enchantement en exigeant une en
poche. La composition d'equipe existe donc des le prologue, et chacun voit ce
que le mode reserve.

**Les golems de fer sont ecartes** le temps du siege, et rendus au village des
qu'il est tenu : ils abattaient les vagues a la place des joueurs, qui n'avaient
plus qu'a regarder.

Tout est repris a la fin du siege. Un marqueur distingue ces armes preteees de
celles qu'un joueur aurait fabriquees, qui ne doivent jamais etre effacees, et
leur infobulle annonce le pret pour que la reprise ne passe pas pour une perte.

**La lame elle-meme** : une Epee d'Emeraude ceremonielle, aux cristaux de
Fureur **eteints**. Elle montre des la premiere minute a quoi ressemble
l'equipement du mode, sans court-circuiter la progression.
- Seul **le joueur qui la retire** la porte.
- S'il meurt pendant le siege, elle tombe au sol et reste jouable : un autre
  peut la ramasser.
- **A la mort du dernier monstre, elle se dissout** en particules prismatiques
  -- et c'est de cette dissolution que naissent les trois faisceaux des ancres.
  La lame ceremonielle *devient* les trois ancres.

**Acte** : au retrait, toute l'equipe recoit un buff court **« le Serment vous
lie »** -- le moment est collectif, pas reserve au porteur.

**Acte** : si personne ne retire la lame, un **rappel a l'ecran apparait au bout
de 60 secondes**, puis se repete.

### 3.2 Le siege du village

**Difficulte.** Le prologue n'emploie QUE des monstres vanilla faibles -- zombie,
squelette, husk. Les factions du modpack sont taillees pour du jeu tres avance
et massacraient des defenseurs en armure de fer ; elles restent reservees aux
sieges d'ancre, comme le prevoyait deja le cahier.

Trois vagues de 3, 5 et 6, **mises a l'echelle du nombre de joueurs presents** :
une vague calibree pour quatre est infaisable en solo.

Le **Serment** (Force I, Resistance I, Regeneration I) est renouvele pendant TOUT
le siege, et non quarante secondes : c'est lui qui rend le village tenable.

L'equipement de depart est conserve apres la victoire -- le retirer punirait
d'avoir gagne. Seule la Lame du Serment se dissout.

**Condition de defaite : plus aucun villageois vivant.** Pas la mort d'un joueur,
qui reapparait et revient -- sa chute ne doit pas condamner l'equipe. Tant qu'un
villageois tient debout, la defense continue.

Si aucun joueur n'est present, le siege **se suspend** au lieu d'echouer.

Six villageois au minimum sont reposes avant chaque tentative, et le village est
repeuple apres un echec : sa condition de defaite etant justement leur absence,
sans repeuplement la mission serait perdue pour toujours.

- Le village est attaque. Les monstres **entrent dans le village** et attaquent
  joueurs et villageois.
- Les monstres sont **attaches au village** (rayon 26 blocs) et surtout ils y
  **convergent** : la laisse empeche de partir mais ne dit pas ou aller, et sans
  cela ils erraient dans tout le village.
  Trois moyens : un but de deplacement vers le point d'attache, en priorite
  faible pour qu'il cede des qu'une cible apparait ; la traque des villageois,
  eux-memes retenus au centre ; et la **luminescence**, qui les rend visibles a
  travers les murs -- le compteur de la barre correspond ainsi toujours a
  quelque chose qu'on peut trouver.
- **Compteur visible** : barre de boss segmentee, « CORROMPUS RESTANTS · N ».
- Message clair a l'ecran : defendre le village.

A la mort du dernier monstre :
1. Quelques secondes de calme.
2. **La Lame du Serment se dissout.**
3. Trois faisceaux de lumiere jaillissent a l'horizon, aux positions des ancres.
4. Titre plein ecran.
5. **Le chronometre apparait et demarre.** Il reste visible toute la partie.

---

## 4. Les ancres

### Cout et paliers

Le palier depend du **rang d'activation**, pas de l'ancre choisie. Il est verrouille
au moment ou le rituel demarre, sur la formule :

> palier = (nombre d'ancres deja actives) + (nombre de sieges deja en cours) + 1

| Palier | Cout | Siege |
|---|---|---|
| 1 | 8 lingots d'Arcencium | 3 vagues, ~2 min |
| 2 | 16 lingots | 4 vagues avec elites, ~3 min |
| 3 | 32 lingots | 5 vagues + mini-boss, ~4 min |

Cela couvre le cas multijoueur ou trois groupes lancent trois rituels en parallele :
ils affrontent les paliers 1, 2 et 3 dans l'ordre de depose de l'Arcencium.

### Echec

Si **tous les joueurs de la zone meurent** : l'ancre se desactive, **l'Arcencium est perdu**,
le compteur redescend. Une nouvelle tentative recalcule son palier au demarrage
(pas de punition qui s'empile).

> A regler a l'essai : la perte totale de l'Arcencium est peut-etre trop punitive.

### Recompense — « l'Echo de la Victoire »

Tous les joueurs ayant inflige des degats pendant le siege recoivent :
- une grosse dotation d'XP,
- un buff de **3 minutes** : Force, Regeneration, Vitesse, de niveau proportionnel au palier.

L'ancre devient un **point de reapparition**.

---

## 5. Les monstres

### Spawn classique

**Le systeme de spawn vanilla reste totalement intact.** Les factions n'apparaissent
que dans les sieges d'ancre et dans nos structures.

### Les six factions

Une faction est tiree au sort par ancre, **jamais deux fois la meme dans une partie**
(120 combinaisons). Chaque faction possede deja sa structure d'escouade.

| Faction | Mod | Composition |
|---|---|---|
| **La Cour Noyee** | Cataclysm | `deepling`, `deepling_angler` *(archer)*, `deepling_brute` *(garde)*, `deepling_priest` *(soigneur)*, `deepling_warlock` *(mage)*, `coral_golem` *(elite)* |
| **La Legion Draugr** | Cataclysm | `draugr`, `koboleton` *(archer)*, `elite_draugr`, `royal_draugr` *(elite)*, `kobolediator` *(elite)* |
| **Le Cercle Arcanique** | Iron's Spellbooks | `cultist`, `pyromancer`, `cryomancer`, `necromancer`, `priest` *(soigneur)*, `archevoker` *(elite)* |
| **Les Oublies** | Undergarden | `rotling`, `rotwalker`, `rotbeast`, `nargoyle` *(volant)*, `forgotten_guardian` *(elite)* |
| **La Horde Gobeline** | Twilight Forest | `kobold`, `blockchain_goblin`, `lower_goblin_knight`, `helmet_crab`, `armored_giant` *(elite)* |
| **Le Sculk** | Deeper Darker | `sculk_snapper`, `sculk_centipede`, `sculk_leech`, `stalker`, `shattered` *(elite)* |

Le Sculk est reserve a l'arene finale.

**Melange vanilla obligatoire** : squelettes en archers, evokers dans le Cercle,
pillards partout. Les factions doivent rester ancrees dans un Minecraft reconnaissable.

### Les elites, par role

| Role | Candidats |
|---|---|
| **Brise-ligne** | `ignited_berserker`, `netherite_ministrosity`, `armored_giant`, `minotaur`, `troll` |
| **Sentinelle** | `coral_golem`, `forgotten_guardian`, `ender_golem`, `citadel_keeper` |
| **Traqueur** | `the_prowler`, `stalker`, `endermaptera`, `nightfall_spider` |
| **Meneur** | `archevoker`, `royal_draugr`, `knight_phantom`, `deepling_warlock`, `death_tome` |

Le **Meneur** buffe ou soigne autour de lui : c'est la cible que designe le Repere d'Echo.

### Le boss final

**Un des trois, tire au hasard a chaque partie :**

- **Ignis** *(Cataclysm)* — titan de feu, plusieurs phases.
- **Ender Guardian** *(Cataclysm)* — teleportations, rayons, invocations. Theme celeste.
- **Twilight Lich** *(Twilight Forest)* — trois phases : bouclier reflechissant, sbires, corps-a-corps.

Le Warden est **ecarte** : concu pour qu'on le fuie, il s'enterre et tue en un coup.
Mauvais boss d'arene.

> Optionnel : reskin prismatique des trois boss via un pack de ressources livre avec le modpack.

---

## 6. La meteo *(implementee)*

**Globale** : elle touche toute la zone en meme temps. **Progressive** : le
tirage suit la phase -- Exploration {Brume, Aurore}, Montee +Nuit, Pression
tout, Assaut {Meteores, Dechirure, Orage} avec des pauses tres courtes (c'est
l'« orage permanent »). Jamais deux fois la meme de suite.

Regles communes, toutes implementees :
- **Preavis de 15 s** (titre + compte a rebours) avant toute meteo tiree au sort.
- Un abri en **materiaux du mod est toujours sur** : les meteores ne brisent
  jamais un bloc de notre espace de noms.
- Duree **2 a 4 minutes** ; toute agressive finie naturellement est suivie de
  **l'Embellie** (60-90 s), pendant laquelle aucune apparition naturelle de
  monstre (les sieges, en EVENT, continuent).
- Le **Filtre de Brume** immunise aux degats de toutes les meteos agressives ;
  la Surcharge de l'Orage lui reste acquise -- s'exposer aux frappes devient un
  style de jeu.

### Brume Prismatique *(douce)*
Brouillard dense a teinte derivante, vue reduite a ~56 blocs -- et la vue des
monstres reduite d'autant (portee de detection -70 %). La fenetre pour
traverser ou contourner sans se battre.

### Aurore *(douce)*
Rubans colores hauts dans le ciel. Les plantes prismatiques brillent aussi de
jour, et les **veines d'Arcencium proches scintillent et carillonnent** : sous
terre, c'est un detecteur. Le moment de descendre miner.

### Nuit d'Arcencium *(charniere, agressive)*
La nuit tombe en plein jour (horloge deplacee puis rendue), **pluie et
tonnerre**, et des **eclairs d'Arcencium** : de vrais eclairs, dont la couleur
annonce l'effet -- on apprend a lire le ciel.

| Couleur | A l'impact |
|---|---|
| **Rouge** | met le feu |
| **Bleu** | gele l'eau en glace, frigorifie et ralentit |
| **Jaune** | **onde electrique** au ras du sol (rayon 10), frappe monstres ET joueurs -- un eclair sur cinq au plus, jamais deux ondes a la fois |
| **Rose** | pose la **Marque Prismatique** |
| **Vert** | laisse une **cicatrice luisante**, minable 30 s -> arcencium brut |

Le repli naturel est la grotte -- mais c'est dehors que tombent les artefacts.

### Pluie de Meteores d'Arcencium *(agressive)*
Cercle d'avertissement ~3 s avant chaque impact. Les impacts blessent, brisent
les blocs fragiles vanilla, **livrent de l'arcencium brut** et percent parfois
jusqu'aux grottes -- un raccourci vers le minage.

### Dechirure Prismatique *(agressive -- remplace la tornade)*
Le lieu se defait, en trois symptomes qui se justifient l'un l'autre :
- **l'apesanteur** : gravite -65 % pour tout le monde, bonds de cinq blocs,
  chutes amorties pendant la tempete ;
- **les eclats en suspension** : des grappes d'arcancium flottent a 12-20
  blocs du sol, atteignables SEULEMENT pendant l'apesanteur -- c'est ce qui la
  justifie ; les eclats non cueillis retombent a la fin ;
- **les failles** : y entrer depose pres d'une **ancre non tenue** (a defaut,
  un point lointain). On sait qu'on arrive quelque part d'utile, pas lequel,
  ni avec qui.
Le danger : tout s'arrete d'un coup. Etre en l'air a cet instant coute cher.

### Orage Prismatique *(agressive)*
Frappes annoncees par une pulsation au sol (~2,5 s), 10 degats dans un rayon
de 3,5 -- et la **Surcharge** (Force II, Vitesse II, 30 s) a tout joueur dans le
rayon. La seule meteo ou l'on cherche a etre touche.

### La Maree Prismatique *(implementee)*
A partir de la **36e minute**, le rayon vivable descend de **750 a 120 blocs**
(60e minute), centre sur le village. Dehors on **survit, mais mal** : une
corrosion magique graduee par la profondeur (~1 coeur pres du bord, jusqu'a 4
loin dedans, toutes les 2 s) et la Faiblesse. Sortir de deux blocs reste
anodin ; s'enfoncer de deux cents devient une expedition. Les **Jambieres de
Maree** annulent tout. Barre de boss violette avec le rayon courant, mur de
brume prismatique visible pres du bord.

### Commandes d'essai
`/arcencium weather <brume|aurore|nuit|meteores|dechirure|orage|embellie> [secondes]`,
`/arcencium weather stop`, `/arcencium skip <minutes>` (avance l'horloge :
phases et Maree).

### Destruction de decor
Les meteores appliquent la regle de resistance : blocs vanilla fragiles
destructibles, **materiaux du mod intouchables**.

---

## 6 bis. L'ambiance des meteos *(implementee)*

Le premier essai a rate sur un point unique : on voyait qu'il se passait
quelque chose, on ne le RESSENTAIT pas. Trois regles en sont sorties, valables
pour toute meteo qu'on ajoutera ensuite.

**Une tempete peuple le monde.** Les apparitions naturelles sont plafonnees par
la lumiere et par le nombre de mobs deja charges : sans pression propre, une
tempete ne change rien a ce qu'on croise, et « au final c'est une nuit
normale ». Chaque agressive pose donc la sienne, par apparition d'EVENEMENT
(qui echappe aux regles de lumiere), plafonnee a douze par joueur, au palier de
la phase. Ces monstres portent une etiquette : ce sont eux qui paient.

**Un coup doit toucher le joueur, pas le decor.** Eclat d'ecran et secousse de
camera, avec une force qui decroit sur la distance -- ce qui suffit a situer
l'evenement sans rien afficher. Un eclair a vingt blocs lave l'ecran, le meme a
soixante n'est qu'un frisson.

**Chaque meteo doit avoir sa couleur d'air.** Brouillard et particules propres a
chacune, y compris pour celles qui n'en avaient pas.

| Meteo | Brouillard | Ambiance |
|---|---|---|
| Brume | pastel derivant, 6-56 | motes de prisme |
| Aurore | aucun, volontairement | rubans de GEOMETRIE (voir plus bas) |
| Nuit | bleu nuit, 96 | pluie prismatique, eclairs, eclats a l'horizon |
| Meteores | cendre chaude, 180 | braises qui montent, cendre qui descend |
| Dechirure | violet, 140 | tout monte : poussiere, eclats, bourdonnement |
| Orage | pourpre, 84 | etincelles, souffle grave, tremblement de fond |

**Le repere de RenderLevelStageEvent est relatif a la CAMERA.** Un sommet en
(x, y, z) atterrit a (camX + x, camY + y, camZ + z). Y passer des coordonnees du
monde dessinait l'aurore a peu pres au DOUBLE de la position du joueur -- des
centaines de blocs plus loin, et a l'altitude 62 plutot qu'au-dessus de lui. Il
n'en restait qu'un lisere lointain, ce qui ressemblait a un probleme d'echelle
alors que c'etait un probleme de place. A retenir pour tout rendu a venir.

**L'Aurore est en geometrie, pas en particules.** Une premiere version en posait
trois par tick dans un volume de quatre-vingts blocs de cote, soit une pour
mille metres cubes : invisible par construction. Et meme en multipliant, des
points epars ne font pas un rideau. Neuf rideaux continus sont donc dessines en
melange additif, lumineux en bas et evanescents en haut. C'est le seul effet du
mode qui ne soit pas fait de particules, et c'est voulu.

Ils sont EVENTES, pas paralleles : paralleles, on tombait selon l'orientation
soit sur un ciel raye, soit sur une seule ligne vue dans l'axe. Et l'Aurore
teinte l'air d'un indigo leger -- sans quoi un melange additif se noie dans un
ciel de plein jour -- avec une lueur qui monte du sol et un carillon de fond,
pour qu'elle se remarque meme en regardant ses pieds.

**La pluie de la Nuit est VRAIMENT coloree.** Le moteur la dessine en blanc pur
sans point d'entree pour la teinter : la seule facon d'y arriver est de fournir
notre propre texture, ce qui vaut alors pour toute pluie du monde. Acceptable
parce que le mode COUPE le cycle meteo vanilla a la mise en place -- il ne pleut
plus que quand la Nuit le decide. Ce choix vaut aussi par lui-meme : une averse
tiree par le jeu pendant une Aurore brouillait une meteo qu'on venait
d'annoncer.

**Les eclats de la Dechirure sont a quatre-huit blocs, pas douze-vingt.** Un
bond en apesanteur culmine vers quatre blocs : au-dela, la recompense etait
decorative. La gravite descend a -78 % pour tenir la promesse des « bonds de
cinq blocs », et chaque eclat se signale par un halo et une colonne jusqu'au
sol.

## 6 ter. Apotheosis : paliers et butin *(implemente)*

Apotheosis se joue sur des heures et son pack de quetes ouvre ses paliers un a
un ; une partie en dure une. Tout est donc deverrouille a la main.

**Les paliers de monde.** C'est LE systeme de progression du mod, et il gouverne
l'apparition des Envahisseurs -- ces « boss » qui sont des monstres ordinaires
nommes, rares et equipes. Au palier de depart, Haven, leur chance vaut ZERO :
c'est pourquoi on n'en voyait aucun. Ils s'ouvrent maintenant au rythme des
phases (Frontier des l'Exploration, Pinnacle a l'Assaut) par leurs avancements,
qui sont du vanilla et ne demandent aucune dependance.

**Rien a activer.** Le palier ACTIF vit dans un attachement d'Apotheosis :
accorder l'avancement ouvre la porte mais laisse un CTRL+T que le mode ne doit
pas exiger. Apotheosis est donc une dependance de COMPILATION (`compileOnly`,
prise dans `run/mods`, jamais embarquee dans le jar), et le mode ecrit le
palier lui-meme par `WorldTier.setTier` -- qui pose l'attachement, previent le
client et remplace les augments du palier precedent.

Les avancements restent accordes en plus : sans eux, l'ecran de selection
d'Apotheosis afficherait comme verrouille le palier ou le joueur se trouve
deja. Et le palier ne DESCEND jamais : un joueur qui en a active un plus haut
de lui-meme le garde.

Toutes les citations de classes d'Apotheosis vivent dans
`com.emerald.compat.ApotheosisTiers`, et l'appelant verifie `ModList` avant d'y
toucher : tant qu'il n'y touche pas, la classe n'est pas chargee, et l'absence
du mod ne coute rien.

**Nos propres regles d'apparition** relevent la chance a tous les paliers, Haven
compris, pour qu'il en sorte des le debut ; le delai entre deux Envahisseurs
passe de trois minutes a trente secondes.

**La Chance** monte de deux a dix points selon la phase : c'est le levier
documente pour la rarete du butin.

**Les materiaux** tombent des monstres de tempete (un sur quatre) et de ceux de
la Maree (un sur deux), a une rarete centree sur la phase. Les sigils et vials
suivent, plus rarement. Sans quoi le systeme resterait un decor qu'on n'a jamais
les moyens d'utiliser.

## 6 quater. La Maree est habitee *(implementee)*

Une zone qui se contente de faire mal se contourne : on n'y va pas, et elle ne
raconte rien. Hors du rayon vivable apparaissent donc des monstres du dernier
palier, et de loin en loin (une fois sur quatorze) un **seigneur de passage**,
annonce a cent blocs a la ronde.

Ce ne sont **pas** les trois boss de fin : Ignis, l'Ender Guardian et le Liche
du Crepuscule restent pour le sommet de l'Arc-en-ciel, et les voir avant leur
heure userait l'evenement. Les seigneurs sont pris chez Cataclysm --
Monstruosite de netherite, Harbinger, Coralssus, Maledictus, Remnant ancien,
Prowler, Wadjet -- avec repli sur le Ravageur si le mod manque.

C'est aussi le seul endroit ou les materiaux rares tombent le mieux : la Maree
devient un endroit ou l'on ENTRE, pas seulement une zone qu'on subit.

## 7. Les artefacts

### 7.1 Notre systeme — un artefact par emplacement

**Convention de nommage** : uniquement des objets et des mecanismes. Rien qui
evoque un etre vivant, une benediction, une malediction ou une divinite. Un
artefact est une piece qu'on sertit, pas une faveur qu'on recoit.

**Six emplacements** : casque, plastron, jambieres, bottes, epee, arc.
Quatre artefacts possibles par emplacement, tous a effet **comportemental**
(pas de simples bonus de statistiques : c'est ce qui nous distingue des gemmes d'Apotheosis).

**Casque, la perception**
- **Lentille du Prisme** : voit ancres, coffres et artefacts a travers les murs, a 40 blocs.
- **Filtre de Brume** : immunise aux degats des meteos agressives.
- **Repere d'Echo** : voir 7.2.
- **Lentille d'Aurore** : vision nocturne, monstres luisants dans le noir.

**Plastron, la survie**
- **Plaque de Gangue** : le coup fatal laisse a 1 PV (recharge 3 min).
- **Coque Prismatique** : absorbe les degats, libere une onde de choc une fois pleine.
- **Reservoir de Prisme** : regeneration lente permanente, doublee hors combat.
- **Plastron de Resonance** : +5 % de degats par coup recu, jusqu'a +50 %.

**Jambieres, le controle**
- **Lest de Gangue** : immunite au recul, insensible a la tornade.
- **Jambieres de Maree** : la Maree Prismatique ne ronge plus, permet de rester dans la zone qui se ferme.
- **Champ de Cristal** : ralentit les ennemis a moins de 4 blocs.
- **Renfort de Siege** : +40 % d'armure pendant un siege d'ancre.

**Bottes, le deplacement**
- **Semelle de Prisme** : vitesse +20 %.
- **Bottes d'Eclair** : double saut.
- **Semelle Vaporeuse** : marche sur l'eau et la lave.
- **Bottes de Retour** : teleportation a l'ancre active la plus proche (recharge 2 min).

**Epee, le corps-a-corps**
- **Regulateur de Lame** : la Fureur Cristalline monte deux fois plus vite.
- **Lame de Chaine** : les coups touchent aussi les ennemis adjacents.
- **Drain de Cristal** : 15 % de vol de vie.
- **Eclat Final** : tuer un ennemi declenche une explosion prismatique.

**Arc, la distance**
- **Tension Rapide** : charge complete en deux fois moins de temps.
- **Fleche Fourchue** : le tir a pleine tension part en trois fleches.
- **Marque Prolongee** : la Marque Prismatique dure trois fois plus longtemps.
- **Fleche Tracante** : les fleches inflechissent leur course vers la cible.

**Glaive, la fureur**

Les quatre repondent aux quatre systemes de l'arme -- la Rage, la Ruee, la
Curee, l'immobilisation -- de sorte qu'aucun ne fasse doublon et que le choix
soit un choix de style et non de puissance.

- **Cran d'Arret** : la Rage ne retombe plus d'un coup, elle perd un cran a la
  fois. Change la NATURE de la retombee et non sa vitesse : le meme budget de
  temps, depense autrement -- de quoi contourner un mur ou changer de cible
  sans repartir de zero.
- **Ruee en Chaine** : un second bond qui touche en ouvre encore un autre,
  **jusqu'a trois**. Le plafond n'est pas une precaution mais la condition pour
  que l'artefact reste un artefact : sans lui, un troupeau de zombies devient
  un moteur de deplacement infini et l'arme n'est plus un corps-a-corps.
- **Onde de Curee** : la Curee porte 1,7 fois plus loin et rend deux fois plus
  de vie. Portee ET plafond montent ensemble a dessein -- elargir seulement le
  cercle serait un gain de degats deguise.
- **Etau de Gangue** : l'immobilisation de la Ruee gagne les ennemis a quatre
  blocs de la cible. Reponse a la seule facon de mourir avec cette arme : etre
  encercle au moment ou l'on bondit.

> Les tables de butin des sanctuaires **lisent desormais l'enumeration Java**
> (`tools/sanctuary_loot.py`). La liste y etait recopiee a la main et avait
> deja pris du retard -- une recompense qui n'existe que dans l'onglet creatif
> n'est pas une recompense.

### 7.2 Le Repere d'Echo (regle particuliere)

- **Actif uniquement pendant les sieges d'ancre.**
- **Une fois par siege** (equivaut au cooldown de 15 min evoque, mais lisible sans minuteur invisible).
- Au debut du siege, il **designe un elite** parmi les assaillants (un Meneur).
- Le tuer avant la fin de la vague donne **un artefact garanti**, beaucoup d'XP,
  et un **buff pour toute l'equipe**. Le laisser filer ne donne rien.

### 7.3 Sertissage

- Se fait a **l'Etabli de Sertissage** (section 8.4).
- **Amovible, mais l'artefact retire est detruit.** *(recommandation, a confirmer)*

### 7.4 Les artefacts du modpack

**Artifacts** (49 objets) et **Relics** (30 objets) sont des accessoires Curios :
ils occupent des emplacements **separes** des notres et s'y ajoutent.

- **On garde tout, y compris les objets comiques** (decision utilisateur).
- Relics monte de niveau a l'usage, avec un arbre de capacites : excellente courbe
  de progression pour une partie de 45 minutes.

Un personnage complet = **6 sertissages + accessoires Curios**.

---

## 8. Equipement et fabrication

### 8.1 A creer

| Objet | Etat |
|---|---|
| Epee d'Emeraude | **existe** |
| Arcencium Bow | **existe** |
| **Heaume d'Arcencium** (armure 3) | **fait** |
| **Plastron d'Arcencium** (armure 9) | **fait** |
| **Jambieres d'Arcencium** (armure 7) | **fait** |
| **Greves d'Arcencium** (armure 3) | **fait** |

Statistiques **legerement au-dessus de la netherite**, sur tous les tableaux :
protection 22 contre 20, tenacite 3,5 contre 3,0, resistance au recul 0,15
contre 0,10, durabilite facteur 45 contre 37, enchantement 22 contre 15.
| **Sceptre d'Arcencium** | **fait**, voir 8.3 |
| **Coffre d'Arcencium** simple + double | **fait** |
| **Etabli de Sertissage** | **fait** |
| **Lame du Serment** (ceremonielle, voir 3.1) | a faire |

**Bonus de set complet, « Resonance Prismatique »** : la Fureur Cristalline ne
retombe plus a zero quand elle expire, elle redescend d'un cran.

### 8.2 Derives de l'Arbre de Prisme

Aucune piece d'Arcencium n'est fabricable sans passer par l'arbre.

- **Branche de Prisme** : le manche. Epee, arc, sceptre.
- **Fibre de Prisme** : la doublure. Casque, plastron, jambieres, bottes.

### 8.3 Le Sceptre d'Arcencium

Troisieme piece de la triade : l'epee est la **Fureur**, l'arc la **Tension**,
le sceptre la **Concorde**.

**Design** : reprend l'epee a la lettre. Hampe sombre, couronne doree ailee
reprenant la garde, cristal prismatique en levitation dans la couronne.
Les cinq cristaux de Fureur deviennent un **anneau de cinq eclats** autour de la
couronne, qui **s'allument un par un pour afficher le rechargement**
(le cooldown se lit sur l'objet, sans interface).

**Clic gauche** : trait prismatique lent.
- 2,5 degats sur un ennemi (epee ~7, arc jusqu'a 6). **Volontairement plus faible.**
- 1 coeur rendu a un allie touche.
- Anti-abus : un meme allie ne peut etre soigne qu'une fois toutes les **1,5 s**.

**Clic droit, l'Onde de Concorde** (rayon 8, recharge 25 s)
- Repousse les monstres.
- Allies : **Regeneration II 8 s** et **+8 % d'armure 15 s**.

### 8.4 L'Etabli de Sertissage

**Seul moyen d'installer un artefact dans une piece d'equipement.**
Fabrique en **Planches Cristallisees + Arcencium**.

C'est la piece qui verrouille la complementarite : les artefacts arraches a la
tempete ne servent a rien sans avoir abattu des Arbres de Prisme.

---

## 9. Economie

### 9.1 Les trois activites complementaires

| Source | Donne | Ne donne pas |
|---|---|---|
| **Grottes** | l'**Arcencium**, monnaie des ancres | aucun artefact |
| **Tempetes** | les **artefacts**, l'equipement enchante | pas d'Arcencium en quantite |
| **Bois** | l'**Etabli de Sertissage** | rien de combattif |

Liens secondaires du bois : les abris (les meteos rendent le bati utile), et les
**Arbres de Prisme qui ne poussent pas partout** (bosquets, pres des villages).

### 9.2 Ou trouver l'Arcencium

| Source | Rendement | Cout |
|---|---|---|
| Filons en grotte | 1-3 lingots / veine | pioche en diamant, exploration. Sur mais lent. |
| Cathedrale, dernier etage | 3-8 lingots + equipement enchante | monter 250 blocs. Dangereux, tres rentable. |
| Crateres de meteorites | 1-2 fragments | sortir sous la tempete. |
| Vaisseau, coffres au tresor | 3-7 lingots | le trouver et y monter. |

**A faire : reduire la frequence de generation du minerai** (actuellement 4 veines/chunk, trop genereux).

### 9.3 Butin en tempete

Un monstre lache un artefact **si et seulement si** :
1. une meteo agressive est active, **et**
2. il meurt **a ciel ouvert** : verification `level.canSeeSky(pos)`, le meme test
   que la pluie vanilla. Sous un arbre, sous un toit, en grotte : rien.

| Ancres actives | Artefact | Equipement enchante | Niveau du butin |
|---|---|---|---|
| 0 | 4 % | 10 % | fer, ench. I |
| 1 | 8 % | 15 % | fer/diamant, ench. I-II |
| 2 | 14 % | 20 % | diamant, ench. II-III |
| 3 | 22 % | 25 % | diamant/arcencium, ench. III-IV |

Les **elites lachent toujours** : 40 % artefact, 60 % equipement.

Le niveau de l'equipement est fourni par les **affixes d'Apotheosis**, branches sur
le nombre d'ancres activees. Rien a ecrire.

### 9.4 Experience

- **x3** sur tous les gains d'XP dans le mode.
- **x5** sur les monstres tues sous une tempete, a ciel ouvert.
- Le minerai d'Arcencium en donne davantage.
- Grosse dotation a chaque siege reussi (l'Echo de la Victoire).

Les **couts d'enchantement ne sont pas touches** : l'acceleration de l'XP suffit,
et ne casse pas la compatibilite avec le modpack.

---

## 10. Le vaisseau, la Racine de Prisme

Probleme : le vaisseau flotte dans le ciel, inatteignable, et hors budget-temps.

**Solution retenue (option A)** : le vaisseau est retenu au sol par une **immense
racine de cristal** descendant jusqu'a la terre.
- Visible de tres loin : donne une raison de lever les yeux des la premiere minute.
- **Escaladable** (~1 a 2 min de montee).
- **Gardee a sa base.**

**Recompense** pour qu'il vaille le detour : un **artefact garanti** plus une reserve
d'Arcencium suffisante pour **payer une ancre entiere**. C'est un troisieme chemin,
un raccourci risque qui court-circuite le minage.

---

## 11. L'interface

Exigence explicite de l'utilisateur : « une interface un minimum travaillee qui ne
soit pas tres moche ».

| Element | Rendu |
|---|---|
| **Chronometre** | Haut a GAUCHE (le centre est pris par Jade, les barres de boss et les titres), cadre prismatique dessine a la main, nom de la phase en dessous. Couleur du vert au rouge a mesure que le temps s'epuise. Visible toute la partie. |
| **Compteur de monstres** | Barre de boss segmentee (natif, fourni par Gateways). |
| **Maree Prismatique** | Barre de boss. |
| **Annonces majeures** | Titres plein ecran natifs. |
| **Les trois ancres** | En permanence sous le chronometre : distance et direction cardinale, vertes une fois tenues. Un titre passe, une position doit rester consultable. |

Maquette du chronometre a produire **avant** de coder l'interface.

---

## 12. Les mods tiers utilises

| Mod | Role dans notre mode |
|---|---|
| **Gateways to Eternity** | **Le moteur des sieges.** Vagues, composition, modificateurs d'attributs par vague, recompenses, temps limite, barre de boss avec compteur, laisse anti-fuite. Entierement pilotable en JSON. |
| **Apotheosis** | Les **affixes** : equipement a prefixes aleatoires, six rangs de rarete. Branche sur le nombre d'ancres. |
| **Apothic Spawners** | Peuplement de la cathedrale (plus tard). |
| **Lootr** | Coffres a contenu **par joueur**. Supprime la course au coffre en multijoueur. |
| **Artifacts** + **Relics** | 79 accessoires Curios, en plus de nos sertissages. |
| **Cataclysm, Iron's Spellbooks, Undergarden, Twilight Forest, Deeper Darker** | Les six factions et les elites. |
| **Waystones, JourneyMap** | Confort. Deja presents dans l'instance. |
| **Curios** | API des emplacements d'accessoires. |

### Le modpack dans l'environnement de developpement

`tools/dev_mods.py` copie des mods du modpack vers `run/mods/` en resolvant leurs
dependances transitivement -- un jar seul refuse de demarrer si l'une manque.

```
python tools/dev_mods.py gateways apotheosis cataclysm irons_spellbooks curios jade
```

Regle de travail : **quand le projet a besoin d'une fonctionnalite, on prend ce
qui existe dans le modpack plutot que d'ecrire une alternative maison.**

Deja installes : Gateways, Apotheosis (+ Attributes, Enchanting, Spawners),
Cataclysm (+ LionfishAPI), Iron's Spellbooks, Curios, GeckoLib, Placebo, Jade,
Tombstone, JourneyMap, Waystones, Balm.

### Le shader du mode

Le mode se joue avec un shader realiste : **Complementary Unbound r5.5.1 +
Euphoria Patches 1.6.4**, pris dans l'instance ATM10 du joueur (c'etait deja
son choix dans son profil principal). Eau realiste, rayons de lumiere,
ombres et eclairage physiques, et surtout la meilleure compatibilite moddee
de sa categorie -- ce qui compte pour un mod qui dessine ses propres
geometries et ses propres brumes. Photon v1.1 (plus lourd, plus strict) reste
l'alternative si l'on veut plus de realisme brut.

Fichiers en place dans l'environnement de dev : `run/shaderpacks/` (le zip de
base et le dossier patche), `run/config/iris.properties` (`enableShaders=true`,
`shaderPack=ComplementaryUnbound_r5.5.1 + EuphoriaPatches_1.6.4`). Dans le
pack livrable, les memes fichiers vont dans `overrides/`.

**Ce que le lancement a appris** : Iris 1.8.8 NeoForge declare Embeddium
incompatible (toutes versions) et **exige Sodium 0.6 pour NeoForge au
demarrage** (`NoClassDefFoundError: net.caffeinemc.mods.sodium...`), bien que
son descripteur ne le declare pas. Sodium NeoForge n'etait nulle part sur la
machine : `sodium-neoforge-0.6.13+mc1.21.1.jar` a ete telecharge depuis
Modrinth avec l'accord du joueur, empreinte SHA-512 verifiee contre celle de
l'API. `run/mods` contient donc Sodium 0.6.13, Iris 1.8.8 et Euphoria
Patcher 1.6.4. Pour le pack livrable base sur ATM10, cela veut dire **Sodium
a la place d'Embeddium** -- a verifier que rien du pack n'exige Embeddium.

### Verifier un lancement sans casser la session du joueur

`runClientWorld` (build.gradle) entre directement dans la sauvegarde `test`
(`--quickPlaySingleplayer`), ce qui force le pack de shaders a compiler ses
programmes -- l'ecran-titre ne le fait pas. Le script de verification qui
l'accompagne obeit a trois regles apprises a la dure :

1. **S'il existe deja une fenetre Minecraft, il ne lance rien.** Le joueur
   teste souvent depuis le meme dossier `run/` au moment ou l'on travaille ;
   un premier script a ferme sa session en pleine Nuit d'Arcencium.
2. **Il ne supprime pas `latest.log`** (le jeu le fait tourner lui-meme) et ne
   croit une ligne du journal que si son heure est posterieure au lancement.
3. **Il ne ferme que son propre arbre de processus** (`taskkill /PID /T`),
   jamais une fenetre par son titre.

**A verifier avec le shader actif** : nos brumes par meteo passent par
`ViewportEvent.ComputeFogColor` / `RenderFog`, que les packs de shaders
recalculent a leur maniere ; et nos geometries en `lightning` / `debugQuads`
(aurore, failles, arcs, fissures) prennent le programme que le pack leur
attribue. Ce qui serait perdu se voit en jeu, pas dans le code.

**Tombstone** change la penalite de mort pour le mieux : une tombe avec une cle
plutot que des objets au sol, qui disparaissent au bout de cinq minutes -- fatal
sur une partie de 45 minutes.

**Apotheosis fait deja les escouades** : ses `apothic_elites` acceptent des
`supporting_entities`, soit un meneur avec ses gardes -- exactement la structure
prevue en 5.2, et c'est ce meneur que designera le Repere d'Echo. Ses
`apothic_invaders` fourniront les elites a equipement et butin dedies.

### Dependances souples

Verifier au demarrage quelles entites existent reellement
(`BuiltInRegistries.ENTITY_TYPE.containsKey`). Les factions absentes sont retirees
du tirage, avec un **repli vanilla** (pillards, squelettes, evokers) si aucune n'est
disponible. Le mod reste jouable seul et devient meilleur dans le modpack.

---

## 13. Le modpack livrable

Objectif : un pack importable dans CurseForge contenant tous les mods necessaires.

L'instance `All the Mods 10 - CUSTOM` contient un `minecraftinstance.json` avec les
**446 identifiants projet/fichier CurseForge**, ce qui permet de generer un
`manifest.json` valide automatiquement.

```
EmeraldWeapons-Pack.zip
├── manifest.json        mods references par ID CurseForge
├── modlist.html
└── overrides/
    ├── mods/            notre jar (absent de CurseForge)
    ├── config/          reglages Gateways, Apotheosis, Lootr...
    ├── defaultconfigs/
    ├── resourcepacks/   reskin prismatique des boss (optionnel)
    ├── shaderpacks/     Complementary Unbound + Euphoria Patches
    └── config/iris.properties
```

Import via *Creer un profil personnalise → Importer*.

### 13.1 `tools/export_modpack.py` *(ecrit, verifie)*

```
python tools/export_modpack.py            # pack complet
python tools/export_modpack.py --slim     # sans kubejs/assets, ~145 Mo de moins
```

Il lit le `minecraftinstance.json` de l'instance CUSTOM -- **on n'invente aucun
identifiant**, on prend ceux que CurseForge tient a jour -- et separe les mods
en deux : ceux que CurseForge sait retrouver seul (439, nommes dans le
manifeste) et ceux qui n'y sont pas (8, embarques dans `overrides/mods`) :
Distant Horizons 2.4.5, Better Combat, CC:Tweaked, EMF, ETF, Not Enough
Animations, playerAnimator, et **notre jar**, pris dans `build/libs` pour que
le pack porte toujours la derniere compilation.

Les overrides emportent `config` (donc la config DH reglee et `iris.properties`),
`defaultconfigs`, `kubejs`, `resourcepacks` (Fresh Animations), `datapacks`,
`options.txt` (donc les touches de tri corrigees) et **le seul shader retenu**,
Complementary Unbound + Euphoria Patches. Jamais les sauvegardes, les journaux
ni les captures. Le manifeste annonce `recommendedRam: 16384`.

Mesure : 439 mods references, 8 embarques, 80 Mo d'overrides, **65 Mo** de zip
en `--slim`. Sortie dans `dist/`, ignore par git (refabricable).

### 13.2 L'image du profil

Prompt dans `tools/prompts/image_du_mode.md` : paysage voxel, **aucun etre
vivant**, une pyramide a degres coiffee d'une ancre prismatique, l'Arc-en-ciel
derriere, le mur de brume au loin. Le fichier se depose en `tools/pack/icon.png`
(1024x1024) ; l'export le place a la racine du zip. CurseForge ne lit pas
l'icone d'un pack importe : elle se regle a la main sur le profil.

---

## 14. Ordre d'implementation

### Etape 1 — Les fondations *(faite)*

L'armure est **derivee de la netherite vanilla** : noircie, puis gravee d'un
reseau de fissures ramifiees qui brillent en arc-en-ciel. Les icones
d'inventaire s'animent par .mcmeta (12 images) ; l'armure PORTEE s'anime via un
calque de rendu maison (`ArcenciumArmorLayer`), les calques d'armure ne passant
pas par un atlas. Genere par `tools/armor_textures.py`.

- [x] **Branche de Prisme** et **Fibre de Prisme** (items + recettes + textures)
- [x] **Armure d'Arcencium** : 4 pieces, materiau d'armure, textures d'objet, texture de calque porte
- [x] Recettes des 4 pieces (Arcencium + Fibre)
- [x] **Bonus de set « Resonance Prismatique »**
- [x] Ajouter Branche/Fibre aux recettes existantes de l'epee et de l'arc
- [x] Onglet creatif, tags, datagen, langue FR/EN

### Etape 2 — Le Sceptre d'Arcencium *(faite)*

Variante **S2** (couronne ouverte). Clic gauche : trait prismatique (2,5 degats,
ou 1 coeur rendu a un allie, plafonne a un soin par allie et par 1,5 s).
Clic droit : Onde de Concorde. Les cinq eclats du bandeau affichent le
rechargement via le predicat de modele `emeraldweapons:charge`.

- [x] Maquette de la texture **a valider avant le code**
- [x] Projectile prismatique (degats 2,5 / soin 1 coeur, cooldown 1,5 s par allie)
- [x] Onde de Concorde (rayon 8, repousse, Regeneration II 8 s, +8 % armure 15 s, recharge 25 s)
- [x] Anneau de 5 eclats qui s'allument selon le rechargement
- [x] Recette (Arcencium + Branche de Prisme)

### Etape 3 — Le coffre et l'etabli

Le coffre est pose. Sa texture vient de la planche de matiere plaquee sur le
gabarit vanilla (`tools/chest_textures.py`), loquet dore conserve pour qu'il
reste lisible. `Sheets.chooseMaterial` ne connaissant que les coffres vanilla
et n'etant pas surchargeable, `ArcenciumChestRenderer` reprend le rendu de
ChestRenderer avec nos materiaux. Aucun fichier d'atlas n'a ete necessaire :
la source du sheet vanilla balaie `entity/chest` de tous les namespaces.

- [x] **Coffre d'Arcencium** simple et double : modele, block entity, texture
- [x] **Etabli de Sertissage** : bloc, interface, logique de sertissage/retrait

### Etape 4 — Le systeme d'artefacts

Les 24 artefacts existent et fonctionnent. Un SEUL objet les porte tous :
l'artefact est un composant de donnees et le modele choisit sa texture par le
predicat `emeraldweapons:variant`. Chaque texture part d'une silhouette vanilla
noircie, teintee et sertie d'or.

Deux artefacts restent inertes tant que le mode de jeu n'existe pas :
**Filtre de Brume** (pas de meteo) et **Jambieres de Maree** (pas de Maree).
Deux autres ont une version generale en attendant : **Renfort de Siege** se
declenche des que trois ennemis pressent le porteur, et **Bottes de Retour**
vise le point de reapparition -- qui SERA l'ancre, celles-ci faisant office de
points de reapparition dans le mode.

Le sertissage n'accepte que notre equipement : armure d'Arcencium, Epee
d'Emeraude, Arc et Sceptre. Aucun equipement vanilla ni d'un autre mod.

- [x] Composant de donnees « artefact serti » sur l'equipement
- [x] Les 24 artefacts, par emplacement
- [ ] Regle particuliere du Diademe d'Echo
- [ ] Tables de butin (coffres + tempete)

### Etape 5 — La boucle de jeu minimale *(en cours)*

L'ossature est posee : `GameState` (SavedData attachee au surmonde, donc une
partie survit a un arret du serveur), `GamePhase` avec ses cinq paliers, un
diffuseur d'etat une fois par seconde, le chronometre a l'ecran, et la commande
`/arcencium start|stop|status` pour eprouver la boucle sans rejouer le prologue.

Le temps est compte en **ticks de monde** et non en horloge reelle : la partie
se fige avec le serveur au lieu d'expirer pendant qu'il est eteint.

- [ ] Preregle de monde « Arcencium », bordure a 750
- [x] **Lame du Serment** plantee au centre, villageois autour
- [x] Confinement avant declenchement (sortie bloquee, minage bloque)
- [x] Retrait de la lame = declencheur de partie
- [x] Buff d'equipe « le Serment vous lie » au retrait
- [x] Rappel a l'ecran apres 60 s sans retrait
- [x] Dissolution de la lame a la fin du siege -> apparition des ancres
- [x] Prologue au village (Gateways)
- [x] Les 3 ancres : placement, faisceau, rituel, palier par rang d'activation
- [x] Sieges via Gateways, 6 factions tirees au sort
- [x] Ancres comme points de reapparition
- [x] Maree Prismatique
- [ ] Arc-en-ciel, arene, boss tire parmi les 3
- [ ] Conditions de victoire et de defaite
- [x] Interface : chronometre (titres et barres a venir)

### Etape 6 — Meteo et economie

- [x] Les 6 meteos, globales, avec progression par ancres
- [x] Preavis de 15 s, Embellie, abris surs
- [x] Resistance des materiaux a la destruction
- [ ] Butin de tempete (`canSeeSky`), multiplicateurs d'XP
- [ ] Reduction de la frequence du minerai d'Arcencium

### Etape 7 — Structures et finitions

- [ ] Racine de Prisme sous le vaisseau + tresor
- [ ] Villages hostiles (pillards vanilla + villageois corrompus)
- [ ] Peuplement de la cathedrale (Apothic Spawners)
- [ ] `tools/export_modpack.py` et le pack CurseForge

---

## 14 ter. Le Sanctuaire d'Ancre *(bati, pas encore branche)*

Reponse au probleme du 14 bis. L'ancre est au sommet d'une pyramide de six
gradins, dans une place forte batie en blocs du mode :

- **muraille** 67 x 67, epaisse de 2, haute de 8, chemin de ronde a 6, merlons
  un bloc sur deux, meurtrieres vitrees tous les six blocs, deux rampes
  d'acces ;
- **quatre tours d'angle** octogonales et creuses, hautes de 13 -- octogonales
  parce qu'une tour carree se confond avec le coin du mur ;
- **corps de garde** au sud : deux tours qui encadrent une voute, une herse de
  barreaux, et la poulie, la corde et la manivelle de Supplementaries pour en
  montrer le mecanisme ;
- **pyramide** 25 x 25, six gradins de 2, escalier plein sud du seuil au
  sommet -- c'est lui qui repond au probleme d'origine ;
- **garnison** postee a la construction, pas apparue a l'approche : on compte
  les silhouettes avant d'entrer et on decide par ou passer. Attachee au lieu
  par `restrictTo`.

**La herse obeit au jeu**, et c'est pourquoi elle n'utilise pas la poulie de
Supplementaries pour de vrai : elle retombe quand le siege d'ancre commence --
on est enferme avec ce qui arrive -- et se rouvre quand il est fini. Un
mecanisme a redstone n'aurait pas su faire les deux. A la main, on tourne la
manivelle ; le levier vanilla est accepte en repli, faute de quoi un
Supplementaries manquant rendrait la porte inouvrable.

**Pas encore branche sur la generation reelle.** `/arcencium sanctuary` le batit
sur place pour l'examiner. La raison de ne pas l'avoir cable tout de suite est
chiffree : l'emprise fait pres de cent mille blocs, trois sanctuaires en font
trois cent mille, et les poser tous au demarrage du monde coutera plusieurs
secondes de gel. Il faudra les batir paresseusement -- au premier chargement de
leur zone -- avant de remplacer le placement actuel.

## 14 bis. A FAIRE EN PRIORITE — le placement des ancres

**Constat.** Les ancres sont posees a 450 blocs du village, sur trois directions
a 120 degres, en cherchant un sol degage dans un rayon de 16 blocs. Rien ne
garantit qu'elles tombent dans une region ACCESSIBLE : elles peuvent echouer au
fond d'un ravin, sur un pic, en pleine mer, ou dans un biome infranchissable a
pied. Une ancre qu'on ne peut pas atteindre bloque toute la partie.

**Direction retenue.** Ne plus poser un bloc nu sur le terrain, mais **au sommet
d'une construction** -- pyramide, temple, socle a degres -- qui garantit a la
fois la visibilite de loin et un chemin pour monter. Les marches font l'acces,
la hauteur fait le repere.

**Candidats reperes dans le modpack** (structures deja taillees pour cela) :

| Mod | Structure | Interet |
|---|---|---|
| L_Ender's Cataclysm | `cataclysm:cursed_pyramid` | pyramide franche, sommet plat |
| AllTheModium | `allthemodium:ancient_pyramid` | tres grande, escaliers exterieurs |
| Explorify | `explorify:badlands_pyramid`, `desert_shrine` | petites, faciles a reskiner |
| Structory Towers | `structory_towers:ancient_temple`, `sacred_relic_temple` | soignees, echelle moyenne |
| Yung's | `betterdeserttemples:desert_temple`, `betterjungletemples:jungle_temple` | acces amenages, tres lisibles |
| Dungeons Arise | `dungeons_arise:abandoned_temple`, `infested_temple` | les plus spectaculaires |

**Pistes de travail.**
1. Extraire une de ces structures au format .nbt (`tools/nbt_structure.py` sait
   deja lire les jars du modpack) et la reskiner a la palette d'Arcencium
   (`tools/reskin.py`).
2. La poser sous chaque ancre, l'ancre au sommet, via le `CenteredTemplateStructure`
   ecrit pour la cathedrale -- il pose deja un template entier sans jigsaw.
3. Valider l'accessibilite : pas d'ancre en mer, pas d'ancre dans un ravin, et
   un chemin praticable depuis le sol.
4. A defaut de structure, batir un socle a degres a la main, comme celui de la
   Lame du Serment mais plus haut.

---

## 15. Questions ouvertes

1. **Artefact amovible ou definitif ?** Recommandation : amovible, mais l'artefact retire est detruit.
2. **La perte totale de l'Arcencium** en cas d'echec de siege est-elle trop punitive ?
3. **Maquette du chronometre** et **maquette du sceptre** a valider avant codage.
4. Duree exacte de la partie (45 ou 50 min) et rayon (750) : **a valider en jouant**.

---

## 16. Decisions actees (ne pas rediscuter)

- Le palier d'ancre depend du **rang d'activation**, pas de l'ancre.
- La meteo est **globale**.
- Les artefacts ne tombent qu'**a ciel ouvert**, sous une tempete.
- Le **Warden est ecarte** comme boss final ; tirage entre Ignis, Ender Guardian, Twilight Lich.
- **Les objets comiques d'Artifacts sont conserves.**
- Le **spawn vanilla reste intact**.
- Les sieges utilisent **Gateways**, pas un systeme maison.
- Le mode devient un **modpack livrable**.
- La partie **ne demarre pas au spawn** mais au **retrait de la Lame du Serment**,
  pour qu'aucun joueur ne rate l'annonce.
- Au retrait : **buff d'equipe « le Serment vous lie »**, et **rappel a l'ecran
  apres 60 s** si la lame reste plantee.

## 17. Rarete et runes *(les deux faites)*

Emprunte a NosTale, et volontairement dans cet ordre : la rarete d'abord,
puisque c'est elle qui ouvre les runes.

### 17.1 La rarete — FAIT

Huit rangs au-dessus du normal, sur les ARMES comme sur les ARMURES :

| rang | nom | couleur |
|---|---|---|
| 0 | *(normal, aucun mot)* | blanc |
| 1 | Utile | `#A0C8FF` |
| 2 | Bon | `#6FD1FF` |
| 3 | De bonne qualite | `#5CE68A` |
| 4 | Excellent | `#C8F050` |
| 5 | Ancestral | `#FFD24A` |
| 6 | Mysterieux | `#C77DFF` |
| 7 | Legendaire | `#FF9B3D` |
| 8 | Phenomenal | `#FF4D6D` |

Le mot precede le nom, dans la couleur du rang. Les couleurs sont une
LECTURE de NosTale, non des valeurs relevees : a corriger si le joueur
fournit les vraies.

Chiffres : `+0,40` degat par rang pour une arme, `+0,35` armure par rang
pour une piece d'armure. L'ecart doit rester faible -- le mode dure une
heure, et une arme qui double ses degats la termine seule.

La montee se tente a l'etabli de sertissage avec des **Eclats du Destin**,
qui ne se fabriquent pas. Le tirage garde le MEILLEUR de N jets, un par
eclat ; on ne redescend jamais. Voir `GearRarity`.

**Le bareme a ete resserre deux fois, et mesure a chaque fois.** Le premier
donnait une chance sur trente-deux meme avec une pile pleine -- c'est-a-dire
jamais. Je l'ai desserre, et il est devenu trop large : quarante eclats
suffisaient a la moitie des Legendaires. Une piece de rang huit obtenue en vingt
minutes rend inutile tout ce qu'on trouvera ensuite.

Bareme actuel, par lots de trente-deux, memoire des tentatives comprise :

| Eclats depenses | R7+ | Phenomenal |
|---|---|---|
| 40 (~20 min) | 11 % | 3 % |
| 100 (~35 min) | 29 % | 9 % |
| 200 | 54 % | 19 % |
| 400 (la partie entiere) | 87 % | 43 % |

Le Phenomenal reste POSSIBLE pour qui y consacre toute sa partie, et improbable
pour tous les autres. On peut toujours tenter, jamais compter dessus.

### 17.2 Les runes — FAIT

Barème relevé sur NosTale (Gameforge EU) ; le prompt ayant servi est dans
`tools/prompts/nostale_runes.md`.

#### La structure — ce que j'avais faux

Je croyais qu'une rune portait **une** statistique dont le rang multipliait la
valeur. Le vrai système fait tout autrement :

- une rune porte **plusieurs options** ;
- **le rang ne multiplie rien** — il décide du *schéma* : combien d'options, et
  de quels grades ;
- chaque option a une **fourchette de grades**, plancher **et plafond** :
  « Dégâts critiques » n'existe qu'en C, « Attaque augmentée » va de C à A et
  jamais en S, « Dégâts relatifs » n'existe qu'en S. Une case S ne reçoit que ce
  qui a le droit d'y être — c'est ce qui la rend précieuse ;
- chaque option a **ses propres valeurs par grade**, reprises du relevé
  (attaque 95 / 142 / 190, SL 11 / 17…) et ramenées à l'échelle de Minecraft —
  pas un multiplicateur unique, qui aplatissait tous les rapports ;
- chaque option **tire sa valeur** entre un min et un max. **Les minima ne sont
  pas publics** (le relevé les donne tous « inconnu ») : on prend 60 % du
  maximum du grade. C'est la seule invention du catalogue, et elle est signalée
  dans le code pour être remplacée le jour où l'on aura les vrais.

C'est bien meilleur que ce que j'avais posé : deux runes de même rang ne
diffèrent plus par un chiffre mais par leur **composition**. Une Légendaire aux
mauvaises statistiques peut valoir moins qu'une Excellente bien tombée — et
c'est cette incertitude qui donne envie d'en ramasser une de plus.

#### Le schéma par rang

| Rang | Schéma | Rang | Schéma |
|---|---|---|---|
| 1 Utile | C | 5 Ancestral | CBA |
| 2 Bon | CC | 6 Mystérieux | CBAA |
| 3 Bonne qualité | CB | 7 Légendaire | CBAAS |
| 4 Excellent | CBB | 8 Phénoménal | **CBAASS** |

Le rang 8 est **notre ajout** : le relevé donne le même schéma au 7 et au 8
(CBAAS), ce qui rendrait chez nous le Phénoménal strictement inutile. C'est le
seul endroit où l'on s'écarte de la source.

Multiplicateurs de grade : C ×1,00 · B ×1,40 · A ×1,90 · S ×2,60.

#### Les deux familles

| Famille | Support | C | B | A | S |
|---|---|---|---|---|---|
| **Arme** | l'arme tenue **et le casque** | Tranchant, Chance, Fureur, Syncope, Saignée | Cadence, Allonge, **SL Att.**, **SL Élém.**, Curée, Aubaine | Percée, Acharnement, Cerné | **Ravage**, **Cataclysme**, **SL Générale** |
| **Armure** | les 4 pièces | Carapace, Égide | Endurance, Esquive, **SL Déf.**, **SL HP/MP** | Absorption | **Régénération**, **Sauvegarde** |

17 options pour l'arme, 9 pour l'armure. Le rang 8 tire six options
**distinctes**, il en faut donc au moins sept par famille — vérifié.

#### Le casque tient lieu d'arme secondaire

NosTale équipe une arme **principale** et une arme **secondaire**, toutes deux
runables, et toutes deux avec des runes d'**arme**. Nous n'avons pas d'arme
secondaire : c'est le **casque** qui en tient le rôle, et il prend donc une rune
d'arme, tout simplement.

Le casque accepte les **deux** familles, dans deux emplacements distincts : une
rune d'armure parce qu'il est une pièce d'armure, une rune d'arme parce qu'il
tient lieu d'arme secondaire.

> **J'avais inventé une troisième famille, à tort.** Mon objection était qu'une
> rune d'arme posée sur un casque ferait exactement ce qu'elle ferait sur
> l'arme — mais c'est précisément ainsi que NosTale fonctionne, et cela suffit :
> le casque n'a pas besoin d'un rôle propre, il a besoin d'un **second
> emplacement offensif**. Une famille de plus n'ajoutait qu'un catalogue à
> maintenir.

Les effets **conditionnels** (Syncope, Saignée, Curée, Aubaine, Acharnement,
Cerné, Cataclysme) rejoignent donc la famille Arme — et c'est là qu'ils sont
chez NosTale, qui range la syncope et le saignement en grade C et la
régénération par victoire en grade B. Une rune d'arme peut désormais tomber
franchement offensive ou franchement opportuniste, et deux Légendaires ne se
ressemblent plus du tout.

#### Les SL — le pont avec la fiche du Héros

C'est la pièce que j'avais manquée. Chez NosTale, « SL Attaque 17 » ne donne pas
dix-sept points d'attaque mais **dix-sept niveaux dans la voie**. Nos runes font
pareil :

| Option | Famille | Grades | Effet |
|---|---|---|---|
| SL Attaque | Arme | C → A | **+9-10 / +11-13 / +14-17** niveaux en Attaque |
| SL Élément | Arme | C → A | idem, en Élément |
| SL Défense | Armure | C → A | idem, en Défense |
| SL HP/MP | Armure | C → A | idem, en Vitalité |
| **SL Générale** | Arme | **S** | **+9 à +13** niveaux dans **les quatre** |

Ce sont des **niveaux entiers** : le tirage ne rend jamais « SL Attaque 11,73 ».

**Deux options SL de la même catégorie ne se cumulent pas** — règle donnée par
le joueur : une SL Attaque sur l'arme et une autre sur le casque, deux SL
Générale, on garde **la plus haute** (`Runes.best`). Les deux *catégories*,
elles, s'ajoutent : une SL Générale et une SL Attaque ne sont pas la même
option. Sans cette règle, cinq pièces gravées SL Défense donnaient
quatre-vingts niveaux, soit plus qu'une partie entière de points dépensés.

Ces niveaux **ne se paient pas** et s'ajoutent par-dessus l'achat. Ils peuvent
pousser une voie **au-delà du centième** — jusqu'à 120, plafond relevé de
NosTale — ce qu'aucune dépense de points ne permet.

C'est de loin l'option la plus forte du catalogue. Mesuré en points de fiche
économisés :

| Grade | Sur une voie à 0 | à 50 | à 90 |
|---|---|---|---|
| C (9-10) | ~10 pts | ~40 pts | ~72 pts |
| B (11-13) | ~13 pts | ~52 pts | ~94 pts |
| A (14-17) | ~17 pts | ~68 pts | ~120 pts |
| S — les quatre voies | ~44 pts | ~176 pts | ~312 pts |

Plus la voie est haute, plus la rune vaut cher — parce que là-haut chaque niveau
coûte jusqu'à dix points. **Un joueur qui a déjà tout dépensé a donc encore une
raison de chercher une bonne rune.**

Deux garde-fous : les **paliers restent bloqués à dix** (le dépassement donne du
linéaire, jamais un palier entier, qu'une rune ne doit pas pouvoir offrir), et
la fiche **sépare à l'écran l'acheté de l'offert** — le prix du niveau suivant se
calcule sur ce qu'on a payé, jamais sur le total.

> Le relevé confirme que les effets **conditionnels** existent bien chez NosTale
> — il cite la syncope et le saignement en grade C, la régénération par victoire
> en grade B. La séparation qu'on avait posée avant de le savoir se trouve donc
> validée, jusque dans le détail des grades.

#### Les trois règles

1. **Une seule rune par emplacement.** Graver, c'est choisir. Le casque a deux
   emplacements — un d'armure, un d'arme — parce qu'il tient le rôle de l'arme
   secondaire de NosTale.
2. **Le rang de la rune ne peut pas dépasser celui de la pièce.** Une pièce
   Phénoménale accepte tout, une pièce Utile n'accepte que de l'Utile. C'est ce
   qui relie les deux systèmes : monter une pièce en rareté **ouvre l'accès** aux
   bonnes runes, ce qui vaut bien mieux qu'ajouter des chiffres.
3. **Graver remplace, et l'ancienne rune est perdue.** Même règle que les
   artefacts : on peut changer d'avis, mais cela coûte.

#### L'obtention — la raison de continuer à tuer

Les runes tombent **des monstres, et d'eux seuls**. Les artefacts dorment dans
les coffres, la rareté se monte à l'établi : ni l'un ni l'autre ne récompense le
combat lui-même. Les runes, si.

Le rang est plafonné par les points de vie maximaux de la bête — même mesure que
pour l'expérience du Héros, seule comparable d'un mod à l'autre :

| PV max | Rang maximum |
|---|---|
| < 15 | 2 |
| < 30 | 3 |
| < 60 | 4 |
| < 100 | 5 |
| < 200 | 6 |
| < 400 | 7 |
| ≥ 400 | 8 |

Sous le plafond, le tirage est **uniforme** — et c'est une correction mesurée.
Je prenais d'abord le plus petit de deux tirages : un rang 8 n'apparaissait
alors que dans 4 parties sur 1000, c'est-à-dire jamais. **Un rang qu'on ne voit
jamais n'est pas rare, il est absent.**

**Mesure sur une partie type** (483 monstres, dont trois boss) : 18 runes
ramassées, un rang 7+ dans **6 %** des parties, un rang 8 dans **3 %**.

Tomber sur une Phénoménale *avec* les bonnes options *et* de bons tirages relève
donc d'une chance considérable. On ne construit pas une partie autour, on s'en
souvient.

#### Un seul jet, pas deux

La fiche du Héros et les runes touchent aux mêmes quatre grandeurs — chance de
critique, dégâts critiques, esquive, critiques subis. **Elles se versent dans
les mêmes totaux** et ne tirent pas séparément. Deux systèmes qui tireraient
chacun le leur donneraient deux coups forts par frappe et deux chances
d'esquiver le même coup, et le joueur ne saurait plus ce qu'il possède.

## 18. Le niveau Heros *(fait, bareme NosTale reel)*

Une progression PARALLELE a celle du jeu, plafonnee a cent, qui rend des points
a repartir entre quatre voies. C'est le modele de NosTale, repris pour la meme
raison : un joueur qui choisit ou mettre ses points se souvient de son
personnage, alors qu'une progression automatique ne se remarque pas.

### 18.1 Le bareme

Le total au niveau cent est FIXE A 486 POINTS, et la table y tombe juste :

| Niveaux | Points par montee | Sous-total |
|---|---|---|
| 2 a 25 | 3 | 72 |
| 26 a 50 | 4 | 100 |
| 51 a 75 | 5 | 125 |
| 76 a 99 | 6 | 144 |
| 100 | 45 | 45 |
| | | **486** |

Le gros lot final est delibere : les derniers niveaux sont les plus longs, et
une recompense plate les rendrait ingrats.

### 18.2 L'experience

`needed(level) = 28 + level * 3/5 + level^2 / 500`, soit six mille trois cents
points en tout. **La courbe a ete mesuree, non estimee** : ma premiere version
en demandait soixante-seize mille — six mille quatre cents monstres — parce que
j'avais ecrit « plus rapide que le jeu » sans jamais faire la somme.

La pente est douce (28 points au premier palier, 106 au dernier) plutot
qu'exponentielle : une courbe raide rendait les vingt premiers niveaux gratuits
et les vingt derniers hors d'atteinte.

L'experience vient du COMBAT et des objectifs, jamais du temps qui passe. Une
creature vaut `2 + PV_max / 4`, plafonne a 120 : la valeur suit ce que la
creature coute, non ce qu'elle est, et cette mesure range d'elle-meme un boss
au-dessus d'un zombie.

**Les ancres donnent des NIVEAUX, pas de l'experience** : dix pour la premiere,
douze pour chacune des deux suivantes. Trente-quatre en tout, soit le tiers de
la progression. C'est enorme a dessein — une ancre coute un siege entier, et la
recompenser par de l'experience ordinaire, que le joueur venait de toute facon
d'amasser en la defendant, ne se remarquerait pas.

### 18.3 Les quatre voies — barème réel de NosTale

**LES POINTS N'ACHÈTENT PAS DE LA VALEUR, ILS ACHÈTENT DES NIVEAUX.** C'est la
découverte qui a fait refaire le système. Je croyais que NosTale ajoutait un
gain fixe par point ; le vrai barème (relevé Gameforge EU, post-extension) montre
tout autre chose : une voie monte de 0 à 100, **chaque niveau coûte de plus en
plus cher**, et **chaque niveau rapporte de plus en plus**. Rendement dégressif
par le coût, croissant par la valeur — rien à voir avec une droite.

**Table de coût** (une seule pour les quatre voies ; le vrai barème Attaque
demande 410 points pour 100 niveaux, celle-ci 406, soit 1 % d'écart) :

| Niveaux | Coût | Niveaux | Coût |
|---|---|---|---|
| 0-9 | 1 | 60-79 | 5 |
| 10-19 | 2 | 80-89 | 6 |
| 20-39 | 3 | 90-96 | 7 |
| 40-59 | 4 | 97 / 98 / 99 | 8 / 9 / 10 |

**C'est ce qui fait le choix**, et les chiffres tombent remarquablement bien sur
nos 486 points :

- une voie pleine coûte **406** des 486 points ;
- il reste 80, soit le **niveau 36** dans une deuxième voie ;
- répartir également donne le **niveau 47 partout** ;
- deux voies pleines demanderaient 812 points : **impossible**.

**Gain linéaire** (la valeur d'un niveau monte par tranche de dix, coefficients
1,0 → 2,4, comme l'Attaque NosTale qui passe de +5 à +20) :

| Voie | Par niveau (base) | Total à 100 |
|---|---|---|
| Attaque | 0,05 dégât | +7,4 dégâts |
| Élément | 0,35 % | +51,8 % aux effets du mode |
| Défense | 0,05 armure | +7,4 armure |
| Vitalité | 0,12 PV | +17,8 PV |

**Paliers tous les 10 niveaux** (et non tous les 20 points), avec des
statistiques secondaires — c'est ce qui empêche une voie d'être un curseur :

| Voie | Palier donne | Total à 100 |
|---|---|---|
| Attaque | proba critique, dégâts critiques | 20 % / +100 % (×2,5) |
| Défense | esquive, critiques subis | 15 % / −50 % |
| Élément | résistance aux dégâts indirects | 35 % |
| Vitalité | dégâts et armure | +3,5 / +5,0 |

La Vitalité **déborde sur les deux autres**, comme la voie HP/MP de NosTale dont
les paliers donnent de la puissance d'attaque et de la défense. C'est ce qui
l'empêche d'être la voie qu'on prend faute de mieux.

**Quatre profils mesurés** (simulation, pas estimation) :

| Répartition | Niveaux | Résultat |
|---|---|---|
| Tout Attaque | 100/0/0/0 | +7,4 dég, crit 20 % ×2,50 |
| Tout Vitalité | 0/0/0/100 | +17,8 PV, +3,5 dég, +5,0 arm |
| Équilibré | 47/47/48/48 | +3,4 dég, +4,0 arm, +6,4 PV, +18 % eff |
| Attaque + Défense | 74/0/74/0 | +4,7 dég, +4,7 arm, esq 10 %, crit 14 % |

Aucune des quatre n'en domine une autre, et chacune se joue différemment.

**Les statistiques secondaires n'existent pas dans Minecraft** — le critique
vanilla est purement géométrique et n'obéit à aucune probabilité. Elles sont
appliquées à la main dans `HeroCombat`, sur `LivingIncomingDamageEvent`, seul
endroit qui voie à la fois qui frappe, qui encaisse et le montant avant
réduction. L'ordre y est explicite : **on esquive d'abord, on critique ensuite,
on résiste en dernier.**

### 18.4 L'interface

- **Jauge permanente** en bas a gauche : niveau et pourcentage du niveau
  suivant, plus un lisere violet quand des points attendent. Le coin inferieur
  gauche est le dernier libre — chronometre et ancres en haut a gauche, minimap
  en haut a droite, barres de siege et annonces au centre, Sonde a droite.
- **Fiche complete** sur la touche **H** : les quatre voies, une ligne chacune,
  avec ce que la voie DONNE et non ce qu'elle vaut. Placement par **+1 / +5 /
  +10**, les boutons impossibles etant grises plutot que refuses en silence.
- **Repli en commande** : `/arcencium hero`, `/arcencium hero <voie> <n>`,
  `/arcencium hero reset`, `/arcencium hero xp <n>` pour les essais.

La fiche ne decide de rien : chaque clic est une demande, le serveur revalide
tout et renvoie la fiche entiere — y compris quand rien n'a ete place. Les
points vivent dans les donnees persistantes du joueur, **qui ne se
synchronisent pas** : sans `HeroSyncPayload`, l'ecran serait vide alors que le
serveur sait tout. C'est exactement la panne qu'avait connue la jauge de Rage.

## 19. L'echelle multijoueur *(fait)*

Un siege calibre pour un joueur est une formalite a quatre. Chaque vague gagne
donc **trois quarts de sa taille par joueur supplementaire** :

| Joueurs | Facteur | Vague de 8 |
|---|---|---|
| 1 | 1,00 | 8 |
| 2 | 1,75 | 14 |
| 3 | 2,50 | 20 |
| 4 | 3,25 | 26 |

**Trois quarts et non un entier.** Deux joueurs valent plus que deux fois un
joueur — ils couvrent deux angles, se relevent, concentrent leurs coups — mais
ils partagent aussi un seul jeu d'ancres et une seule heure. Doubler franchement
punirait le fait de jouer ensemble ; ne rien changer le recompenserait.

Plafond de quarante creatures par vague : ce n'est pas un reglage d'equilibre
mais une securite serveur. L'effectif est compte une fois, a l'ouverture du
siege — un joueur qui arrive en cours de vague ne la fait pas gonfler sous ses
pieds, car la jauge de progression compte deja les monstres promis et la voir
reculer serait pire.

Reste a decider : faut-il aussi mettre a l'echelle le cout en Arcencium des
ancres (8 / 16 / 32), ou la duree de l'heure ?


## 20. Le critique des armes *(fait)*

Il manquait. La fiche du Héros et les runes distribuent de la chance de critique
et des dégâts critiques, mais **les armes elles-mêmes n'en avaient aucun** : un
joueur sans point d'Attaque et sans rune ne critiquait jamais, et les deux
systèmes semblaient greffés sur rien.

Chaque arme part donc d'une base, **et cette base monte avec sa rareté**
(+0,7 % de chance et +4 % de dégâts critiques par rang). C'est ce qui donne
enfin à la rareté un effet qu'on **ressent** : jusqu'ici elle n'ajoutait que des
dégâts plats, qu'on ne distingue pas d'une bonne arme ordinaire.

| Arme | Rang 0 | Rang 8 |
|---|---|---|
| Glaive | 7,0 % ×1,62 | 12,6 % ×1,94 |
| Arc | 5,0 % ×1,75 | 10,6 % ×2,07 |
| Lame | 5,0 % ×1,70 | 10,6 % ×2,02 |
| Sceptre | 3,0 % ×1,90 | 8,6 % ×2,22 |

**Les quatre ne sont pas égales, à dessein.** Le Glaive frappe vite et souvent :
beaucoup de chance, peu de dégâts. Le Sceptre frappe rarement et fort :
l'inverse. Le produit reste comparable — au maximum, Glaive ×1,77 et Sceptre
×1,78 de dégâts moyens — mais la **sensation** diffère.

Les trois sources (arme, fiche, runes) se versent dans **un seul total** et
tirent une seule fois. Voir §17.2 et `HeroCombat`.

## 21. Les commandes de test *(fait)*

Le mode a deux systèmes qu'on ne peut pas éprouver en jouant : les runes tombent
dix-huit fois par partie, et le niveau 100 demande cinq cents monstres. Ces
commandes les rendent immédiats.

| Commande | Effet |
|---|---|
| `/arcencium rune weapon <rang> [n]` | donne n runes d'arme de ce rang |
| `/arcencium rune armor <rang> [n]` | idem, famille armure |
| `/arcencium rune drop <pv> <morts>` | simule N morts d'une bête de X PV, rend la distribution des rangs |
| `/arcencium hero level <n>` | offre n niveaux de Héros |
| `/arcencium hero xp <n>` | donne n points d'expérience |
| `/arcencium hero <voie> <n>` | monte une voie de n niveaux |
| `/arcencium hero reset` | rend tous les points |

`rune drop` et `rune <famille>` appellent **la même loi que le jeu**
(`RuneDrops.simulate`, `RuneMark.roll`) et non une copie : une mesure faite au
banc d'essai vaut donc pour la partie. Une simulation qui recalculerait sa
propre loi ne testerait qu'elle-même.


## 22. L'amelioration +1 a +10 *(fait)*

Le troisieme systeme qui touche une piece. Trois systemes, trois questions
differentes -- c'est ce qui les rend compatibles plutot que redondants :

- la **rarete** dit ce que la piece EST, et commande le rang des runes ;
- les **runes** et **artefacts** disent ce qu'elle FAIT ;
- l'**amelioration** dit seulement de combien elle frappe ou protege PLUS.

### 22.1 Le bareme

Releve de NosTale, tel quel :

| Cran | +1 | +2 | +3 | +4 | +5 | +6 | +7 | +8 | +9 | +10 |
|---|---|---|---|---|---|---|---|---|---|---|
| Gain | 5 % | 9 % | 13 % | 18 % | 24 % | 31 % | 39 % | **55 %** | **75 %** | **110 %** |

Sa FORME est ce qui compte : les sept premiers montent doucement, puis le
huitieme saute a 55 % et le dixieme a 110 %. Les trois derniers valent a eux
seuls plus que les sept premiers reunis. Un +7 est une piece correcte qu'on
obtient sans y penser ; un +10 est un evenement.

Le bonus **multiplie** les degats propres de l'arme (`ADD_MULTIPLIED_BASE`), pas
le total du joueur -- sinon un +10 triplerait aussi tout ce que la fiche du
Heros a construit.

### 22.2 L'echelle des materiaux

| Cran vise | Materiau | Quantite |
|---|---|---|
| +1 / +2 / +3 | Fer | 4 / 6 / 9 |
| +4 / +5 / +6 | Or | 4 / 6 / 9 |
| +7 / +8 | Diamant | 4 / 7 |
| +9 | Netherite | 2 |
| +10 | Arcencium | 6 |

Elle fait deux choses d'un geste : elle donne aux metaux vanilla une raison
d'exister passe la cinquieme minute, et elle **borne** la progression -- on ne
monte pas un +9 sans avoir trouve de la netherite, quelle que soit sa chance.

Il faut **en plus** une **Pierre de Forge**, qui ne tombe que des creatures
(12 %). Le metal se ramasse en creusant ; si la pierre aussi, le systeme entier
recompenserait le temps passe plutot que le jeu joue.

### 22.3 Les chances, et ce qu'un echec coute

| Depuis | +0 | +1 | +2 | +3 | +4 | +5 | +6 | +7 | +8 | +9 |
|---|---|---|---|---|---|---|---|---|---|---|
| Reussite | 90 % | 82 % | 74 % | 62 % | 52 % | 44 % | 36 % | 26 % | 18 % | 10 % |

**Un echec ne fait pas redescendre.** Il coute la pierre et le metal, rien de
plus. J'avais commence par faire retomber d'un cran a partir du septieme, pour
la tension ; la mesure a tranche : la marche aleatoire demandait **3 153
pierres et 11 854 diamants** pour un +10 -- c'est-a-dire jamais, dans un mode
d'une heure. *Une tension qu'on n'atteint pas n'est pas une tension.*

**Cout mesure, depuis zero :**

| Cible | Pierres (median) | Materiaux |
|---|---|---|
| +5 | 7 | 24 fer, 18 or |
| +8 | 15 | 24 fer, 38 or, 38 diamants |
| +9 | 21 | + 11 netherite |
| +10 | 29 | + 60 lingots d'Arcencium |

Une partie rapporte une soixantaine de pierres : le +10 est atteignable, et
coute a peu pres tout ce qu'on ramasse.

### 22.4 Le nom

`GearName` compose le nom des DEUX systemes qui y ont droit : `+8 Legendaire
Glaive d'Arcencium`. Il en fallait un seul endroit -- la rarete l'ecrivait deja,
l'amelioration voulait l'ecrire aussi, et chacune aurait efface l'autre.

### 22.5 Commandes de test

| Commande | Effet |
|---|---|
| `/arcencium upgrade <0-10>` | pose directement un cran sur l'objet en main |
| `/arcencium upgrade try <n>` | tente n fois, avec la vraie loi, sans payer |
| `/arcencium upgrade sim <cible>` | simule 1000 montees, rend le cout median |
| `/arcencium upgrade kit` | 64 pierres et 64 de chaque metal |

## 23. A FAIRE — les evenements aleatoires

Des fenetres de quelques minutes, tirees au hasard pendant la partie, qui
augmentent temporairement :

- les **chances d'amelioration** d'un equipement ;
- les **chances de rarete elevee** au tirage des Eclats du Destin ;
- le **rang des runes** que laissent les monstres.

L'interet est d'introduire un rythme : on met de cote ses pierres et ses eclats
en attendant la fenetre, au lieu de les depenser au fil de l'eau. Cela donne
aussi une raison de surveiller l'ecran entre deux sieges.

Restent a decider : la frequence, la duree, l'ampleur du bonus, et si les trois
fenetres sont distinctes ou si une seule les ouvre toutes.


## 24. Les elements *(fait)*

Quatre elements, **deux couples opposes** : Eau ↔ Feu, Lumiere ↔ Obscur. Entre
les deux couples, rien. Une seule question a se poser devant un ennemi -- « suis-je
son contraire ? » -- au lieu d'un tableau de seize cases.

| | contre son contraire | contre lui-meme | ailleurs |
|---|---|---|---|
| Multiplicateur | ×1,60 | ×0,45 | ×1,00 |

### 24.1 Le calcul

Comme chez NosTale, **l'element se calcule sur les degats bruts** :

```
elementaire = brut × puissance × affinite × voie Element × (1 − resistance)
```

Il **s'ajoute** au coup au lieu de le multiplier -- sinon il profiterait du
critique, et le Sceptre, qui n'en a pas, serait puni deux fois.

### 24.2 L'asymetrie qui fait le systeme

**Le joueur CHOISIT le sien, la creature PORTE le sien.** Sans cette asymetrie
il n'y aurait rien a preparer : on ne choisit pas contre quelque chose qui
choisit aussi.

- L'element appartient au **joueur**, pas a l'arme. J'avais commence par le
  faire porter par l'arme : il fallait accorder chaque arme separement, et deux
  verites apparaissaient des qu'on en changeait. C'est la repartition de NosTale
  -- la fee porte l'element, l'arme la force.
- **Chacun recoit un element au lancement**, tire sans remise : a quatre, chacun
  en a un different. Un menu de choix au depart demanderait de decider avant
  d'avoir rien vu du bestiaire ; un tirage impose un point de vue, et c'est en
  decouvrant ce qu'on affronte qu'on apprend s'il faut en changer.
- Pour en changer, il faut **trouver une Pierre elementaire** et s'en servir
  (clic droit, en main). Aucune commande ne le fait -- un raccourci aurait fini
  par etre le seul chemin qu'on emprunte, et la boucle ne serait jamais eprouvee.

Les Pierres tombent des creatures **de leur element** (22 %). C'est la boucle :
pour frapper l'Obscur il faut une Pierre de Lumiere, donc chasser des creatures
de Lumiere -- qu'on combat mal justement parce qu'on n'est pas encore accorde.

### 24.3 Les resistances des creatures — fixes

Chaque creature a un **profil complet de quatre resistances**, pas un chiffre :

| Profil | Eau | Feu | Lumiere | Obscur |
|---|---|---|---|---|
| Eau | 55 % | **0** | 20 % | 20 % |
| Feu | **0** | 55 % | 20 % | 20 % |
| Lumiere | 20 % | 20 % | 55 % | **0** |
| Obscur | 20 % | 20 % | **0** | 55 % |

**Le zero est la porte** : c'est lui qui recompense le joueur qui a prepare le
bon element. Sans lui le systeme ne serait qu'une taxe. Il n'y a donc pas UN bon
element, mais un par famille d'ennemis.

Attribution par les TRAITS et jamais par une liste de noms : immunise au feu →
Feu, aquatique → Eau, mort-vivant ou lanceur de sorts → Obscur. **La Lumiere n'a
aucun representant naturel** -- elle est reservee a ce que le mode place
lui-meme. La croiser doit vouloir dire quelque chose.

### 24.4 Les boss bi-element

Deux elements, affinite calculee sur la **moyenne** des deux couples : contre un
boss Obscur + Feu, une arme de Lumiere obtient 1,6 et 1,0, donc 1,3. Plus 18 %
de resistance, et jamais zero meme devant un contraire.

On moyenne plutot que de prendre le minimum : le minimum rendrait tout boss
insensible au choix d'element, et la mecanique disparaitrait au moment ou elle
compte le plus.

## 25. L'equipement des monstres *(fait)*

Sans lui, tout le reste casse le jeu : le joueur monte sa fiche, sa rarete, ses
runes et ses ameliorations pendant une heure, et si le bestiaire ne bouge pas la
quarantieme minute devient une promenade.

Les monstres utilisent **les memes systemes que le joueur** -- meme rarete, meme
amelioration, memes tables. Retoucher un bareme demain profite au bestiaire le
jour meme.

**Le stade** se lit sur trois sources, dont on prend la plus AVANCEE : temps
ecoule, ancres tenues, palier du siege. Un joueur qui prend trois ancres en vingt
minutes est en avance ; lui envoyer des monstres de vingtieme minute le punirait
de sa vitesse.

| Stade | Echelon | Arme | Armure |
|---|---|---|---|
| 0 % | cuir | 4,0 | 7 |
| 25 % | maille | 6,0 | 12 |
| 50 % | fer, +2 | 7,7 | 15 |
| 75 % | diamant, +3 | 9,7 | 20 |
| 100 % | diamant, +4 | **12,2** | 20 |

**L'ARMURE SATURE, PAS L'ARME**, et c'est la mesure qui l'a dit. Minecraft
plafonne la reduction a vingt points d'armure ; un plastron de diamant complet y
arrive deja. J'avais monte le bestiaire a trente-huit points -- dix-huit de purs
chiffres perdus, pendant que les monstres devenaient injouables a 80 % de
reduction.

L'echelle s'arrete donc au diamant et c'est l'ARME qui porte la difficulte : les
degats montent lineairement et ne plafonnent jamais. Un monstre de fin de partie
n'est pas plus dur a tuer, il est plus **dangereux**.

Ni Legendaire ni Phenomenal sur un monstre : ce sont les deux rangs que le joueur
poursuit. Leur equipement tombe a 1,5 % -- un butin, pas une source.


## 26. L'aura d'amelioration *(fait)*

Ce que l'amelioration MONTRE. Le bareme suit NosTale, tel que le joueur l'a
decrit et que le releve le confirme : un cycle rouge / vert / blanc, joue deux
fois, et c'est l'**ampleur** qui separe les deux tours.

| Cran | Couleur | Ampleur |
|---|---|---|
| +1 a +4 | blanc froid, faible | croissante -- une presence, pas une teinte |
| +5 / +6 / +7 | rouge / vert / blanc | courte |
| +8 / +9 / +10 | rouge / vert / blanc | **longue, constante, large** |

Les crans +1 a +4 n'ont pas de couleur documentee : on ne leur en invente pas.
Tout passe par une seule table (`UpgradeGlow`), lue cote serveur et cote client,
pour que l'arme et l'armure ne divergent jamais.

### 26.1 L'arme : quatre effets, un seul systeme

- **Le halo** *(client)* -- l'arme redessinee en lumiere additive, agrandie,
  deux couches (un corps dense, un voile diffus) et une troisieme tres large au
  +8. C'est ce qui fait la difference entre une aura et un nuage de points : le
  halo epouse la silhouette exacte de la lame. Il **respire**, chaque couche a
  son rythme. Rendu a la premiere personne (le porteur) et a la troisieme (les
  autres), par deux chemins et une seule routine.
- **Il y avait une hélice de particules, retirée.** Elle était fausse par
  construction : le serveur devinait la position de la main, or la main est
  dessinée par le client, animée par les membres et l'objet. Aucun réglage ne
  pouvait rattraper ça. La leçon vaut au-delà : *une particule serveur ne peut
  pas suivre un point qui n'existe que dans le rendu.* Ce qui doit épouser
  l'arme se fait au rendu — c'est le halo, et il le fait bien.
- **L'onde** *(serveur)* -- au +8 et plus, chaque coup porte fait partir un
  anneau de douze particules de la cible vers l'exterieur. C'est le moment
  qu'on retient : le halo finit par se fondre dans le paysage, l'onde n'existe
  qu'un instant.
- Les creatures armees au +5 et plus emettent l'helice : voir un zombie dont
  l'epee brille rouge dit ce qu'on affronte avant le premier coup.

### 26.2 L'armure : une coque autour, jamais dessus

**La première version effaçait l'armure.** Une lueur additive posée sur la
pièce à 55 % : du blanc additif à cette force blanchit tout ce qu'il recouvre,
et un plastron +10 devenait un bloc blanc. La règle qui manquait, dite par le
joueur : *une amélioration ajoute, elle ne remplace jamais l'apparence de base.*

D'où la **coque** : un maillage gonflé bien au-delà de l'armure (déformation
1,75 contre 1,0 pour l'armure extérieure), dessiné à 20 % au plus. Vu de front,
sa face ne teinte la pièce que faiblement — elle reste elle-même, réchauffée de
sa couleur. Vu à la silhouette, on voit ses flancs, hors du corps, contre le
décor : c'est là que la couleur fait un liseré, et c'est ce liseré qu'on lit
comme une aura. Il ne couvre rien puisqu'il est à côté.

- Elle **respire**, chaque pièce à son propre rythme.
- **Les braises** au +8 : de lentes étincelles montent de chaque pièce.

### 26.3 Ce qu'on n'a pas fait, et pourquoi

- **Pas de halo ni de lueur sur les creatures** : elles n'ont que l'helice.
  Greffer les calques sur chaque type de rendu du modpack est un chantier a
  part ; les particules suffisent a les signaler.
- **Le halo derive de quelques centimetres** sur sa couche la plus large : la
  transformation propre a l'objet est hors de portee. Sous le seuil de ce que
  l'oeil distingue sur une lueur diffuse.
- **La rarete n'influence pas encore l'aura.** Le releve dit que R7 ajoutait
  historiquement une couche et que la brillance montait avec la rarete, sans
  decrire comment. A reprendre quand on saura quoi dessiner.

## 27. Les chiffres de dégâts *(fait)*

Un coup qui ne s'affiche pas ne s'évalue pas. Le joueur monte sa fiche, ses
runes, ses améliorations — sans chiffre, il ne sait jamais si le +8 a changé
quelque chose. Le chiffre est la seule preuve tangible de tout ce qu'on a bâti.

- **Le chiffre part du serveur, après armure et résistances** : c'est celui
  qu'on a *infligé*, pas celui qu'on a demandé. Le critique est décidé plus tôt
  et noté sur la victime le temps d'un tick.
- **Le critique se voit avant de se lire** : plus gros, doré avec un liseré
  orange, précédé d'un éclair, et il **bondit** — parabole d'un bloc puis
  retombée — là où un coup ordinaire monte doucement et s'efface. On le
  reconnaît du coin de l'œil, au milieu d'une vague, sans lire le nombre.
- Dessiné face à la caméra, avec la police du jeu, **à travers les murs** : un
  chiffre caché derrière le monstre qui l'a reçu ne servirait à rien.
- Seuls les coups portés par un **joueur** s'affichent.


## 27. Les meteos, refaites *(fait)*

Le reproche etait juste et mesure : les six meteos puisaient dans les memes
particules que les armes, le sceptre et les plantes -- la mote de Prisme, la
tige d'End, la poussiere de redstone -- et tout finissait par se ressembler.

**Regle appliquee : chaque meteo a son vocabulaire, code pour elle, sans rien
emprunter.** Quinze particules nouvelles (`tools/weather_particles.py`,
`client/WeatherParticles.java`), deux rendus en geometrie la ou des points ne
suffisent pas. Mesure apres coup : la seule particule vanilla restante dans la
meteo est `EXPLOSION_EMITTER` a l'impact d'un meteore, gardee parce qu'une
explosion est une explosion.

| Meteo | Vocabulaire |
|---|---|
| **Brume** | *nappes* qui rampent au sol, doublees dans les creux ; *formes fantomatiques* qui se defont quand on approche (opacite = distance) ; souffle etouffe |
| **Aurore** | rideaux en geometrie (inchanges) ; *lucioles de cristal* qui montent des filons d'Arcencium -- l'aurore repond aux veines |
| **Nuit** | *gouttes* fines, chacune d'une couleur d'eclair, qui *se brisent en eclats de cristal* au sol -- presque blancs, un reflet de leur couleur ; l'onde jaune et les cicatrices vertes parlent en eclats aussi (l'anneau colore, juge enfantin, n'existe plus) |
| **Meteores** | *tete* blanche, *braises* qui refroidissent de l'orange au gris le long de la chute, *cendres* qui tombent en se balancant, *onde de choc* a plat a l'impact, grondement lointain ; **secousses** rares avec *poussiere* qui monte du sol, et **fissures reelles** (voir 27.4) |
| **Dechirure** | *eclats de terre* et *brins d'herbe* qui decollent en tournant ; les eclats d'Arcencium sont signales par le sol qui monte vers eux ; **failles en geometrie** |
| **Orage** | ciel vraiment couvert ; *pluie oblique* par **rafales** ; **eclairs de chaleur** qui allument l'horizon, tonnerre qui roule loin ; *etincelles* sur le metal ; **arcs en geometrie** qui courent au sol, **convergent** vers la frappe, eclatent en etoile a l'impact, et courent autour du porteur de Surcharge ; la frappe **monte du sol** |

### 27.1 Les deux rendus en geometrie

- **Les failles** (`RiftRenderer`) : une fente noire dechiquetee bordee d'une
  lueur violette, face a la camera. Deux types de rendu, et il le faut : le
  coeur noir en fondu classique (un noir additif est invisible), le bord en
  additif. La forme est un bruit *seede* sur la position -- stable d'une image a
  l'autre, sinon elle tremblerait comme un defaut d'affichage. Le serveur
  n'envoie plus des nuages de portail mais la **position** des failles
  (`RiftSyncPayload`, toutes les dix ticks).
- **Les arcs** (`StormArcRenderer`) : entierement client. Un arc n'a aucun
  effet de jeu ; le synchroniser ne servirait qu'a le retarder. Chaque client
  tire ses arcs autour de son joueur, en rubans face camera le long d'une ligne
  brisee, un quart de seconde.

### 27.2 Deux techniques a retenir

- **La particule posee a plat** (`FlatParticle`) : les anneaux d'eclatement et
  l'onde de choc ecrivent eux-memes leurs quatre sommets dans le plan du sol.
  Un anneau face camera est un disque qui flotte ; couche, c'est une trace, et
  c'est cela qu'on lit comme un impact.
- **La couleur par l'emetteur** : les textures sont blanches ou grises, la
  teinte vient du code. Une goutte prend la couleur de l'eclair qu'elle annonce
  sans qu'il faille une image par couleur ; une braise refroidit d'elle-meme.

### 27.3 Les secousses et les fissures des Meteores

Toutes les 45 a 80 secondes (jamais dans les vingt premieres), le sol tremble
pour tout le monde : deux secondes et demie, une cloche de secousse plafonnee
a la demi-force, un tonnerre rendu grave, de la poussiere terreuse qui monte
du sol autour de chaque joueur, la pierre qui craque. **Rare a dessein** : une
camera qui tremble gene vite.

Une secousse sur deux ouvre une **fissure : une vraie ouverture dans le sol**,
pas une image. Sa taille est tiree au sort, les grandes bien plus rares :

| Taille | Poids | Largeur | Profondeur | Longueur |
|---|---|---|---|---|
| Craquelure | 70 % | 1 bloc | 2-4 | 4-8 |
| Moyenne | 22 % | 1-2 | 4-7 | 8-14 |
| Grande | 6 % | 2-3 | 8-14 | 14-22 |
| Abime | 2 % | 4-5 | 16-30 | 22-34 |

Ce qui la fait paraitre vraie :
- **une forme de craquelure**, pas de tranchee : une ligne courbee lentement,
  dentelee finement, avec une ou deux *ramifications* en biais (presque
  toujours pour les grandes, rarement pour les petites), et des bouts qui
  finissent en cheveu -- les 18 % extremes ne s'ouvrent jamais ;
- **des parois en gradins** : chaque colonne est creusee selon un profil en V,
  profonde au milieu, a peine entamee au bord ;
- **des gravats** au fond, faits de la matiere otee (pave, pave d'ardoise,
  terre grossiere, gravier), et quelques pierres deplacees sur la bordure ;
- **une annonce** : une fente sombre et fine se dessine et se propage depuis
  le centre, une seconde et demie avant que le sol ne cede -- puis
  l'effondrement court lui aussi du centre aux bouts, avec la poussiere et
  le bruit d'eboulis ;
- **de la chaleur au fond des grandes seulement** : une lueur rouge sourde qui
  respire, des braises qui montent. Une craquelure de deux blocs n'a pas de
  magma.

Garde-fous : la meme liste blanche que les meteores (vanilla, sans obsidienne
ni coffres de mods), jamais l'eau, **jamais sous les pieds d'un joueur** (le
pont qui reste sous lui vaut mieux qu'une chute), jamais a moins de 48 blocs
du village, jamais sous un toit, trois fissures au plus a la fois. Le trou
reste : la tempete a marque la terre, comme les crateres.

La forme (principale et ramifications) est deduite de la position par un bruit
seede, **a l'identique chez le serveur qui creuse et chez le client qui
dessine** (`FissureShape`) : la fente annoncee et le trou coincident, et rien
d'autre que le centre, la direction, la longueur et la largeur ne transite
(`FissureSyncPayload`).

### 27.4 L'Orage refait : la charge qui rampe au sol

Avant : un orage vanilla recolore en violet, sous un ciel intact -- un cercle
d'avertissement, un carillon, un eclair copie du jeu de base. Son identite est
ailleurs : **la Nuit fait tomber des eclairs colores du ciel ; l'Orage fait
ramper la charge au sol.** Cinq choses :

1. **Le ciel se couvre vraiment** : la pluie et le tonnerre du jeu de base sont
   declenches (obscurite, pluie grise, son), et ses eclairs blancs sont bloques
   a la naissance (`EntityJoinLevelEvent`, sauf ceux d'un trident : ils ont
   une cause). Seules nos frappes tombent.
2. **Eclairs de chaleur** : le ciel clignote sans que rien ne tombe (un eclat
   d'ecran doux, ne chez le client), la brume violette s'allume a l'horizon
   avec l'eclat, et le tonnerre roule a soixante-dix blocs, un peu apres.
3. **Rafales** : le vent souffle par a-coups ; la pluie s'epaissit et se couche
   dans la rafale, et on l'entend arriver (les sons de vent de la Brise).
4. **La frappe se renverse** : plus de cercle, plus de carillon. L'air aspire,
   un son grave enfle, et chez les clients les **arcs convergent** vers le
   point, de plus en plus vite, le point gresille ; puis la decharge **monte du
   sol vers le ciel** (l'eclair se revele par le bas, en deux ticks et demi),
   claque comme un trident, et les arcs eclatent en etoile. Les points de
   frappe transitent (`StormStrikePayload`) : c'est un fait de jeu, tous
   doivent le voir au meme endroit.
5. **La Surcharge se voit** : celui qui la porte gresille pendant trente
   secondes, et des arcs lui courent autour du corps.

### 27.5 Ce qui a change apres l'essai

- **Fissures invisibles a l'essai** : le garde-fou du village (48 blocs)
  rejetait tout pres du refuge, et le rythme etait trop lent. Le garde-fou
  depend maintenant de la taille (12 blocs + la longueur maximale : 20 pour
  une craquelure, 46 pour un abime), les secousses viennent toutes les
  35-65 s (la premiere apres 10-25 s), trois sur quatre ouvrent une fissure,
  et les fissures vivent leur vie **quelle que soit la meteo** -- meme sans
  aucune. Commande d'essai : `/arcencium fissure [petite|moyenne|grande|abime]`.
- **Plus de monstres sous les tempetes agressives** : la pression passe de
  1-3 monstres toutes les 3 s a 2-4 toutes les 2 s, plafond par joueur
  12 -> 19.
- **Derniere particule vanilla** : l'arrivee par une faille (portail inverse)
  parle desormais en debris de Dechirure. Il ne reste que l'explosion du
  meteore, gardee parce qu'une explosion est une explosion.

### 27.6 Le voile de ciel : ce que le shader a appris

Deux captures du joueur sous Complementary ont tout dit : une Brume avec « du
brouillard au sol et nulle part ailleurs » sous un ciel bleu, une Pluie de
Meteores sous un beau ciel clair. **Un pack de shaders recalcule le
brouillard et le ciel a sa maniere et ignore `ComputeFogColor` /
`RenderFog`.** Et meme sans shader, le brouillard vanilla ne touche pas le
ciel. Toute l'ambiance par meteo tenait a ces evenements : elle disparaissait.

La reponse : **dessiner le ciel couvert nous-memes** (`SkyVeilRenderer`).
Une coupole autour de la camera, apres le ciel et avant le terrain, en
geometrie ordinaire avec ecriture de profondeur : le terrain, plus proche,
passe devant ; le ciel disparait derriere ; et un shader la traite comme un
objet lointain, pas comme du ciel qu'il repeindrait. Couleur et opacite par
meteo (`WeatherClient.veilFor`), montee avec l'intensite ; la brume laisse un
peu de lumiere au zenith, un ciel de cendres non ; le voile de l'Orage
s'allume avec les eclairs de chaleur.

| Meteo | Voile |
|---|---|
| Brume | pastel derivant, 92 %, plus clair au zenith ; et des nappes DANS L'AIR, pas seulement au sol |
| Aurore | indigo leger, 45 % : les rideaux se lisent meme en plein jour |
| Nuit | indigo profond, 55 % (la nuit vanilla fait le reste) |
| Meteores | rouge-brun de cendres, 88 %, et **l'horloge bascule au crepuscule** (13200) comme la Nuit a minuit : ciel rouge, lumiere basse -- l'apocalypse ne se joue pas a midi |
| Dechirure | violet, 72 % |
| Orage | pourpre sombre, 85 %, qui s'eclaire a chaque eclair de chaleur |

**Ou le dessiner, vu en capture** : juste apres le ciel, sous Iris, la
coupole passait par le programme de CIEL du pack (phase « sky »), qui calcule
sa propre couleur et ignore la notre -- le ciel restait bleu. Dessinee a la
fin du rendu (apres la meteo), a la distance du mur de brouillard de chaque
meteo (Brume 56, Orage 84, Nuit 96, Dechirure 140, Meteores 150, Aurore
210), avec test et ecriture de profondeur, elle est un objet comme un autre :
le terrain plus proche passe devant, le reste disparait dedans. Le voile EST
le mur de brouillard, sous shader comme sans. Et la pluie de la Nuit, noyee par la
pluie grise du pack, passe a vingt-deux gouttes par tick, plus grosses.

**Vu en captures, sous Complementary, dans le monde d'essai** (`runClientWorld`
+ datapack `autotest`, captures F2 automatiques) : la Brume couvre le ciel
d'un pastel qui derive, le sommet de la pyramide s'y fond, des nappes
flottent dans l'air ; les Meteores se jouent sous un ciel rouge-orange de
cendres au crepuscule, silhouettes noires, flocons de cendre -- l'apocalypse
demandee ; la Nuit est une voute indigo zebree de trente gouttes colorees
par tick ; l'Orage un ciel bouche pourpre-gris sous la pluie ; la Dechirure
un ciel lavande, et ses failles en geometrie se voient ; l'Aurore garde ses
rideaux, lisibles en plein jour sur un ciel a peine assombri. La commande
d'essai `/arcencium fissure [taille]` ouvre desormais la fissure DEVANT le
joueur (pour la voir), et chaque ouverture ou refus s'ecrit dans le journal
du serveur avec sa taille et sa raison.

**Le sanctuaire ne se fend pas -- et c'est un piege d'essai.** Une fissure
ouverte sur le parvis du sanctuaire d'essai s'annoncait, chauffait, mais
n'enlevait *zero* bloc : le dallage est en `polished_gangue`, un bloc du mod,
et la meteo ne casse que du vanilla (voir `fragile`). Voulu -- le sanctuaire
est un refuge --, mais cela rend tout essai de fissure au sanctuaire
trompeur. Les essais d'effondrement et de failles se font **dans la nature**
(`verify_client5.sh` deplace le joueur a 60-200 blocs par `spreadplayers`
avant de forcer la meteo). Chaque fissure ecrit dans le journal le bloc de
sa colonne centrale et le nombre de blocs retires : un zero se voit.

**Le premier effondrement en biome naturel a creuse jusqu'au socle.** Une
grande fissure (3 x 16 x 11) a retire 1012 blocs au lieu de deux cents : les
disques de creusement se recouvrent le long de la ligne, et chacun repartait
du NOUVEAU sol, si bien qu'une meme colonne etait creusee six fois, jusqu'a
y = -1. Corrige : chaque colonne memorise sa surface d'origine et la
profondeur deja creusee, et ne descend jamais plus bas que le disque le plus
exigeant qui la touche. Le journal donne le compte de blocs : il doit rester
de l'ordre de la largeur x la longueur x la moitie de la profondeur.

Vu en captures dans la nature : la faille de la Dechirure (fente noire
bordee de rose, debris et brins d'herbe en suspension, « step in to travel »)
se lit parfaitement sous Complementary.

### 27.7 Le mode eteint n'eteint plus la meteo forcee

Le joueur teste en **exploration libre** (mode eteint) : toutes ses sessions
depuis fin aout le montrent. Or le tick serveur de la meteo s'arretait tout
entier avec le mode -- une meteo forcee a la commande s'annoncait, le client
jouait son ambiance, mais rien cote serveur : ni foudre, ni meteore, ni
secousse, ni fissure. C'est pour cela que `/arcencium fissure` « ne
marchait pas ». Desormais, mode eteint = **rien n'est planifie**, mais une
meteo forcee vit entierement, et les fissures aussi.

### 27.8 Une lecon sur le rendu lightning

Le rendu `lightning` (additif) **elimine les faces arriere** ; `debugQuads`
non. Les arcs de l'Orage etaient ecrits dans un seul sens : la moitie d'entre
eux -- ceux qui couraient vers la droite de l'ecran -- etaient invisibles.
Un ruban de lumiere n'a pas de bon cote : on l'ecrit dans les deux sens.

### 27.9 Ce qui reste hors de portee

- **Pas de son custom** : le mod n'a aucun fichier audio. L'ambiance sonore
  superpose des sons vanilla (hauteur, volume, cadence). Une vraie bande son
  demanderait des fichiers qu'il faudrait produire.
- **Le rendu n'a pas ete vu** : tout compile et chaque particule est
  enregistree, texturee et employee (verifie par script), mais les densites, les
  vitesses et les couleurs sont des reglages a l'oeil. `/arcencium weather <id>`
  permet de les eprouver une par une.


## 28. La specialisation du personnage *(en conception, valide en partie)*

Le personnage s'ameliore comme une arme, de **+1 a +20**. De +1 a +15 il
gagne des **ailes de cristal prismatique** qui grandissent a CHAQUE palier ;
de +16 a +20 les ailes ne changent plus, chaque palier ajoute une animation
autour du corps (motes en orbite, anneau au sol, trainee, arcs, onde) --
jamais rien au-dessus de la tete. Chaque palier donne des **points de heros**
a repartir dans les voies existantes : **120 points** au total (3 par palier
de +1 a +5, 5 de +6 a +10, 7 de +11 a +15, 9 de +16 a +20).

**Les ailes** : un eventail de lames de cristal qui part de l'epaule, releve
-- davantage de lames vers le haut, peu sous l'horizontale --, avec une
seconde rangee plus courte derriere a partir de +6 ; a +15 les lames du haut
se rapprochent au-dessus de la tete. Couleurs sobres, base argentee. Deux
apparences (Obscures, Givre) utilisent un second motif, a plumes pendantes.
Ecarte par le joueur : les eventails de fee trop colores, le motif « os et
plumes pendantes » pour la base, toute couronne au-dessus de la tete, et des
ailes qui retombent.

**Le materiau** : un objet existant recolore et renomme (une plume, ou un
eclat), jamais un objet fait de zero. Chances de succes decroissantes,
**jamais de retrogradation**, l'echec consomme le materiau.

**Les apparences** se debloquent a +15 par des objets rares (boss puissants,
coffres rares) et changent totalement les ailes. Bonus valides par le joueur :

| Apparence | Comment on l'obtient | Bonus |
|---|---|---|
| **Prismatiques** | les ailes de base, a +15 | +5 % degats elementaires, +5 % vitesse |
| **Obscures** | boss d'element Obscur | +6 % chance critique, +15 % degats critiques, +5 % vitesse |
| **Rubis** | coffres rares seulement, les plus rares | +10 % attaque, +7 % vitesse |
| **Pierres precieuses** | boss puissants | +4 % attaque, defense, vie et element, +5 % vitesse |
| **Aurore** | coffres de sanctuaire | +7 resistance elementaire, -5 % resistances elementaires de l'ennemi, regeneration lente hors combat, +3 % vitesse |
| **Tempete** | boss tue pendant un Orage | +10 % cadence (tir ou corps a corps), +5 % chance de deferlement, +3 % vitesse |
| **Braise** | boss tue pendant les Meteores | +10 % degats de Feu, brulure sur coup critique, +5 % vitesse |
| **Givre** | boss d'element Eau | +6 % esquive, +8 % defense, givre sur coup critique (ralentit, +15 % degats d'Eau subis), +5 % vitesse |
| **Emeraude** | boss final ou coffre ultime | +12 % points de vie, +7 % defense, +8 % vitesse |

### 28.1 Ce qui est construit *(fait, en attente des textures)*

- **Les donnees** : palier (0-20) et apparence dans les donnees persistantes
  du joueur (`Specialization`), copiees a la mort, envoyees a la connexion, a
  chaque nouveau spectateur et a chaque changement (`WingsSyncPayload`, vers
  tous ceux qui voient le joueur -- les ailes se regardent de l'exterieur).
- **Le rendu** (`WingsLayer`) : deux plans textures attaches au torse,
  derriere les omoplates, ouverts vers l'arriere et l'exterieur, qui battent
  lentement et plus vite en mouvement ; envergure de 12 % a +1 a 1,7 bloc a
  +15 (vu en capture : 1,7 bloc faisait des ailes de la taille de la tete ;
  2,6 blocs, racine un peu plus basse et plus ouverte, donne l'envergure
  voulue). Apparences de lumiere en emissif plein feu, Obscures et Papillon
  eclairees par le monde. Verifie en jeu sous Complementary, de dos et de
  face, pour rubis et prismatiques (`verify_wings.sh`, F5 puis F2). La texture est une aile DROITE, racine a 12 % du
  bord gauche et 78 % du haut ; l'aile gauche est son miroir.
- **Les textures** viennent de ChatGPT (`tools/prompts/ailes_specialisation.md`),
  deposees dans `tools/wings_input/wing_<apparence>.png` et importees par
  `tools/wings_import.py` (512 px, detourage d'un fond blanc ou vert si le PNG
  n'est pas transparent). Trois sont peintes et validees : prismatiques,
  rubis, aurore.
- **Commande d'essai** : `/arcencium ailes <palier> [apparence]`.

Abandonne en route, et pourquoi : sept maquettes dessinees par code (eventails,
plumes, coupoles, gemmes, papillon, dragon) et les seize sprites 32x32 de
Placebo recolores -- aucune n'approchait les ailes peintes que le joueur
voulait ; les prompts ChatGPT y sont arrives du premier coup.

### 28.2 La mecanique *(faite)*

Tranche par le joueur : **la specialisation se garde d'une partie a
l'autre**, et le materiau est **la Plume d'Arcencium**.

- **Ou elle vit** : hors de la sauvegarde du monde, qu'une nouvelle partie
  remplace -- dans `<serveur>/emeraldweapons/specialization.json`, par
  joueur (`SpecializationStore`) : palier, apparence, apparences
  debloquees, echecs. Chargee au demarrage du serveur, ecrite a chaque
  changement.
- **La Plume d'Arcencium** (`ArcenciumFeatherItem`, la plume vanilla
  recoloree en prisme) : clic droit = une tentative du palier suivant. Cout
  et chance par palier vise :

  | Palier | +1..+5 | +6..+10 | +11..+15 | +16 | +17 | +18 | +19 | +20 |
  |---|---|---|---|---|---|---|---|---|
  | plumes | 1,1,2,2,3 | 3,4,4,5,5 | 6,6,7,7,8 | 10 | 12 | 14 | 16 | 18 |
  | chance | 100..80 % | 75..55 % | 50..30 % | 25 % | 22 % | 19 % | 16 % | 13 % |

  Jamais de retrogradation ; l'echec consomme les plumes. Esperance : ~130
  plumes pour +15, ~540 pour +20 -- une progression de compte, sur
  plusieurs parties. Chaque reussite rend ses **points de heros** (3, 5, 7,
  9 par tranche de cinq paliers : 120 en tout) directement dans la cagnotte
  de la fiche.
- **Le butin** : la plume tombe des monstres, 6 % + 22 % x (PV / 200), une
  ou deux sur les gros ; la **Plume d'apparence** tombe des puissants (300 PV
  et plus, 35 %) selon leur element (Obscur -> Obscures, Eau -> Givre) ou la
  meteo (Orage -> Tempete, Meteores -> Braise), sinon parmi Pierres
  precieuses, Emeraude, Papillon, Aurore. Le Rubis ne tombe d'aucun monstre :
  coffres rares seulement (a brancher dans les tables de butin).
- **Les apparences** (`SkinFeatherItem`, la meme plume teintee par l'apparence
  qu'elle porte) : clic droit a +15 ou plus debloque et pose l'apparence ;
  une apparence debloquee se reprend librement. Les bonus (section 28,
  tableau valide) s'appliquent a +15 et au-dela (`SkinBonus`) : attaque,
  defense, vie, vitesse et cadence par modificateurs d'attribut ; critique,
  esquive, resistance, percee, declenchement et element au meme endroit que
  la fiche et les runes (`HeroCombat`) ; brulure et givre sur coup critique ;
  regeneration de l'Aurore hors combat.
- **Commandes d'essai** : `/arcencium ailes <palier> [apparence]`,
  `/arcencium ailes tenter`, `/arcencium ailes plumes <n>`,
  `/arcencium ailes apparence <id>`.
- **Les dix ailes sont peintes** (ChatGPT, prompts de
  `tools/prompts/ailes_specialisation.md`) et importees ; envergure 3,4
  blocs a +15 (le joueur voulait +30 %).

Reste : les animations de +16 a +20, le Rubis dans les coffres, la fiche de
heros qui montre le palier, et la vitesse de tir des arcs (la cadence ne
joue que sur les armes de corps a corps).

## 29. Distant Horizons et les animations *(installes en dev, verifies en jeu)*

Le joueur veut l'horizon lointain pour l'immersion. Ce qui a ete mesure avant
de choisir :

- **ATM10 livre deja Distant Horizons 2.2.1-a** (`DistantHorizons-2.2.1-a-1.21.1-neo-fabric.jar`),
  present dans l'instance CUSTOM avec Iris 1.8.8 et Complementary. Le pack le
  livre **rendu desactive** (`rendererMode = DISABLED`, rayon 256) ; l'instance
  CUSTOM l'a active a la main (rayon 512, le 13 juin 2026).
- **Client ou serveur ?** Le rendu et la generation des LOD sont **cote client**.
  En solo, le serveur integre genere le terrain lointain lui-meme. Sur un serveur
  dedie, la 2.2.1 ne genere rien : le client ne voit que ce qu'il a deja explore.
  A partir de la **2.3**, le meme jar installe **aussi sur le serveur** genere les
  LOD et les envoie aux clients. Pour le mode multijoueur, il faut donc DH >= 2.3
  des deux cotes ; sinon, client seul suffit.
- **Iris 1.8.8 accepte toute DH >= 2.0.4** (chaine dans `DHCompat` : "Iris
  requires DH [2.0.4] or DH API version [1.1.0] or newer"), et se branche par
  reflexion sur l'API. Journal du test : "DH Ready, binding Iris event
  handlers... DH Iris events bound". Complementary r5.5.1 a ses programmes
  `dh_terrain` / `dh_water`. Les DH 3.x (2026) changent le moteur de rendu et
  notent elles-memes qu'Iris ne les suit pas encore : a eviter.
- **Versions Modrinth NeoForge 1.21.1** : 2.2.1-a (sept. 2024, celle du pack),
  2.3.6-b (oct. 2025 : support serveur, "fix neoforge server startup crash"),
  2.4.5-b (dec. 2025 : corrections Iris sur NeoForge), 3.0 a 3.2 (2026).

### 29.1 Les reglages, et pourquoi

Machine : Ryzen 7 5800X (8 coeurs / 16 threads), 128 Go de RAM, RTX 3080 Ti
12 Go, 2560x1440. Ce que DH consomme : **du CPU** (il fait tourner le vrai
worldgen sans structures pour le terrain lointain, puis compresse en LOD) et
**de la VRAM** (les mailles). La RAM n'est pas un levier : les LOD vivent dans
une base SQLite par dimension (`saves/<monde>/data/DistantHorizons.sqlite`).

`run/config/DistantHorizons.toml` (copie de la config CUSTOM, meme version,
memes cles) :

| Cle | Valeur | Pourquoi |
|---|---|---|
| `lodChunkRenderDistanceRadius` | 256 | chaque partie se joue sur un monde neuf : ~200 000 chunks a produire, l'horizon s'etend du proche au loin pendant la premiere demi-heure. 512 ne se remplirait jamais en 60 min ; garder 512 pour l'exploration libre sur un monde qui persiste |
| `verticalQuality` / `horizontalQuality` | HIGH / HIGH | 12 Go de VRAM, large |
| `maxHorizontalResolution`, `transparency` | BLOCK, COMPLETE | detail max, eau et verre transparents |
| `distantGeneratorMode` | FEATURES | arbres et vegetation, sans structures (comme le pack) |
| `numberOfWorldGenerationThreads` / ratio | 8 / 0.8 | la moitie des 16 threads, le jeu garde le reste pour son tick et Sodium |
| `numberOfLodBuilderThreads` / ratio | 4 / 0.5 | |
| propagateur / fichiers | 2 / 0.5 chacun | |
| `enableAutoUpdater` | false | DH ne doit pas se mettre a jour seul et casser la compat Iris |
| `rendererMode` | DEFAULT | le pack le livre DISABLED |

Le rayon et la charge CPU se changent a chaud dans le menu DH (touche du mod),
sans redemarrer.

### 29.2 Le test en jeu

`verify_dh.sh` : entre dans la sauvegarde `test`, monte le joueur a y=140 en
spectateur, attend 150 s, capture. Resultat avec Complementary Unbound : les
reliefs au-dela des 12 chunks vanilla sont bien des LOD, rendus par le shader
(fond de brume coherent). En 2 min 30, 693 sections de niveau 0 ecrites dans la
base.

**Le seul bruit** : 260 erreurs `ServerTickEvent error: NullPointerException
LocalPlayer.blockPosition()` pendant les 13 s ou le client compile le shader a
l'entree du monde (le serveur integre tique deja, `Minecraft.player` est encore
null). Bug de la 2.2.1, sans effet : la generation demarre des que le joueur
existe. L'instance CUSTOM n'en a aucune dans son journal du 13 juin (compilation
du shader plus rapide, fenetre plus courte). La 2.4.5-b devrait l'oter ; a
verifier si le joueur accepte le telechargement.

### 29.3 Animations de combat : rien dans ATM10

Le scan des 443 mods de l'instance CUSTOM ne trouve **aucun mod d'animation de
combat ou de deplacement** : `player-animation-lib` n'est qu'une bibliotheque
(Iron's Spellbooks s'en sert) et `cleanswing` empeche juste de frapper l'herbe
a la place du creeper. Les candidats existants pour NeoForge 1.21.1, tous a
telecharger (Modrinth, verifie le 2 sept. 2026) :

| Mod | Ce que ca change | Cote | Poids |
|---|---|---|---|
| Fresh Animations 1.10.4 (pack de ressources) + Entity Model Features 3.3.3 + Entity Texture Features 7.2.1 | les monstres et villageois bougent de facon realiste (marche, tete, membres) | client seul | 2,3 Mo |
| Not Enough Animations 1.12.4 | le joueur : arc, manger, grimper, ramer, carte, objets tenus | client seul | 1,9 Mo |
| First Person Model 2.7.2 | on voit son corps (et ses ailes) a la premiere personne | client seul | 1,6 Mo |
| Better Combat 2.4.0 (+ playerAnimator 2.0.4) | animations d'attaque par type d'arme, allonge, combos ; nos glaive et sceptre demandent un JSON `weapon_attributes` | les deux | 1,2 Mo |
| ParCool 4.0.0.3 | deplacements : roulade, saut de haie, escalade, ramper, saut mural | les deux | 1,1 Mo |
| Camera Overhaul 2.1.1 | inclinaison et inertie de la camera | client seul | 0,1 Mo |
| Epic Fight 21.17.3.1 | refonte totale du combat, monstres re-animes ; lourd, change tout l'equilibre, nos armes a decrire | les deux | 8,6 Mo |
| Physics Mod 3.0.32 | ragdolls a la mort, tissus | client seul | 61,8 Mo |

### 29.4 Ce qui est installe (2 sept. 2026, accord du joueur)

Telecharges depuis Modrinth, SHA-512 verifiees, dans `run/mods` (et
`run/resourcepacks` pour le pack) :

| Fichier | Role | Cote |
|---|---|---|
| `DistantHorizons-2.4.5-b-1.21.1-fabric-neoforge.jar` | remplace la 2.2.1 du pack | client ; **aussi serveur** pour le multijoueur |
| `entity_model_features-3.3.3-1.21-neoforge.jar` + `entity_texture_features-7.2.1-1.21-neoforge.jar` | moteur des modeles animes (EMF exige ETF >= 7.2.0) | client |
| `FreshAnimations_v1.10.4.zip` | pack de ressources : monstres, villageois, animaux animes | client, **a activer** dans `options.txt` (`resourcePacks`) |
| `notenoughanimations-neoforge-1.12.4-mc1.21.1.jar` | animations du joueur (arc, manger, grimper, ramer, carte) | client |
| `bettercombat-neoforge-2.4.0+1.21.1.jar` + `player-animation-lib-forge-2.0.4+1.21.1.jar` (remplace la 2.0.1) + `cloth-config-15.0.140-neoforge.jar` (deja dans ATM10) | animations d'attaque par arme, allonge, enchainements | les deux |

Ecartes par le joueur : First Person Model, ParCool ; par moi : Epic Fight
(refonte totale, equilibre du mode a refaire), Physics Mod (61 Mo, lourd).

**Better Combat et nos armes** : `data/emeraldweapons/weapon_attributes/` declare
`arcencium_glaive` (`parent: bettercombat:glaive`, deux mains, trois coups) et
`oath_blade` (`bettercombat:sword`). **Le sceptre n'a volontairement pas de
fichier** : son tir part du clic gauche (`ArcenciumScepterClient.onAttackInput`),
et Better Combat ne prend le clic que des objets qu'il connait ; son repli par nom
reconnait `sceptre`, `wand`, `staff`, `rod`, pas `scepter`. L'arc reste vanilla
(le repli ne vise que `two_handed_bow`).

**DH 2.4.5 : la config a change de forme** (`_version = 3`) : les threads sont un
seul reglage `[common.multiThreading] numberOfThreads = 8`, ratio 0.8 ; la
generation est dans `[common.worldGenerator]` (donc valable aussi sur un serveur
dedie) ; une section `[server]` regle l'envoi des LOD aux clients (500 Ko/s par
joueur par defaut). La migration a garde le rayon et l'auto-updater mais a remis
la qualite en MEDIUM : HIGH/HIGH reappliques.

**Mesure** : 8 threads, mode FEATURES, sur le monde `test` : 51 puis 72, 81 et
89 chunks/s en montee de regime. A ce rythme un rayon de 64 chunks est plein en
2 min 30, 128 en 10 min, 256 en 45 a 55 min : le bon reglage pour un monde neuf
de 60 minutes. L'erreur `LocalPlayer.blockPosition()` de la 2.2.1 a disparu.
Reste dans le journal, sans effet sur les LOD : `[Supplementaries] Failed to get
Road Sign Block Entity during generation` quand le worldgen de DH pose un panneau
de route dans sa region sans entites de bloc (une dizaine par session).

**Verification en jeu** (`verify_anim.sh`, `verify_anim2.sh`) : tout charge sans
avertissement, pack actif (`Reloading ResourceManager: ... file/FreshAnimations`),
registre d'armes Better Combat synchronise, un zombie tue au glaive (progres
« Chasseur de monstres »), horizon DH a 256 sous Complementary en capture.

**Pour l'instance CUSTOM** (le modpack joue) : memes fichiers a poser, retirer
`DistantHorizons-2.2.1-a` et `player-animation-lib-forge-2.0.1`, activer le pack
dans `options.txt`, reprendre `run/config/DistantHorizons.toml`. Attention :
CUSTOM tourne avec Embeddium et non Sodium ; Iris y est present mais le journal
du 13 juin ne montre pas ses mixins Sodium appliques.

## 30. La derniere partie : l'Arc-en-ciel, le boss, la fin *(fait, verifie en jeu)*

Ce que le cahier promettait des la premiere page : trois ancres, l'Arc-en-ciel,
le boss a son sommet, la Maree qui referme tout. Le joueur l'a demande en ces
mots : « quand on a detruit les trois sanctuaires, l'apparition de la derniere
zone qu'on avait choisie avec le boss et les monstres, et le message de
victoire et/ou de defaite ».

### 30.1 Ce qui se passe

1. **La troisieme ancre tenue** (`GameManager.resolveAnchor`) appelle
   `Finale.begin`. Le titre « L'Arc-en-ciel se leve » reste cinq secondes ; le
   chat donne la distance et la direction, puis le nom du boss.
2. **L'arene** est la **Prison Givree** de Cataclysm (`cataclysm:frosted_prison`,
   choisie par le joueur), posee par le chemin de `/place structure` :
   `Structure.generate` assemble les pieces (103 a l'essai, emprise
   142 x 139 x 174), puis `StructureStart.placeInChunk` les deverse. **Six chunks
   par tick** : d'un seul coup, la pose figeait le serveur 5,2 s (« Running
   5238ms or 104 ticks behind »). Le boss et les gardes viennent quand le
   dernier chunk est pose. Sans Cataclysm : une butte de deepslate.
3. **Le site** : a 300 blocs du village, sur la bissectrice de deux
   sanctuaires, jamais a moins de 200 d'un sanctuaire ; plein est a defaut.
   La commande d'essai le leve a 120 blocs devant le joueur.
4. **Le boss**, tire au sort parmi ce qui est installe : Ignis, Ender Guardian
   (Cataclysm), Liche (Twilight Forest) ; Wither sinon. Il nait au point le
   plus haut pres du centre de l'arene (« a son sommet »), marque
   `emeraldweapons_final_boss`, persistant.
5. **Les gardes** : le Sculk de Deeper and Darker, reserve a l'arene depuis le
   cahier (snapper, centipede, leech, shattered), plus **un seul Traqueur** en
   sentinelle -- il a sa propre barre de boss, dix Traqueurs auraient couvert
   l'ecran. Dix au lever, puis tant que le boss vit, 2 a 3 de plus pres des
   joueurs presents dans l'arene toutes les 45 s (plafond 10). Sans le mod :
   le repli vanilla du palier 3.
6. **La Maree se recentre sur l'arene** (`PrismaticTide` prend `finale()`
   comme centre) : le village est englouti, le dernier quart d'heure se joue
   dans la prison.
7. **Victoire** : le boss meurt (`LivingDeathEvent` sur l'etiquette). Titre
   VICTOIRE en or cinq secondes, son de defi, trois feux d'artifice par joueur,
   le temps de la partie dans le chat, les gardes se dissipent en ames de
   sculk. **Defaite** : le chrono a zero (`GameTicker`) -> `Finale.defeat` :
   titre DEFAITE violet, souffle du Wither, « la Maree a tout recouvert ».
   Cinq secondes apres, le rappel `/arcencium stop`.

### 30.2 L'Arc-en-ciel dans le ciel

L'arene est a 300 blocs : hors distance de rendu, et une balise ne se voit
pas de si loin. L'Arc-en-ciel est donc **dessine sur la coupole**, comme le
voile de meteo (`RainbowArchRenderer`, AFTER_WEATHER, `debugQuads`) : sept
bandes de teinte, un arc dont l'ouverture depend de la distance -- etroit et
bas de loin, au-dessus de la tete quand on est dessous. Ce n'est pas un objet,
c'est une direction : on marche vers l'arc. Le client le sait par
`GameSyncPayload.finalePos` (septieme champ : `composite` s'arrete a six, codec
ecrit a la main). Le panneau des objectifs montre aussi une ligne « ◈ direction
distance » en couleur tournante, et dit « Victoire » ou « Defaite » a la fin.

### 30.3 Essai

`/arcencium finale [boss]` leve l'arene devant le joueur ; `finale win` et
`finale lose` jouent les deux fins. `verify_finale.sh` (scratchpad) : Prison
posee, Ignis au sommet, chat « The Rainbow rises 120 m away, to the S. / Ignis
guards its summit. », « Victory in 7:22 » puis « Time is up », aucune erreur.
Deux pieges rencontres : l'avertissement **« reglages experimentaux »** bloque le
client des que Twilight Forest ou Deeper and Darker entrent dans `run/mods`
(`confirmedExperimentalSettings` mis a 1 dans `level.dat` de la sauvegarde
test) ; et **tuer le client de test ne sauve pas le monde** -- l'etat de partie
sur disque reste celui du dernier arret propre.

`verify_arch.sh` : l'arc vu de 450 m (etroit, au-dessus de la prison), de 250 m
(plus large) et de 69 m (il passe au-dessus de la tete), avec la ligne
« ◈ N 450m » du panneau. La pose par morceaux a pris 6 s sans figer le
serveur (« 103 pieces sur 108 chunks »).

Reste ouvert : le boss tombe-t-il bien du sommet vers la cour ? (Ignis fait
quatre blocs de large ; a voir en jouant.) Et la Liche n'a pas encore ete vue.

## 31. La Forge d'Arcencium *(faite, a valider en jeu)*

Le joueur voulait « un etabli specifique pour monter le stuff, qui montre
clairement les materiaux necessaires selon le niveau d'amelioration et la
probabilite de reussir ». L'Etabli de Sertissage savait forger, mais en
cachant tout : la pierre dans la case d'artefact, le metal pris dans le sac
sans qu'on sache lequel, le tirage au moment de prendre la piece.

### 31.1 Ce que fait la forge

- **Bloc** `arcencium_forge` (`ArcenciumForgeBlock`) : enclume de fer sombre
  au foyer de braises, textures derivees de l'etabli par recoloration
  (`tools` : aucun, c'est un script PIL d'une fois ; voir la texture). Se
  mine a la pioche de fer, eclaire faiblement. Recette : trois lingots
  d'Arcencium, fer / enclume / fer, trois briques de deepslate.
- **Une seule case** (`ArcenciumForgeMenu`). On y vient l'arme en main : elle
  **monte d'elle-meme** sur la forge a l'ouverture (cote serveur, le client
  recoit le contenu). Le metal et la Pierre de Forge restent dans le sac.
- **L'ecran** (`ArcenciumForgeScreen`, 176 x 240) montre tout : le cran
  actuel et le suivant avec sa chance, les pierres portees, puis
  **l'echelle entiere des dix crans** -- metal (icone), `porte/requis` en vert
  ou rouge, nom du metal, chance -- la ligne du prochain cran en surbrillance
  doree, les crans passes coches. Un bouton **Forger** ; le verdict s'affiche
  sous le bouton (reussi +N, echec, materiaux manquants).
- **Le bouton** passe par `clickMenuButton`, le mecanisme vanilla des menus :
  aucun paquet a ecrire, et le serveur revalide piece, cran, pierre et metal
  avant de tirer. On paie d'abord (pierre puis metal), on tire ensuite --
  la regle de l'etabli, inchangee. Le verdict voyage par `ContainerData`.
- **Les regles ne changent pas** : bareme, chances, materiaux et absence de
  retrogradation sont ceux de `Upgrade` (section 22). L'etabli sait toujours
  forger ; la forge est le chemin clair.

### 31.2 Essai

`/arcencium forge` ouvre la forge sans bloc ; `/arcencium upgrade <n>` pose
un cran sur la piece en main. `verify_forge.sh` (scratchpad) : glaive +3, fer,
or, trois pierres, ouverture, deux clics sur Forger par la souris (position
calculee depuis la fenetre), puis le bloc pose.

**Piege du generateur de donnees** : `runData` echoue avec `run/mods` tel
quel -- ce n'est pas nous, c'est **Lootr**, dont le generateur de compat copie
un `logo.png` inexistant (`LootrCompatDataGenerators.gatherData`) des qu'il
recoit `GatherDataEvent`. Il faut sortir `lootr-neoforge-*.jar` de `run/mods`
le temps de la generation, puis le remettre.

## 32. Le premier vrai essai, et ce qu'il a corrige *(2 sept. 2026)*

Quarante minutes de jeu, **premier sanctuaire toujours pas tenu**. Le joueur a
tout releve d'un coup ; chaque point est mesure ci-dessous avant d'etre corrige.

### 32.1 L'Arcencium etait introuvable — quatre goulots, pas un

C'est la monnaie de TOUT le mode (ancres, equipement, runes, amelioration).
Quatre choses le rendaient rare a la fois :

| Goulot | Avant | Apres |
|---|---|---|
| **Le poids en coffre** | l'entree pesait **1 contre 14** dans son lot : une chance sur quinze qu'elle sorte, quelle que soit la pile promise | poids 6 au sanctuaire, 4 ailleurs (aussi frequent que le meilleur du lot) |
| **La pioche** | `needs_diamond_tool` : on trouve un filon a la dixieme minute sans pouvoir le casser | `needs_iron_tool`, et une pioche de fer dans le kit |
| **Le filon** | 4 veines/chunk, taille 6, de -32 a 48 | **9 veines**, taille 8, de -48 a **64** (les grottes de surface comptent) |
| **Les monstres** | n'en lachaient **aucun** | un sur huit, **un sur trois** sous tempete ou Maree (1-2) |

Quantites en coffre relevees : sanctuaire 1-3 → 3-6 / 4-8 / 5-10 selon le
palier ; cathedrale et citadelle 1-3 → 2-5 et jusqu'a 5-10 au tresor. Meteo :
cratere 1-2 → 3-5, cicatrice 1-2 → 2-4, eclats d'orage 2-3 → 4-6.

**La lecon** : quand une ressource semble rare, regarder le POIDS avant la
quantite. Un lot bien dote qui ne sort jamais ne dote rien.

### 32.2 Quatre-vingt-dix minutes

`GAME_MINUTES` 60 → 90, et les phases gardent leurs proportions :
Montee 18 → **27**, Pression 36 → **54**, Assaut 48 → **72**, Fin 60 → **90**.
La Maree part avec la Pression, donc a 54 minutes.

### 32.3 Le confort : ce qu'on ne doit jamais avoir a fabriquer

Le joueur testait dans l'environnement de DEV, ou aucun mod de confort n'etait
installe : ni JEI (donc **aucun moyen de voir les recettes**), ni sac a dos, ni
poubelle, ni tri. Ils sont tous dans le modpack ; ils sont maintenant dans
`run/mods` aussi (`tools/dev_mods.py jei sophisticatedbackpacks trashslot
invtweaks craftingtweaks inventoryessentials actuallyadditions`).

Le kit de depart (`GameManager.equipStarter`) donne en plus :

- **Sac a dos en netherite** (`sophisticatedbackpacks:netherite_backpack`) : le
  plus grand du pack, tous les emplacements ;
- **Etabli de poche** (`actuallyadditions:crafter_on_a_stick`) ;
- **pioche de fer** Efficacite I et **32 torches**.

Resolus par identifiant (`BuiltInRegistries.ITEM.getOptional`) : sans le mod,
on n'a rien et rien ne casse.

**La poubelle** existait deja : c'est **TrashSlot**, une case sous l'inventaire.
**Le tri au clic du milieu** ne marchait plus parce que TROIS mods se
disputaient le clic : les tris de Sophisticated Backpacks et Sophisticated
Storage, et celui d'InvTweaks. Les deux premiers sont debranches, InvTweaks
garde le clic du milieu (« trier ce qui est sous le curseur ») dans `run/` et
dans l'instance CUSTOM.

### 32.4 Les reperes, enfin trouvables

La Cathedrale et la Citadelle existaient depuis longtemps et **n'apparaissaient
jamais** : trois biomes seulement (marais, marais de paletuviers, foret sombre)
et 96 chunks d'ecart, soit 1536 blocs — la zone de jeu fait 750 de rayon.

- biomes : 3 → **28 terres** (plaines, forets, taigas, savanes, jungles, deserts…) ;
- ecart : cathedrale 96/40 → **40/16** (~640 blocs), citadelle 60/24 → **28/11** ;
- a l'ouverture du jeu, `GameManager.announceLandmarks` annonce la distance et
  la direction de chacune (tags `emeraldweapons:arcencium_cathedral` /
  `arcencium_citadel`, recherche a 6 chunks de rayon).

Ce sont des objectifs **optionnels**, plus faciles qu'un sanctuaire, et le
meilleur rendement en Arcencium du mode.

### 32.5 Les lags

Mesure dans le journal de SA partie (`run/logs`, monde `Try1`, 22h45–23h25) :
**27 « Can't keep up »**, dont deux de 10 et 12 secondes, et des arrets de 2 a
4 secondes toutes les minutes. Entre eux, les lignes des threads de generation
de Distant Horizons.

C'est ma faute : j'avais regle DH sur **8 threads a 0,8** de temps de calcul —
la moitie du processeur, en permanence, pendant que le serveur integre tique.
Ramene a **4 threads a 0,35**, rayon **192** au lieu de 256. L'horizon se
remplit un peu moins vite ; le jeu reste fluide. Config recopiee dans CUSTOM.
Verifie apres coup : **zero** « Can't keep up » sur la session d'essai.

Second levier, valide par le joueur : l'instance CUSTOM allouait **60 Go** de
tas Java. Un tas enorme n'accelere rien -- Minecraft n'en utilise qu'une
fraction -- mais allonge les pauses du ramasse-miettes, qui se voient comme des
saccades. Ramene a **16 Go** (`minecraftinstance.json`, `allocatedMemory`
60000 → 16384 ; l'ancien fichier est garde en `.bak-60go`). A faire **CurseForge
ferme**, sinon l'application reecrit le fichier en quittant.

## 33. Le deuxieme retour du joueur *(3 sept. 2026)*

### 33.1 Le profil importe plantait : c'etait nous

`Mod 'architectury' is not available!` en tete du rapport -- un leurre. Plus
haut dans le journal : **`Failed to register class ArcenciumBowClient with
@EventBusSubscriber`** : la classe ecoute `FMLClientSetupEvent`, un evenement
du **bus de mod**, sans `bus = Bus.MOD`. NeoForge **21.1.193** (le dev) devine le
bus tout seul ; **21.1.174** (celui de CurseForge et de l'instance CUSTOM)
refuse, notre mod ne se construit pas, et le premier mod qui parle a
Architectury tombe sur un chargement casse. Corrige d'un mot ; les neuf autres
abonnes au bus de mod l'ecrivaient deja.

**La lecon** : le dev tourne sur un NeoForge plus recent que le pack. Un
plantage qui n'apparait QUE dans l'instance CurseForge vient de la, avant
toute autre hypothese.

### 33.2 « Le jeu est en anglais »

Le joueur joue en **fr_ch**. Minecraft ne retombe pas sur `fr_fr` pour une
autre variante du francais : il retombe sur l'anglais. `fr_ch.json` et
`fr_ca.json` sont des copies de `fr_fr.json`, et soixante-dix cles qui etaient
restees en anglais dans `fr_fr` (les blocs, quelques raretes) sont traduites.

### 33.3 La fete (`util/Celebration`)

Une reussite ne disait rien : une ligne grise et un son d'enclume. Maintenant,
partout la meme chose -- **titre plein ecran** dans la couleur de l'evenement,
gerbe de particules autour du joueur, deux sons, et un **feu d'artifice** pour
les grandes marches : +8 et au-dela a la forge et a l'etabli, rang 5 et plus
pour la rarete, paliers ronds (+5, +10, +15, +20) pour la specialisation.

### 33.4 L'Autel de Specialisation

Le pendant de la Forge pour le personnage : bloc `specialization_altar`
(forge teintee violet, cristal pale au centre), menu sans case -- les plumes
restent dans le sac -- et bouton **Tenter** qui appelle `Specialization.tryUpgrade`,
la meme routine que la plume en clic droit : une regle, deux portes. L'ecran
montre les **vingt paliers en deux colonnes** (plumes portees / requises,
chance), le prochain surligne. Recette : Arcencium, plumes autour d'un bloc
d'amethyste, deepslate. `/arcencium autel` pour l'essai.

**L'economie**, comme le joueur l'a voulu : « facile parce qu'on en ramasse
beaucoup, pas parce qu'il en faut peu ». Couts ×2,5 (296 plumes de +0 a +20 a
100 %) ; drops de 6 %+22 %·pv/200 a **25 %+40 %·pv/200**, 1 a 3 plumes sur les
puissants. Mesure : ~70 plumes attendues pour +10, ~190 pour +15, ~650 pour +20,
et une partie en rapporte 150 a 180. Le +20 se gagne sur plusieurs parties. La
Pierre de Forge passe de 12 a 20 %, 1 a 3.

### 33.5 Les artefacts, enfin

- **Les notres tombent des monstres** : la table de la section 9.3 n'avait
  jamais ete ecrite. Sous meteo agressive et a ciel ouvert, 4 / 8 / 14 / 22 %
  selon les ancres tenues, double pour les puissants ; les monstres de tempete
  et de Maree y ont droit sans condition. En coffre, le lot « vide » passe de
  96 a 40 : 44 % d'artefact par coffre au lieu de 25.
- **Ceux du modpack** (`compat/ModAccessories`) : Artifacts (49) et Relics (30)
  tires dans le registre par espace de noms, meme chance. Aucune classe des
  deux mods n'est citee.
- **Les reliques arrivent etudiees** (`compat/RelicResearch`) : Relics
  verrouille chaque capacite derriere une enigme d'etoiles a relier. Par
  reflexion sur `IRelicItem.setAbilityResearched`, tout ce que le joueur porte
  est marque etudie une fois par seconde, d'ou que cela vienne.

### 33.6 Les reperes colles au village

`random_spread` ne connait pas le village. Une **zone d'exclusion** de 12
chunks autour de `arcencium_villages` sur les deux ensembles : la cathedrale et
la citadelle se trouvent, mais a une marche.

### 33.7 Les lags au combat

Le journal de sa session ne montre que deux arrets, a la mise en place. Le reste
est cote client, et le client de dev tournait avec le **tas par defaut : 32 Go**
(le quart de la machine), le meme mal que l'instance a 60 Go : de longues pauses
du ramasse-miettes qui se voient quand on frappe. `build.gradle` fixe desormais
**8 a 16 Go** avec G1 regle court pour toutes les configurations de lancement.

Un serveur local n'y changerait rien : le serveur integre tourne deja sur son
propre thread ; le probleme etait la memoire du client.

### 13.3 Le menu principal *(refait)*

Le profil importe affichait le menu d'ATM10 : « Modpack Background (Please
Change Me) », « LOGO TEXT HERE Est. 2019 », un « Custom Button » et un bouton
d'affiliation Akliz. Tout cela vit dans **`packmenu/resources`** de l'instance
-- un pack de ressources ordinaire lu par le mod PackMenu :

| Quoi | Ou |
|---|---|
| Le fond | `assets/packmenu/textures/gui/background.png` (1920x1080) |
| Le logo | `assets/packmenu/textures/gui/logo.png` (300x300, dessine a 100x100) |
| Les boutons | un JSON par bouton dans `assets/packmenu/buttons/` |
| Leurs textes | `assets/packmenu/lang/en_us.json` |
| Le titre, le panorama, la position du logo | `config/packmenu.cfg` |
| **Le nom en bas a gauche** | ailleurs : `config/bcc-common.toml`, `modpackName` |

Fait : fond = une vraie image du mode (le village et l'horizon sous Distant
Horizons, recadree hors de l'interface) ; logo = l'embleme du mode (pyramide a
degres, ancre prismatique, arc-en-ciel, `tools/pack/packmenu/`) ; les deux
boutons de demonstration supprimes ; `modpackName = "Mode Arcencium"`,
version 1.1.0. `tools/export_modpack.py` emporte desormais le dossier
`packmenu`, donc le menu voyage avec le profil.

**A refaire quand le jeu sera ferme** : le fond vient d'une capture 854x480
recadree et agrandie. Une vraie prise en 1920x1080, interface cachee (F1),
demande `overrideWidth`/`overrideHeight` dans `run/options.txt` et un client
libre -- `shoot_menu.sh` (scratchpad) le fait, il refuse tant qu'une partie
tourne.

## 34. Trois bugs de jeu, et la plume *(3 sept. 2026)*

### 34.1 La Brume Prismatique brillait la nuit

Sous le shader, en pleine nuit, la brume devenait des **taches blanches
lumineuses** entre les arbres. Le voile se dessine en geometrie SANS lumiere
(`debugQuads`) : sa couleur est la meme a midi et a minuit. De jour, un pastel
clair passe pour de la brume ; la nuit, il devient une lampe.

`SkyVeilRenderer` multiplie desormais la couleur du voile par la clarte du
ciel : `1 - getStarBrightness()`, avec un plancher a 0,16 pour qu'il reste
lisible. L'Orage garde son eclat d'eclair (`max(clarte, flash)`), sinon la
foudre ne se verrait plus la nuit.

**La lecon** : tout ce qu'on dessine sans lumiere doit suivre le ciel a la main,
sinon il brille la nuit.

### 34.2 Les pretres et les pyromanciens ne se battaient pas

Chez Iron's Spellbooks, **`PriestEntity`, `PyromancerEntity` et
`ApothecaristEntity` heritent de `NeutralWizard`** : ce sont des MARCHANDS. Ils
ne sont pas passifs par accident, ils sont concus pour commercer. Deux des
trois sorciers du palier 2 etaient donc des figurants.

Verifie dans le jar : implementent `Enemy` -- `cultist`, `keeper`,
`cryomancer`, `necromancer`, `archevoker`, `fire_boss`. Le vivier du palier 2
prend maintenant `cultist` et `keeper` a la place du pyromancien et du pretre.
La garnison des sanctuaires, qui tire du palier 2, en profite.

### 34.3 Les coffres des tours n'etaient pas defendus

Le joueur a trouve la faille : entrer dans le sanctuaire, monter la vis d'une
tour, vider quatorze coffres, ressortir -- sans un combat.

La cause tient en une ligne : `restrictTo(centre, 40)`. **Tous** les
defenseurs etaient attaches au CENTRE du sanctuaire, et leur
`MoveTowardsRestrictionGoal` les y ramenait ; ils quittaient donc les tours
pour s'agglutiner dans la cour. Un garde retenu par le centre n'est pas un
garde de tour.

- `SanctuaryGarrison.spawnGuard` attache chacun a SON poste (rayon 12) ;
- `postGuard(level, pos, rayon)` pose un gardien attache de pres ;
- `Sanctuary.towerInterior` en pose **un par palier** avec les deux coffres,
  rayon 5 : il ne descend pas, et on ne peut pas l'attirer dehors ;
- la salle du tresor en recoit **trois**, rayon 6.

### 34.4 La plume ne monte plus rien toute seule

Demande deja faite, mal appliquee : la Plume d'Arcencium montait un palier au
clic droit, sans montrer ni le cout, ni la chance, ni le gain. Elle renvoie
maintenant a l'**Autel de Specialisation** (section 33.4), qui est le seul
chemin -- comme la Forge l'est pour les armes.

### 34.5 L'Aurore servait a rien

« Elle est jolie, mais elle n'apporte rien de bien et rien de mal », et c'est
l'une des deux seules meteos du debut de partie : une fenetre sur cinq gaspillee.

Le cahier lui donnait pourtant un role -- « les veines d'Arcencium proches
scintillent : sous terre, c'est un detecteur, le moment de descendre miner ».
Le code faisait bien quelque chose, mais deux details le rendaient invisible :

1. la sonde cherchait dans un **cube de douze blocs**, donc il fallait deja
   etre sur la veine ;
2. elle posait ses lucioles **sur le filon**, c'est-a-dire DANS la pierre, ou
   personne ne les voit.

Refait : la sonde balaie **quarante blocs** autour du joueur et envoie un **rai
de lumiere du filon jusqu'a six blocs au-dessus du sol**. Depuis la surface, on
voit des colonnes prismatiques sortir de terre, et l'on sait ou creuser. Six au
plus par joueur, une par colonne, rafraichies toutes les trois secondes.

**Le cout tenu** : parcourir 80x64x80 blocs par joueur et par seconde serait
cent mille lectures. On interroge d'abord la **palette de chaque section de
chunk** (`LevelChunkSection.maybeHas`) : une section sans Arcencium repond non
sans qu'on l'ouvre, et il n'en reste qu'une poignee a lire.

Et pour recompenser celui qui creuse, pas seulement celui qui regarde : **un
morceau d'Arcencium brut de plus (1-2) par filon casse pendant l'Aurore**.
Sous-titre refait : « Les veines d'Arcencium percent le sol. Descendez miner. »

### 34.6 Le niveau de Heros se perdait a la mort

Une heure de jeu effacee par une chute. La cause est vieille comme les mods :
**a la mort, Minecraft ne ressuscite pas le joueur, il en construit un autre**
et ne recopie qu'une poignee de choses. Le niveau de Heros, son experience, ses
points places et son element vivent dans `player.getPersistentData()` -- qui
reste sur le cadavre.

`util/PlayerPersistence` ecoute `PlayerEvent.Clone` et recopie le compose
entier, cle par cle, sans ecraser ce que le jeu a deja copie. Tout y passe : la
Rage du Glaive, la Surcharge, les refroidissements -- ils sont tous dates, ce
qui doit expirer expirera seul. Les attributs se remettent d'eux-memes :
`HeroEvents.onTick` reapplique la fiche et la renvoie au client periodiquement.

**La regle, deja notee pour la synchronisation, se double d'une seconde :**
`getPersistentData()` ne traverse ni le RESEAU (il faut un paquet) ni la MORT
(il faut `PlayerEvent.Clone`).

**Pour reparer une partie en cours** : `/arcencium hero level <niveaux>` rend
les niveaux perdus, `/arcencium hero xp <montant>` l'experience.

### 34.7 Le halo de l'arme restait a la hanche

Depuis Better Combat, l'arme se tient en travers du corps et sa lueur restait
la ou le vanilla met la main. Cause mesuree dans le jar de playerAnimator :
`HeldItemMixin.changeItemLocation` se greffe sur le calque vanilla de l'objet
tenu et applique, juste avant de dessiner, l'os **« rightItem » /
« leftItem »** de l'animation -- echelle, position (en seiziemes), rotations
Z, Y, X (radians). Notre calque de halo rejouait les transformations vanilla et
s'arretait la.

`client/compat/AnimatedHand` lit le meme os **par reflexion** (playerAnimator
n'est pas une dependance) et `UpgradeHandLayer` l'applique apres ses
retournements de bras. Sans playerAnimator, sans animation active, ou sur un
porteur qu'il n'anime pas (monstre), rien ne change.

### 34.8 Les ailes fantomatiques

« Certaines sont tres belles, on voit leur ombre ; la majorite sont vitreuses,
sans ombre. » Les deux « belles » sont Obscures et Papillon : les seules
rendues en MATIERE. Les huit autres etaient en `entityTranslucentEmissive` --
plein feu et translucide, ce qui, par construction, ne projette pas d'ombre
sous un shader et laisse voir a travers.

Desormais **toutes** les ailes se rendent d'abord en decoupe opaque eclairee
par le monde (`entityCutoutNoCull`) : un corps, une ombre. Les apparences de
lumiere recoivent par-dessus une seconde passe emissive translucide (alpha
150, teinte de la peau) qui les fait luire la nuit sans les rendre
fantomatiques.

### 34.9 Deux choses qui ne sont pas a nous

- **Plantage en recherche creative** : `PerkItem.appendHoverText` d'**Ars
  Nouveau 5.8.3** appelle `InputConstants.isKeyDown` (GLFW) depuis le thread
  ou Minecraft construit l'index de recherche des infobulles -- « GL error
  off-thread ». Pas une ligne a nous dans la trace. Mettre Ars Nouveau a jour
  (5.13.1) est risque : sept extensions Ars et six mods en dependent, tous
  epingles par ATM10. **Contournement** : chercher avec JEI (panneau de
  droite), pas avec l'onglet de recherche de l'inventaire creatif.
- **« All The Mods 10 » en bas a gauche** : ce n'est pas BCC (corrige pour
  rien) mais **AllTheTweaks**, qui l'ecrit en dur selon son « pack mode ». Le
  mod ne fournit que cela, Discord et quelques blocs-logos ; rien n'en depend.
  Il sort du profil des que le jeu est ferme (jar verrouille tant qu'il tourne).

## 35. L'armure amelioree, troisieme version : le lisere et la gravure *(3 sept. 2026)*

### 35.1 Pourquoi la deuxieme a echoue

La coque gonflee et translucide de la section 26 « respirait » autour du
corps. En 3D, cela se lit comme du **cellophane colore**, et le blanc pur des
+7 et +10 ecrasait la piece. Le joueur : « pas beau du tout ». L'aura de
NosTale est un sprite 2D ; un maillage gonfle n'en est pas la traduction.

### 35.2 Le lisere (`client/ModRenderTypes.rim`, `UpgradeArmorLayer`)

On ne dessine que le **contour**. La coque est rendue en ne gardant que ses
**faces arriere** : elles sont de l'autre cote du corps, le test de profondeur
les cache partout ou le corps est devant, et il n'en survit qu'un trait au bord
de la silhouette, large comme le debord de la coque. Aucun shader.

**Premiere tentative, ratee** : inverser l'elimination dans l'etat GL
(`glCullFace(GL_FRONT)` dans le creneau de superposition du type de rendu). En
jeu la coque s'est dessinee PLEINE : l'ordre n'a pas survecu au pipeline --
Sodium et Iris tiennent l'etat de rendu a leur compte. **Ce qui marche** : ne
pas toucher au pilote et retourner les faces elles-memes. `ModRenderTypes.flipped`
enveloppe le tampon et rejoue les quatre sommets de chaque quad a l'envers ;
une face avant retournee est une face arriere, et l'elimination ordinaire fait
le reste, quel que soit le moteur.

Trois coques, pour trois epaisseurs (debord sur l'armure exterieure gonflee
d'un) : fine 1,35, moyenne 1,7, large 2,5. Translucide et non additif : le
trait se voit sur la neige comme dans le noir.

### 35.3 La palette, et l'echelle

Le joueur a choisi la palette du mode plutot que le cycle de NosTale :

| Cran | Couleur | Trait | En plus |
|---|---|---|---|
| +1, +2 | blanc froid | fin | -- |
| +3, +4 | blanc froid | moyen | -- |
| +5 / +6 / +7 | or / turquoise / violet | moyen | -- |
| +8 / +9 | or / turquoise | **double** : trait moyen net + voile large | **pulsation** |
| +10 | **prismatique** (la teinte tourne en 6 s) | double | pulsation |

La **pulsation** n'est pas une respiration : une seule onde part des pieds et
gagne la tete en 2,2 s (`UpgradeGlow.pulse`), chaque piece s'allume a son
passage. C'est la vague de la lame, portee au corps.

`item/UpgradeGlow` reste la table unique : le halo de la lame, ses particules
et l'armure suivent la meme palette -- une lame +10 tourne aussi.

### 35.4 La gravure (armure d'Arcencium seulement)

Les **jointures des plaques**, relevees dans la texture de l'armure elle-meme
(`tools/armor_engraving.py` : saut de luminance entre texels voisins, bord
exterieur des pieces), en blanc sur fond transparent. `ArcenciumArmorLayer`
les rend apres les fissures, emissives et translucides, dans la couleur du
cran : faibles de +1 a +4, franches de +5 a +7, pleines et au passage de l'onde
a partir de +8. Une amelioration ajoute ; la piece reste dessous.

Les autres armures du modpack n'ont pas de gravure -- il faudrait un calque par
texture -- et gardent le lisere seul.

## 36. Le debut de partie, deuxieme lot *(4 sept. 2026)*

### 36.1 L'atelier du village (`game/Workshop`)

Les trois stations -- Forge d'Arcencium, etabli de sertissage, Autel de
Specialisation -- sont posees a la mise en place, a **douze blocs plein est
de la Lame**, sur une dalle de briques de gangue avec deux lanternes. Le joueur
l'a voulu pour donner une raison de REVENIR au village : sans lui, les stations
se fabriquent (Arcencium, plumes, amethyste) et personne ne les a avant la
deuxieme moitie de partie.

### 36.2 L'equipement vanilla (`item/GearEligibility`)

Toutes les **epees** et toutes les **armures** de l'espace de noms `minecraft`
passent par les trois systemes, avec des plafonds :

| | Pieces du mode | Pieces vanilla |
|---|---|---|
| Amelioration | +10 | **+7** -- puis « Trop faible pour aller au-dela » |
| Rarete | Phenomenal (8) | **Ancestral (5)** -- l'eclat ne fait rien, rien n'est consomme |
| Runes | rang ≤ rarete | rang ≤ rarete, donc **5 au plus** |

Les pieces des autres mods ne passent pas : on ne connait ni leur force ni
leur equilibre. Le bonus de rarete et d'amelioration s'appliquait deja a tout
ce qui porte des degats ou de l'armure (`RarityStats`) ; seules les portes
etaient fermees.

### 36.3 Les runes, comme le joueur les voulait

Le rang donnait un **schema fixe** : une Legendaire avait toujours cinq
options et toujours un S. Maintenant :

- le **nombre d'options est tire** entre le schema moins deux (une au moins)
  et le schema entier -- une Legendaire en a 3, 4 ou 5 ; une Phenomenale 4 a 6 ;
- les **grades sont tires sans remise dans le vivier du rang** : « CBAAS »
  n'est plus une suite imposee mais cinq lettres dont on en prend `count`. Le
  S n'est plus garanti, il est possible ;
- chaque option tire sa valeur entre **68 %** du maximum et le maximum (les
  degats critiques : +39 a +57 %, les chiffres du joueur) ;
- **les runes tombent facilement** : 9 % de base (3 % avant), +11 % sur les
  betes coriaces ;
- **le rang suit l'heure** : Exploration ≤ 3, Montee ≤ 5, tout ouvert des la
  Pression -- combine au plafond par points de vie ; sous le plafond un rang
  pese `plafond - rang + 2`, et les boss tirent deux fois en gardant le
  meilleur. **Mesure** (483 monstres, trois boss, 3 000 parties simulees) :
  63 runes par partie, un rang 7+ dans 25 % des parties, un rang 8 dans 2 %.
  Avec le 8 reserve a l'Assaut et un poids en `+1`, il ne sortait dans AUCUNE
  partie : un rang qu'on ne voit jamais n'est pas rare, il est absent.

### 36.4 Les ailes portent (`client/WingsFlightClient`, `specialization/WingsFlight`)

En l'air, touche Saut tenue : des +5 la chute se freine, des +10 on plane
(une poussee vers le regard), a +15 presque une elytre, a **+20 le double
saut** (le meme que les Bottes d'Eclair). Le plane se calcule sur le CLIENT --
le mouvement d'un joueur est pilote par son client -- et le serveur efface les
degats de chute a proportion (67 % pardonnes a +5, tout a +15). On ne monte
jamais : un plane descend toujours, c'est ce qui le laisse honnete.

### 36.5 Les chiffres de degats, enfin visibles

Ils existaient (`DamagePopClient`) mais etaient dessines DANS le monde, a
l'etape « apres les particules » -- que le pipeline d'Iris ne rend pas. Ils
sont maintenant projetes sur l'**interface** : on retient les matrices de la
camera a chaque image, on projette la position du coup a l'ecran, on ecrit
le chiffre la. Le HUD est dessine apres le shader, quel que soit le shader.
Le critique reste plus gros, dore, precede d'un eclair, et il bondit.

### 36.6 Les Ailes du Souverain Astral

Trois propositions dans `tools/prompts/ailes_souverain_astral.md` (Couronne
d'Astres, Firmament Brise, Aurore Souveraine) : apparence, bonus, animation
ajoutee par le mod, prompt. Le joueur choisit ; l'apparence, son bonus et son
animation viendront ensuite.

## 37. La Traque, les hauts rangs de rune, la courbe d'amelioration *(4 sept. 2026)*

### 37.1 « Il n'y a pas assez de monstres »

Le joueur cherchait des monstres a farmer et n'en trouvait pas. La cause n'est
pas un reglage mais une consequence : **le mode se joue a midi**
(`WorldSetup` fixe l'heure a 1000, la meteo la retient), or Minecraft ne fait
apparaitre d'hostiles a ciel ouvert que dans le noir. Le bestiaire vivait dans
les grottes pendant que la partie se joue en surface -- et la partie DEMANDE de
farmer : runes, plumes, Arcencium.

`game/Prowl` ajoute une **pression**, sans toucher aux regles d'apparition du
jeu. Toutes les cinq secondes, on compte les hostiles autour de chaque joueur ;
s'il en manque, on en pose un ou deux **derriere lui**, sur un anneau de 22 a
38 blocs. Le nombre vise suit la phase :

| Phase | Hostiles vises dans 40 blocs | Vivier |
|---|---|---|
| Prologue | 0 *(le siege suffit)* | -- |
| Exploration | 10 | palier 1 |
| Montee | 14 | palier 2 |
| Pression | 18 | palier 3 |
| Assaut, Fin | 22 | palier 3 |

Trois garde-fous : la **zone sure du village** (rien n'apparait dans
quarante-huit blocs, mais la passe continue -- les monstres se posent AUTOUR) ;
les traques **ne sont pas persistants**, ils s'effacent d'eux-memes et rien ne
s'accumule ; et un **casque force** sur la tete, sans quoi la moitie du vivier
vanilla brule au soleil -- on aurait peuple le monde de torches.

### 37.1 ter Le compte se fait a l'etage du joueur

Premiere mesure de la version corrigee : **zero pose en une minute**. La cause
etait le volume du compte -- un cube de RADIUS de demi-cote, soit cent
quatre-vingt-douze blocs d'arete, qui ramassait **tous les monstres des grottes
sous les pieds du joueur**. Huit y sont toujours ; la cible etait donc toujours
atteinte, et la Traque ne posait jamais rien.

On ne compte plus que sur vingt blocs de hauteur : c'est bien d'un PAYSAGE
qu'il s'agit, pas d'une colonne jusqu'au socle du monde.

### 37.1 bis On peuple, on ne chasse pas *(corrige apres essai)*

La premiere version posait les monstres a **vingt-deux blocs** et leur
**donnait le joueur pour cible**. Le joueur : « je me fais harceler non-stop,
ce n'est pas le but ; c'est a moi d'aller vers eux, pas a eux d'etre a cote de
moi ». Il a raison, et l'erreur etait de conception : j'avais ecrit une
PRESSION la ou il fallait une POPULATION.

| | Avant | Maintenant |
|---|---|---|
| Anneau d'apparition | 22-38 blocs | **48-96 blocs** |
| Cible designee | le joueur | **aucune** |
| Rayon du compte | 40 blocs | **96 blocs** |
| Vises (Exploration → Assaut) | 10-22 | **8-20** |
| Village | la passe s'arretait | **zone sure de 48 blocs, la passe continue** |

Le chiffre vise decrit desormais une **densite de paysage** : sur un disque de
quatre-vingt-seize blocs, huit a vingt silhouettes, c'est un monde habite qu'on
traverse -- et non une meute au coude. Et comme aucun d'eux ne recoit d'ordre,
ils ne viennent que si l'on s'approche.

### 37.2 Les rangs 7 et 8 de rune existent enfin

Le joueur : « l'objectif c'est quand meme d'avoir la possibilite d'obtenir des
runes rang 7 et 8, juste moins frequemment ». Or ils sortaient dans 2 % des
parties quoi qu'on fasse du tirage -- et j'avais d'abord cherche la correction
du mauvais cote.

**Le goulot n'etait pas le tirage, c'etait le plafond par points de vie** :
il fallait 400 PV pour ouvrir le rang 8, et seuls les trois boss d'une partie
y arrivaient. La table descend donc d'un cran -- une bete a 200 PV (monstre de
siege tardif, seigneur de Maree) peut donner du rang 8 :

| PV max | < 15 | < 30 | < 60 | < 100 | < 200 | ≥ 200 |
|---|---|---|---|---|---|---|
| Rang maximum | 3 | 4 | 5 | 6 | 7 | 8 |

**Mesure**, avec la Traque qui double le bestiaire croise : 116 runes par
partie, un rang 7 ou plus dans **76 %** des parties, un rang 8 dans **34 %**.
Par rune : rang 1 une fois sur trois, rang 7 une fois sur cent, rang 8 une fois
sur deux cent cinquante. Possibles, et bien plus rares que les autres.

### 37.3 Le +10 ne double plus les degats

« Deux cents pour cent au plus dix, c'est beaucoup trop » -- et c'est juste :
une arme qui triple ses degats termine seule une partie de quatre-vingt-dix
minutes, et la rarete, les runes et la fiche du Heros deviennent decoratives.

Le plafond descend a **+110 %**, la FORME est conservee -- c'est elle qui compte :

| Cran | +1 | +2 | +3 | +4 | +5 | +6 | +7 | +8 | +9 | +10 |
|---|---|---|---|---|---|---|---|---|---|---|
| Avant | 10 | 15 | 22 | 32 | 43 | 54 | 65 | 90 | 120 | 200 |
| **Maintenant** | 5 | 9 | 13 | 18 | 24 | 31 | 39 | **55** | **75** | **110** |

Les trois derniers crans valent toujours a eux seuls plus que les sept premiers
reunis (240 contre 139) : c'est bien a partir du +8 qu'on gagne gros. Et
l'equipement vanilla, plafonne a +7, s'arrete a +39 % -- l'ecart avec les armes
du mode se creuse au bon endroit.

## 38. Voir loin : ce qui etouffait Distant Horizons *(4 sept. 2026)*

« Dans certaines videos on voit vraiment tres loin, et dans mon mode pas tant
que ca. » Trois causes, mesurees -- et **deux ne venaient pas de DH**.

### 38.1 Notre propre brouillard (la cause principale)

`WeatherClient.onRenderFog` fixait le plan lointain a **56 a 210 blocs** selon
la meteo. DH en affiche **4 096**. On coupait donc a **2 a 7 %** de ce qu'il
sait montrer -- et comme une meteo du mode tourne presque en permanence apres
l'Exploration, on ne voyait quasiment jamais loin. Ce n'etait pas DH, c'etait
nous.

Une seule meteo est vraiment un brouillard, et son nom le dit : la **Brume
Prismatique** (72 blocs, c'est tout son propos). Les autres teintent le ciel et
assombrissent ; elles n'ont aucune raison de fermer l'horizon :

| Meteo | Avant | Maintenant |
|---|---|---|
| Brume Prismatique | 56 | **72** *(c'est un brouillard)* |
| Orage Prismatique | 84 | **420** |
| Nuit d'Arcencium | 96 | **520** *(il fait noir, ce n'est pas du brouillard)* |
| Dechirure | 140 | **620** |
| Meteores | 180 | **780** |
| Aurore | 210 | **1 400** |

### 38.2 Le brouillard propre a DH

`farFogStart` valait **0,4** : DH commencait a voiler des 40 % de sa portee,
en exponentiel carre a densite 2,5. La moitie lointaine s'effacait toute
seule. Et le brouillard de HAUTEUR, a densite **20** sous y=80, effacait les
plaines basses -- exactement les « structures mal chargees au loin ».

Profil pose (`tools/dh_profile.py`, applique aux trois configurations) :
`farFogStart` 0,75 · `farFogDensity` 1,0 · `heightFogDensity` 3,0 ·
`heightFogEnd` 0,9.

### 38.3 La generation etait bridee -- par moi

Quatre fils a 35 % du temps : reglage pris le soir ou l'on cherchait la cause
des lags. **Cette cause etait le tas de 32 Go**, corrige depuis (§33.7). Le
brida est donc reste sans raison, et le relief lointain mettait un temps fou a
se construire.

Sur un Ryzen 5800X (seize fils) : **8 fils a 70 %**, limite de requetes 20 →
50, portee 192 → **256 chunks (4 096 blocs)**, qualite verticale et horizontale
en EXTREME.

### 38.4 Ce que le profil ne peut pas faire

DH **n'affiche que ce qu'il a deja genere**. Un monde neuf montre peu, quel que
soit le reglage ; les videos ou l'on voit a perte de vue sont tournees sur des
mondes ou DH a tourne des heures, ou pre-generes. Deux remedes possibles, si le
rendu ne suffit toujours pas :

- laisser une partie tourner une fois : la generation continue en fond ;
- pre-generer avec Chunky autour du village avant de jouer.


## 39. Les Ailes de Pierres Precieuses : belles en image, ternes en jeu *(4 sept. 2026)*

Le joueur les a repeintes et les trouve « trop elevees et trop serrees » une
fois portees. **J'ai verifie avant de conclure**, et ma premiere lecture etait
fausse : le cadrage (boite du dessin dans la toile) et la repartition de la
matiere sont IDENTIQUES a celles du Givre et des Prismatiques, qui rendent tres
bien -- centre de masse a (0,47 ; 0,50) contre (0,51 ; 0,51), meme part de
matiere dans le tiers haut. Ce n'est donc ni un decalage, ni un centrage.

**LA CAUSE ETAIT L'ANCRAGE, et le joueur l'a tenu bon contre deux de mes
diagnostics.** Le calque posait TOUTES les ailes sur le meme point de leur
toile -- (0,12 ; 0,78) ecrit en dur. Or chaque peinture place sa racine ou elle
veut. Releve (centre de masse des 8 % de matiere les plus proches du coin
bas-gauche) :

| Aile | racine (u ; v) |
|---|---|
| Obscures | (0,12 ; 0,85) |
| Prismatiques, Rubis, Aurore | (0,14-0,15 ; 0,85-0,87) |
| Givre, Braise, Tempete, Emeraude | (0,16-0,17 ; 0,83-0,85) |
| Papillon | (0,21 ; 0,79) |
| **Pierres Precieuses** | **(0,21 ; 0,76)** |

Toutes etaient donc dessinees un peu trop haut, et les Pierres Precieuses --
racine la plus haute ET la plus rentree -- l'etaient le plus : « trop elevees
et trop serrees », mot pour mot. `WingSkin` porte desormais la racine de
chaque apparence et le calque s'en sert.

**Les deux diagnostics precedents etaient faux**, et il faut le noter parce
qu'ils sont instructifs. J'ai d'abord accuse les branches separees : elles sont
voulues, et le Givre a exactement les memes en rendant tres bien. La mesure a
tranche autrement. En relevant sur les dix ailes l'**etalement de teinte**
(0 = une seule couleur, 1 = arc-en-ciel) et la **saturation moyenne** :

| Aile | Etalement | Saturation |
|---|---|---|
| Givre, Rubis, Tempete, Braise | 0,01 - 0,02 | 0,47 - 0,80 |
| Obscures, Papillon | 0,06 - 0,09 | 0,20 - 0,69 |
| Emeraude, Aurore | 0,16 - 0,17 | 0,44 - 0,71 |
| Prismatiques | 0,33 | **0,16** *(pastel)* |
| **Pierres Precieuses** | **0,56** | **0,71** |

Le jeu d'ailes suit donc une regle que personne n'avait formulee : **soit une
famille de teintes, meme tres saturee ; soit beaucoup de teintes, mais pales**.
Les Pierres Precieuses enfreignent les deux a la fois, et a un bloc de large
l'oeil ne peut plus GROUPER les plumes en un objet -- chacune devient une tache,
et l'ensemble se lit comme des confettis.

**L'epreuve qui tranche** : reduire l'image a 64 pixels, ce que le jeu en fait.
Le Givre et les Prismatiques restent des ailes ; les Pierres Precieuses
deviennent un gribouillis. **Corollaire** : la variete d'une aile a l'autre gagne a
passer par le PATRON plutot que par la couleur.

Ces deux relevés restent vrais et utiles -- ils disent comment une texture se
LIT une fois reduite -- mais ils n'expliquaient pas la plainte du joueur, qui
portait sur le PLACEMENT. Il l'a maintenu deux fois ; il avait raison.

**Le patron retenu** : le **Vitrail** (brief complet dans
`tools/prompts/ailes_pierres_precieuses.md`). De larges panneaux de verre
colore tenus par un plombage noir epais, en deux branches, avec une racine d'or
massive. Le plombage est ce qui manquait : des lignes sombres epaisses
survivent a la reduction et GROUPENT la forme, ce qui autorise enfin des
couleurs nombreuses et franches.

En attendant une repeinture (prompt dans `tools/prompts/ailes_pierres_precieuses.md`) :

- `WingSkin` porte desormais un **ecartement** et une **envergure** par
  apparence. Les Pierres Precieuses recoivent +14 degres et +15 % : les deux
  branches se separent et chaque pierre redevient lisible. Toutes les autres
  gardent zero -- une aile bien composee n'en a pas besoin ;
- `specialization/WingGems` : **les pierres tombent des ailes**, demande du
  joueur. Une gemme toutes les trois tiques s'egrene et s'efface, dans six
  couleurs franches. Aucune texture peinte : on donne un bloc de gemme a la
  particule de poussiere qui tombe, et elle en prend la couleur -- emeraude,
  redstone, lapis, or, amethyste, diamant. Cote serveur, donc visible par
  toute l'equipe.

## 40. Les Ailes du Souverain Astral *(4 sept. 2026)*

Le joueur a choisi le patron A -- **la Couronne d'Astres** -- et son bonus, puis
a peint les deux images : le **Vitrail** pour les Pierres Precieuses, et
l'astrale. Nuit profonde piquetee d'etoiles, nervures d'or, nebuleuse violette
et turquoise au coeur.

### 40.1 L'import : detourer un fond NOIR

`tools/wings_import.py` savait detourer le blanc et le vert. Les deux images
arrivent sur fond **noir opaque**, et un simple seuil de luminance aurait troue
l'aile astrale de part en part -- elle est elle-meme d'un bleu presque noir.

On procede donc **par region** : le fond est la zone sombre CONNEXE qui touche
le bord de l'image (remplissage par diffusion depuis les quatre cotes). Tout ce
qui est sombre mais ENFERME dans le dessin -- l'ombre entre deux plumes, le
creux d'une gemme -- reste opaque. Les bords recoivent un degre d'un pixel pris
de la luminance, pour que la decoupe ne soit pas crenelee.

Les textures passent aussi de 512 a **1024** : ces peintures ont du detail a
garder.

### 40.2 Ce que les deux nouvelles valent, mesure

L'epreuve des 64 pixels, sur fond de ciel et sur fond de nuit :

| Aile | Racine (u ; v) | Lisible reduite |
|---|---|---|
| Pierres Precieuses (vitrail) | (0,12 ; 0,80) | **oui** -- l'or groupe les panneaux, les couleurs se lisent en bandes ordonnees |
| Souverain Astral | (0,18 ; 0,87) | **oui** -- silhouette sombre franche, nebuleuse et nervures d'or au coeur |

Le vitrail regle ce qui clochait : le plombage dore fait exactement le travail
attendu, et les sept teintes ne se lisent plus comme des confettis.

L'astrale est rendue en emissif mais **retenue a 0,72** : plein feu, ses etoiles
se seraient lavees dans la lumiere au lieu de s'allumer.

### 40.3 Le bonus : la Constellation

+12 % de chance de critique et +20 % de degats critiques -- au-dessus de toutes
les autres apparences -- et surtout :

> **Chaque critique allume une etoile** (jusqu'a cinq). A cinq, le coup suivant
> est un **critique garanti** qui frappe **tout ce qui entoure la cible**
> (rayon 3, 60 % des degats) et eteint les etoiles.

Les etoiles s'eteignent seules apres **huit secondes** sans critique : sans
cela on les accumulerait sur des poules avant d'entrer au sanctuaire, et la
recompense ne recompenserait plus le combat. Chaque etoile monte d'un ton --
on ENTEND la constellation se remplir.

C'est ce qui distingue ces ailes d'un sac de pourcentages : elles demandent de
tenir le rythme, et elles rendent un moment plutot qu'un chiffre.

### 40.4 L'obtention

La Plume du Souverain Astral tombe **du boss final, et de lui seul**, a la
condition que les **trois sanctuaires** soient tombes -- une victoire obtenue
en courant droit a l'arene ne la donne pas. **Une chance sur trois** : il faut
gagner plusieurs fois, ce qui convient a une apparence qui se garde entre les
parties. Elle est explicitement hors du vivier des plumes de monstre.

### 40.5 Les animations : deux versions refusees, puis la regle

**Premiere version** : la poussiere qui tombe d'un bloc pour les pierres du
Vitrail -- un grain de deux pixels, chute en une demi-seconde. Invisible ; le
joueur ne l'a jamais vue.

**Deuxieme version** : des gemmes-objets qui tombaient de l'aile toutes les
quatre tiques, et pour le Souverain Astral des etoiles blanches (END_ROD)
partout -- aux pointes, en anneau autour des epaules, en trainee de plane, en
couronne. Verdict du joueur : les pierres « font pleurer les ailes », et les
etoiles sont « trop visibles, ca gache la vue et empeche de contempler les
ailes ». Il a demande « des choses plus discretes et plus petites ».

**La regle qui en sort, a garder pour tout effet d'aile futur** : un effet
d'aile est un ACCENT, jamais un spectacle. L'aile est le spectacle. Ce qu'on
ajoute doit se lire du coin de l'oeil et disparaitre quand on regarde en face.

Ce qui reste, et rien de plus :

| Aile | Effet | Cadence |
|---|---|---|
| Vitrail | un **glint** : une seule mote prismatique (5 a 10 centiemes de bloc, fondu en entree et en sortie) posee SUR l'aile, sans vitesse -- une facette qui accroche la lumiere. Rien ne tombe. | une toutes les 2,5 s |
| Souverain Astral | le **scintillement est dans la lueur de la texture** (`WingsLayer` : deux ondes emissives qui ne battent jamais a l'unisson) et le battement plus lent et plus ample ; aucune particule au repos | continu, rendu client |
| Souverain Astral | la **Constellation**, parce qu'elle est une information de jeu : une mote par etoile allumee, qui tourne lentement au-dessus de la tete | une par etoile toutes les 20 tiques |
| Souverain Astral | l'etoile gagnee : une mote ; la frappe pleine : douze motes autour de la cible | a l'evenement |

Plus d'anneau, plus de trainee, plus de couronne.

---

## 41. Deux facons de jouer, et une refonte des coffres *(4 sept. 2026)*

### 41.1 Le regime du monde : Defi ou Monde ouvert

Le mode n'avait qu'une facon de se jouer : quatre-vingt-dix minutes, la Maree
qui referme la carte, une victoire ou une defaite. C'est une bonne course --
mais tout ce qu'on a bati autour (meteo, runes, ameliorations, specialisation,
ailes) demande plus de temps qu'une course n'en laisse.

**Le regime appartient au MONDE** (`GameState.Mode`, sauvegarde en NBT), pas au
joueur ni au serveur : deux mondes peuvent se jouer differemment, et un monde ne
change pas de nature entre deux connexions.

**Comment on choisit** — trois portes, une seule verite :

1. **une carte dans le chat a la connexion**, tant que la question n'a pas de
   reponse : un titre, une ligne par regime, deux boutons cliquables ;
2. **`/arcencium partie defi`** et **`/arcencium partie libre`** -- c'est
   exactement ce qu'appellent les boutons ;
3. **la Lame du Serment refuse de venir** tant que personne n'a tranche
   (`ModeChoice.ready`). Un defaut silencieux aurait suffi, mais lancer par
   megarde un chronometre de quatre-vingt-dix minutes sur un monde qu'on
   voulait habiter est le genre d'erreur qu'on ne peut plus defaire.

Le choix se verrouille au retrait de la Lame ; `/arcencium stop` rouvre le lobby
et donc le choix.

### 41.2 Ce que change le Monde ouvert

| | Defi | Monde ouvert |
|---|---|---|
| Chronometre | 90 min, defaite au bout | aucun |
| Maree Prismatique | de la minute 54 a la fin | jamais |
| Phases (meteo, equipement des monstres) | l'horloge | **les ancres tenues** : 0 → Exploration, 1 → Montee, 2 → Pression, 3 ou arene levee → Assaut |
| Difficulte de fond (`MobGear.stage`) | le temps ecoule | **le cycle** : +1/3 par tour de piste |
| Boss abattu | ecran de victoire, fin | **le cycle recommence** |
| Meteo, prologue, sanctuaires, sieges, butin | identiques | identiques |

**Le cycle** (`GameManager.raiseNextCycle`, vingt secondes apres la mort du
boss) : trois nouveaux sanctuaires se dressent ailleurs -- la rosace tourne de
37 degres par cycle et s'ecarte de 60 blocs jusqu'a trois cycles. Les anciens
**restent debout** : ce sont des ruines qu'on a prises, et la carte se couvre
peu a peu de sanctuaires morts. L'interface remplace le compte a rebours par
**« Cycle N »**.

### 41.3 La meteo s'annonce par un presage, plus par son nom

On lisait « Orage Prismatique dans 12 s » : une fiche technique, et plus rien a
decouvrir. Le preavis dure maintenant **dix a quinze secondes tirees au sort**
(une duree constante se compte), il part **une seule fois**, et chaque meteo a
**sa phrase**, qui decrit un signe et jamais la chose :

| Meteo | Presage |
|---|---|
| Brume | « L'air s'epaissit ; au loin, les couleurs se brouillent. » |
| Aurore | « Le ciel palit, comme s'il retenait sa lumiere. » |
| Nuit | « Le jour recule. Quelque chose attend qu'il s'eteigne. » |
| Meteores | « Une odeur de pierre chaude descend du ciel. » |
| Dechirure | « Quelque part l'air se fend, et le bruit arrive en retard. » |
| Orage | « Les cheveux se dressent ; la lumiere gresille. » |

Le panneau de l'interface ne dit plus que **« ⚠ Presage »**, dans la couleur de
la meteo -- seul indice offert a qui la connait. Le nom arrive avec la meteo
elle-meme, en plein ecran.

### 41.4 Le personnage appartient au MONDE

`SpecializationStore` ecrivait dans le dossier du serveur, qui en solo est le
dossier du jeu : **un seul personnage pour tous les mondes de la machine**. On
remettait a zero dans un monde d'essai et le personnage du vrai monde
disparaissait avec.

Le fichier vit desormais dans `<monde>/emeraldweapons/specialization.json`.
Chaque monde a son niveau d'ailes et ses apparences, comme il a deja son niveau
de Heros (donnees du joueur) et son equipement.

L'ancien fichier global n'est **ni lu ni efface** : il est signale a la
connexion, et **`/arcencium personnage importer`** le reprend dans le monde ou
l'on est. Le recopier tout seul aurait donne le meme personnage maxe a tous les
mondes -- exactement ce qu'on venait de corriger.

### 41.5 Les coffres : cent cinquante-six devient vingt

**La mesure d'abord.** Un sanctuaire comptait quatre tours d'angle de sept
etages et huit tourelles de porte de six, a **deux coffres par etage**, plus
les quatre du tresor : **156 coffres**. On sortait du premier sanctuaire avec de
quoi finir la partie, et les deux suivants n'avaient plus rien a donner.

Trois coupes, sans qu'un seul bloc du monument change :

- les **tourelles de porte** n'ont plus de coffre : ce sont des postes de garde,
  leurs gardiens restent ;
- **un** coffre par etage au lieu de deux ;
- **un etage sur deux**, en commencant par le premier -- le sommet reste paye,
  la tour ayant un nombre impair d'etages.

**Vingt coffres par sanctuaire.** Le gardien, lui, reste a *chaque* etage : on
ne monte pas plus facilement, on monte pour moins de coffres et chacun compte.

### 41.6 Le butin suit l'echelle d'amelioration

Un coffre ne donne pas ce qui est **cher**, il donne ce qui **sert
maintenant**. On trouvait neuf diamants par coffre des le premier sanctuaire,
alors que le diamant n'entre dans l'amelioration qu'a **+7** -- une fortune
inutile, la pire des recompenses.

| | Palier 1 | Palier 2 | Palier 3 |
|---|---|---|---|
| Ce qu'il finance | +1 a +6, la specialisation | +7, +8 | +9, +10, le boss |
| Fer / Or | 75 / 45 | 15 blocs / 57 | — |
| Diamant | **5** | 69 | 86 |
| Netherite | — | 9 eclats | 23 lingots |
| Lingot d'Arcencium | — | — | 41 |
| Plumes d'Arcencium | 20 | 38 | 71 |
| Eclats du Destin | 20 | 29 | 39 |
| Artefacts | 4 (1 coffre sur 5) | 7 (1 sur 3) | 10 (1 sur 2) |
| Notre equipement | — | — | ~2 pieces (1 coffre sur 13) |

*(moyennes par sanctuaire, 200 tirages, `scratchpad/sim_loot.py`)*

Trois decisions dans ce tableau :

- **les fioles d'experience disparaissent des trois paliers.** L'experience du
  mode se gagne en tuant, le niveau de Heros ne les lit meme pas, et par vingt
  coffres elles rendaient l'enchantement gratuit ;
- **les artefacts ne sont plus garantis.** Ils l'etaient aux paliers deux et
  trois : cinquante artefacts par partie, pour six emplacements -- on ne
  choisissait plus, on rangeait. Et **dix artefacts majeurs** (Filtre de Brume,
  Jambieres de Maree, Plaque de Gangue, Bottes de Retour, Eclat Final, Drain de
  Cristal, Fleche Fourchue, Ruee en Chaine, Coque Prismatique, Repere d'Echo)
  sont **ecartes du palier un** et **trois fois plus probables au palier
  trois** ;
- **notre equipement** quitte le tirage ordinaire du palier trois -- ou les
  quatre pieces d'armure tombaient a quatre lancers, ce qui vidait la Forge de
  son sens -- pour un tirage a part : une chance sur treize, soit une piece ou
  deux par sanctuaire, jamais la panoplie.

---

## 42. L'Aurore se dit, et le menu ne se perd plus *(4 sept. 2026)*

### 42.1 L'Aurore parle a qui a des veines sous les pieds

Rappel du concept (section 6) : l'Aurore est **la fenetre de la mine**. Les
veines d'Arcencium a moins de **40 blocs** envoient un **rai de lumiere** du
filon jusqu'au-dessus du sol -- six colonnes au plus, rafraichies toutes les
trois secondes -- et **chaque filon casse pendant l'Aurore rend 1 a 2 morceaux
d'Arcencium brut de plus**.

Rien de tout cela ne se DISAIT. Le sous-titre « Descendez miner » passe en trois
secondes, sous un titre, une fois ; les colonnes de lumiere ne veulent rien dire
pour qui ignore leur regle ; et le supplement de minerai tombe au milieu du
reste du filon, indiscernable. Deux messages, jamais plus d'un chacun par
Aurore et par joueur :

- quand des veines chantent **effectivement pres de lui** : « L'Aurore fait
  chanter *n* veine(s) d'Arcencium -- la plus proche a *d* blocs, vers le
  *cardinal*. Suivez les colonnes de lumiere : le filon rend le double tant
  qu'elle dure. » Un conseil qui compte les veines qu'on a sous les pieds est
  une information ; un conseil qu'on repete est un bruit ;
- a son **premier filon casse**, sur la barre d'action : « L'Aurore double la
  veine ».

### 42.2 Le menu du mode revenait a celui d'ATM10

Le menu (fond peint, embleme, boutons) vivait **uniquement** dans
`packmenu/resources/` de l'instance CurseForge, pose a la main une fois. Le
depot n'en gardait qu'une copie morte dans `tools/pack/packmenu/`, que rien ne
reinstallait.

**Mesure** : les deux instances portaient l'image d'ATM10 **du 8 juin**
(2560x1440), pas la notre (1920x1080) -- et `export_modpack.py`, qui recopie le
dossier de l'instance, l'emportait telle quelle. Le profil importe ouvrait donc
sur le menu d'ATM10, fond « Please Change Me » et bouton Akliz compris. Il a
suffi que CurseForge repare une instance pour tout perdre en silence.

**Le depot fait desormais foi.** `tools/menu_arcencium.py` repose
`tools/pack/packmenu/assets` par-dessus l'instance, et `export_modpack.py`
applique le meme calque au zip apres avoir copie le dossier de l'instance : une
instance reparee redevient juste au passage suivant, et le zip ne peut plus
mentir. Le bouton Akliz, qu'un calque ne peut pas supprimer, est livre en
version invisible (0x0, hors ecran).

### 42.3 Le damier violet : un jar reecrit sous un jeu ouvert

**Ce n'etait pas une perte, c'etait une lecture a moitie faite.** A 18h40 j'ai
recopie le jar dans les instances pendant que le client demarrait (18h38).
Minecraft lisait le fichier au moment ou il etait reecrit :

    java.util.zip.ZipException: invalid distance too far back

sur CHAQUE modele et CHAQUE structure du mod -- d'ou le damier violet et noir
sur tout notre contenu, onglet creatif et village compris. Le jar sur le disque
etait juste (`testzip()` sain, 1458 entrees) ; un redemarrage suffisait.

La regle « ne jamais toucher a la session du joueur » etait ecrite pour les
LANCEMENTS ; elle vaut autant pour l'ECRITURE. `tools/deploy_jar.py` la rend
mecanique : il lit les lignes de commande des `java`/`javaw` en cours, **refuse
toute instance dont un jeu tourne**, et verifie le zip apres copie.

### 42.4 La contradiction de l'Aurore : le diamant d'abord

Le minerai d'Arcencium se mine **a la pioche de diamant**. Une meteo qui montre
les veines d'Arcencium et paie double dessus ne servait donc a rien tant qu'on
n'avait pas de diamant -- c'est-a-dire pendant la phase d'Exploration, la seule
ou l'Aurore tombe. On donnait une clef a qui possedait deja la serrure.

- **la sonde cherche aussi le diamant** (`#c:ores/diamond`, donc les variantes
  moddees aussi) : meme rai de lumiere, meme portee de 40 blocs ;
- **un filon de diamant casse pendant l'Aurore rend 1 a 2 diamants de plus**, et
  **une fois sur deux un Arcencium brut avec**.

La veine d'Arcencium qu'on voit briller a quarante blocs devient atteignable
dans la meme fenetre : la meteo ne montre plus une porte fermee, elle donne la
clef et la porte.

---

## 43. Le gel de fin de siege *(4 sept. 2026)*

### 43.1 La mesure

Journal du joueur, instance « Mode Arcencium », 4 septembre :

```
18:54:11  Can't keep up! Running 3506ms or 70 ticks behind
18:56:25  Can't keep up! Running 6996ms or 139 ticks behind
18:56:45  Can't keep up! Running 5800ms or 116 ticks behind
18:58:12  Can't keep up! Running 7104ms or 142 ticks behind
```

Quatre gels de 3,5 a 7,1 secondes, tous juste apres la defense du village --
« je ne peux ni manger ni rien faire, je ne peux meme pas ouvrir l'inventaire ».
Ce sont les TROIS SANCTUAIRES. Le fil serveur est unique : tant qu'il batit, il
ne repond plus, et le client attend ses reponses (l'inventaire est une requete
serveur ; manger aussi).

**Pourquoi c'est si lourd**, en arithmetique et non en intuition : l'emprise
deblayee fait `2*(HALF + TOWER_RADIUS) + 1 = 211` colonnes de cote, soit
**44 521 colonnes**, chacune lue sur une cinquantaine de blocs vers le haut et
treize vers le bas -- plus de **deux millions de lectures**, avant la moindre
pose.

### 43.2 Le chantier s'etale

`Sanctuary.Job` : le corps de `build()` devient une **file d'etapes**, consommee
sur un **budget de douze millisecondes par tique** (sur les cinquante d'une
tique serveur), un seul chantier a la fois. Le deblaiement est coupe en bandes
de deux colonnes -- cent six etapes a lui seul.

**L'ordre est intouche.** Il porte des annees de corrections : la cour avant la
pyramide, le couloir avant l'ascension, le calque avant-dernier, la garnison en
dernier quand plus un bloc ne bouge. Seul le MOMENT change. `build()` existe
toujours et vide la file d'un coup : c'est la voie des commandes et des essais.

Les trois sanctuaires mettent alors une minute ou deux a se dresser, a 450
blocs de la, pendant qu'on s'equipe au village. Personne ne les regarde monter.

**Et l'on mesure desormais** : chaque chantier ecrit dans le journal son temps
total de fil serveur ET **sa pire etape**. Si une etape unique -- une tour, la
pyramide -- depasse encore la tique, le chiffre le dira et on la coupera a son
tour. C'est ce qui manquait pour trancher sans deviner.

### 43.3 Un coffre rase ne doit pas vomir son contenu

Dans le meme journal, dix fois :

```
Failed to create block entity minecraft:barrel ... got Block{minecraft:air}
    at BarrelBlock.onRemove -> Containers.dropContentsOnDestroy
    at Sanctuary.set -> Sanctuary.clearSite
```

Le deblaiement passe sur des villages et des structures. Chaque coffre et
chaque tonneau appelait son `onRemove`, qui **fait tomber tout son inventaire
au sol** : des centaines d'entites-objets a nourrir, et une entite de bloc
recreee sur de l'air. On retire l'entite de bloc AVANT de poser l'air : plus
rien a laisser tomber, plus rien a recreer.

### 43.4 Un serveur dedie n'aurait rien change a CE gel

La question s'est posee -- Docker, beaucoup de RAM. La machine a **128 Go et un
Ryzen 7 5800X** : la RAM n'a jamais ete la contrainte, et un gel de tique ne
s'achete pas en giga-octets. Le travail est **mono-fil** ; un serveur dedie
l'aurait fait exactement au meme rythme, en deconnectant le client au lieu de
le figer.

Ce qu'un serveur dedie apporte reellement : deux JVM au lieu d'une, donc les
pauses de ramasse-miettes du client ne s'ajoutent plus a celles du serveur, et
l'on peut regler les deux separement. C'est un gain sur le lag DE FOND, pas sur
les pics de generation. A garder pour quand les pics auront disparu.

En attendant, un reglage concret : le client tourne en `-Xms256m -Xmx16384m`.
Un tas qui part de 256 Mo pour monter a 16 Go se redimensionne sans arret. Un
tas FIXE de 10 a 12 Go (`-Xms10240m -Xmx10240m`) supprime ces redimensionnements
-- et au-dela de 12 Go, les pauses de ramasse-miettes s'allongent au lieu de
raccourcir.

---

## 44. L'Aurore guide vraiment *(4 sept. 2026)*

### 44.1 Pourquoi elle ne guidait rien

Verdict du joueur apres dix minutes de minage sous une Aurore : « je n'etais
pas du tout guide, c'est moi qui l'ai trouve par hasard ». Deux causes, toutes
deux de notre cote, et aucune n'etait une question de dosage :

1. **une particule se cache derriere la pierre.** Le rai montait du filon
   jusqu'au-dessus du sol ; sous terre, il traverse vingt blocs de roche, et
   les particules sont dessinees avec le test de profondeur. Or c'est SOUS
   TERRE qu'on a besoin d'etre guide -- en surface il n'y a rien a miner ;
2. **`sendParticles` ne quitte pas trente-deux blocs.** Le serveur ne l'envoie
   qu'aux joueurs a moins de 32 blocs, alors que la sonde en cherchait 40 : les
   filons lointains -- les seuls qu'on n'aurait pas trouves seul -- etaient
   precisement ceux qui n'affichaient rien.

### 44.2 Trois canaux, dont aucun ne se cache

| Canal | Ce qu'il donne | Ou il vit |
|---|---|---|
| **Le panneau** (`VeinHudClient`) | fleche **relative au regard**, distance, profondeur (▲/▼), trois filons | HUD -- insensible a la roche ET aux shaders |
| **Les jalons** | une silhouette lumineuse **a travers les murs**, sur chaque filon | lueur d'entite (porte-armure marqueur, invisible) |
| **Le carillon** | la hauteur du son monte quand on approche | audio -- marche les yeux sur la paroi |

La fleche est **relative** et non cardinale : « sud-ouest » demande de savoir ou
est le sud, « en haut a droite » se suit sans reflechir. Le signe de l'angle
compte -- l'angle croit vers l'est puis le sud, c'est-a-dire vers la GAUCHE du
joueur ; sans ce moins, la boussole envoie exactement a l'oppose.

Les jalons sont des porte-armures **invisibles et luisants** : le rendu ne
dessine alors que leur contour, et le contour de lueur traverse les murs -- rien
d'autre dans le jeu ne le fait pour un BLOC. `setSmall` et `setMarker` etant
prives, on les pose par la sauvegarde (`saveWithoutId` puis `load`) ; sans
« Marker », le jalon garde sa boite de collision et l'on s'y cognerait en
percant la paroi, sur un obstacle invisible. Ils sont balayes a chaque
rafraichissement, a la fin de l'Aurore et au debut de toute meteo.

**La portee passe de 40 a 64 blocs** : a quarante, il faut deja etre presque
dessus, et une galerie ordinaire en fait cent.

### 44.3 Ce que l'Aurore donne au corps

« Elle n'aide pas du tout a miner. » Desormais, tant qu'elle dure :

- **Hate II** -- la pioche ;
- **Vitesse I** -- la galerie ;
- **la faim descend deux fois moins vite** : on reprend la moitie de
  l'epuisement a chaque passage. Pas une pause -- ce serait une invulnerabilite
  deguisee -- mais de quoi tenir une longue descente sans remonter manger ;
- **le diamant rend 1 a 2 de plus**, et une fois sur deux un Arcencium brut ;
- **le minerai d'Arcencium rend le double**.

Une fenetre de minage doit se sentir dans les mains, pas seulement se lire dans
le ciel.

### 44.4 Le reglage de la machine

`tools/java_args.py`. Le client tournait en `-Xmx16384m -Xms256m` : un tas qui
part de 256 Mo pour monter a 16 Go se redimensionne sans cesse, et au-dela de
douze gigaoctets les pauses de ramasse-miettes s'ALLONGENT -- le collecteur a
plus de memoire a parcourir, pas moins de travail. La machine a 128 Go et un
Ryzen 7 5800X : la RAM n'a jamais ete la contrainte, le reglage l'etait.

Tas **fixe de 10 Go** et jeu d'options G1 eprouve sur Minecraft moddé : des
pauses courtes et regulieres plutot que rares et longues, ce qu'il faut a un jeu
qui dessine soixante images par seconde. Le script refuse toute instance dont le
jeu tourne -- CurseForge reecrit `minecraftinstance.json` a la fermeture et
effacerait le reglage.

---

## 45. Reprendre, mettre en pause, et la mesure du chantier *(4 sept. 2026)*

### 45.1 Une partie reprise reprend vraiment

**Le chronometre se gardait deja tout seul** : il se compte en tics de MONDE,
qui ne courent pas pendant que le jeu est ferme. On revient a la seconde exacte
ou l'on est parti, et cela n'a jamais demande une ligne de code.

Deux choses, en revanche, ne vivaient qu'en memoire vive :

- **le siege du village.** Quitter pendant le prologue laissait la partie en
  PROLOGUE sans aucune vague : la lame retiree, le joueur confine au village, et
  plus rien qui puisse arriver. Une partie perdue pour de bon, et pas par le
  jeu. Il **repart depuis sa premiere vague** -- on ne sait pas ou il en etait,
  et redemander trois vagues vaut mieux que rendre la partie impossible ;
- **les sanctuaires en attente.** Quitter pendant qu'ils se dressent laissait
  des ancres annoncees a l'interface et RIEN sur le terrain. Au chargement, on
  regarde chaque ancre : si son bloc n'est pas la, le chantier retourne dans la
  file. Le palier se lit desormais sur le RANG de l'ancre et non sur ce qui
  reste a batir, sans quoi le seul sanctuaire manquant aurait recu le palier
  trois.

`GameManager.resume`, appele par `WorldSetup` au demarrage du serveur.

### 45.2 La pause

`/arcencium pause` et `/arcencium reprendre`. On ne peut pas arreter l'horloge
du monde -- elle fait pousser le ble et tourner les fours -- alors on note
l'instant ou l'on s'arrete, et au retour **on decale le depart d'autant**. Tout
ce qui se lit sur le temps ecoule suit sans le savoir : les phases, la Maree, la
defaite. **La meteo ne tire plus non plus** : revenir dans une Nuit d'Arcencium
qu'on n'a pas vue arriver serait exactement la punition qu'on cherchait a
eviter. L'etat est SAUVEGARDE : une pause survit a la fermeture du jeu, ce qui
est meme le cas le plus courant.

L'interface affiche « ⏸ 89:58 » en bleu : un compte a rebours arrete sans rien
qui l'explique se lit comme un jeu bloque.

### 45.3 Le chantier, mesure puis coupe en deux

On ne devine plus quelle etape coute : chaque chantier journalise son temps
total **et le nom de sa pire etape**. Trois passages, trois mesures :

| Etat | Total | Pire etape |
|---|---|---|
| avant | 5 500 ms **en une tique** | -- |
| file d'etapes | 5 551 ms etales | **pyramide, 1 148 ms** |
| pyramide par quadrants | 5 698 ms | **muraille, 546 ms** |
| muraille en tranches de 24 | 6 082 ms | **pyramide q1, 519 ms** |

Le pic est passe de **7 secondes a un demi**, et ce demi-seconde est une pose de
structure indivisible (`template`) : on s'arrete la. Six secondes de fil serveur
etalees sur vingt-cinq, a 450 blocs de la, pendant qu'on s'equipe au village.

### 45.4 Deux fautes trouvees par la mesure

**Le balayage qui tuait le serveur.** `sweepMarks` effacait les jalons de
l'Aurore en parcourant `level.getEntities().getAll()`. Retirer une entite
pendant qu'on parcourt la vue TROUE ses sections, et la vue rend alors des
nulls : `Cannot invoke Entity.getTags() because entity is null`, serveur a
terre en une minute. On releve d'abord, on efface ensuite. **La meme faute
dormait dans `Finale.dissolveGuards`** -- elle ne s'etait jamais reveillee
parce qu'elle ne tourne qu'une fois par partie.

**La boussole qui mentait.** J'avais raisonne que le vecteur « a droite » du
joueur etait `(cos yaw, sin yaw)` et corrige le signe en consequence. C'est le
vecteur A GAUCHE : lacet zero regarde le sud, et le sud a l'est sur sa gauche.
La capture d'essai l'a montre d'un coup d'oeil -- le filon pose a l'est
s'affichait a droite. Verifie ensuite dans l'autre sens : le filon droit devant
affiche ↑, celui a l'est affiche ←. Une boussole se relit sur une image, pas
sur un raisonnement.

### 45.5 Un filon par VEINE, pas par colonne

Le panneau affichait « Diamant 63m ▲5 » trois fois de suite : un filon naturel
de diamant tient sur deux ou trois colonnes, et la sonde en gardait un par
colonne. Trois lignes identiques ne guident vers rien de plus qu'une seule. Huit
blocs d'ecart minimum entre deux lignes, et les trois designent trois endroits.

---

## 46. La Battue et l'Heure Doree *(4 sept. 2026)*

### 46.1 Pourquoi la Brume est morte

Deux causes, mesurees et non supposees.

**Le rendu.** `config/DistantHorizons.toml` porte `enableVanillaFog = false` : DH
coupe le brouillard du jeu et dessine le sien sur 4 096 blocs. Notre mur a 72
blocs etait donc neutralise, et l'on voyait le terrain lointain A TRAVERS la
brume, sous un ciel reste bleu. « On voit parfois derriere et parfois on ne voit
pas » : c'etait exact, et ce n'etait pas rattrapable sans piloter la config de
DH meteo par meteo.

**Le jeu.** Son seul effet etait `FOLLOW_RANGE -70 %` sur les hostiles a 48
blocs -- c'est-a-dire rien de perceptible. Elle ne donnait rien et prenait la
vue.

### 46.2 LA BATTUE : la fenetre de combat

Plus un gramme de brouillard : ni mur, ni coupole, ni particules. L'horizon est
degage, et il n'y a plus rien qui puisse mal se dessiner.

| | |
|---|---|
| Ce qu'on voit | **tout ce qui vit a 64 blocs se detoure**, a travers les murs (lueur d'entite -- la meme technique que les jalons de l'Aurore) |
| Ce qu'on gagne | detection ennemie **-70 %** ; **critique garanti** sur une creature qui ne vous a pas pris pour cible ; **vivier double** ; **+50 %** de plumes, pierres de forge, cristaux, runes et experience de Heros |
| Duree | 2 minutes fixes |
| Son | une nappe tres basse toutes les huit secondes |

Elle repond a l'Aurore : **l'Aurore envoie miner, la Battue envoie combattre.**
Le vivier double se peuple dans l'ANNEAU de 48 a 96 blocs -- on ne pousse
toujours rien vers le joueur, « c'est a moi d'aller vers eux ».

Le critique d'embuscade est distinct du critique force de la Constellation :
seul ce dernier declenche la Nova astrale. Les confondre aurait donne
l'explosion a chaque creature surprise, sans aile ni etoile.

### 46.3 Le noir et blanc : construit, verifie, retire

L'ambiance « vieux film » a ete faite et elle FONCTIONNAIT, y compris sous Iris
+ Complementary : le jeu embarque le programme `color_convolve` (la vision du
Creeper) avec un uniforme `Saturation` ; a zero, chaque pixel devient sa
luminance. Un seul fichier JSON, aucun GLSL. La saturation etant un uniforme,
elle se pilotait en continu -- fondu de trois secondes, et des a-coups de
couleur rendus par les coups portes et recus.

Le joueur l'a essayee et tranchee : « au debut c'etait sympa, mais a la longue
c'est vraiment genant ». Retiree entierement. **La lecon vaut d'etre gardee :
un post-traitement du jeu passe sous Iris, et ce qui est dessine APRES la chaine
garde ses couleurs.**

### 46.4 L'HEURE DOREE : la fenetre de l'atelier

Les autres meteos poussent DEHORS. Celle-ci fait RENTRER.

- **son ciel ne nous coute rien** : on ne peint pas un voile, on DEPLACE
  L'HORLOGE a 11 800 -- juste avant le coucher. Le soleil devient rasant et
  dore, et c'est le jeu (ou le pack de shaders) qui le rend. L'horloge est
  rendue a la fin, comme pour la Nuit d'Arcencium ;
- **+15 points de reussite** a la Forge. Points fixes et non multiplicateur :
  sur un +9 a 10 % cela fait 25 %, sur un +1 a 95 % cela ne change rien. La
  fenetre vaut pour les paris qu'on n'ose pas ;
- **l'Etabli ne prend plus l'Eclat du Destin** sur une tentative de rarete.
  L'Eclat est la seule monnaie qu'on ne puisse pas produire : le rendre, c'est
  offrir une tentative entiere. Seul l'Eclat est rendu -- une rune ou un
  artefact serti reste consomme ;
- **l'interface dit le chiffre DU MOMENT** : l'ecran de la Forge et l'infobulle
  interrogent la meteo du CLIENT, sans quoi ils afficheraient dix pour cent
  pendant que le serveur en roule vingt-cinq. Une interface qui ment sur un
  pari est pire qu'une interface muette ;
- deux minutes trente.

Les trois douces se partagent donc les trois verbes du mode : **Aurore = miner,
Battue = combattre, Heure Doree = forger.**

---

## 47. Les grottes prennent vie -- le plan, et l'etape 1 *(5 sept. 2026)*

### 47.1 Le plan arrete avec le joueur

Six etapes, chacune verifiee en jeu avant la suivante :

1. **L'ambiance de la Battue** (aube, corbeaux, cor, hurlements, tambour) et le
   **blanc / rouge** -- *faite*.
2. **La Proie** (cerf ou sanglier du Twilight Forest, tire au sort) et **la
   Serie** (butin x1,5 / x2 / x3 sur les kills enchaines, affichee).
3. **La Resonance** (la pioche comme sonar : les minerais du meme type
   repondent a 4 / 8 / 12 blocs selon l'outil) et **les Percees** (la roche
   qui s'ouvre en couloir, escalier, cheminee-bassin ou salle, 1 sur 45,
   sous y = 48, en exposant les filons qu'elle croise).
4. **Les Poches** (1 minerai casse sur 12 s'ouvre sur une geode, une cache, un
   filon riche -- ou le Vide, verrouille tant que moins de deux sanctuaires
   sont tenus).
5. **Les Puits et les Brumes d'Aurore** : pendant l'Aurore, des colonnes de
   lumiere (blocs traversables, chute lente, remontee) se levent dans les
   grottes, et des paires de brumes etoilees relient deux points -- on s'y
   dissout et l'on traverse la roche jusqu'a l'autre. Annonce a 45 s et 15 s
   de la fin, extinction bloc par bloc, chute lente a qui est encore dedans.
6. **Les Echos** (Souffle, Secousse, Chant, Yeux), toutes les 3 a 5 minutes
   sous terre.

Perimetre : partout sous terre, sauf les 48 blocs du village et l'emprise des
sanctuaires. Rien a fabriquer, rien a poser : ce sont les grottes qui vivent.

### 47.2 Etape 1 : ce qu'on entend et voit de la Battue

Tout ce qui ne peut PAS mal se dessiner -- l'horloge, le son, la lueur
d'entite, des creatures vivantes -- et rien d'autre (`weather/BattueScene`).

| | |
|---|---|
| **L'aube** | horloge a 23 000 : lune encore la, premiere lueur a l'est, lumiere bleue -- l'oppose de l'Heure Doree |
| **Les corbeaux** | 5 a 8 `twilightforest:raven`, tenus en cercle a 14 blocs au-dessus du joueur (leur IA les poserait en dix secondes), rayon et hauteur qui ondulent ; ils partent avec la meteo |
| **Le cor** | la corne de chevre du jeu, variantes « call » et « seek » ; a 70 blocs au debut, puis 50, puis 30 -- la chasse se rapproche |
| **Les hurlements** | des loups a 40-70 blocs, toutes les 15 a 25 s, direction au sort |
| **Le tambour** | une grosse caisse au joueur quand un hostile qui ne l'a pas vu est a moins de 16 blocs ; tempo de 30 a 8 tiques selon la distance ; se tait des qu'il est repere |

**Blanc / rouge / or** : la couleur d'une lueur d'entite est celle de son
EQUIPE de scoreboard. Trois equipes (`arc_battue_white/red/gold`), chaque
creature y est rangee chaque seconde selon son etat -- cible sur un joueur ou
non, Proie ou non -- et toutes sont videes a la fin. Gratuit, et fiable sous
tout pack de shaders.

Verifie en jeu : captures de l'aube aux corbeaux, des contours blancs, du
zombie passe au rouge en prenant le joueur pour cible ; `blanc present`,
`rouge present`, `equipes videes`, `corbeaux partis`.

### 47.3 Etape 2 : la Proie et la Serie

**La Proie** (`weather/BattueHunt`). Une seule par Battue, tiree au sort entre
`twilightforest:deer` et `twilightforest:boar` -- deux betes terrestres, ni
nageuses ni volantes. Grossie a 1,6 par l'attribut `generic.scale` du jeu (pas
de retexture), 60 PV, nommee (*Cerf Noir, Seize-Cors, Cerf de Prisme, Grand
Brocard / Solitaire, Vieille Bete, Ecorche, Ragot*), lueur OR par l'equipe de
scoreboard. Ses buts d'IA sont remplaces : flotter, FUIR les joueurs a 24
blocs, errer, regarder. Sa vitesse est calee sur le sprint du joueur --
l'attribut vaut 0,10, et le but de fuite le multiplie par 1,45 pour le cerf
(0,145 : on ne le rattrape pas en ligne droite) et 1,3 pour le sanglier (a
egalite : on le rattrape en coupant). Le sanglier accule CHARGE : six de degats
et un recul toutes les quatre secondes, puis il refuit avec un eclair de
vitesse. Une laisse de 120 blocs la ramene vers son point d'apparition ; elle
brame toutes les vingt secondes ; sa position est sur la boussole (« Proie 72m
▼36 », en or). L'abattre sonne l'hallali (la corne « call » du jeu) et rend une
**rune au plafond de la phase**, 3 a 5 plumes et 60 d'experience de Heros. La
rater ne coute rien : « La Proie s'est echappee ».

**La Serie.** Deux kills a moins de huit secondes ouvrent une serie : x1,5 de
butin, x2 a cinq, x3 a dix, sur TOUT ce que la Battue rend deja (plumes,
pierres, cristaux, runes, experience). Elle tombe si l'on s'arrete. Le
serveur ne parle qu'aux kills (`StreakPayload` : compte, multiplicateur, tic
du dernier kill) ; le client (`StreakHudClient`) dessine la barre qui se vide
depuis ce tic, le « ×2 ! » au centre a chaque palier, et « Serie perdue » une
seconde quand elle tombe. Le gestionnaire de kill passe en priorite HAUTE pour
que le kill qui ouvre un palier en profite lui-meme.

**Les chances au-dela de un** : une serie a x3 porte la chance d'une plume a
plus de cent pour cent ; plafonner serait mentir. La partie entiere est due, la
fraction se joue (`RuneDrops.rolls`).

**La boussole sert a tout** : `VeinSyncPayload` porte desormais deux bits par
entree -- Arcencium, diamant, Proie, et la Brume d'Aurore a venir.

Verifie en jeu : « Battue : la Proie « Seize-Cors » (cerf) », « ↙ Proie 72m
▼36 », « SERIE ×1,5 4 kill(s) » puis « ×2 5 kill(s) », « Hallali ! Seize-Cors
est tombe. », Proie partie a l'arret.

### 47.4 Etape 3 : la Resonance et les Percees

Le paquet `mine` porte desormais le sous-sol, avec ses regles communes
(`Underground`) : SOUS y = 48 seulement, jamais a moins de 48 blocs du village
ni de 110 d'une ancre, et l'on ne touche qu'a la ROCHE NATURELLE -- un bloc
pose, un coffre, un minerai arretent tout. Le minerai n'est jamais detruit, il
est decouvert.

**La Resonance** (`mine/Resonance`) : casser un minerai fait repondre les
minerais DU MEME TYPE caches dans la roche autour -- un carillon a leur endroit,
plus haut quand ils sont proches, et un jalon lumineux de deux secondes et
demie a travers la pierre (`mine/Jalons`, la technique des filons de l'Aurore
sortie pour servir a tous : un porte-armure marqueur invisible et luisant qui
porte sa propre date de mort). Six echos au plus, et jamais un filon deja a
l'air libre. La portee suit l'outil -- bois et or 2, pierre 3, fer 4, diamant
8, netherite et au-dela 12 -- et double pendant l'Aurore. Toujours actif,
jamais en creatif.

**Les Percees** (`mine/Breakthrough`) : en cassant de la PIERRE sous y = 48,
une chance sur quarante-cinq que la roche cede. Un craquement, un grondement,
« La roche cede. » sur la barre d'action, et le passage s'ouvre BLOC PAR BLOC
-- une tranche par tique, avec le bruit et les eclats du bloc (evenement 2001)
pour que la fissure se voie courir. Quatre formes :

| Forme | Emprise | Ce qu'elle fait |
|---|---|---|
| Couloir (40 %) | 1x2, 6 a 14 blocs droit devant | avancer vite |
| Escalier (30 %) | descend d'un bloc par bloc, 5 a 10, avec un palier | descendre sans sauter |
| Cheminee (15 %) | gorge 2x2 de 6 a 12 blocs, chambre 3x3x3 au sol D'EAU, puis un couloir qui repart | descendre d'un coup, sans se faire mal |
| Salle (15 %) | 5x4x5 | respirer, poser une base |

L'emprise ENTIERE est verifiee avant le premier bloc : de la roche, de l'air
ou du minerai, rien d'autre, et pas une goutte de fluide a son contact --
sinon pas de percee du tout. Vingt secondes de repit entre deux. A la fin, la
faille plante DEUX A QUATRE MINERAIS dans les parois qui bordent ce qu'elle a
ouvert (ardoise sous zero, diamant seulement sous seize, Arcencium une fois sur
quatre) : « ca casse des filons ».

Commandes d'essai : `/arcencium percee <couloir|escalier|cheminee|salle>` et
`/arcencium resonance`.

Verifie en jeu : echos presents ; couloir ouvert avec un minerai en paroi ;
escalier descendant avec deux cuivres exposes ; cheminee « gorge ouverte » et
« eau a 12 » (le fond de la chambre, par les blocs) ; salle carree.

Piege d'essai a retenir : `execute as @p run tp @s ~ ~ ~` SANS `at @s` prend
la position de la source de la fonction -- le spawn du monde -- et
`/fill` refuse au-dela de 32 768 blocs, en silence dans une fonction.

### 47.5 Etape 4 : les Poches

`mine/Pockets`. En cassant un minerai sous y = 48, une chance sur douze (une
sur six pendant l'Aurore) qu'il s'ouvre : un craquement, un echo creux, et
derriere lui -- dans la direction du regard, quantifiee -- une cavite qu'on n'a
pas creusee : une gorge d'un bloc, puis un blob de 3x2x3 aux coins rognes, qui
s'ouvre du plus pres au plus loin par le chantier des Percees (memes tranches,
memes garde-fous : de la roche, de l'air ou du minerai, et rien a moins d'un
bloc d'un fluide, sinon rien). Au fond :

| | | |
|---|---|---|
| **Geode** | 50 % | 45 % des parois en amethyste, des cristaux qui poussent vers l'interieur (ils eclairent : c'est la seule poche qu'on VOIT s'ouvrir), et au sol 2-3 pierres d'element et 1-2 plumes |
| **Cache** | 30 % | un coffre, eparpille : fer et or, ou or et diamant sous zero, des torches, une rune une fois sur trois |
| **Filon riche** | 15 % | 6 a 10 blocs d'Arcencium dans les parois |
| **Le Vide** | 5 % | 5x4x5, NOIR, et une elite de la garnison des sanctuaires attachee a la cavite -- elle paie double |

**Le Vide est verrouille** tant que moins de deux sanctuaires sont tenus
(`GameState.anchorsActive() < 2`) : avant, la poche redevient une geode.

**Une Percee sur six debouche sur une Poche**, au bout de la faille.

Aucun message : le trou parle de lui-meme. Le journal, lui, dit tout
(« Poche GEODE ouverte derriere ... vers south (19 blocs) », ou pourquoi elle a
ete refusee).

Commande d'essai : `/arcencium poche <geode|cache|filon|vide>`.

Verifie en jeu : geode aux parois d'amethyste et Pierres de Lumiere au sol ;
coffre de la cache exactement au fond (par le bloc) ; filon de six Arcencium en
paroi ; Vide verrouille sans deux sanctuaires (aucune elite).

Deuxieme piege d'essai, meme famille que le premier : `execute as @p run
execute if entity @e[distance=..12]` sans `at @s` mesure la distance depuis le
spawn du monde.

### 47.6 Etape 5 : les Puits et les Brumes d'Aurore

`mine/AuroreCaves`, avec deux blocs sans objet ni recette (`AuroreLightBlock`,
`StarMistBlock` : incassables, sans butin, sans collision, lumineux, rendus en
translucide par `render_type` dans le modele -- textures procedurales, car ce
sont des effets de lumiere et non des pieces d'identite).

**Au debut de l'Aurore**, autour de chaque joueur (rayon 64, 400 colonnes
sondees au hasard, jamais dans un chunk qu'il faudrait charger, jamais sous le
ciel, jamais hors du perimetre d'`Underground`) :

- **2 a 4 Puits** la ou il y a au moins six blocs d'air au-dessus d'un sol
  naturel -- les plus grands vides d'abord, jamais deux a moins de douze blocs.
  La colonne MONTE bloc par bloc (un par tique, une note qui grimpe). Dedans on
  monte (0,22/tique), on descend accroupi, la chute est remise a zero a chaque
  tique. Le mouvement est pose des deux cotes, comme une colonne de bulles ;
- **1 a 2 paires de Brumes** : deux lieux a 30-120 blocs, en preferant le plus
  grand ecart de hauteur (c'est une remontee). Six blocs chacune (une croix et
  deux de haut). Entrer dans l'une declenche le voyage : un porteur invisible
  (porte-armure marqueur, `noPhysics`) suit une courbe de Bezier a travers la
  roche en 70 tiques, le joueur le chevauche (re-attache a chaque tique s'il
  descend), invulnerable, dans une trainee de motes ; a l'arrivee il est pose
  sur l'ancre jumelle. Le depart ne se fait qu'en ENTRANT (touche cette tique
  et pas la precedente), et jamais dans les trois secondes qui suivent une
  arrivee : on ne rebondit pas.
- La brume la plus proche est sur la boussole (`KIND_MIST`, « Brume 34m ▼12 »).

**La fin, annoncee** : a 45 s et a 15 s de la fin (`WeatherManager.
remainingTicks`), « Les puits d'Aurore s'eteignent dans N secondes ». A la
fin, les colonnes s'eteignent DE HAUT EN BAS, un bloc par tique ; qui est
encore dedans recoit dix secondes de chute lente ; les brumes se dispersent ;
un voyage en cours va jusqu'au bout.

Commandes d'essai : `/arcencium grottes ouvrir|fermer`.

Verifie en jeu : « 2 puits et 1 paire(s) de brumes leves », l'une a y = 16 et
l'autre a y = 0 ; le voyage capture en plein vol DANS la roche (x -405, y 7)
puis a l'arrivee exacte (-410, 0, -401) ; le puits qui porte le joueur de y = 0
a 7 puis 13 ; les deux avertissements ; « puits eteint » et « brume dispersee »
par les blocs apres la fin.

Troisieme piege d'essai : SendKeys reserve `{ } ( ) + ^ % ~` -- une commande
tapee au chat qui en contient est tronquee, et un chat reste ouvert apres un
echec (Echap avant `t`).

### 47.7 Etape 6 : les Echos

`mine/Echoes`. Jusqu'ici rien n'arrivait dans une galerie. Tant qu'un joueur
est SOUS TERRE (sous y = 50, sans ciel au-dessus, dans le perimetre
d'`Underground` : pas les 48 blocs du village, pas l'emprise des sanctuaires),
un echo lui arrive toutes les 3 a 5 minutes -- le premier au bout de 2 a 3,
pour que la premiere descente en rencontre un. Le compte ne tourne que sous
terre : remonter le fige, redescendre le reprend. Jamais deux fois le meme
d'affilee. Chacun est annonce d'une ligne courte, en italique, comme un
presage :

- **Le Souffle** (30 %) -- « Un souffle passe. » Un souffle de Breeze, et les
  torches a 12 blocs (murales, d'ame comprises) tombent : l'objet est au sol,
  recuperable. Le noir revient, et ce qui vient avec. S'il n'y avait rien a
  souffler, la paroi se fend a la place : pas d'echo vide.
- **La Secousse** (30 %) -- « La paroi se fend. » La secousse des Meteores
  (`WeatherPulsePayload`, 55 de tremblement, sans flash), un craquement de
  debris antiques, et 2 a 4 minerais apparaissent sur les parois exposees a
  8 blocs (le tirage par profondeur des Percees, `Breakthrough.oreFor`, avec
  l'Arcencium dedans), chacun detoure huit secondes.
- **Le Chant** (28 %) -- « Quelque chose chante dans la pierre. » Une cache
  est plantee dans la roche PLEINE a 15-25 blocs (six faces de roche autour),
  et un carillon d'amethyste la fait entendre pendant 90 s : plus fort et plus
  aigu a mesure qu'on approche, toutes les deux secondes de loin, chaque
  seconde a moins de douze. Pas de boussole : c'est l'oreille qui guide.
  A moins de trois blocs, « Le chant s'arrete : la pierre s'ouvre » -- la
  Poche-cache s'ouvre (gorge, blob, coffre garni selon la profondeur, rune une
  fois sur trois), et le bloc devant la gorge se fend. Trop tard : « Le chant
  s'est tu. »
- **Les Yeux** (12 %, rare) -- « Quelque chose vous regarde. » Un battement de
  coeur de Warden, et trois hostiles du vivier des sieges (`SiegeRoster.
  forTier`, palier = ancres tenues + 1, equipes par `MobGear`) se levent dans
  le noir a 16-24 blocs, la ou l'on peut se tenir (deux d'air sur du plein),
  DEJA DETOURES pendant dix secondes, et vous ont pris pour cible. Le combat
  qui vient a vous.

Commandes d'essai : `/arcencium echo souffle|secousse|chant|yeux`.

Verifie en jeu (galerie taillee de 57 x 4 x 57 sous vingt-huit blocs de
roche, chaque echo force par la commande) : le Souffle fait tomber les quatre
torches posees (bloc absent, objets au sol) ; la Secousse pose 3 minerais sur
569 parois candidates ; le Chant plante sa cache a 24 blocs, et le joueur
teleporte a deux blocs l'ouvre (« Poche CACHE ouverte derriere -418 22 -417
vers east », le bloc cible est de l'air, la ligne « la pierre s'ouvre » au
chat) ; les Yeux levent trois hostiles marques (« Quantite : 3 »), a cible.

Quatrieme piege d'essai : quand le script tourne en arriere-plan, la fenetre
du jeu garde le focus entre deux commandes, donc `Echap` OUVRE le menu pause
au lieu de le fermer -- une commande sur deux se perdait. Desormais
`pauseOnLostFocus:false` dans `run/options.txt`, et le chat tape `t`,
`Ctrl+A`, la commande : plus d'Echap nulle part.

## 48. L'Aurore, revue sur mesure *(6 sept. 2026)*

« J'ai mine pendant deux minutes en vertical, presque aucune fissure, et j'ai
fini par decouvrir DE L'ARCENCIUM alors que je n'avais toujours pas de
diamant. » Mesure dans le journal de la session (9 h 58) et dans les reglages,
avant de toucher a quoi que ce soit :

- **L'Arcencium etait douze fois plus abondant que le diamant** : neuf veines
  de huit par chunk entre -48 et 64 (pic a y = 8), contre 7 + 2 + 4 tentatives
  de diamant de taille 4 a 8, la moitie jetees a l'air libre, entre -144 et 16
  (pic a -64). A y = 16-20 on tombe sur l'Arcencium avant le diamant,
  mathematiquement.
- **La boussole menait a une porte fermee** : le filon le plus proche, toutes
  sortes confondues -- donc presque toujours de l'Arcencium, inminable sans
  diamant.
- **« 0 puits et 0 brume »** : l'Aurore a ete annoncee au joueur en surface
  (y = 99) et le sondage des grottes se faisait autour de SA hauteur (plafonne a
  47) : une plage vide.
- Les Percees n'etaient pas en cause : sous y = 48 seulement, une sur 45, vingt
  secondes de repit ; parti de y = 99 il avait casse ~30 blocs eligibles, soit
  0,7 percee attendue. Elles restent telles quelles (le joueur n'a pas retenu
  cette proposition-la).

Quatre changements, acceptes sur proposition :

1. **L'Arcencium, plus rare et plus profond que le diamant**
   (`ModWorldGenProvider`) : deux veines de cinq par chunk entre -64 et 0, la
   moitie de celles exposees a l'air jetees, comme le diamant. On rencontre le
   diamant d'abord, l'Arcencium ensuite, et l'Aurore le double. Ce qui manque
   au compte vient des Poches, des Percees, des Echos et des coffres.
2. **Les Eclats d'Arcencium** (`mine/ArcenciumShards`, objet
   `arcencium_shard`, recette 4 eclats = 1 brut) : le filon reste un bloc a
   pioche de diamant pour le brut, l'experience et la Fortune ; mais une pioche
   d'un cran en dessous n'en repart plus les mains vides : un ou deux eclats
   (plus un ou deux pendant l'Aurore), et un mot une fois sur la barre
   d'action. Le fer est le chemin lent, le diamant le chemin plein ; aucun n'est
   un mur. La texture est decoupee dans celle du brut (l'image du joueur), rien
   d'invente.
3. **La boussole sait ce qu'on peut miner** (`WeatherEffects.prioritise`,
   `hasArcenciumPick`) : sans pioche capable de tirer le brut quelque part sur
   soi, le diamant passe devant (a rang egal, le plus proche) ; avec, l'
   Arcencium d'abord. Le message compte ce qu'on montre : « 6 filon(s) : 6 de
   diamant, 0 d'Arcencium -- le plus proche a 70 blocs », suivi de « Sans pioche
   en diamant sur vous, l'Aurore mene au diamant d'abord : c'est lui, la clef »
   ou de « Pioche en diamant sur vous : l'Aurore mene a l'Arcencium d'abord ».
   Le sondage descend desormais du plafond d'Underground jusqu'a la roche-mere
   (l'Arcencium vit sous zero, et l'appel se recoit en surface), et il est
   ETALE : trois chunks par tique, les plus proches d'abord, 81 chunks en 26
   tiques, un resultat garde dix secondes ou seize blocs de marche. D'un coup,
   il coutait 100 a 170 ms.
4. **Les Puits et les Brumes se levent SOUS le joueur** (`AuroreCaves`) :
   sondage fixe de y = 47 a -60 sous sa position, quelle que soit sa hauteur.
   Et « qui descend trouve » : un joueur autour de qui rien ne s'est leve
   (en surface sans grotte dessous, ou parti miner ailleurs) recoit ses puits
   et ses brumes en passant sous terre, une fois, jamais dans la derniere
   minute (`descents`, reessai toutes les dix secondes).

Verifie en jeu, en quatre passages : la pioche en fer casse le filon et laisse
UN eclat en poche, pas de brut ; la pioche en diamant laisse le brut, pas
d'eclat ; l'Aurore lancee avec le joueur a y = 75 leve « 2 puits et 1 paire »
a y = -1 et -26 sous lui ; la boussole affiche « Diamant 18m ▼46 » sans pioche
et « Arcencium 18m ▼31 » avec ; le joueur envoye dans le Nether pendant le
debut (« 0 puits ») recoit « a la descente de Dev, 2 puits et 1 paire » huit
secondes apres son retour sous terre ; le sondage fait « 81 chunks en 26
tiques ».

Pieges d'essai, cinquieme serie : `runData` plante dans le GatherDataEvent de
`lootr` (il cherche `../logo.png`) avant d'ecrire quoi que ce soit -- les deux
JSON generes de l'Arcencium ont ete ecrits a la main, identiques a ce que le
provider produirait, et le provider reste la source. Une vraie casse de bloc se
fait a la souris (`mouse_event` bouton gauche tenu, P/Invoke) : SendKeys ne
tient pas un clic. Et `execute if items entity @s inventory.*` ne regarde PAS
la barre d'outils : c'est `hotbar.*` qui recoit ce qu'on ramasse.

## 49. La Premiere Forge, et l'atelier qu'on voit *(6 sept. 2026)*

`game/FirstForge`, appele a la victoire du prologue (`GameManager.openTheGame`).

Le prologue enseignait a se battre et rien d'autre. On en sortait avec trois
sanctuaires a prendre et aucune raison de toucher aux trois etablis -- que le
joueur, faute d'avoir essaye une fois, ne cherchait meme plus : « j'ai du mal a
les trouver dans le village ». Chaque defenseur repart donc avec DE QUOI FAIRE
LES TROIS GESTES DU MODE, une fois chacun :

- **huit lingots de fer** -- le cout de deux ameliorations au premier cran, lu
  dans `Upgrade.cost(1)` et non recopie : une piece defensive, puis l'arme ;
- **trois plumes d'Arcencium** -- `Specialization.COST[1]`, le premier palier
  d'ailes, garanti (cent pour cent de reussite a ce cran) ;
- **trois lignes** qui disent a quoi sert chaque etabli, et ou il est.

On donne la MATIERE, jamais le resultat : le geste reste a faire, et c'est lui
qu'on veut enseigner. Une piece deja amelioree n'aurait rien appris.

**L'atelier signale.** Les trois etablis sont detoures d'or pendant dix
minutes, et le message donne la distance, la direction et les coordonnees.

Deux corrections en chemin, l'une et l'autre trouvees par la capture :

1. **Le jalon marqueur ne se voyait pas.** `Jalons.place` pose un porte-armure
   MARQUEUR : sans corps, son contour tient en un pixel. Sur un filon, le bloc
   colore fait le travail ; sur un etabli, on ne voyait rien (premiere capture a
   l'appui). `Jalons.glow` pose desormais un `block_display` qui porte la forme
   du bloc, agrandi d'un centieme, avec `glow_color_override` pour la couleur :
   le contour exact du bloc, a travers les murs, sans collision.
2. **L'atelier ne se souvenait pas de lui-meme.** On cherchait les trois blocs
   autour de la Lame, et dans un monde d'essai remis en place plusieurs fois la
   recherche tombait sur les etablis d'un atelier precedent (six blocs plus bas).
   `Workshop.place` ecrit desormais son centre dans `GameState` (`Workshop` en
   NBT), et la recherche part de la ; le balayage autour du village reste la
   porte de secours des parties commencees avant ce changement.

Verifie en jeu : huit lingots et trois plumes comptes dans le sac, trois
contours poses, et les etablis trouves EXACTEMENT la ou l'atelier venait d'etre
pose (-659, 279, 269 / 271 / 273 pour un centre en -659, 279, 271). Les deux
captures montrent les trois contours dores a quatorze blocs a decouvert, puis a
travers un mur de pierre dresse entre le joueur et l'atelier.

Voir aussi `RUNES.md`, ecrit le meme jour : le releve complet des options de
runes, leurs fourchettes par grade et ce qu'elles font vraiment.

## 50. Les runes, revues avec le joueur *(6 sept. 2026)*

Le releve `RUNES.md` a ete relu par le joueur ; ce qu'il en a dit, et ce qui
en a ete fait :

- **« Une rune peut avoir de 1 a 10 options : CC/BB/AAA/SSS. »** Mon schema
  s'arretait a six ; il etait faux. `RuneMark.PATTERN` monte desormais vers ce
  plein : C, CC, CCB, CCBB, CCBBA, CCBBAAA, CCBBAAASS, CCBBAAASSS. Mesure sur
  133 runes tirees en jeu : rang 1 = 1 option, rang 8 = 8 a 10, jamais plus de
  deux C, deux B, trois A, trois S, jamais un doublon.
- **Renommages** (langues seules, les identifiants ne bougent pas) : Chance
  devient **Precision** ; les « SL » deviennent **PC** (PC Attaque, PC Element,
  PC Defense, PC PV/PM, PC Generale) ; Sauvegarde devient **Bastion**.
- **Cerne retiree** (« bizarre sur une arme ») : elle reste dans l'enum pour
  que les runes deja tirees se relisent, tous ses maxima a zero, et
  `Rune.of` ne la tire plus. **Execution** la remplace : degats majores sur
  une cible sous 30 % de vie -- le miroir de l'Acharnement, qui joue sur SA
  propre vie.
- **Trois options d'armure ajoutees**, C a A, en points fixes : **Garde**
  (melee), **Pavois** (distance, `IS_PROJECTILE`), **Sceau** (magie,
  `neoforge:is_magic`). Et **Riposte**, S, qui renvoie une part des degats :
  il fallait une troisieme option S d'armure pour remplir « SSS ».
- **Corrections acceptees** : Aubaine affiche sa vraie chance (41-60 %) ;
  Percee ignore reellement une part de l'armure (`CombatRules` avant/apres) ;
  Egide progresse de C a B (3,0 / 3,8 / 4,7) ; Bastion reduit TOUS les degats
  subis, comme son texte le dit. Le tout dans `RuneEvents.onIncoming`, dans
  l'ordre esquive, fixes, pour cent, armure.
- **Raretes** : famille B, « la lumiere » -- Limpide, Diaphane, Splendide,
  Magnifique, Solaire, Celeste, Feerique, Prismatique. Huit mots identiques au
  masculin et au feminin : le mot precede le nom de l'objet, et « Excellente
  Glaive » ne pouvait pas s'accorder.

**L'element, en sursis.** Le joueur songe a retirer le systeme entier :
resistances a attribuer a chaque monstre, calculs de degats, pierres de
changement, bonus d'ailes specifiques. Mesure de l'empreinte : huit classes
dans `element/` (969 lignes), la voie Element de la fiche, les pierres
d'element (`ELEMENT_STONE`), deux ailes (Braise, Eau) et le tooltip d'arme.
Rien n'est retire tant qu'il n'a pas tranche ; le plan est dans la reponse du
jour.

**Les monstres suivent-ils la courbe ?** Oui, et c'est mesure dans `MobGear` :
cinq echelons du cuir a la netherite, amelioration jusqu'a +3 pour l'armure et
+6 pour l'arme, rarete jusqu'au rang 4 et 6, tires sur le STADE de la partie --
le plus avance du temps ecoule, des ancres tenues et du palier du siege.

**La commande qui fait apparaitre des runes.** Elle existait deja sous son nom
anglais ; elle parle desormais francais et dit ce qu'elle a donne :

    /arcencium rune arme|armure <rarete 1-8> [combien 1-64]
    /arcencium rune weapon|armor <rarete 1-8> [combien 1-64]   (les deux marchent)

La rarete est celle de la piece : 1 = Limpide, 8 = Prismatique. Le message
rappelle la rareté et le schema de cases (« 5 rune(s) -- Rune d'arme de rarete
Prismatique (cases CCBBAAASSS) »), et chaque tirage part au journal, option par
option, ce qui rend le banc d'essai possible.

Verifie en jeu : cinq runes d'arme de rang 8 dans la barre, douze runes
d'armure de rang 3 reparties en neuf plus trois, le nom anglais toujours
accepte. Au-dela de trente-six, le sac est plein : `Inventory.add` rend faux et
JETAIT la pile en silence -- les runes en trop tombent maintenant aux pieds.
Mesure : 9 dans la barre, 27 dans le sac, et des objets au sol.

Cinquieme piege d'essai : ne jamais taper `+=` dans une commande envoyee par
SendKeys -- le plus y signifie MAJ, et la commande part tronquee. On compte les
deux zones separement. Et un objet lache par un joueur qui VOLE sort du rayon
en deux secondes : le compter avec `distance=..8` ne trouve rien.

## 51. L'etabli qui avalait les runes *(6 sept. 2026)*

Rapport du joueur : « une epee en fer de rarete 4, une rune de rarete 2 : ca ne
m'a pas dit que ca n'a pas marche, la rune a disparu et je ne la voyais pas sur
l'arme. »

**La cause, lue dans `SocketBenchMenu.socket`** : l'apercu d'amelioration
passait AVANT la gravure, et il se declenchait des que le joueur avait dans le
sac le metal du cran suivant -- quoi qu'il y ait dans l'autre case. La piece
sortait telle quelle, la rune posee etait consommee a la prise, et rien n'etait
grave. La Premiere Forge, qui donne justement huit lingots de fer, rendait le
bogue certain pour tout le monde.

Trois corrections :

1. **La rune d'abord**, et l'apercu d'amelioration seulement quand c'est une
   Pierre de forge qui est posee.
2. **Un refus se dit.** `Runes.refuse` rendait deja la raison, l'etabli ne la
   montrait pas. Barre d'action, en rouge : « Cette rune ne se grave pas sur
   cette piece : une rune d'arme va sur une arme ou un casque... » ou « Rune
   Solaire : trop haute pour une piece Magnifique. Montez d'abord la rarete de
   la piece. » Et le journal le note.
3. **Fermer l'etabli rend ce qui est pose**, meme ouvert par commande : l'acces
   NULL rendait `access.execute` muet, et ce qui etait pose disparaissait.

`/arcencium etabli` ouvre l'ecran sans le bloc ; `/arcencium etabli essai` joue
l'etabli reel (piece en main, objet en main gauche) et ecrit au journal ce qui
en sort : c'est le banc d'essai.

Verifie en jeu, dans les conditions du rapport (epee en fer de rarete 4, huit
lingots dans le sac) : la rune d'arme de rang 2 est gravee, les huit lingots
intacts, la rune consommee, « Rune gravee : Rune d'arme Diaphane » ; une rune
d'armure est refusee (`family`) et rendue au sac ; une rune d'arme de rang 6 est
refusee (`rank`) et rendue.

Deux pannes d'environnement sur le chemin, notees pour la prochaine fois :
`build/moddev/artifacts/neoforge-21.1.193.jar` corrompu (« invalid distance
too far back » a l'analyse des mods) -- on le supprime, Gradle le refait ; et
Distant Horizons qui ne trouve plus `sqlScripts/scriptList.txt` dans son propre
jar une fois sur trois au demarrage -- le jar est sain, on relance.

## 52. L'amelioration qui se voit *(6 sept. 2026)*

« Entre le +1 et le +7, je ne les remarque vraiment pas beaucoup. Entre le +8
et le +10, j'aime bien, mais ca ne se voit pas assez, surtout sur notre epee. »
Trois propositions acceptees, sur toutes les armes, et calibrees par captures
(le harnais `shoot_auras.sh` : neuf armes en barre, une capture par cran a la
troisieme puis a la premiere personne, de nuit).

**Mesure de depart** : le +1 etait un contour blanc a 40 % d'intensite,
dessine a 1,07 fois l'arme avec 0,42 d'alpha -- un voile a peine plus fort
qu'un enchantement ; la couche large du +8 etait a 0,09 d'alpha, invisible par
construction. Sur la capture « avant », +1 et +4 ne se distinguent pas d'une
arme nue.

1. **Le halo recalibre** (`UpgradeGlow`, `UpgradeHaloRenderer`) : 75 % des le
   +1, 100 % au +4 ; contour a 1,12 et 0,45 d'alpha, seconde couche a 1,30
   des le +5, couche large a 1,50 et 0,18 au +8. Un premier essai a 0,80
   d'alpha blanchissait la lame entiere et tuait tout le reste : la mesure a
   ramene a 0,45.
2. **La jauge sur la lame** (`Notched`). J'avais promis des encoches, une par
   cran, qu'on compte : la mesure les a refusees -- une epee tient sur seize
   pixels, sa lame sur onze, sept traits n'y tiennent pas et l'on ne voyait
   qu'une lame blanchie. A la place, la lame se REMPLIT DEPUIS LA POINTE, un
   septieme par cran, d'un bleu froid de +1 a +4 (blanche, la jauge se
   confondait avec le fer), puis de la couleur du palier, avec un trait sombre
   a la frontiere. Au +8 la lame entiere prend la couleur -- or, turquoise,
   puis la teinte tournante du prismatique -- et une lumiere blanche la balaie
   de la garde a la pointe. Meme technique que la vague des raretes : chaque
   face du modele est teintee d'apres sa hauteur, ce qui vaut pour toutes les
   armes sans une texture de plus.
3. **Les etincelles**, posees PAR LE RENDU. Le serveur ne sait pas ou est la
   main (§ UpgradeAuraEvents) ; le rendu tient la matrice de l'objet. A la
   premiere personne, un point pris au hasard le long de la lame passe par la
   pose puis par la rotation de la camera (mesure a lacet 90 : la rotation
   DIRECTE pose le point devant et a droite, l'inverse derriere). A la
   troisieme personne la pose de la couche est reecrite par les mods
   d'animation et par le rendu du corps en vue subjective -- le point retombait
   a trois ou quatre metres quelle que soit la rotation -- on prend alors la
   main dans le repere du corps (`yBodyRot`). 0,12 etincelle par cran et par
   tique, la couleur du palier ; au +8, six de plus le long de la lame a chaque
   coup : la trainee.

Captures « apres », premiere personne : +1 pointe bleue et contour, +4 lame
bleue aux quatre septiemes, +7 violette entiere, +8 or avec ses etincelles,
+10 blanc tournant ; le coup au +10 laisse un nuage d'etincelles de la couleur
de l'instant, sur l'epee de fer comme sur l'epee d'emeraude. Troisieme
personne : les trois auras se lisent a quatre metres.

## 53. La boussole de l'Aurore, qui vise enfin *(6 sept. 2026)*

« Une fois arrive a l'etage du diamant, ca ne me disait pas dans quelle
direction il se trouve. J'ai mine dans toutes les directions et je ne l'ai pas
trouve. » Capture a l'appui : le panneau annoncait « Diamant 23m » avec une
fleche vers la gauche. Deux causes, mesurees toutes les deux.

**1. La fleche etait trop grossiere.** Huit secteurs, donc quarante-cinq
degres par case : au bout d'un tunnel de vingt-trois blocs, on pouvait passer
a NEUF BLOCS ET DEMI a cote du filon. Elle passe a seize secteurs (quatre et
demi), avec deux nouveautes : « « » et « » » disent de quel cote corriger
quand on est entre deux fleches, et une CIBLE ◎ s'affiche sous six degres --
le signal qu'on peut creuser tout droit, a deux blocs pres.

**2. « Les silhouettes brillent a travers la roche » etait faux.** Le jalon
etait un porte-armure marqueur : sans corps, son contour tient en un pixel
(meme defaut que les etablis de l'atelier, §51). Corrige d'abord en
`block_display` -- et la mesure a montre que cela ne suffisait pas : UNE LUEUR
D'ENTITE NE SE DESSINE QUE SI L'ENTITE EST RENDUE, et Sodium ne rend pas ce qui
se trouve dans une section de terrain masquee. Trois captures au meme endroit :
a vingt-trois blocs dans un massif plein, un fantome a peine visible ; a quatre
blocs dans la pierre, RIEN ; les deux memes blocs otes, le contour cyan eclate.
Un filon enterre est precisement le cas ou la lueur ne marche pas.

**Le repere a l'ecran** (`client/VeinMarkerClient`) : on projette soi-meme la
position du filon dans l'interface, apres tout le rendu du monde. Ni la roche,
ni Sodium, ni les shaders d'Iris n'ont leur mot a dire -- c'est le seul canal
dont on soit maitre de bout en bout. Un losange creux, de la couleur de la
sorte, a la place EXACTE du filon ; trois au plus, comme le panneau ; rien
quand le filon est hors champ, la fleche s'en charge (coller des losanges aux
bords encombrait l'ecran de six marques immobiles, capture a l'appui).

Verifie en jeu, un diamant plante a vingt-trois blocs plein est dans un massif
de pierre : plein est, le losange est au centre et le panneau affiche ◎ ; a
trente degres, le losange glisse et la fleche devient « ‹ » ; dos au filon,
plus de losange et la fleche pointe en bas ; a quatre blocs dans la pierre, le
losange tient toujours. Le journal confirme le jalon serveur sur le bon bloc
(-377, 20, -400).

Les jalons `block_display` restent : ils servent quand le filon donne sur une
grotte ouverte. Ils ne sont plus reposes que si la liste change -- les recreer
toutes les deux secondes faisait clignoter la lueur -- et le message d'annonce
ne promet plus ce qu'ils ne tiennent pas.

## 54. Les grottes qui suivent, la Chambre d'Aurore, le Rappel *(6 sept. 2026)*

« Je tombe tres rarement sur les portails etoiles, et je ne suis pas tombe
non plus sur les colonnes. » Mesure dans le journal du joueur : son Aurore
avait bien leve 3 puits et 1 paire -- entre 80 et 115 blocs SOUS la surface
ou il se tenait, une seule fois, et la brume la plus proche de sa galerie
n'est jamais montee sur le panneau (quatrieme ligne d'un panneau qui en
montre trois). Trois causes : trop peu, leves une fois autour du point de
depart, invisibles.

**A. Plus, et qui suivent** (`AuroreCaves`). 4 a 6 puits et 2 a 3 paires par
levee ; une grotte de 4 blocs d'air suffit (6 avant). `servedAt` retient OU
la levee a eu lieu : a 48 blocs de la, une nouvelle levee. Et le panneau
reserve leurs lignes a la brume et au puits les plus proches, apres les
trois filons (`VeinHudClient.order`) ; le paquet passe a trois bits par
entree (`VeinSyncPayload.put`), avec le genre Puits.

**B. La Chambre d'Aurore** (`mine/AuroreChamber`), l'idee du joueur. En
cassant de la roche sous y = 48 pendant l'Aurore, une chance sur 40, trente
secondes de repit : une chambre de 5 x 4 x 5 s'ouvre devant soi, bloc par bloc
(la mecanique des Percees), et une brume se leve au centre. Sa jumelle se
leve dans l'ordre : contre le filon que la boussole designe (une poche de 3 x
3 x 3 creusee contre le minerai, qui reste en place), sinon dans la plus grande
grotte du sondage, sinon au jour. Le message dit ou elle mene.
`WeatherEffects.guidedVein` retient le filon designe a chaque joueur ;
`AuroreCaves.placePair` pose une paire a la demande. `/arcencium chambre`
l'ouvre sans casser quarante pierres.

**C. Le Rappel** (`AuroreCaves.placeRecall`, bloc `recall_mist`, la brume
teinte or). A la fin de l'Aurore, chaque joueur sous terre voit une brume de
rappel se lever a ses pieds, 45 s. Y entrer, c'est le voyage a travers la
roche, droit vers le premier bloc a ciel ouvert au-dessus (`Heightmap
MOTION_BLOCKING_NO_LEAVES`). Un seul sens ; le depart reste possible apres
la fin de l'Aurore tant qu'une brume de rappel existe.

Verifie en jeu : premiere levee « 4 puits et 2 paires » ; la chambre ouverte
en (-396, 20, -400) avec sa brume au centre, la jumelle en (-379, 19, -400)
contre le diamant plante en (-377, 20, -400) qui reste intact, « ... contre un
filon de Diamant, a 17 blocs » ; entre dans la brume, le joueur arrive dans la
poche ; la brume de rappel posee a ses pieds, et le joueur remonte au jour ;
une seconde Aurore, puis 60 blocs plus loin sous terre : « a la descente de
Dev, 4 puits et 3 paires ». Le panneau montre les lignes Brume et Puits.

## 55. L'audit : quarante-cinq agents, et ce qu'ils ont trouve *(9 sept. 2026)*

Le joueur a rendu une liste apres son essai : l'Aurore trop courte et jamais
premiere, l'Heure Doree sans moyen de rentrer, la rarete introuvable apres le
village, les lags qui « bloquent totalement le jeu », et « gros bug : il n'y a
plus aucun coffre dans les tours des sanctuaires ». Plutot que de traiter les
points un par un, huit enqueteurs ont fouille le mode en parallele, chaque
trouvaille a ete confiee a un contradicteur charge de la refuter, et la
synthese n'a garde que ce qui a survecu. Plusieurs affirmations du dossier
sont mortes la : l'equipement des monstres, le rythme des phases et le
perimetre de minage ont ete laisses intacts, faute de preuve.

### A. Les coffres : la cause, et pourquoi personne ne l'avait vue

`chestY = y + base + storey + 1` visait le plancher de l'etage AU-DESSUS.
Le coffre de l'etage 2 se posait exactement la ou passe la vis de l'etage 3 --
elle l'ecrasait -- et le dernier tombait un bloc au-dessus du parapet, sur la
terrasse. Quatre coffres sur vingt disparaissaient a chaque sanctuaire.

Le compte rendu ne pouvait pas le dire : il comptait les POSES. Il relit
maintenant chaque emplacement et annonce combien ont survecu. Les quatre
coffres d'une tour tournent aussi sur les quatre coins de leur salle
(`corner`) au lieu de s'empiler dans la meme colonne.

Et les huit TOURELLES DE PORTE paient a leur tour, un coffre chacune, au
rez-de-chaussee. Elles n'avaient rien : « elles gardent, elles ne paient pas ».
Le joueur les voulait servies, et il a raison -- on traverse ces tours a chaque
entree sans jamais les fouiller. Mais pas au regime des tours d'angle : trois
coffres chacune auraient porte le sanctuaire de vingt a quarante-quatre, et
c'eut ete un autre jeu. Vingt-huit, donc, et la fouille d'une porte vaut le
detour sans valoir une tour.

### B. L'etabli : quatre defauts, tous verifies au journal

- **La duplication.** Un clic-maj sur la case de resultat rendait la piece ET
  la gardait, sans limite. `quickMoveStack` s'arrete desormais sur cette case.
- **Le double de.** `onTake` s'executait aussi chez le client, avec une autre
  graine : « Excellent » a 09:50:23.238, « Legendaire » douze millisecondes
  plus tard, pour une seule prise. Une garde de cote, et le de est unique.
- **L'imprimante a Eclats.** L'Heure Doree remboursait l'Eclat a CHAQUE prise :
  cinq minutes de fenetre suffisaient a monter au Phenomenal. Une tentative
  offerte par fenetre, retenue par joueur (`goldenUsed`).
- **La pile detruite.** Une pile entiere de Pierres de Forge partait par
  tentative ; on n'en consomme plus qu'une, et la mise en Eclats est plafonnee
  a seize par prise.

### C. Le vrai probleme de l'amelioration n'etait pas au village

`RuneDrops` posait la porte des runes AVANT le cristal elementaire et la
Pierre de Forge : rien ne tombait sans rune. Un zombie laisse une rune une
fois sur dix, donc une Pierre une fois sur cinquante. Une tentative coute une
Pierre, une partie en demande une quarantaine : il aurait fallu deux mille
morts en quatre-vingt-dix minutes. Les deux boucles passent devant la porte.
Les taux ecrits (20 % et 22 %) ne bougent pas -- ils s'appliquent enfin.

Et la defense du village donne desormais six Eclats du Destin, ce qui n'est
pas un chiffre rond : c'est `PITY_PER_DRAW`, donc six essais d'un coup. Le
message annonce la chance reelle d'atteindre Splendide. La pitie, elle, se
CONSOMME maintenant : sans cela, deposer cent trente Eclats un par un donnait
onze fois plus de jets que la meme depense en une prise.

### D. Les lags : trois secondes et demie, dans une seule etape

Mesure : 542 a 7 372 ms de fil serveur par sanctuaire, pire etape 3 474 ms.
La cause n'etait pas le nombre de blocs mais la GENERATION du terrain -- un
sanctuaire se dresse a quatre cent cinquante blocs du village, sur du sol que
personne n'a jamais charge, et la premiere bande de deblaiement en reclamait
quatorze chunks d'un coup. Le budget de douze millisecondes par tique n'y
pouvait rien : il compte apres l'etape, et une etape ne se coupe pas.

Quatre corrections :

1. **Le prechargement par paliers.** Demander un chunk fini en entraine une
   vingtaine derriere lui. On monte donc toute la zone d'un etage a la fois
   (structures, biomes, relief, decors, fini) : la cascade est bornee a un
   etage.
2. **Le deblaiement a une colonne** par etape au lieu de deux, et **le
   rhabillage en bandes de huit** au lieu d'un seul bloc de 211 x 211.
3. **La sonde du sommet** partait du plafond du monde et redescendait a vide :
   deux millions de lectures d'air par chantier. Elle part six blocs au-dessus
   du parapet.
4. **Le balayage des jalons** parcourait toutes les entites du monde toutes
   les dix tiques, du debut a la fin de la partie, pour des reperes qui vivent
   quelques minutes. Un compteur, et il ne tourne plus a vide.

Il restait le pire, et le banc d'essai l'a trouve tout seul.

### D bis. Le sanctuaire qui se rebatissait a chaque connexion

Le journal du monde d'essai, a chaque ouverture, sans exception :

    Partie reprise : 3 sanctuaire(s) a rebatir
    Pyramide de Cataclysm non posee a y=322 : repli sur la notre
    Ancre non posee en BlockPos{x=-670, y=324, z=716} : minecraft:void_air
    Sanctuaire palier 1 : 20 coffres poses, 0 survivants

Trois sanctuaires refaits a CHAQUE lancement -- huit, quatre et quatre
secondes de fil serveur, plus le pic de generation -- et refaits pour rien,
puisqu'ils se dressaient au-dessus du plafond du monde, ou le jeu ne rend que
du vide : ni ancre, ni coffre.

La mecanique. La reprise decidait « ce site est inacheve » en regardant si le
bloc d'ancre est la. Or l'ancre coiffe le FAITE de la pyramide, et la position
retenue devient celle du faite. Que la pose echoue une fois -- ou qu'un joueur
casse l'ancre, ou simplement qu'il l'active -- et l'ouverture suivante rebatit
un sanctuaire entier en prenant cet ancien faite pour sol, quarante blocs plus
haut. Puis la suivante, quarante blocs plus haut encore. Le monde d'essai en
etait a 322, 335 et 342.

`GameState` retient donc ce qu'il a BATI (`markBuilt`, sauvegarde sous
`Built`) au lieu de le deduire du terrain, et la reprise ne remet en file que
les sites qui n'ont jamais porte leur monument. Un garde-fou refuse en plus de
batir au-dela du plafond du monde. C'est probablement la moitie des « lags qui
reviennent souvent » : ils revenaient a chaque connexion.

Verifie en deux ouvertures d'affilee, avec une fermeture PROPRE entre les deux :

    [ouverture 1] Partie reprise : 3 sanctuaire(s) a rebatir
                  Sanctuaire demande a y=324, ramene a 270 : le plafond est a 320
                  Sanctuaire retenu comme bati : demande y=324, dresse y=312
                  (trois fois, 28 coffres poses et 28 survivants chacun)
    [ouverture 2] « a rebatir » : 0     sanctuaires batis : 0

Le journal de bord du monde porte desormais les six positions, le sol vise et
le faite obtenu. Il a fallu trois essais pour le mesurer : le banc TUAIT le
client, si bien que le monde ne se sauvegardait jamais et que la deuxieme
ouverture relisait un etat vieux d'une heure. On envoie maintenant la fermeture
de fenetre, celle du joueur, et l'on attend que le processus rende la main.

### E. L'Aurore premiere, et cinq minutes

`firstDrawn` force l'Aurore au premier tirage : c'est la seule meteo qui
APPREND quelque chose, et elle donne le diamant sans lequel rien ne
s'ameliore. Elle passe de deux-quatre minutes a cinq fixes -- de la surface a
y = 12 il y a quatre-vingts blocs, soit une minute et demie a la pioche de fer
sous Hate II, avant meme de chercher un filon. L'ecart avant la premiere
meteo est fixe a soixante secondes : sur un serveur neuf il valait dix
secondes, pendant que les sanctuaires se dressaient encore.

La Hate II et la Vitesse s'affichent enfin comme effets : quarante pour cent
de vitesse de minage, et rien a l'ecran ne le nommait.

### F. L'Heure Doree : les Portes, et l'horloge retenue

La fenetre recompense de s'asseoir a l'atelier, et l'atelier est au village --
que le joueur avait quitte. `weather/GoldenGate` ouvre donc une Porte doree a
neuf a quinze blocs de chaque joueur et une seconde a l'atelier ; y entrer
tient du pas de cote, et la porte du village renvoie chacun a la sienne. La
boussole les designe (genre 5 du paquet). A la fin de la fenetre elles tiennent
QUARANTE-CINQ SECONDES de plus, avec le compte a rebours en barre d'action.

L'horloge, elle, etait posee une fois a 11 800 et laissait courir le temps :
sur cinq minutes on finissait a 17 800, soit soixante-dix secondes de lumiere
doree puis trois minutes et demie de nuit noire. Elle avance six fois moins
vite, de 11 800 a 12 800. La Battue recoit la meme retenue, de 23 000 a
23 800 : son aube de chasse disparaissait au bout de cinquante secondes.

### G. La Battue : le tambour bat pendant la poursuite

Le tambour ne sonnait que pour les hostiles qui ne vous avaient pas vu :
pendant la poursuite -- le coeur de la Battue -- il se taisait. La Proie y
entre, avec un rayon de vingt-quatre blocs puisqu'elle se stabilise a sept
blocs devant. Et son nom s'affiche : `Visibility.NEVER` valait pour les trois
equipes, si bien que « Seize-Cors » etait nomme et invisible.

### H. Distant Horizons : les trous, pas la portee

« Parfois les choses tres loin sont mal chargees et on voit l'interieur. » La
portee avait ete reglee en septembre (section 38) ; ce sont deux autres cles.
`upsampleLowerDetailLodsToFillHoles` etait faux : au passage d'un niveau de
detail au suivant, le maillage grossier ne recouvre pas exactement le fin et
la difference reste vide -- on voit au travers. `overdrawPrevention` valait
zero : les LOD se dessinaient par-dessus les vrais chunks, deux surfaces au
meme endroit, celle qui gagne changeant avec l'angle. Les deux sont passees
dans `tools/dh_profile.py`, qui les pose dans les trois configurations.

Les fils de generation ne bougent PAS : les avoir brides en cours de route
traitait des lags qui venaient du chantier des sanctuaires, corrige a la
source ici meme.

### I. Ce qui a ete verifie, et comment

Trois passages du banc d'essai, journal purge avant chacun.

| ce qu'on mesure | avant | apres |
| --- | --- | --- |
| coffres survivants par sanctuaire | 16 sur 20 | 28 sur 28 |
| pire etape du chantier | 3 474 ms | 552 a 1 013 ms |
| sanctuaires rebatis a chaque connexion | 3 | 0 |
| horloge de l'Heure Doree sur 100 s | vers la nuit | 11 823 -> 12 176 |
| horloge de la Battue sur 45 s | vers le plein jour | 23 046 -> 23 365 |

La premiere meteo tiree a bien ete l'Aurore, avec « 4 puits d'Aurore, 2 paires
de brumes etoilees » et six filons de diamant montres. Une Porte doree s'est
ouverte a treize blocs, a annonce « les Portes tiennent encore 45 secondes » a
la fin de la fenetre, puis s'est dissipee.

Les trois sanctuaires du cycle suivant, sur du sol jamais visite et par le
chemin normal du jeu (la file d'etapes, pas la commande), ont rendu « 20
coffres poses, 20 survivants » chacun, avec 552 a 1 013 ms pour la pire etape ;
puis « 28 poses, 28 survivants » une fois les tourelles de porte servies.

Le banc des butins, enfin : cinquante zombies tues par le joueur, inventaire
vide au depart.

| ce qui tombe | attendu | ramasse |
| --- | --- | --- |
| Pierres de Forge | ~10 | 12 |
| cristaux elementaires | ~11 | 18 |
| runes | ~5 | 3 |
| plumes d'Arcencium | ~14 | 16 |

Avant la correction, la Pierre et le cristal etaient enfermes derriere les
trois jets de runes : au plus trois monstres sur cinquante pouvaient en
laisser.

Le banc lui-meme a coute trois essais, et les deux premiers etaient faux --
c'est la lecon utile. Une fonction de datapack ne renvoie PAS le resultat de
ses commandes a la conversation : `data get` et `scoreboard players get` n'y
ecrivent rien, il faut un `tellraw`. Et cinquante zombies convoques sur le
meme bloc s'ecrasent les uns les autres (`maxEntityCramming`, vingt-quatre) :
ils mouraient par ecrasement avant le coup du joueur, et l'evenement de butin
ne passait que deux fois sur cinquante. Une sonde posee dans `RuneDrops` l'a
dit en une ligne, la ou trois heures de raisonnement auraient tourne en rond.

## 56. Cinq minutes pour toutes les meteos *(9 sept. 2026)*

« Deux minutes c'est bien trop court. » Le joueur l'avait dit de l'Aurore ; il
le dit maintenant des autres, et la raison est la meme pour toutes. Une meteo
du mode n'est pas un decor qui passe, c'est une FENETRE : on la voit tomber, on
decide ce qu'on en fait, on s'y rend, on le fait. Les trois premieres etapes
mangeaient les deux minutes et il ne restait rien pour la quatrieme.

Toutes les meteos tirees durent donc cinq minutes, et FIXES : une duree tiree
entre deux et quatre minutes ne s'annonce pas et ne se planifie pas.

| meteo | avant | apres |
| --- | --- | --- |
| Aurore, Heure Doree | 5 min | inchange |
| Battue | 2 min | 5 min |
| Nuit | 2 min 30 a 4 min | 5 min |
| Meteores, Dechirure, Orage | 2 min a 3 min 20 | 5 min |
| Embellie | 1 min a 1 min 30 | inchange |

L'Embellie ne bouge pas : ce n'est pas une meteo qu'on tire, c'est l'accalmie
qui suit chaque tempete agressive, et cinq minutes de rien ne sont pas un
cadeau.

**Les horloges suivent.** Quatre meteos forcent l'heure du jour, et les
allonger sans les retenir aurait refait la faute de l'Heure Doree qui
finissait de nuit :

- la **Nuit** posait minuit et laissait courir : sur cinq minutes elle se
  terminait a 24 000, c'est-a-dire AU LEVER DU SOLEIL. Un huitieme de vitesse,
  minuit a 18 750, il fait noir du debut a la fin ;
- les **Meteores** posaient le crepuscule et finissaient a 19 200, en pleine
  nuit noire, alors que tout leur interet est le ciel bas et rouge. Un sixieme
  de vitesse, 13 200 a 14 200 : le jour tombe pendant qu'elles tombent ;
- la **Battue** avait deja sa retenue, calee sur deux minutes ; la pente passe
  du tiers au huitieme pour couvrir les cinq ;
- l'**Heure Doree** etait deja calee sur cinq minutes.

**Ce que cela change au rythme, et ce que cela ne change pas.** L'ecart entre
deux tirages n'a pas bouge : deux a quatre minutes en Exploration et en
Montee, une minute et demie a trois en Pression, vingt a quarante secondes
pendant l'Assaut. En Exploration, la meteo occupait donc deux minutes sur
cinq ; elle en occupe cinq sur huit. Et comme aucune des agressives ne monte
en puissance avec le temps -- leurs cadences sont plates -- cinq minutes
d'Orage font deux fois et demie la foudre de deux minutes, sans courbe. Si le
mode parait trop charge a l'essai, c'est l'ecart entre tirages qu'il faudra
allonger, pas la duree qu'il faudra reprendre.

## 57. Le sous-sol sous le village, le rappel qui attend, l'atelier elargi *(9 sept. 2026)*

### A. « J'ai mine dix minutes, il ne s'est rien passe »

Ni chambre, ni percee, ni poche, ni echo, sur deux Aurores entieres. Le
journal de partie du joueur a donne la reponse en une passe : il minait SOUS
LE VILLAGE.

Les deux zones de paix d'`Underground` etaient des CYLINDRES sans fond --
quarante-huit blocs autour du village, cent dix autour de chaque ancre, du
plafond du sous-sol jusqu'au fond du monde. Or ce qu'un joueur fait pendant
l'Aurore, c'est creuser vers le bas depuis la ou il se tient, et la ou il se
tient c'est le village, avec l'atelier et les trois etablis.

Sur treize endroits releves dans son journal, entre y = -8 et y = -37, ONZE
tombaient dans les quarante-huit blocs du village : de treize a quarante-quatre
blocs du centre.

| endroit mine | distance au village | avant | apres |
| --- | --- | --- | --- |
| (-312, 232) | 13 | bloque | libre |
| (-327, 202) | 23 | bloque | libre |
| (-343, 193) | 38 | bloque | libre |
| (-347, 183) | 48 | libre | libre |

La zone de paix a maintenant un fond : sous y = 24, plus aucune emprise de
surface ne protege quoi que ce soit. Le village est a y = 71 et le sous-sol
commence a 48 : il reste quarante-sept blocs de roche entre le plus haut
evenement possible et le plancher du village.

Et la regle se lit en jeu. `/arcencium what` ajoute une ligne :

    sous-sol a vos pieds (y=-20) : AUTORISE | village a 2 blocs | plafond y=48
    sous-sol a vos pieds (y=30)  : interdit | village a 2 blocs | plafond y=48

C'est exactement la question qu'on ne pouvait pas poser, et qui a coute deux
Aurores au joueur.

### B. Le Rappel etait une trappe, il devient une porte

« Quand la meteo se termine, ca me fait remonter directement. » La brume se
levait « a ses pieds » au sens propre : sur son bloc et sur celui de sa tete.
Le joueur etait donc DEDANS des la premiere tique, et le depart partait tout
seul. La detection de bord existait pourtant -- il faut ne pas toucher a la
tique precedente -- mais le bloc n'existait pas a la tique precedente.

La brume s'ouvre desormais A COTE, jamais sur lui, et le joueur est declare
« touchait deja » a la pose : meme colle a elle, rien ne part tant qu'il n'y
entre pas de lui-meme.

Et elle taille s'il le faut, ce que le joueur demandait. Trois passes : les
quatre voisins de plain-pied, puis les quatre diagonales, puis une alcove d'un
bloc sur deux ouverte dans la premiere paroi de ROCHE NATURELLE venue. Jamais
un bloc pose, jamais un minerai, jamais un coffre.

Verifie dans une poche d'un seul bloc, quatre parois de deepslate :

    BILAN RAPPEL y=-20 | a cote e1 o0 s0 n0 | SUR LUI=0

L'alcove a ete taillee a l'est, la brume s'y est posee, et le joueur est reste
a y = -20.

### C. L'atelier a une rangee d'en face

Le mode se joue dans un modpack, et le joueur passait son temps a chercher une
enclume. Reparer, retirer un enchantement, tailler une gemme : ce sont les
gestes qui ENTOURENT nos trois etablis, et les envoyer chercher ailleurs casse
la boucle qui ramene au village.

La dalle passe de 7 x 5 a 10 x 9, avec quatre lanternes au lieu de deux. En
face de nos trois stations, a quatre blocs, sept postes empruntes :

| poste | ce qu'il sert |
| --- | --- |
| enclume | reparer, renommer, combiner les enchantements |
| meule | retirer un enchantement, reparer sans livre |
| table de forge | monter au netherite |
| etabli | tout le reste, et le sertissage des gemmes d'Apotheosis |
| table de taille | tailler et fusionner les gemmes |
| table de recuperation | demonter une piece pour reprendre ce qu'elle porte |
| table de reforge simple | refaire les affixes d'une piece |

Les trois d'Apotheosis sont demandes au REGISTRE et poses seulement s'ils
existent : sans lui, la dalle a trois places vides et le mode tourne. Le
journal le dit alors, une ligne par poste absent.

Verifie en jeu : les sept postes repondent « POSTE OK » a leur position.

### D. Le pack partait de la mauvaise instance

`export_modpack.py` lisait « All the Mods 10 - CUSTOM ». Ce profil n'est pas le
notre : c'est une copie d'ATM10 dans laquelle le mode avait ete glisse a
l'epoque ou il n'etait qu'un mod, et son `minecraftinstance.json` porte
`installedModpack: All the Mods 10 - ATM10`. Le zip heritait de cette
filiation, avec la liste d'add-ons et les reglages d'un autre pack.

Il part maintenant de « Mode Arcencium » : aucun modpack de base, 438 add-ons
CurseForge, et la meme liste de mods a quatre fichiers pres -- trois jars
desactives qui trainaient dans l'autre profil, et AllTheTweaks, qu'on ne
voulait deja pas.

## 58. Le systeme s'ouvre a tout l'equipement *(9 sept. 2026)*

### A. Pourquoi une epee de PIERRE passait deja

Le joueur s'est etonne : « j'avais une epee en pierre avec les statistiques
d'Apotheosis, j'ai pu la runer ET l'ameliorer ». Les deux sont vrais et ne se
contredisent pas. Un affixe d'Apotheosis est une DONNEE posee sur l'objet, pas
un objet neuf : l'epee reste `minecraft:stone_sword`, donc vanilla, donc
admise par la regle d'alors -- « l'espace de noms minecraft, et rien d'autre ».

Ce que cette regle fermait, c'etait le reste du modpack. Quatre cent quarante
mods, et pas une seule de leurs armes ne pouvait entrer a l'etabli.

### B. Deux familles, deux plafonds, et c'est tout

`GearEligibility` ne demande plus « d'ou vient cet objet » mais « est-il des
notres » :

| | Forge | rarete | runes |
| --- | --- | --- | --- |
| l'equipement du mode | +10 | Prismatique | rang 7 |
| tout le reste, vanilla comme modde | +7 | Solaire | rang 5 |

Un seul plafond pour ce qui n'est pas de nous, et non un troisieme palier pour
les mods : on ne connait ni la force ni l'equilibre de quatre cents mods, et
pretendre les classer serait inventer. Le plafond garde intacte la seule chose
qui compte, l'equipement du mode reste ce qu'on cherche parce qu'il est le seul
a aller au bout.

Ce qui compte comme arme se lit aux ETIQUETTES communes -- `c:tools/melee_weapon`,
`c:tools/ranged_weapon`, `c:tools/bow`, `c:tools/crossbow`, `c:tools/spear`,
`c:tools/mace` -- que NeoForge remplit pour le jeu, que les mods serieux
remplissent pour eux, et que les scripts d'unification du modpack completent.
`SwordItem` sert de filet. Une armure se lit a `Equipable` et a son
emplacement, l'armure de cheval exclue. Une pile de plus d'un objet n'est
jamais un equipement : c'est le garde-fou contre une etiquette trop large.

Verifie en jeu, `/arcencium what` en main :

    twilightforest:ironwood_sword     | WEAPON  | plafond +7,  Solaire
    minecraft:netherite_sword         | WEAPON  | plafond +7,  Solaire
    minecraft:diamond_chestplate      | ARMOR   | plafond +7,  Solaire
    emeraldweapons:arcencium_glaive   | WEAPON  | plafond +10, Prismatique
    emeraldweapons:arcencium_chestplate | ARMOR | plafond +10, Prismatique
    minecraft:diamond_pickaxe         | refusee par les etablis
    minecraft:stick                   | refusee par les etablis

### C. Nos armes et les gemmes d'Apotheosis

Apotheosis range chaque objet dans une CATEGORIE, et c'est elle qui decide
quelles gemmes s'y sertissent. Lecture faite dans son code : `bow` teste
`BowItem`/`CrossbowItem` ; les quatre categories d'armure testent `Equipable`
et l'emplacement ; `melee_weapon` teste les MODIFICATEURS D'ATTRIBUT de
l'objet, c'est-a-dire s'il donne des degats d'attaque en main principale.

| notre piece | categorie | avant |
| --- | --- | --- |
| Epee d'emeraude, Lame du Serment | melee_weapon | deja bonne |
| Glaive d'Arcencium | melee_weapon | deja bonne |
| Arc d'Arcencium | bow | deja bonne |
| les quatre armures | helmet, chestplate, leggings, boots | deja bonnes |
| **Sceptre d'Arcencium** | **none** | **aucune gemme** |

Le Sceptre est declare `new Item.Properties().durability(900)` : il ne donne
aucun modificateur d'attaque, donc Apotheosis le rangeait dans `none` et
aucune gemme ne s'y posait. On ne touche pas a ses statistiques pour autant --
la Concorde n'est pas une arme de melee et n'a pas a le devenir. On passe par
le point d'extension prevu, la carte de donnees
`apotheosis:loot_category_overrides`, qui force sa categorie sans rien changer
d'autre. Les deux entrees d'origine d'Apotheosis y sont recopiees, pour que
notre fichier ne puisse pas les effacer s'il remplacait au lieu de fusionner.

Le mode expose aussi enfin ses etiquettes communes -- `c:tools/melee_weapon`,
`c:tools/ranged_weapon`, `c:tools/bow`, `c:armors` -- ce qu'il aurait du faire
depuis le debut : elles ne servent pas qu'a nous, elles rendent notre
equipement visible a tout mod du pack qui lit les etiquettes.

Verifie en jeu : les cinq etiquettes repondent presentes sur l'epee, le glaive,
le sceptre, l'arc et le plastron ; la carte de donnees se charge sans un
reproche.

## 59. Rendre les armes fabricables, et faire pousser le prisme *(9 sept. 2026)*

« Tout notre systeme repose sur le fait d'avoir des armes de notre mode.
Peut-etre qu'on devrait revoir les tables de craft. » Releve fait, et il y avait
de quoi.

### A. Ce que coutait l'equipement complet

| arme | Arcencium | emeraudes | prisme | autre |
| --- | --- | --- | --- | --- |
| Epee d'emeraude | 3 | 2 | 2 branches | **2 epees en netherite** |
| Glaive | 4 | 9 (un bloc) | 1 branche, 1 fibre | rien |
| Sceptre | 3 | 1 | 1 branche | rien |
| Arc | 3 | 2 | 1 branche | 1 arc |

Plus l'armure : 5, 7, 7 et 4 lingots. **Trente-sept lingots** pour l'ensemble,
quatorze emeraudes, et deux epees en netherite.

Trois murs, et le premier etait enorme. DEUX EPEES EN NETHERITE, c'est huit
debris antiques, deux modeles de forge et l'or qui va avec : hors de portee en
quatre-vingt-dix minutes, sur l'arme qui donne son nom au mode. Le BOIS DE
PRISME n'avait aucune generation dans le monde -- l'arbre ne poussait que d'un
plant -- donc les branches et les fibres ne venaient que du village d'Arcencium
ou des coffres de sanctuaire : sans passage par l'un des deux, aucune arme
fabricable, quel que soit le minerai ramasse. Et le MINERAI rendait un brut par
bloc, a deux filons de cinq par chunk sous y = 0.

### B. Les quatre allegements

1. **L'epee d'emeraude prend une epee de diamant**, plus deux de netherite.
2. **Le glaive prend trois emeraudes**, plus un bloc entier. Le total des
   quatre armes tombe de quatorze emeraudes a huit.
3. **Le minerai rend deux bruts.** Tout l'equipement coute moitie moins de
   pioche, sans qu'une seule recette bouge.
4. **L'armure suit une regle enfin tenue** : la silhouette du jeu, un lingot
   remplace par la fibre de prisme. Elle ne l'etait que pour le plastron ; le
   casque, les jambieres et les bottes coutaient le plein tarif PLUS une fibre.
   Vingt lingots au lieu de vingt-trois.

En pioche, l'ensemble passe de trente-sept blocs de minerai a dix-sept.

### C. L'Arbre de Prisme pousse, et il est beau

Le joueur voulait « un bel arbre, de differentes tailles, avec des formes
majestueuses ». Une seule silhouette repetee ne fait pas un bosquet, elle fait
un decor : il y en a donc trois.

| taille | charpente | ce qu'elle donne |
| --- | --- | --- |
| petit | tronc courbe, feuillage en nuage | le buisson qui remplit les bords |
| moyen | celle du grand chene : tronc qui se divise, houppier rond | six a treize blocs |
| grand | celle du cerisier : tronc court, branches horizontales, rideaux de feuilles | celui qu'on voit de loin |

Un tirage les melange -- un sur dix est grand, un tiers est moyen, le reste est
petit -- et le plant tire sa taille comme le monde : planter un prisme et voir
sortir un grand est la moitie du plaisir.

Le bosquet se pose un chunk sur six, sur le sol, la ou un plant de prisme
survivrait, dans les douze biomes qui portent deja le village d'Arcencium :
l'arbre appartient au meme paysage, et l'etendre a tout l'overworld en ferait
une banalite.

Et la Premiere Forge donne desormais quatre branches et deux fibres, de quoi
monter une arme et une piece d'armure : la porte ne reste jamais fermee.

Verifie en jeu : les trois tailles se posent, cinq, dix et cinq blocs de tronc
dans la colonne centrale, et un feuillage de 169 blocs pour le moyen contre 432
pour le grand.

### D. Le generateur de donnees remarche

Il plantait depuis des mois : la generation partait de `run/`, ou vivent les
quatre cent quarante mods du modpack, et Moonlight y appelle
`Minecraft.getInstance()` pendant `GatherDataEvent` -- il n'y a pas de client en
generation. On ecrivait donc les fichiers generes A LA MAIN, ce qui avait laisse
passer au moins une divergence : le minerai etait a pioche de diamant dans le
JSON livre et a pioche de fer dans le generateur. Une regeneration l'aurait
silencieusement rouvert au fer, et avec lui toute la mecanique des Eclats.

Une ligne dans `build.gradle` -- `gameDirectory = project.file('run-data')` --
donne a la generation son propre dossier, vide de mods. Elle remarche, et les
quatre cents fichiers generes portent enfin ce que le generateur dit vraiment.

## 60. Le plantage « charge_pad », et les lags qui ne venaient pas d'ou l'on croyait *(9 sept. 2026)*

« Il y a toujours beaucoup trop de lags ! Ca arrive en combat, en minant, apres
une mission. C'est injouable ! » -- et un plantage, « Exception ticking world :
Cannot set property charge_pad ... as it does not exist in Block{minecraft:air} ».

### A. Ce que le journal de la partie disait vraiment

Quatorze retards en dix-neuf minutes, de 2 a 19 secondes. Correles un par un
avec nos propres lignes de journal :

| heure | retard | ce que notre mod faisait |
| --- | --- | --- |
| 15:47 a 16:02 | 12 retards de 2 a 6,6 s | rien : aucune ligne de notre mod dans les 25 s d'avant |
| 16:03:17 | 18,8 s | le sanctuaire 1 se termine a 16:03:18 (27,6 s de fil serveur) |
| 16:03:45 | 13,3 s | le sanctuaire 2 commence, sur sol vierge |
| 16:04:09 | plantage | pendant le chantier du sanctuaire 2 |

Deux choses distinctes, donc. Le chantier, qui coute encore vingt-sept
secondes chez le joueur contre trois a huit en dev. Et un BRUIT DE FOND d'un
retard par minute, sans rapport avec ce que le mode fait, present dans chaque
session depuis le 4 septembre :

| session | monde | minutes | retards | > 5 s | fils DH |
| --- | --- | --- | --- | --- | --- |
| 4 sept. 18:52 | T1 | 18 | 13 | 5 | 8 a 0,7 |
| 6 sept. 13:58 | Test commandes | 60 | 94 | 18 | 8 a 0,7 |
| 7 sept. 20:25 | Nouveau monde | 41 | 32 | 10 | 8 a 0,7 |
| 9 sept. 10:57 | T4 | 46 | 36 | 7 | **4 a 0,4** |
| 9 sept. 15:44 | T5 | 19 | 14 | 6 | 8 a 0,7 |

Le nombre de fils de Distant Horizons n'est PAS la variable decisive : meme
taux avec quatre fils qu'avec huit. C'etait pourtant le reglage qu'on avait
touche dans les deux sens.

### B. Le profil du joueur tournait sans aucun reglage JVM

La ligne de commande du client, dans le rapport de plantage :

    -Xmx16384m -Xms256m

Rien d'autre. Pas de G1 regle, pas de tas fixe. `tools/java_args.py` existe
exactement pour cela, et sa propre notice explique qu'un tas qui part de 256 Mo
pour monter a 16 Go passe son temps a se redimensionner, chaque agrandissement
etant une pause. Il n'avait ete applique qu'a « All the Mods 10 - CUSTOM » ; le
profil « Mode Arcencium », cree le 4 septembre, n'en avait jamais herite. Le
client de dev, lui, a les bons reglages depuis le debut -- et n'a jamais
montre ce bruit de fond.

Pose le 9 septembre : dix gigaoctets fixes et le jeu d'options G1. C'est la
premiere chose a verifier apres la prochaine partie : si le bruit de fond
tombe, c'etait lui.

### C. Le dev ne reproduit pas le profil, et c'est pour cela qu'on ne voyait rien

`run/mods` contient 43 jars. Le profil en a 446. Un chantier de sanctuaire y
prend trois a huit secondes de fil serveur ; chez le joueur, vingt-sept. Tout
ce qu'on a mesure « en jeu » l'a ete dans un monde dix fois plus leger que le
sien. `tools/dev_mods.py` lit desormais le profil « Mode Arcencium » ; un vrai
A/B des lags devra se faire avec les 446 jars.

### D. Le plantage : un chunk fini et deblaye dans la meme tique

La station de charge de PneumaticCraft n'est pas de nous : elle vient d'une
structure d'un autre mod, generee dans un chunk que le chantier venait de
FINIR. En finissant un chunk, le jeu inscrit ses entites de bloc fraiches pour
leur `onLoad` a la tique suivante. Si, dans la MEME tique, une etape de
deblaiement remplace leur bloc par de l'air, NeoForge appelle `onLoad` quand
meme -- il ne verifie pas `isRemoved` -- et la station tente de poser une
propriete sur de l'air. Avec un budget de douze millisecondes, un
prechargement et un deblaiement tenaient souvent dans la meme tique.

Les etapes de prechargement au palier FULL CLOSENT desormais leur tique
(`Step.closesTick`) : les entites se chargent, puis seulement on deblaie.
Cent quatre-vingt-seize tiques de plus par sanctuaire, dix secondes que
personne ne voit. Et en garde-fou, `removeErroringBlockEntities = true` dans
le profil : une entite de bloc qui plante est retiree au lieu d'emporter le
monde.

Le monde T5 ne portait aucune entite PneumaticCraft dans ses regions : elle
n'a vecu que le temps d'une tique, ce qui confirme le scenario.

### E. Le chantier ne genere plus rien sur le fil serveur : il demande

Le premier correctif fermait la tique apres chaque chunk fini. C'etait juste,
mais chaque `getChunk(..., true)` BLOQUAIT encore le fil serveur le temps de la
generation, quel que soit le palier demande : le chunk se fabrique sur les fils
de travail, mais le fil serveur attend la reponse. Chez le joueur, avec quatre
cent quarante mods de generation, cela faisait vingt-sept secondes de fil
serveur par sanctuaire.

Un TICKET fait exactement ce que fait un joueur qui marche : il dit au systeme
de chunks « je veux celui-la fini », et le systeme le fabrique en arriere-plan,
sur ses fils, sur autant de tiques qu'il faut. Le fil serveur n'y touche que
pour la promotion finale. Le chantier pose donc un ticket par chunk du site
(`TicketType arcencium_chantier`, niveau 33 : fini, mais ni entites ni blocs
qui tiquent, et qui expire seul apres deux minutes), puis une etape d'ATTENTE
se represente a chaque tique tant qu'un chunk manque -- en fermant sa tique a
chaque fois, ce qui garde la protection contre le plantage « charge_pad ». Le
compte rendu dit combien de tiques on a attendu. Les tickets sont rendus a la
fin.

Mesure en dev, trois sanctuaires sur sol vierge par le chemin normal du jeu :

| | avant (getChunk bloquant) | apres (tickets) |
| --- | --- | --- |
| fil serveur par sanctuaire | 9 000 a 9 900 ms | 1 329 a 2 408 ms |
| pire etape | prechargement, 1 700 ms | pyramide, 343 ms |
| « Can't keep up » pendant les trois chantiers | 3 | 0 |
| chunks attendus en arriere-plan | -- | 229, 47 et 34 tiques |

Le prechargement a disparu du classement des pires etapes : il ne coute plus
rien au fil serveur. Ce qui reste est de la pose de blocs, deja en bandes.

## 61. Les tombeaux muets, et les reglages JVM que CurseForge efface *(12 sept. 2026)*

### A. « Je n'arrive pas a activer les tombeaux, rien ne se passe »

Le registre des sceaux (`SanctuarySeals`) etait VOLATIL -- « cela se rebatit,
cela ne se sauve pas ». C'etait vrai tant que la reprise rebatissait tout ;
c'est faux depuis qu'elle ne rebatit plus ce qui existe (§55 D bis). Un
sanctuaire bati la veille n'avait donc plus un seul sceau inscrit : le clic sur
un tombeau cherchait sa position dans une liste vide, ne trouvait rien, et se
taisait. Et un joueur qui avait eveille ses cinq sceaux la veille se serait vu
refuser l'ancre au retour, sans pouvoir recliquer des sceaux deja allumes.

Les sceaux sont maintenant ECRITS dans le journal de bord a la pose
(`GameState.setSeals`, etiquette `Vaults`) et RELUS a la reprise
(`SanctuarySeals.restore`). Et l'etat eveille/endormi ne vit plus en memoire :
il se lit sur le bloc, qui porte `lit=true` et survit a tout. Chaque consultation
-- le clic, l'ancre, la commande, le rappel periodique -- relit d'abord les blocs
charges (`refresh`).

Verifie en deux ouvertures avec fermeture propre entre les deux :

    [ouverture 1]  Sceaux : ... endormi x5   puis   5 sceau(x) eveille(s)
    [ouverture 2]  Sceaux : ... eveille x5   sans rien toucher

Et l'inverse : batis sans eveiller, recharge, « endormi x5 », eveille, « eveille x5 ».

Au passage, `SanctuaryMist.nearestAnchor` -- volatil lui aussi -- se rabat sur
les ancres du journal de bord quand sa liste est vide : les commandes d'essai
repondaient « aucun sanctuaire connu de cette session » devant un sanctuaire
bien reel.

### B. CurseForge a efface les reglages JVM

Les reglages poses le 9 septembre (§60 B) n'ont jamais tourne : a la fermeture
du jeu, CurseForge a reecrit `minecraftinstance.json` et remis `override:
false, memoire 4096, args : aucun`. Le fichier n'est pas la source de verite de
CurseForge, il en est une copie. La session du 11 septembre a donc joue avec
`-Xmx16384m -Xms256m` et rien d'autre, comme avant : trente retards en
cinquante-quatre minutes, de deux a neuf secondes, un par minute pendant la
Battue, sans lien avec nos lignes de journal, Distant Horizons generant sans
interruption pendant cinquante-deux des cinquante-trois minutes.

La seule facon durable est de saisir les arguments dans l'application
CurseForge elle-meme (profil, Reglages, Java). La chaine est celle de
`tools/java_args.py`, tas fixe de dix gigaoctets et G1 regle.

## 62. Accelerer la partie, et le Carnet qui l'apprend *(12 sept. 2026)*

« Il me reste quarante minutes et je n'ai toujours pas fait le premier
sanctuaire. Heros 18, specialisation +9, une epee en diamant +5, rarete 2 ou
4. Monter tous les equipements a +5 serait impossible. » Et le joueur tranche :
on n'allonge pas la partie, on l'accelere. Il a raison : un mode plus long
avec les memes taux resterait un mode ou l'on manque de tout.

### A. Le compte, avec ses chiffres

A soixante-quatorze minutes de jeu, sans avoir pu toucher une ancre (bug des
tombeaux, §61). Ce que coutait vraiment un +5 sur cinq pieces, avec les
chances de reussite de la Forge :

| cran | chance | tentatives en moyenne | metal par tentative |
| --- | --- | --- | --- |
| +1 | 90 % | 1,1 | 4 fer |
| +2 | 82 % | 1,2 | 6 fer |
| +3 | 74 % | 1,4 | 9 fer |
| +4 | 62 % | 1,6 | 4 or |
| +5 | 52 % | 1,9 | 6 or |

Soit vingt-quatre fer et dix-huit or par piece, **cent vingt fer et
quatre-vingt-dix or** pour cinq pieces -- parce que chaque echec emportait le
metal avec la Pierre. Le diamant et l'Arcencium tombent a l'Aurore ; le fer et
l'or ne tombaient nulle part de special. « J'etais rapidement bloque parce qu'il
me manquait du fer et de l'or » : c'est exactement ce que dit le tableau.

### B. Les quatre leviers

1. **Un echec a la Forge ne coute plus que la Pierre** (`Upgrade.refund`). On
   paie toujours d'abord -- un tirage ne doit jamais preceder un paiement qui
   pourrait echouer -- mais le metal revient dans le sac sur un rate. Le +5
   sur cinq pieces tombe a soixante fer et quarante or, et c'est le cout de la
   reussite, pas celui de la malchance.
2. **Le fer et l'or dans les recompenses.** La defense du village donne
   vingt-quatre fer et douze or (huit fer avant) ; chaque Proie de Battue lache
   une cache de douze a seize fer et six a huit or. Le metal tombe la ou le
   joueur revient de toute facon.
3. **L'experience Heros une fois et demie** : un zombie vaut dix, non sept.
   La courbe comptait sur les trente-quatre niveaux des trois ancres ; meme
   corrigees, elles arrivent tard, et le mode doit se finir en quatre-vingt-dix
   minutes.
4. **L'Eclat du Destin deux fois plus souvent** : un monstre sur six au combat
   ordinaire, un sur deux sous la Maree ou l'orage. La rarete a 2-4 apres une
   heure ne suivait pas le rythme des armes.

### C. Le Carnet

« Je ne sais pas du tout comment fabriquer les armes et je n'ai aucun moyen de
le savoir. Un joueur ne saura jamais comment ca fonctionne, surtout pour runer
l'arme ou monter sa rarete. » Le manuel existe (GUIDE.html), mais personne ne
lit trente pages en pleine partie.

Le Carnet (`quest/Quests`) dit UNE chose a la fois, au moment ou elle sert, et
la coche quand c'est fait. Dix etapes dans l'ordre naturel d'une partie :

| # | etape | ce qu'on verifie | ce qu'elle paie |
| --- | --- | --- | --- |
| 1 | Le premier Arcencium | un brut, un lingot ou quatre eclats dans le sac | 2 Eclats du Destin |
| 2 | Trois lingots | trois lingots | 3 Pierres de Forge |
| 3 | Le bois de Prisme | une branche ou une fibre | 4 emeraudes |
| 4 | Votre premiere arme | une arme du mode portee ou dans le sac | 6 Pierres, 8 fer |
| 5 | La Forge : +1 | une piece a +1 | 3 Eclats |
| 6 | Une rune gravee | une piece qui porte une rune | 3 plumes |
| 7 | Monter la rarete | une piece de rang 2 ou plus | 4 plumes |
| 8 | La specialisation | +1 a l'Autel | 2 Eclats, 6 or |
| 9 | Eveiller un sceau | un sceau eveille, n'importe ou | 8 lingots d'Arcencium |
| 10 | Tenir une ancre | une ancre active | 12 Pierres de Forge |

Chaque etape se verifie sur ce que le joueur PORTE ou A FAIT, toutes les deux
secondes -- jamais sur un clic dans une interface, qu'on rate ou qu'on ne fait
pas dans l'ordre. L'etape 4 dessine les quatre recettes en lettres dans le
chat, avec la legende. La memoire vit dans les donnees persistantes du joueur :
elle survit a la mort et a la session, et le Carnet se rouvre a la bonne page
a la connexion. Une ligne en bas de l'ecran, au-dessus de la fiche du Heros,
dit l'etape en cours ; `/arcencium quete` la relit avec sa recette.

Les recompenses sont petites et tournees vers l'etape suivante : le Carnet ne
remplace pas le jeu, il l'ouvre. La neuvieme paie huit lingots, soit le prix
exact de la premiere ancre.

### D. Le lag : ce qu'on sait, ce qu'on ne peut pas mesurer ici

La session du 11 septembre : trente retards en cinquante-quatre minutes, de
deux a neuf secondes, sans lien avec nos lignes de journal ; un par minute
pendant la Battue, un toutes les deux minutes le reste du temps ; Distant
Horizons a genere pendant cinquante-deux des cinquante-trois minutes. Et les
reglages JVM du 9 septembre n'ont jamais tourne : CurseForge les a effaces
(§61 B).

Le dev a tente de rejouer le profil entier -- les 446 jars installes par
`tools/dev_mods.py` -- pour comparer, sur le meme tour du monde, la generation
lointaine allumee et eteinte. Trois lancements, trois murs : Sodium contre
Embeddium (ecarte), un banc orphelin d'une session precedente qui a ferme le
client suivant, puis « Mod 'architectury' is not available! » au demarrage,
l'ordre de construction des mods en userdev appelant Architectury avant qu'il
soit pret. Ce n'est pas un defaut du profil, c'est le banc qui ne sait pas
porter quatre cent quarante-six mods. Le jeu leger est remis.

La mesure fidele se fera donc SUR LE PROFIL, en deux parties courtes et
comparables : d'abord avec les arguments JVM saisis dans l'application
CurseForge, puis, si les retards restent, avec `enableDistantGeneration =
false` dans `config/DistantHorizons.toml` -- la vue au loin ne montre alors
que le terrain deja visite, mais plus rien ne se genere en arriere-plan.
C'est la seule variable qu'on n'a pas encore isolee, et c'est celle que le
journal designe : elle tourne sans relache, dans chaque session, depuis le
4 septembre.

### E. Ce que le banc a verifie *(12 sept. 2026)*

Deux lancements du jeu leger (`verify_carnet.sh`), le Carnet remis a zero, ce
qu'il attend donne etape par etape par commande, puis cinquante zombies tues
d'un coup par le joueur.

- **Le premier lancement n'a pas demarre.** Le Carnet est un abonne
  d'evenements : sa classe se charge a la construction du mod, avant
  l'enregistrement des objets, et sa liste d'etapes construisait les piles de
  recompense avec `ModItems.FATE_SHARD.get()` -- « Trying to access unbound
  value ». Les recompenses sont devenues des fournisseurs, resolus au moment
  de payer.
- **Neuf etapes sur dix cochees dans l'ordre**, chacune dite puis franchie
  dans le chat, avec sa recompense. La neuvieme s'est cochee parce que le
  monde d'essai gardait un sceau eveille du banc des tombeaux (§61) : c'est
  bien l'etat du bloc qui fait foi, pas une memoire volatile. La dixieme
  demande une ancre active et n'a pas ete jouee au banc ; elle lit le meme
  compteur que la Finale.
- **Les recompenses disaient « + 0 × Air »** : on lisait le nom et le compte
  APRES avoir range la pile, et `add` vide ce qu'on lui tend. Lus avant,
  desormais.
- **Les taux.** Cinquante zombies : 6 puis 7 Eclats du Destin (un sur six
  attendu, soit 8 ; ~4 avant) ; seize niveaux Heros annonces, Heros 18 a la
  fin (un zombie vaut 11 points, 8 avant).
- Une lecon de banc : SendKeys reserve `{ } [ ]`, donc un `/give` avec
  composants ne passe pas par le chat simule. Les commandes a accolades vont
  dans une fonction du datapack, et le chat n'appelle que `/function`.

## 63. Les sanctuaires a neuf cents blocs, et le triangle qui tourne *(12 sept. 2026)*

« Je trouve que les sanctuaires spawn bien trop proche du joueur et bien trop
proche les uns des autres. Il me suffit de regarder autour de moi et je les
vois presque tous, comme ca, depuis le village de depart. »

**Ce qu'on a mesure avant de toucher.** Chaque ancre etait a 450 blocs du
village, a 90, 210 et 330 degres, le meme triangle a chaque partie ; 780
blocs entre deux sanctuaires. Un site fait 193 de cote, des tours de 42 et une
pyramide de 40. Et le profil regle Distant Horizons a 256 chunks, soit 4 096
blocs de vue : a 450, un sanctuaire est a un dixieme de la portee. Il n'y a
rien a cacher, on les voit forcement.

**Le choix du joueur, parmi trois** : eloigner et casser le triangle. La
distance passe a **900 blocs**, l'ensemble **tourne au hasard** a chaque mise
en place, et chaque ancre **glisse de cent blocs au plus** sur chaque axe
(`GameState.ANCHOR_DISTANCE`, `ANCHOR_JITTER`, `GameManager.ring`). Le meme
anneau sert au cycle du mode Libre, qui garde ses +60 par cycle. La zone de
jeu suit : la Maree part de **1 400** au lieu de 750, sans quoi le sanctuaire
le plus loin serait ne dehors ; elle descend plus vite, pas plus tot, et le
dernier sanctuaire en sort onze minutes apres son depart, comme avant a peu de
chose pres.

**Au banc** (`verify_distance.sh`, deux mises en place de suite dans le monde
d'essai, les positions lues dans le journal -- `ring` les ecrit desormais) :

| mise en place | tour | du village | entre ancres |
| --- | --- | --- | --- |
| 1 | 25° | 862 / 927 / 857 | 1 541 / 1 549 / 1 493 |
| 2 | 129° | 909 / 857 / 822 | 1 488 / 1 485 / 1 505 |

La construction elle-meme n'a pas ete rejouee : c'est le meme chantier, aux
memes tickets, qu'au §60, seules les coordonnees changent. A pied, neuf cents
blocs font trois minutes et demie ; les ailes et le rappel avec teleporteur
sont faits pour ca.

## 64. Le Carnet dans le livre de FTB Quests *(12 sept. 2026)*

« Quand je parlais de systeme de quete, c'etait ici » -- une capture du livre
d'ATM10, avec ses chapitres Bienvenue, Ligne principale, Stockage, Logistique.
« D'ailleurs on s'en fiche de tous les autres, presque, sauf ceux des
artefacts et de l'amelioration des armes avec les gemmes. » Le carnet du §62
etait le bon contenu au mauvais endroit : le chat.

### A. Une seule detection, deux visages

Le code qui sait si une etape est faite (`quest/Quests`, les dix predicats)
ne bouge pas. Ce qui change, c'est ce qu'il en fait :

- **Avec FTB Quests** (le profil), le carnet se tait. Il ACCORDE un succes
  cache par etape -- `emeraldweapons:carnet/<cle>`, dix fichiers sans
  affichage, au critere impossible -- des que l'etape est vraie, dans
  n'importe quel ordre. Le livre porte une tache « succes » par quete, et
  c'est lui qui affiche, ordonne, coche et paie. `/arcencium quete` ouvre le
  livre.
- **Sans FTB Quests** (le dev leger), le chat et la ligne d'ecran du §62
  restent, et les succes s'accordent aussi.

Pas de tache KubeJS, pas de tache « objet » : une tache « succes » tient
dans un champ, et l'on garde le OU de l'etape 1 (un brut, ou un lingot, ou
quatre eclats) que le livre ne sait pas dire.

### B. Le chapitre, et le livre taille

`tools/quests_book.py` ecrit le chapitre « Mode Arcencium » (dix quetes en
chaine, icones du mode, memes recompenses qu'au §62, recettes en lettres dans
la description de la quatrieme ; plus une quete a part, « Les gemmes
d'Apotheose », a cocher a la lecture) dans `modpack/config/ftbquests/quests/`
puis l'installe : `--dev` dans `run/config` pour le banc, sans option dans le
profil. Le texte est en ligne ET dans les tables `lang/fr_fr.snbt` et
`en_us.snbt`, aux identifiants derives de la clef (le meme a chaque
generation, pour que la progression sauvegardee s'y rattache).

Dans le profil, l'outil ne garde que quatre chapitres : le notre,
**Artefacts**, **Reliques** et **Enchantement d'Apotheose** ; les
cinquante-cinq autres partent, les groupes vides avec, et l'icone du livre
devient le lingot. Le chapitre des gemmes d'Apotheose que le joueur croyait
la n'existe pas dans ce livre : les tables de langue en gardent les titres,
aucun fichier de chapitre ne les porte. D'ou la quete a part, qui dit ou sont
les trois tables dans l'atelier.

Avant de tailler, le livre entier va dans `dist/ftbquests_atm10_<date>.zip`,
et le profil « All the Mods 10 - CUSTOM » le garde intact. L'outil refuse
d'ecrire quand un java tourne sur l'instance, comme `deploy_jar.py`. (Les
quetes d'ATM10 sont « tous droits reserves » : rien n'en est redistribue, le
profil est prive.)

### C. Au banc, et deux pieges de FTB Quests

`verify_book.sh` : le jeu leger avec les trois jars FTB (Library, Teams,
Quests) et Architectury, la meme sequence de dons que le banc du §62, puis
`/ftbquests open_book`, une capture, et une fermeture propre pour que la
progression d'equipe s'ecrive (`saves/test/ftbquests/<uuid>.snbt`).

Trois lancements :

1. **Quatre quetes sur dix changeaient d'identifiant au chargement.** Les
   identifiants FTB sont des `long` SIGNES ecrits en hexa : un identifiant
   qui commence par 8 a F ne se lit pas, et le livre lui en attribue un autre
   -- la quete perd ses dependances et sa progression, et la table de langue
   ne la retrouve plus. Le banc l'a vu net : chaque identifiant a bit haut a
   ete reattribue, aucun autre. `ident()` masque desormais le bit haut.
2. **La table de langue ne se lisait plus** (« Expected ':', got '"' »). FTB
   reecrit les tables a sa facon, les listes sur plusieurs lignes ; en
   retirant nos anciennes entrees ligne par ligne, on laissait des lignes
   orphelines. Le retrait suit maintenant les crochets.
3. **Neuf quetes sur neuf atteignables cochees** dans le livre, dans l'ordre
   des dons, zero ligne de Carnet dans le chat, tables de langue chargees
   sans erreur. La dixieme demande une ancre tenue ; la quete des gemmes se
   coche a la main.

Dans le profil : 55 chapitres retires, 4 gardes (le notre compris), sauvegarde
`dist/ftbquests_atm10_20260912.zip`. Le manuel dit ou trouver le livre
(le bouton dans l'inventaire : la touche « Open Quests » n'est pas liee dans
les options du joueur).

## 65. La mort, les runes chanceuses, les Eclats doubles, et le Sac d'Arcencium *(12 sept. 2026)*

Apres la partie du 12 septembre (deuxieme sanctuaire presque pris, puis une
mort a trente minutes de la fin) : « c'est vraiment tres punitif de mourir ;
impossible d'avoir des runes de rarete max en debut de jeu ; tres difficile
de monter la rarete ; je passe une grande partie de mon temps a faire le tri
dans mon inventaire ; je n'ai pas de four en deplacement ». Quatre decisions
du joueur, apres proposition chiffree.

### A. La mort : rien ne change

« Les joueurs devront s'adapter en craftant des waystones. » Corail Tombstone
garde deja les objets dans une tombe ; le cout est le trajet, et Waystones
est dans le pack. On n'y touche pas.

### B. Le coup de chance des runes

Les deux plafonds -- la phase (3, 5, puis 8) et la bete -- restent la loi.
Une rune tombee sur quarante y echappe et tire son rang A EGALITE de 1 a 8,
comme demande (`RuneDrops.lucky`). Un zombie du premier quart d'heure peut
laisser un rang 8 : une rune sur trois cent vingt. Sur les cent seize runes
d'une partie : trois coups de chance, un rang 7 ou plus dans deux parties
sur trois, un rang 8 dans une sur trois.

### C. Les Eclats du Destin doubles

Le compte : chaque Eclat est un tirage ; rang 2 ou plus a 20 %, rang 4 a
4 %, rang 7 a 0,25 %. Monter cinq pieces au rang 4 demande deux cents Eclats,
une partie en donnait cent au taux du §62. Les des ne bougent pas, la
matiere double :

| source | avant | apres |
| --- | --- | --- |
| chaque coffre de sanctuaire | 1 a 3, une fois sur deux | + 6 garantis |
| chaque Proie de Battue | rien | 8 |
| la premiere defense du village | 6 | 12 |
| les monstres | 1 sur 6 | 1 sur 6 |

Soit environ deux cent cinquante par partie tenue jusqu'au bout.

### D. Le Sac d'Arcencium, et les poches que les stations lisent

« Notre propre inventaire, qui contiendrait uniquement nos objets, et que
notre forge reconnaitrait sans que j'aie besoin de transvaser. » Le pack a
Sophisticated Backpacks, qui sait tout cela. Plutot qu'une interface a
ecrire, un sac PREREMPLI (`game/ArcenciumBackpack`), donne avec le kit de
depart et porte dans le dos (case Curios) :

| case | amelioration | reglage |
| --- | --- | --- |
| 0 | ramassage avance | par mod : le notre, Apotheosis, Artefacts, Reliques |
| 1 | ramassage avance | par objet : fer, or, diamant, emeraude, charbon, minerais bruts, fleches, et les dechets |
| 2 | aimant avance | meme filtre par mod, et l'experience |
| 3 | destruction avancee | chair putrefiee, oeil d'araignee, os, ficelle, pomme de terre empoisonnee |
| 4 | cuisson automatique | brut d'Arcencium, fer, or, cuivre bruts -- le four portable |
| 5 | alimentation | le sac nourrit |
| 6 | piles agrandies | |

Et `item/Stash`, les poches du joueur : l'inventaire, puis tout objet porte
qui expose un conteneur (capacite ItemHandler -- le sac la fournit), dans
l'inventaire ou dans une case Curios. La Forge (Pierre et metal, et le
metal rendu), l'Autel (plumes), le Carnet (ce qu'on possede, ce qu'on porte)
et les cadeaux passent tous par la. L'Etabli a sertir garde ses cases : on y
POSE les Eclats et la rune, c'est la mise. Les trophees sont coupes a la
source (`trophymanager-server.toml`, dropFromMobs = false).

Trois pieges de l'API du sac, lus au banc puis dans le bytecode :

1. **Un sac neuf n'a pas d'identite.** Tant que la pile ne porte pas d'UUID
   de contenu, `getUpgradeHandler()` rend un conteneur factice a zero case
   (« Slot 0 not in valid range - [0,0) »). `setContentsUuid` d'abord.
2. Le nombre de cases s'ecrit sur la pile a la premiere ouverture ;
   `setSlotNumbers` le fait a la main.
3. **Les teintes sont en ARGB** (15 sept., « notre sac a dos est mal
   texture ») : `ModItemColors` rend la couleur stockee telle quelle, les
   couleurs par defaut du sac valent 0xFF......, et ItemRenderer 1.21.1 lit
   l'alpha. Nos 0x2F8F5A et 0x9CE8FF sans alpha rendaient la toile
   transparente : il ne restait que les attaches grises. Teintes posees en
   0xFF2F8F5A / 0xFF9CE8FF ; le nom garde du RVB (TextColor s'ecrit en
   #RRGGBB). Un sac deja donne garde ses anciennes couleurs : `/arcencium sac`
   en redonne un.

`verify_sac.sh` : sac donne par `/arcencium sac`, « dans le dos » ; six
piles jetees aux pieds ; dix secondes plus tard, Eclats 5, Pierres 2, fer 8
dans les poches, chair putrefiee 0 (ramassee puis detruite), brut 0 (deja
en cuisson) ; `/arcencium sac payer` sur l'epee en main : Pierre 2 -> 1,
fer 8 -> 4, pris DANS le sac -- la barre d'objets ne portait que le charbon
et l'epee ; quarante secondes plus tard, quatre lingots d'Arcencium cuits.

## 66. Idees pour plus tard : le Defi plus dur, les vendeurs de Haven, le mode libre masque *(dictees le 13 sept. 2026, notees le 16)*

Notees ici a la demande du joueur, une fois le premier chantier des armes de
Haven livre, et PAS A IMPLEMENTER pour l'instant : rien de ce qui suit n'est
commence.

### A. Le nouveau Defi

- Volontairement plus difficile : on ne le finit pas du premier coup.
- La defaite ramene tout le monde dans la ville de Haven, SANS rien perdre :
  tout l'inventaire (pas seulement l'equipement), les runes gravees, les
  ameliorations, la rarete, le niveau de Specialisation et le niveau Heros.
- Chaque nouvelle tentative se joue dans un MONDE NEUF, jamais dans le meme ;
  on repart du village de depart, qui ne change pas.
- Dans le Defi, jamais les armes de Jak ni ses pouvoirs : ils restent dans
  Haven (le confinement de MorphGunKeeper, deja en place).
- Les ameliorations deviennent plus dures : baisser les chances de reussite
  des ameliorations d'arme, des runes et de la Specialisation -- aujourd'hui
  chaque grade passe trop facilement. Cela va avec le Defi plus dur et avec
  les objets vendus qui garantissent une reussite.

### B. Les vendeurs de Haven

- Des PNJ vendeurs DANS LA VILLE seulement, jamais au village du Defi. A
  l'arrivee apres une defaite, un message annonce qu'ils sont apparus.
- Ils vendent des objets speciaux : par exemple un objet qui garantit la
  reussite de la prochaine amelioration d'arme, de la prochaine montee de
  rarete ou de la prochaine Specialisation. D'autres idees d'objets a trouver.
- On paie en QUETES, pas en monnaie -- c'est ce qui donne une vraie utilite a
  la ville : tuer certains monstres, survivre une minute dans la ville pendant
  un evenement difficile, des epreuves de conduite (passer en voiture dans des
  cercles apparus sur la carte, en temps limite). La quete remplie, on va
  chercher l'objet chez le vendeur.

### C. Le mode libre masque

En meme temps que la refonte du Defi, pas avant : la vitre bleue de la borne
s'eteint et ne repond plus (message « bientot »), la rouge seule vote le
Defi. Il faudra pouvoir la rallumer facilement.

### D. A concevoir le moment venu

Le lien avec la Specialisation, qui se garde deja d'une partie a l'autre
(SpecializationStore), et la facon de transporter inventaire, runes, rarete
et niveaux vers un monde neuf : un fichier par joueur cote serveur, sans
doute, sur le modele de specialization.json.

## 67. Des rues pleines partout, et ce que le joueur a decide le 16 sept. *(16 sept. 2026)*

### A. « Quand je me deplace en voiture un peu plus loin dans la ville, les rues sont vides »

Le reglage du 15 septembre peuplait une BULLE autour du joueur : apparitions
de 16 a 40 blocs, retrait a 72. A pied, ca passe ; a 40 m/s, on traverse la
bulle en une seconde et l'on arrive toujours dans des rues vides. La bulle
n'a jamais ete un bon modele pour une ville qu'on traverse en volant.

**La population est maintenant celle de toute la ville** (`HavenInvasion`,
refonte du 16 sept.) :

- chaque tuile au sol de la carte d'invasion -- un troncon du monde -- a un
  QUOTA tire de sa surface praticable : une cellule sur 150 pour les monstres,
  sur 180 pour les habitants, arrondi par un hasard fixe de la tuile (sinon
  les rues etroites restaient toutes vides). Ville entiere : ~1 200 monstres
  ou ~1 000 habitants ; autour d'un joueur a dix troncons de vue : 128 monstres
  au sol mesures, une centaine d'habitants ;
- chaque seconde, les troncons CHARGES (blocs et entites) sous leur quota sont
  completes, les plus loin des joueurs d'abord (ils viennent d'apparaitre au
  bord de la vue), 64 apparitions par seconde au plus, a plus de 16 blocs de
  tout joueur et hors de sa vue a moins de 24 ;
- chaque entite compte pour le troncon ou elle est NEE (`homeOf`, donnees
  persistantes), pas pour celui ou elle se tient : au premier essai, les
  monstres qui convergeaient sur les cobayes vidaient leurs troncons, que la
  ville remplissait a nouveau sans fin (188 troncons vides et 16 monstres de
  trop sur un seul apres 30 s de combat) ;
- les entites sont PERSISTANTES (`setPersistenceRequired`) : le jeu ne les
  retire ni au loin ni au repos, et `Mob.checkDespawn` remet alors leur
  noActionTime a zero (elles flanent au soleil fige sans notre balayage). Loin
  des joueurs, leurs troncons se dechargent avec elles ; elles gelent, et sont
  la ou on les a laissees quand on revient ;
- un monstre ou un habitant qui se recharge n'est accepte que s'il est de la
  ville d'aujourd'hui (`welcome` : ville ouverte, generation courante,
  espece du mode). La GENERATION (`HavenInvasionState`) change a chaque
  retrait general (fermeture, pose) : ce qui dormait dans un troncon
  decharge ne revient jamais -- sans elle, les monstres d'un banc d'essai
  precedent seraient revenus dans la rue du banc des vehicules ;
- garde-fous : 600 monstres et 480 habitants charges, quelle que soit la
  distance de vue ; sans aucun joueur dans la ville, rien n'apparait ; les
  phantoms restent par joueur (4).

Le banc (`invasion`, 43 OK) charge cinq zones de 13 x 13 troncons -- bien plus
qu'un joueur n'en voit : 522 monstres sur 343 troncons a quota (98 %, aucun en
exces, 7 vides), 445 habitants (98 %), 6 apparitions pres des joueurs toutes
hors de vue, 316 monstres qui tiquent tous deplaces sauf 5 (207 geles dans des
troncons charges sans tique, comme au-dela de la distance de simulation en
jeu), rechargement accepte ou refuse selon generation et mode. Tique : 6,8 ms
au repos et 16,0 ms en combat a 541 monstres, 16,8 ms a 445 habitants, sur une
reference de 3,8 ms. Deux lecons de banc : ne juger que les entites dont le
troncon tique ; compter par naissance, jamais par position.

### B. Deux correctifs du meme jour

- La reconstruction du decor attendait cinq secondes qu'un joueur sorte du
  trou, puis reposait le bloc quand meme : mure. Une case occupee -- joueur,
  monstre, habitant, voiture et ses parties -- attend maintenant qu'elle se
  libere, sans limite (`HavenDestruction.occupied`).
- En difficulte Paisible, le jeu retire tout monstre et l'invasion ne peut pas
  avoir lieu ; seul le journal le disait. Le joueur en est prevenu a
  l'arrivee et au bouton (`warnPeacefulDifficulty`).

### C. Ce que le joueur a decide

- Ordre des chantiers : rues pleines (fait), puis le TRAFIC VOLANT en ville
  paisible, puis les huit ameliorations du Morph Gun.
- **Les armes par quetes** (a faire avec le jalon B) : au depart, SEULE l'arme
  rouge (Scatter Gun) ; des PNJ de Haven donnent des quetes dont les
  recompenses sont les armes suivantes ET des bonus utilisables dans le Defi.
  « Un reel interet a rester dans la ville, deux gameplays differents. »
  Rejoint les vendeurs payes en quetes du §66.

### D. Le trafic de Jak 3, lu dans les sources (etude du 16 sept.)

Les voitures civiles suivent un GRAPHE ORIENTE (`nav-graph`, pas un nav-mesh
ni un chemin), enfoui dans le bsp-header du niveau (champ `city-level-info`),
que le decompilateur n'exporte pas. `tools/jak_navgraph.py` le lit octet a
octet dans `raw_obj/ctyport-vis.go` (offsets verifies contre les types de
`nav-graph-h.gc` et `traffic-engine-h.gc`) : graphe 112, 118 noeuds et 128
branches vehicule (a sens unique, 15 m/s presque partout, 4 m de large, rayon
de virage 8 m, 11 carrefours), 311 segments de voie (7 160 m), 1 sortie vers
le quartier industriel. Le trafic PNJ ne roule QUE sur la voie haute, a
l'altitude de `*traffic-height-map*` (17,5 m = cellule 75 sur tout le port,
quelques bosses), avec un pilote `citizen-norm-rider` au siege 0 et des
sieges passagers vides. Conduite : consigne de vitesse proportionnelle (gain
2/s) avec 0,4 s d'anticipation, arcs de virage aux noeuds, freinage derriere
le vehicule de devant (collision predite a 2 s dans un cone de 45 degres),
repulsion laterale, cap lisse par la vitesse ; le jeu ne tient que ~6
vehicules civils a la fois (a verifier), apparus a 12 m + hasard x 180 m les
uns des autres. Rendu de controle : `build/jak/traffic/ctyport_navgraph.png`,
verifie : les voies suivent les rues, les deux bras, le pont et le bras central.

## 68. Le trafic volant de la ville paisible *(16 sept. 2026)*

« La ville se remplit de villageois des differentes regions qui marchent,
certains volent en voiture volante. » Fait : en mode paisible, les voitures et
les motos civiles de Jak 3 circulent sur la voie haute, un habitant au volant.

### A. Les voies : le graphe du jeu, extrait a la main

Le decompilateur d'OpenGOAL n'exporte pas le `nav-graph` (voir §67 D).
`tools/jak_navgraph.py` le lit dans `raw_obj/ctyport-vis.go` et ecrit
`data/emeraldweapons/jak/haven_traffic.json` : 118 noeuds et 128 branches
vehicule, en cellules du volume, avec pour chaque noeud l'altitude de la voie
d'apres `*traffic-height-map*` (75,0 presque partout, quelques bosses jusqu'a
86), son cap et son rayon de virage (8 m partout), et pour chaque branche sa
vitesse (15 m/s, 10 sur cinq d'entre elles), sa largeur (4 m) et son nombre
maximal d'usagers. Une seule sortie du quartier, au bout du bras est (branche
47, vers le quartier industriel) : on s'y eloigne de 30 blocs et l'on
disparait. Rendu de controle par-dessus la vue de dessus du volume, verifie :
les voies suivent les rues, les deux bras, le pont entre les tours et le bras
central. Un seul segment sur 311 frole des blocs du volume (un toit a un bloc
sous l'origine, bout du bras est), sans consequence.

### B. Le pilote : la conduite IA de Jak 3, portee et simplifiee (`TrafficDriver`)

Cote serveur, a chaque tique, a la place de la physique de vol :

- le point vise est 0,4 s devant sur la voie (hvehicle-util.gc:185), et
  deborde sur la branche suivante, choisie d'avance au hasard parmi celles qui
  partent du noeud d'arrivee, sans depasser leur nombre d'usagers
  (vehicle-control.gc:181-219) ;
- la vitesse suit la consigne au gain 2/s (a = 2 (v visee - v),
  hvehicle-util.gc:213) : la vitesse de la branche plus l'ecart propre du
  vehicule (car-a/b +0..3 m/s, car-c -2..0, motos +0..4), bornee au bout de
  la branche par la vitesse de virage sqrt(rayon x 12 m/s2), elargie jusqu'au
  double pour un virage doux, sans borne sous 10 degres, appliquee des la
  distance de freinage (vehicle-control.gc:98-131, hvehicle-util.gc:49-55) ;
- le vehicule de devant : s'il passe a moins de 4,5 blocs de notre axe et
  qu'une collision est predite dans les 2 s, on ne va pas plus vite que lui
  (hvehicle-util.gc:131-145). Un premier critere « a moins de 10 blocs dans un
  cone de 45 degres » attrapait les voitures de la voie d'en face (a 6,9 blocs
  au plus pres, 24 en mediane) ;
- l'altitude suit la voie entre les deux noeuds : a_y = 8 (h - y) - v_y
  (hvehicle.gc:623-624), l'origine du vehicule sur la carte de hauteur comme
  dans le jeu (hvehicle.gc:66-78) ;
- le deplacement est cinematique mais passe par `VehiclePhysics.move`, donc par
  les collisions de la ville et des autres vehicules : contre un obstacle (une
  voiture de joueur garee sur la voie), la vitesse bloquee tombe a zero et le
  vehicule repart quand la voie se libere ; le cap suit la vitesse, lisse a
  0,6 x v(m/s) par seconde (hvehicle.gc:639-646).

### C. La population des voies (`HavenTraffic`)

Comme celle des rues : chaque branche a un quota tire de sa longueur (un
vehicule tous les 80 blocs, arrondi par un hasard fixe ; Jak 3 : 12 m + hasard
x 180 m, ~100 m en moyenne, mais six vehicules civils en tout pour la ville),
et les branches dont le depart est charge sont completees, les plus loin des
joueurs d'abord, quatre apparitions par seconde, 60 vehicules charges au plus.
Un vehicule nait sur sa voie a plus de 64 blocs de tout joueur, hors de sa vue
a moins de 96 (les voies sont en plein ciel : a 160, presque tout se voyait et
rien n'apparaissait), a plus de 24 blocs d'un autre, dans l'air libre, DANS UN
TRONCON QUI TIQUE, lance a la vitesse de la branche. Modele au hasard parmi les
six civils (comme le jeu). Le pilote est un habitant d'une des sept regions,
sans metier, sans intelligence (setNoAi), invulnerable, assis a la place 0 ;
il ne compte pas pour la population des rues.

UN VEHICULE GELE EST RETIRE. Au bord de la zone qui tique (la distance de
simulation, en jeu), une entite s'arrete net ; sur une voie, les suivants
freinent derriere elle et s'entassent : le banc a montre quatre vehicules a
12 blocs d'intervalle, tous a l'arret, derriere un cinquieme gele. Jak 3 fait
disparaitre ses voitures au-dela de 247 m de la camera ; ici, celui qui entre
dans un troncon sans tique disparait a la seconde suivante et renait plus
loin.

Persistants et de la ville d'aujourd'hui comme les habitants (etiquettes,
generation, `HavenInvasion.welcome` traite un vehicule du trafic comme un
habitant : PAISIBLE seulement) ; le pilote, sauvegarde DANS son vehicule,
porte les memes etiquettes. Retires au retour de l'invasion, a la fermeture, a
une pose, au depart, hors de la grille. On ne monte pas dedans (Jak 3 les
detourne ; pas ici, pas pour l'instant) ; on s'y cogne, et ils freinent
derriere une voiture de joueur qui prend leur voie. Indestructibles comme tous
les vehicules ; les faire exploser sous le Morph Gun est une idee pour plus
tard.

### D. Le banc

Trois zones de voies loin des joueurs simules s'ajoutent au banc de l'invasion
(bras ouest, bras est, pont) : le trafic n'apparait qu'a 64 blocs et hors de
vue a moins de 96, et les cinq zones des ancres n'ont presque aucune voie qui
convienne. Verifie : vehicules sur leur branche (ecart lateral maximal ~1
bloc) et a l'altitude de la voie (0,4 bloc au plus), avec pilote, distance
parcourue par vehicule pendant sa vie (les zones du banc ne tiquent que sur
80 blocs : un vehicule les traverse en cinq secondes), vitesse de croisiere,
acceptes au rechargement en paisible, tous retires au retour de l'invasion.
Deux lecons de banc : un vehicule qui « a une vitesse » mais ne bouge pas est
un vehicule gele ; et une file de vehicules a l'arret a toujours une tete.

Mesure du 16 sept. (banc invasion, 47 OK) : 14 vehicules pour un quota de 38
sur 48 branches chargees (les zones du banc ne tiquent que sur 80 blocs, un
vehicule les traverse en cinq secondes ; 76 vehicules observes en 20 s), tous
sur leur branche (0,9 bloc d'ecart au plus) et a l'altitude de la voie (0,9),
tous avec pilote ; 8 sur 8 suivis deux secondes ont parcouru plus de 10 blocs,
14 sur 14 entre 5 et 22 m/s ; tique 16,0 ms a 522 habitants et 14 vehicules,
sur une reference de 4,7 ms. En jeu, autour d'un joueur, la zone qui tique
fait 300 blocs de cote et les voies s'y remplissent a leur quota.

## 69. La voie haute passe au-dessus du pont entre les tours *(19 sept. 2026)*

**Le retour du joueur** : « la hauteur max n'est pas assez haute vers les ponts
entre les deux tours dans la ville, il faudrait adapter la hauteur max seulement
quand ce n'est pas assez haut ».

**La cause.** La voie haute du joueur etait PLATE : cellule 75,0 partout
(`VehiclePhysics.HAVEN_TRAFFIC_CELL`), parce que la carte de trafic de Jak 3 vaut
17,5 m « presque partout » sur le port. Presque : le tablier du pont entre les
deux tours monte en arc de la cellule 66 aux cellules 74 et 75 (dessus en 76,0),
sur 28 blocs de large. Une voiture pilotee en voie haute a ses propulseurs en
75,0 et le dessous de ses boites vers 73 : elle heurtait le tablier DE COTE. Les
sondes ne regardent que vers le bas, rien ne la faisait monter.

**Ce que fait le jeu.** `*traffic-height-map*` a une BOSSE a cet endroit : +10 m
au-dessus du pont (cellule 85), sur une emprise d'environ 170 x 100 blocs, en
pente douce (0,29 au plus). Et le jeu relit cette carte a chaque image pour la
voiture du joueur comme pour le trafic (`hvehicle.gc:726-728` ; `:619` pour le
trafic) : le niveau de vol n'est pas une constante. Le cable tendu entre les
tours passe a la cellule 106, vingt blocs au-dessus de la bosse.

**« Seulement quand ce n'est pas assez haut ».** La carte du jeu a cinq bosses
sur le port, et des creux de 1 a 4 blocs (bras du nord, bras de l'est). L'outil
mesure ce que chaque bosse DEGAGE dans notre volume : les colonnes ou un bloc
plein coupe la bande d'une voiture a plat (un bloc sous l'origine, trois
au-dessus) et ne la coupe plus a la hauteur de la carte.

| Bosse | Hauteur | Colonnes degagees | Voie du joueur |
|---|---|---|---|
| pont entre les tours | +10 | **1 728** | gardee |
| carrefour du bras est | +6 | 6 | trafic seulement |
| bout de la jetee ouest | +7 | 5 | trafic seulement |
| bout de la jetee est | +7 | 5 | trafic seulement |
| carrefour du bras ouest | +8 | 1 | trafic seulement |

Les quatre dernieres ne degagent que des cretes de mur : dans notre ville elles
ne servent a rien, et la voiture du joueur y serait montee sans raison visible.
Une bosse est gardee pour le joueur des 50 colonnes degagees (`USEFUL_BUMP`).
Ailleurs sur le port, la voie plate ne percute rien que la carte du jeu evite
(rendu `build/jak/traffic/voie_haute.png`).

**Le changement.**
- `tools/jak_navgraph.py --mod` ecrit aussi `haven_lane_map.json` : la carte
  decoupee sur l'emprise du port (55 x 33 points, pas de 24 blocs), en cellules,
  en deux grilles -- `rise`, la carte du jeu, et `player_rise`, les bosses
  gardees pour le joueur. L'outil refuse une decoupe dont le tour n'est pas nul :
  hors de la decoupe les coordonnees sont bornees, la voie reste plate au large.
- `haven/traffic/HavenLaneMap` la lit DANS LE JAR, des deux cotes : c'est le
  client du conducteur qui simule sa voiture, il lui faut le meme plancher qu'au
  serveur (le gestionnaire de ressources du serveur ne suffit pas). Bilineaire,
  comme `get-height-at-point`. Sans fichier, voie plate et une erreur au journal.
- `VehiclePhysics.trafficY` = base 75,0 + `HavenLaneMap.playerRise`, a l'aplomb
  de la voiture. La fin de montee et la bascule se jugent a cette altitude.
- Le trafic des habitants suit la carte entiere, creux compris
  (`HavenTraffic.laneY`), au lieu d'une droite entre les altitudes de ses deux
  noeuds : c'est a la carte que l'outil avait verifie les voies contre le volume.

**Mesures.** Banc hors jeu (`simu_voie.py` du scratchpad : la loi verticale du
mod le long de la carte, a 2 blocs par tick) : la voiture traine au plus 1,5
bloc sous la carte dans les pentes et passe au moins 4,7 blocs au-dessus du
tablier sur toutes les approches (nord, sud, le long du pont, en diagonale ;
cara, carc, moto). En jeu (banc vehicules, `planBridge`, trois traversees a
x 620, gaz a fond) : montee finie au tick 16 ; jamais sous 2,000 blocs par tick ;
aucune boite dans un bloc ; 5,01 a 5,30 blocs entre les boites et le tablier ;
propulseurs jusqu'en cellule 85,7 ; passe le pont, retour a la cellule 75,000.
Hors du pont, la voie du joueur vaut 75,0 la ou le trafic monte de 8 (controle).
Les six bancs : vehicules 129, invasion 47 (trafic a 0,3 bloc de la carte), haven 11,
salles 26, vote 36, armes 122, aucun KO.
Coupe du pont, avant et apres : `rendu_pont.py` du scratchpad, montree au joueur.

**Ce que le joueur verra.** En voie haute, la voiture s'eleve toute seule a
l'approche du pont entre les tours et redescend apres, comme le trafic. Rien ne
change ailleurs.

## 70. Les huit armes ameliorees : ce que dit le source de Jak 3 *(etude du 19 sept. 2026)*

Reference du jalon B du Morph Gun. Lu dans `goal_src/jak3/engine/target/gun/`
(`gun-red-shot.gc`, `gun-yellow-shot.gc`, `gun-blue-shot.gc`, `gun-dark-shot.gc`,
`gun-util.gc`) et `engine/target/target-gun.gc`. Conversions : 4096 unites = 1 m
= 1 bloc ; (seconds 1) = 300 tiques GOAL = 20 tiques du jeu ; vitesse en blocs
par tique = m/s / 20. Tout est LU dans le code, sauf mention « deduit ».

### 70.1 Le socle commun

- **Table maitresse** `target-gun-type-set!` (`target-gun.gc:633-897`) : gachette,
  delai, portee par arme. Rouge 1 et 3 : appui, 330 tiques GOAL (1,1 s), 180 avec
  le secret. Rouge 2 : maintien, 240 (0,8 s). Jaune 1 et 2 : appui, 96 (0,32 s).
  Jaune 3 : appui, delai 0. Bleu 1, 2, 3 : canon tournant (delai 120 -> 30 selon
  la rotation), mais `target-gun-check` force le delai de bleu 2 a 0
  (`:3353-3361`) : faisceau continu. Sombre 1, 2, 3 : maintien, 255 (0,85 s).
- **Le cout se paie de deux facons** : `ammo-required` n'est qu'un SEUIL ; le
  debit a lieu dans `target-gun-fire` pour une liste fermee (`:2899-2916` : les
  quatre armes de base, rouge 3, jaune 2, sombre 2, sombre 3). Rouge 2, jaune 3,
  bleu 2 et bleu 3 se debitent eux-memes, par paliers ou par seconde : il faut un
  ACCUMULATEUR FRACTIONNAIRE cote serveur (MorphGunData compte en entiers).
- **Plafonds** (`fact-h.gc:169-172`, `game-info.gc:72-146`) : jaune 100, rouge 50,
  bleu 100, sombre 5 ; chaque amelioration de capacite ajoute la moitie de la base
  (la base entiere pour le sombre) : 200 / 100 / 200 / 15 avec les deux, ce que
  `GunForm.Family.capacity` porte deja.
- **Changement d'arme** (`target-gun-marking-menu`, `:1324-1574`) : nouvel appui
  sur la meme direction = arme possedee suivante, en boucle -- `GunForm.select`
  le fait deja. REFUSE pendant une charge (`charge-active?`) : Peace Maker ET
  Wave Concussor.
- **Delais propres** (`gun-util.gc:1121-1141`, `target-gun-can-fire-dark?`) :
  2 s entre deux Mass Inverter, 9 s entre deux Super Nova, en plus du delai de
  gachette : un tableau de dernier tir par forme et par joueur.
- **Une cible ne prend pas deux fois le meme tir** : le jeu s'appuie sur ses
  `attack-id`. Wave Concussor (liste de 64 cibles deja frappees), Beam Reflexor
  (6 ignores pendant 0,15 s), Arc Wielder (id renouvele toutes les 0,4 s). Chez
  nous `GunImpacts.hurt` remet l'invulnerabilite a zero : l'anti-doublon doit
  vivre dans le tir.

### 70.2 Les huit armes

| Arme | Gachette et cadence | Degats | Cout | Portee et effet |
|---|---|---|---|---|
| **Wave Concussor** (rouge 2) | maintien = charge 0,1 a 1 s, tir au RELACHEMENT ; 16 tiques entre deux charges | max(1 ; 5 x intensite) : 5 au centre a pleine charge, 1 au bord | 1 a 5 rouges, par paliers de charge (0,1 / 0,25 / 0,5 / 0,75 / 1 s) | onde au sol autour du tireur, rayon final 3 a 18 blocs selon la charge, etendue en 14 tiques ; une touche par cible ; poussee radiale ; a moins de 6 blocs touche toujours, au-dela ligne de vue |
| **Plasmite RPG** (rouge 3) | appui ; 22 tiques (12 avec le secret) | 12 dans 20 blocs ; 2 au contact | 10 rouges (8) | grenade a 3,25 blocs/tique, toujours lancee vers le haut (y >= 0,3), gravite 45 m/s2 (0,1125 bloc/tique2), rebonds x0,6, vie 3 s ; visee balistique automatique (cible dans 35 blocs, cone 45 degres, denivele < 7) ; meche de proximite : 13,3 blocs, 0,5 s au plus, immediate a 2 blocs |
| **Beam Reflexor** (jaune 2) | appui ; 6,4 tiques, comme le Blaster | 1,5 (2 avec le secret), puis 1 des la 2e touche | 1 jaune, +1 au 2e et au 3e ennemi | tir a 10 blocs/tique, 6,67 apres un rebond ; rebonds ILLIMITES sur le decor (le y reflechi plafonne a 0,2 : jamais vers le ciel), 4 ennemis au plus (7) ; apres un rebond, 75 % de chances de se reviser vers un ennemi (sphere de 100 blocs centree 50 devant) ; vie 3 s (5) |
| **Gyro Burster** (jaune 3) | appui = lance la soucoupe ; 2e appui = l'active sur place ; une seule a la fois | 2 par tir | seuil 10, puis 50 jaunes draines sur la rafale (12,5 par seconde) | soucoupe lancee a 5 blocs/tique vers le haut (31 degres), freinee a 0,5 en 2 tiques, rebondit sur les murs ; tire apres 1 s : 2 tirs par tique pendant 4 s (6 avec le secret), cibles a 35 blocs tirees au sort (ennemi x28, a l'ecran +2), tirs perdus vers le bas faute de cible ; puis tombe et s'eteint |
| **Arc Wielder** (bleu 2) | canon tournant, faisceau CONTINU tant que la gachette est tenue | 2,5 par cible et par 0,4 s (6,25 par seconde) | 1 bleu a l'amorce, puis 7,5 par seconde | corde de 12 noeuds espaces de 6 blocs (66 au plus) ; chaque noeud s'accroche a l'ennemi le plus proche dans 4 blocs et dans un cone de 53 degres, un ennemi par chaine ; le premier mur coupe l'arc |
| **Needle Lazer** (bleu 3) | canon tournant (8 -> 2 tiques), TROIS aiguilles par salve | 1 par aiguille | 2 bleus par salve (1,5) | cible tiree au sort dans 40 blocs (ennemi x28, proche +4, a l'ecran +2, jamais a plus de 30 degres au-dessus) ; l'aiguille part EXPRES de travers (15 degres du cote oppose, +-15 au hasard), vole libre 3 a 10 blocs, puis vire a 360 -> 720 degres/s (double apres 1 s) ; 1,5 a 5 blocs/tique selon l'alignement ; AUCUN rebond, vie 3 s |
| **Mass Inverter** (sombre 2) | maintien ; 2 s entre deux tirs | presque aucun degat direct : a la retombee, 2 x les degats pris en l'air + max(1 ; hauteur / 2) | 1 sombre | champ au sol ne sur le tireur, 0 -> 30 blocs en 1 s (1,5), tenu 6,75 s ; les ennemis levitent 7 a 9 s entre 1 et 3,5 blocs du sol, tournent, et se jettent les uns sur les autres (billard : un autre ennemi dans 25 blocs, cone 45 degres, ligne de vue) |
| **Super Nova** (sombre 3) | maintien ; 9 s entre deux tirs | 32 par cible | 10 sombres (8) | missile en quatre phases (0,4 bloc/tique 0,2 s ; 0,75 -> 2,5 en 0,4 s ; 2,5 -> 6,75 en 0,5 s avec un arc de 8,5 blocs ; ligne droite 4 s) ; plante dans un mur : deux bips puis detonation apres 1,4 s ; frappe 64 cibles dans 300 m, 0,3 s apres la detonation ; flash 2 s, flou 5 s, champignon |

Sons du jeu (pour choisir des equivalents Minecraft) : `red2-charge`,
`red2-shot` ; `red3-fire`, `red3-bounce`, `red3-blast` ; `yellow2-shot`,
`yellow2-ricco` ; `yellow3-shot`, `yellow3-fire`, `yellow3-zap` ;
`blue-gun2-loop`, `blue-gun2-spin` ; `blue-gun3-shot`, `blue-gun3-trace` ;
`grav-gun` ; `purple-3-shot`, `purple-3-trail`, `pg3nxplo`.

### 70.3 Ce que notre code porte deja, et ce qui manque

**Deja la** : `GunForm.select` (le cycle de la croix), les capacites,
`GunFire.tick` et `GunTriggerPayload` (serveur autoritaire), les gachettes
`PRESS` et `SPIN`, `GunImpacts` (degats, sondes, casse du decor, cibles autour),
`GunArcEntity` (segment de foudre), `GunBlasterShotEntity` (tir rectiligne
extrapole par le client), `GunPeaceBallEntity` (charge, lancer, explosion en
liste de cibles), `GunHud`, le repli a reserve vide.

**Manques communs**, a faire avant les armes : l'accumulateur fractionnaire
d'eco ; deux gachettes nouvelles, `CHARGE` (tir au relachement : le delai de
gachette perdue doit TIRER le Wave Concussor, pas l'annuler) et `CONTINUOUS` ;
le verrou de changement d'arme pendant la charge du Wave Concussor ; les delais
propres par forme ; l'anti-doublon par tir ; une POLYLIGNE dans
`GunTracePayload` (Arc Wielder, rebonds du Beam Reflexor).

**Par arme** : Wave Concussor = entite d'onde qui s'etend, intensite
decroissante, poussee, jauge de charge. Plasmite RPG = grenade a gravite et
rebonds, visee balistique, meche de proximite. Beam Reflexor = reflexion sur les
blocs, compteur d'ennemis, re-visee. Gyro Burster = entite tourelle complete,
tirage pondere, drain par seconde, 2e appui. Arc Wielder = corde a noeuds et
chainage. Needle Lazer = 3 projectiles, depart de travers, guidage (reprendre
`ArcenciumBowEvents.steerHoming`). Mass Inverter = champ, etat de levitation par
monstre, degats differes x2, billard. Super Nova = vol par phases, trois
impacts, frappe de zone -- a BORNER a la distance de simulation plutot qu'a
300 blocs --, flash et flou cote client.

**Points d'attention** : le Gyro Burster tire 40 fois par seconde (charge du
serveur et du reseau : plafonner les trainees visibles) ; le Mass Inverter n'a
de valeur que si le x2 differe est vraiment porte ; la Super Nova coute 10
sombres sur 15.

## 71. Jalon B, premiere moitie : les armes rouges et jaunes ameliorees, et le plan des quetes *(19 sept. 2026)*

### 71.1 Ce que le joueur a decide le 19 sept.

Ordre confirme : **les huit armes d'abord, les quetes ensuite** (« des quetes
plus tard avec des PNJ »). Tant que les quetes n'existent pas, tout ce qui est
code est DONNE A L'ARRIVEE pour etre essaye (`GunForm.ARRIVAL_MASK`) ; le jour
des quetes, on n'arrivera plus qu'avec le Scatter Gun.

**Le plan des PNJ, valide** -- quatre mentors, un par couleur d'eco, plus le
commandant :

| PNJ | Ou | Quetes | Armes gagnees |
|---|---|---|---|
| **Torn**, le commandant | comptoir du Hip Hog | accueil, patrouille des 12 points d'eco, puis CONTRATS REPETABLES (defense du port, tenir une minute) qui paient en bonus pour le Defi | -- |
| **Sig**, le chasseur | place du bras ouest | chasses : 25 monstres au Scatter Gun ; 3 brutes en armure | Wave Concussor, Plasmite RPG |
| **Tess**, l'armuriere | stand de tir | epreuves de tir : cibles chronometrees ; tirs a plus de 20 blocs ; phantoms en vol | Blaster, Beam Reflexor, Gyro Burster |
| **Keira**, la mecano | cour du bras central | courses aux anneaux : rase-sol, voie haute par-dessus le pont des tours, moto | Vulcan Fury, Arc Wielder, Needle Lazer |
| **Samos**, le sage | plate-forme de la tour ouest | recolte d'eco des quatre couleurs sans mourir ; tenir la plate-forme 60 s ; trois vagues et une elite | Peace Maker, Mass Inverter, Super Nova |

- PNJ : **les heros de Jak 3 sur un corps de villageois** (choix du joueur parmi
  trois : heros de Jak 3, habitants anonymes, attendre les vrais modeles 3D). Une
  entite a nous, que les zombies n'attaquent pas ; les vrais modeles pourront
  venir plus tard, rendus montres d'abord.
- **Bonus pour le Defi retenus** : sceaux de reussite garantie (amelioration,
  rarete, Specialisation -- l'idee du §66 B), provisions de depart (Pierres de
  Forge, lingots d'Arcencium, Eclats), rune garantie. **Refuse** : le « second
  souffle » (une resurrection gratuite).
- Une quete d'arme est unique et donne l'arme PLUS un bonus ; progression par
  joueur, gardee d'une partie a l'autre (modele : SpecializationStore) ; lignes
  independantes, armes de rang 3 apres six quetes faites ; dialogue par carte
  cliquable dans le chat (comme le choix du regime, §41), suivi de quete a l'ecran.

### 71.2 Les quatre armes, et les choix de portage

Chiffres : §70 et `GunSpec`. Ce qui n'allait pas de soi :

- **Deux chiffres pour le cout** : `cost` est le SEUIL du jeu (ammo-required),
  `debit` ce que le tir preleve aussitot. Le Wave Concussor (paliers de charge),
  le Beam Reflexor (un de plus au 2e et au 3e monstre) et le Gyro Burster (50 sur
  la rafale) prelevent le reste eux-memes, par entiers : les paliers du jeu
  tombent juste (0,625 par tique = 5/8), aucun accumulateur a virgule sur la pile.
- **La gachette CHARGE** (Wave Concussor). Un MAINTIEN dans le jeu, mais le tir
  part au relachement : la charge vit dans `GunFire.State`, paie ses paliers
  (`GunSpec.waveCost`), gele sa force a reserve vide. **Une gachette perdue vaut un
  relachement et TIRE** -- le delai de dix tiques qui annulait prudemment les
  autres armes aurait mange la charge payee. L'arme quitte la main : charge
  eteinte, eco rendu (la regle de la boule du Peace Maker). Verrou de changement
  d'arme etendu (`GunFire.isCharging`). Les tiques de gachette de la pile servent
  au HUD : la case rouge se remplit d'orange pendant la charge.
- **L'onde est une entite immobile** (`GunShockwaveEntity`) : un seul paquet, le
  client dessine l'anneau d'apres son age (`GunRenderers.Shockwave`, couronne et
  rideau en RenderType.lightning) et seme les braises. Boite de culling elargie au
  rayon final, sinon l'anneau disparait des que son centre sort de l'ecran. Elle
  court AU SOL (tranche de 4 blocs) et ne casse rien.
- **La grenade** (`GunGrenadeEntity`) reste sous le plafond de 3,9 blocs par tique
  des paquets : suivi vanilla, pas de calcul cote client. Visee balistique du jeu
  portee telle quelle (mesuree : y de 0,1344 pour une cible a 25 blocs). Ecart
  assume : le souffle CASSE le decor (48 blocs dans 3,5) -- le plan disait « sans
  casse », mais une roquette qui ne casse rien dans une ville ou le Blaster casse
  aurait detonne ; la ville se reconstruit en 10 a 15 s.
- **Le Beam Reflexor n'est PAS une entite** (`GunReflexor`) : dix blocs par tique
  et un chemin que seul le serveur connait (hasard de la re-visee). Il vit en
  memoire du serveur et envoie chaque tique SA LIGNE BRISEE
  (`GunTracePayload.REFLEXOR`). Garde-fou : il s'eteint au bord des troncons
  charges -- un rayon dans un troncon absent le ferait charger. Ecart : la
  re-visee exige une ligne de vue (le jeu non), pour ne pas mitrailler un mur.
- **La soucoupe** (`GunSaucerEntity`) tire des RAYONS, pas des projectiles :
  quarante entites par seconde et par soucoupe pour deux tiques de vol, non. Poids
  du tirage simplifies (devant le tireur x3) : les autres poids du jeu visent des
  especes absentes de Haven. Un mur pendant le lancer la renvoie (le jeu la fait
  exploser). Sous 10 eco jaunes, le jeu bascule sur le Blaster : on fait de meme.
- **Modeles** : `gun-grenade` et `gun-saucer` cuits par `tools/jak_gun.py` (liste
  SHOTS) dans l'atlas commun, qui garde sa taille (256 x 512).
- **Armes deja donnees** : une arme d'un lobby en cours recoit les formes neuves A
  LA CONNEXION (`MorphGunKeeper.upgrade`), pas dans le gardien, qui repasserait
  toutes les secondes sur une arme dont on a retire des formes expres.

### 71.3 Ce que les verifications ont appris

- Banc `armes` : 150 OK. Wave : paliers 99 puis 95, onde de 18 blocs, trois
  monstres frappes une fois (PV 3,2 / 12,3 / 16,3 a 5, 12 et 17,5 blocs), intacts
  hors tranche et derriere un mur, pousses (1,0 bloc par tique), gachette perdue
  qui tire (16 tiques, 4 eco), eco rendu. Plasmite : 90, y de 0,2873, second tir
  refuse, visee 0,1344, monstre vise tue, rebond. Reflexor : 199, rebond a 6,67,
  sol a 40 degres -> 0,236 au lieu de 0,64, quatre monstres et 197, reserve vide au
  2e. Gyro : 160 tirs, 50 eco, trois monstres tues, fin de vie, reserve de 20.
- **Un banc peut salir le monde** : un tir casse une pierre d'un mur d'essai,
  `HavenDestruction` la repose 10 a 15 s plus tard -- APRES le retrait du mur, et
  pour de bon. Le passage suivant trouvait deux pierres dans son ciel. `unslab`
  reconstruit d'abord, et `prepare` balaie les pierres d'un passage interrompu.
- **La planche a servi** (`tools/gun_particles.py --planche-b`) : les traits de la
  soucoupe etaient presque INVISIBLES (points de 0,1 tous les 0,75 bloc) et celui
  du Reflexor trop fin ; grossis (0,16 tous les 0,5 bloc ; 0,22) avant tout essai
  en jeu. Les chiffres du banc ne pouvaient pas le dire.

Les six bancs apres ce lot : armes 150, haven 11, salles 26, vote 36, vehicules 129,
invasion 47, aucun KO.

**Reste du jalon B** : Arc Wielder, Needle Lazer, Mass Inverter, Super Nova
(modeles `gun-dark-2-ring`, `gun-nuke`, `gun-nuke-sphere` deja extraits), puis
les quetes.

## 72. Jalon B, seconde moitie : les armes bleues et sombres ameliorees *(19 sept. 2026)*

Les douze formes du Morph Gun tirent. Toutes donnees a l'arrivee
(`GunForm.ARRIVAL_MASK` = les douze) jusqu'aux quetes (§71.1). Chiffres : §70 et
`GunSpec`.

### 72.1 Les quatre armes, et les choix de portage

- **Arc Wielder** (`GunArcBeam`, gachette BEAM). Le jeu en fait un canon tournant
  dont il force le delai a zero : le tir ALLUME l'arc (1 eco), puis il agit a
  chaque tique tant que la gachette est tenue et boit 0,375 eco par tique --
  exact en binaire (3/8), donc un simple cumul dans `GunFire.State`, rien a
  virgule sur la pile. La corde : 12 noeuds de 6 blocs, chaque noeud s'accroche au
  monstre le plus proche de sa place libre (4 blocs, cone de 53 degres), un monstre
  par chaine, et le premier mur la coupe. **Un coup par monstre et par 8 tiques**
  (2,5 points) : c'est ce que fait l'identifiant d'attaque du jeu, renouvele
  toutes les 0,4 s. L'arc casse le bloc qui l'arrete, mais UN TOUTES LES DEUX
  TIQUES : a un par tique il forait vingt blocs par seconde (le banc l'a montre :
  le mur d'essai perce en une tique, le monstre « protege » tue derriere).
- **Needle Lazer** (`GunNeedles`). Pas des entites, comme le Beam Reflexor : a
  pleine cadence l'arme en tire trente par seconde ; elles vivent en memoire du
  serveur, un paquet par tireur et par tique (des paires debut-fin, 32 aiguilles
  au plus). **Le guidage a du etre repris dans le source** (gun-blue-shot.gc:
  159-304), l'etude l'avait resume a l'envers : 360 degres/s de base ; A MOINS DE
  12 m, de 360 (contre la cible) a 720 (a 12 m), multiplie par (2 - alignement),
  puis jusqu'au double entre 1 s et 1,5 s de poursuite ; vitesse de 30 a 100 m/s
  selon le carre de l'alignement ; deux sous-pas par image. Deux lecons du banc :
  (1) a un pas par tique, une aiguille a 5 blocs par tique depassait sa cible :
  QUATRE SOUS-PAS par tique ; (2) meme ainsi, une aiguille qui frolait la boite
  etroite d'un zombie (0,6 bloc) se mettait EN ORBITE STABLE a 2,2 blocs et ne
  touchait jamais -- un monstre survivait a trente-deux aiguilles. Dans le jeu les
  ennemis ont de grosses spheres de collision, un passage a un metre y est une
  touche : l'aiguille touche donc SA cible a moins d'un bloc du centre
  (`PROXIMITY`), et pique dessus si elle est a moins de 3 blocs et de travers.
- **Mass Inverter** (`GunGravityFieldEntity`, `GunLevitation`). Un champ au sol
  sous le tireur, 0 -> 30 blocs en une seconde, tenu 6,75 s ; les monstres pris
  levitent 7 a 9 s, sans poids, tenus entre 1 et 3,5 blocs du sol, en rotation,
  sans cible ni chemin. **Il ne blesse pas, il multiplie** : un coup sur un monstre
  en l'air est ANNULE et GARDE (`LivingIncomingDamageEvent`), et a la retombee le
  monstre prend 2 x ce qui a ete garde + max(1 ; hauteur / 2). Billard : le monstre
  frappe en l'air file vers un autre (25 blocs, 45 degres, en vue) et le choc a
  plus de 10 m/s s'ajoute. Le drapeau « sans poids » s'ECRIT DANS LE MONDE : on le
  retire a l'arret du serveur AVANT la sauvegarde (`ServerStoppingEvent`, pas
  `Stopped`), et a son retour pour un monstre dont le troncon a ete decharge en
  pleine levitation -- sinon des zombies flotteraient pour toujours.
- **Super Nova** (`GunNukeEntity`, modele `gun-nuke`). Vol par paliers du jeu, dont
  l'arc de 8,5 blocs (sinus de 0 a 270 degres : le missile monte, revient, puis
  PLONGE sous sa ligne) ; plante dans un mur pendant la sortie du canon : deux
  bips, detonation 28 tiques plus tard ; sinon detonation au contact. La frappe
  tombe 6 tiques apres : 32 points a 64 monstres. **Ecart assume : 96 blocs de
  rayon, pas 300** -- le jeu frappe tout son niveau charge ; ici la ville fait
  1 200 blocs et ses monstres gelent loin des joueurs. Eclair blanc (2 s, en
  carre : il aveugle une demi-seconde) et secousse de 3 degres cote client
  (`GunNovaPayload`, `GunNovaClient`), selon la distance, rien au-dela de 128 blocs.
- **Delais propres** (`GunSpec.cooldown`) : 40 tiques pour le Mass Inverter, 180
  pour la Super Nova, par arme et par joueur, en plus du delai de gachette ; tenue
  pendant l'attente, la gachette tire des qu'elle le peut, sans clic.
- `gun-dark-2-ring` n'est PAS cuit : il ne vit que par l'echelle de ses os, animee
  par le jeu ; au repos c'est un disque plat. Le mod dessine son anneau lui-meme.

### 72.2 Verifications

- Banc `armes` : **174 OK**. Arc : amorce 199, corde de 5 noeuds sur trois
  monstres et coupee par le mur, 6 coups en 16 tiques, 184 apres 41 tiques, arret
  au relachement, reserve de 3 bue en 7 tiques. Aiguilles : 198, ecarts au regard
  de 18 a 22 degres, 3 touches sur 3, 13 salves en 2 s (ecarts 7 5 5 4 3 3 2...),
  26 eco. Inverter : 14, levitation a 6 et 20 blocs mais pas a 35, pas de second
  champ avant 2 s puis 13, trois tirs de Blaster gardes (PV 20, garde 6,0),
  retombee 0 / 16,3 / 20. Nova : sous 10 eco l'arme bascule sur le Peace Maker
  (comme le jeu), 15 -> 5, pas de second missile avant 9 s, trois monstres frappes,
  missile plante puis detone.
- Les six bancs apres ce lot : armes 174, haven 11, salles 26, vote 36, vehicules 129,
  invasion 47, aucun KO.
- Un banc peut se polluer lui-meme : des aiguilles perdues d'un essai piquaient un
  monstre du suivant (`purge` eteint desormais les tirs en vol et rend leur poids
  aux monstres).
- Planche C (`tools/gun_particles.py --planche-c`) : l'arc et les sillages etaient
  trop fins, les colonnes du champ perdues dans 2 800 blocs carres ; grossis (0,28,
  0,19) et densifiees (14 par tique) avant livraison.
- Non vu sans le jeu : les anneaux (onde, champ), les modeles en mouvement,
  l'eclair et la secousse. C'est la premiere chose a regarder en jeu.

## 73. Quatre retours du joueur : la vague, la grenade, les chocs, la vitesse *(20 sept. 2026)*

Premier essai en jeu des douze armes et de la voie haute. Quatre remarques.

### 73.1 « Tous les monstres disparaissent, une nouvelle vague les remplace »

Le plus gros defaut, et le plus difficile a nommer : « parfois, je suis en train
de taper des monstres et d'un coup, ils disparaissent ».

**Ce que la relecture a elimine.** La generation sauvegardee du monde du joueur
vaut 0 : `HavenInvasion.removeAll` -- le seul retrait en masse de notre code --
n'a JAMAIS ete appelee. Le journal de sa partie ne montre qu'un seul changement
de mode, celui qu'il a demande au bouton. Minecraft, lui, ne retire pas une
entite persistante.

**Ce qui a ete trouve, et corrige : LE SOLEIL.** La ville vit sous un midi fige.
Les monstres au sol portent un casque de fer incassable, qui les protege ; LES
PHANTOMS VOLENT TETE NUE. `Phantom.aiStep` les enflamme des qu'ils voient le
ciel : ils brulaient, mouraient en une quinzaine de secondes, et le peuplement
en remettait quatre par joueur aussitot. Des monstres qui disparaissent en
plein combat et sont remplaces : c'est exactement ce que le joueur decrit.
Desormais le feu ne mord pas sur l'invasion (`HavenInvasion.onBurn`, et le
balayage eteint ce qui brule).

**Ce qui a ete pose pour la suite : une surveillance qui nommera le coupable.**
Si une autre cause existe, il faut la voir. `HavenPopulationWatch` compte, par
seconde, les monstres perdus AVEC LEUR RAISON -- Minecraft la donne : KILLED
(mort), DISCARDED (quelqu'un a appele discard), UNLOADED_TO_CHUNK (troncon
deconnecte, normal). Des huit perdus en une seconde autrement que par un
dechargement, une ligne du journal donne le compte, l'etat de la ville, ET LA
PILE D'APPEL du premier retrait : elle nomme la methode fautive, la notre ou
celle d'un autre mod. Trois releves par demarrage, rien tant que tout va bien.

### 73.2 La grenade du Plasmite RPG qui explose en plein ciel

La meche de proximite du jeu (`check-should-explode`, gun-red-shot.gc:293-400)
s'arme sur un monstre DEVANT la grenade a moins de 13,33 m, et la fait exploser
au passage au plus pres : delai = (distance / vitesse) x cosinus. Chez Jak 3
les ennemis ont de grosses spheres de collision et la grenade vole vers l'un
d'eux. Chez nous, n'importe quel monstre devant armait la meche, MEME A DIX
BLOCS DE LA TRAJECTOIRE : la grenade, toujours lobee vers le haut (le jeu releve
le tir a y >= 0,3), explosait une tique plus tard en l'air, loin de tout.

Il manquait une seule question : VA-T-ELLE PASSER PRES DE LUI ? L'ecart au plus
pres doit maintenant rester sous 3 blocs (`PLASMITE_FUSE_MISS`). Sinon la
grenade poursuit sa route et tombe sur le sol, comme le joueur l'attend.

### 73.3 Les chocs des vehicules

« S'il y a une collision, rien ne se passe. » C'etait vrai : une voiture
s'arretait contre une autre comme contre un mur, et ne faisait rien a personne.

`VehicleImpacts` porte la regle de Jak 3 : TOUT SE DECIDE PAR LA QUANTITE DE
MOUVEMENT, masse x vitesse. Impulsion d'un choc a restitution 0,4 (celle du
jeu) : j = 1,4 u mA mB / (mA + mB), chacun en recoit j / sa masse.

| Choc | Mesure du banc |
|---|---|
| car-a contre car-a a l'arret, 2 blocs/tique | percutee 1,362 (0,7 u), percuteuse 0,672 |
| moto (masse 2) contre car-c (masse 9) a 2 blocs/tique | moto renvoyee a -0,233, voiture 0,495 |
| renverser | monstre et habitant tues (40 PV pour une voiture lancee), projetes a 1,28 bloc/tique |
| mur | la vitesse perdue d'un coup fait le fracas et les eclats |

Trois choix a retenir :

- **Chacun calcule sa part.** Le client du conducteur simule SA voiture, le
  serveur le trafic : chacun applique son impulsion avec la vitesse de l'autre
  telle qu'il la connait. Aucun paquet, et la voiture du conducteur ne subit
  jamais une vitesse venue du serveur (qui la figeait, §64).
- **Quand le meme cote simule les deux, il regle les deux en une fois.** Sinon le
  percuteur voyait l'approche et rebondissait AVANT que le percute ne tique :
  celui-ci ne voyait plus personne et ne bougeait pas. La moto ping-pongait
  contre une car-c immobile (banc du 20 sept.).
- **La recherche porte a huit blocs.** `getEntitiesOfClass` regarde la boite
  d'entite de l'autre, 3 blocs de cote, alors que les vraies boites d'un vehicule
  font huit blocs de long : cherchee sur sa boite d'entite, une voiture pile
  devant restait introuvable.

Renverser : tout ce qui marche dans la rue prend 2,5 PV de Jak par unite de
quantite de mouvement et part devant le vehicule. MONSTRES COMME HABITANTS : le
joueur a tranche le 20 sept. pour la fidelite a Jak 3, ou l'on renverse les
civils. Les habitants naissent invulnerables (aucune arme, aucune chute ne les
touche) : le type de degat des vehicules est donc le seul de la balise
bypasses_invulnerability. Aucun joueur n'est jamais touche, ni personne a bord
d'un autre vehicule -- on heurte la voiture, pas son pilote. L'invulnerabilite
vanilla de dix tiques n'est pas remise a zero : un vehicule qui traine un corps
ne le frappe que deux fois par seconde. La vitesse donnee est POSEE et non
ajoutee : sous le vehicule, le corps etait repris a chaque tique et partait a
130 m/s au bout de six.

Le bruit du choc se decide sur LA VITESSE PERDUE DANS LA TIQUE (`watch`), quelle
qu'en soit la cause : le freinage le plus dur ne retire que 0,14 bloc par tique,
tres loin du demi-bloc d'un choc. Une particule neuve, `jak_vehicle_spark`
(tools/vehicle_particles.py), et un type de degat dedie, avec ses messages de
mort dans les quatre langues.

### 73.4 « J'ai l'impression d'aller a la meme vitesse que les PNJ »

Mesure : le joueur monte a **40 m/s** (banc vehicules, 40,00 m/s mesures), le
trafic croise entre **15 et 19 m/s** (branches du nav-graph a 15 m/s, cinq a 10,
plus l'ecart de Jak 3 : +0..3 pour les voitures, +0..4 pour les motos ; banc
invasion : 16 vehicules entre 5 et 22 m/s). Le joueur va donc DEUX FOIS ET DEMIE
plus vite, exactement comme dans Jak 3 -- et depuis les chocs, cette vitesse lui
donne l'avantage qu'il attendait. Si l'impression persiste en jeu, c'est la ville
(virages, rues etroites) qui empeche d'atteindre 40, pas le reglage.

Les six bancs apres ce lot : vehicules 135 (les chocs), invasion 47, armes 174,
haven 11, salles 26, vote 36, aucun KO.

## 74. Trois retours du joueur : l'equilibre des vehicules, la meche de la grenade, des mods *(21 sept. 2026)*

Second essai en jeu, trois demandes :

> « Quand j'ai parle de collision, c'etait aussi pas simplement le fait de se
> pousser et d'avoir un choc, mais aussi qu'il y ait un systeme de gravite et
> d'impact qui change l'equilibre du vehicule, un peu comme sur le jeu original. »
>
> « Normalement, la grenade explose des qu'elle touche quelqu'un. Et si ça ne
> touche personne, il y a une espece de compte a rebours sonore et la grenade
> finit par exploser. »
>
> Des mods : Grassier Grass (herbe « tapered »), la nouvelle version de Distant
> Horizons, Wakes, Streams Reflowing, et le shader Euphoria Patches avec
> Complementary.

### 74.1 L'equilibre des vehicules

Jak 3 fait de chaque vehicule un CORPS RIGIDE (rigid-body.gc) : une position,
une orientation complete, et des propulseurs qui le tiennent. Un choc porte en un
point, l'incline et le fait tourner ; les propulseurs le remettent d'aplomb. Nos
vehicules ne connaissaient que leur lacet. `VehicleAttitude` ajoute le tangage,
le roulis et la vrille, en reprenant les lois du jeu (hvehicle-physics.gc) :

| Ce qui tient le vehicule | Source | Chez nous |
|---|---|---|
| deux propulseurs de sustentation, avant et arriere, a egale distance du centre de masse | :181-223 (ressort), :129-180 (voie haute) | chacun pousse selon SA distance au sol ou au plancher : le nez qui plonge rapproche le propulseur avant, qui le releve ; sur une pente, le vehicule epouse le relief |
| l'amortisseur de chaque propulseur | :198-212 | retire, par pas du jeu, une part de la vitesse du point qui descend |
| le controle du tangage | :290-321, pitch-control-factor 0,5 (voitures) et 1 (motos) | freine toute rotation de tangage, meme en l'air |
| deux propulseurs de roulis a 1,7 m de l'axe | :330-367, car.gc:294-300 | commandes par sin(roulis)^3 + 0,075 x vitesse de roulis : mous pres de l'aplomb, fermes quand ça penche |
| le poids du pilote, deplace de 0,6 m du cote du virage | :512-521, player-shift-x | le vehicule se couche DANS le virage |
| les propulseurs de direction | :370-392 | ils ramenent le lacet a celui du volant : ils eteignent une vrille |
| l'amortissement du corps rigide | car.gc:69 | 0,995 par 1/60 s |

Les masses et les boites d'inertie sont celles du jeu (`VehicleSpec.Balance`) :
car-a 4 x 3 x 6 m, les autres 3 x 4 x 6 ; le centre de masse de la car-c est 1 m
derriere la racine, celui des motos 0,6 m devant -- leurs propulseurs en sont
ainsi toujours a egale distance.

**LA GRAVITE FAIT L'EQUILIBRE.** Le pilote pese une masse. Volant a fond, son
poids passe de 0,6 m sur le cote, et le vehicule se couche jusqu'a ce que les
propulseurs de roulis le retiennent : sin3 = 0,6 / (1,02 m). Une car-a se couche
a 25 degres, une moto -- quatre fois plus legere -- a 42. C'est le « couche dans
le virage » de Jak 3.

**UN SEUL AJOUT AU JEU : un petit rappel lineaire** (`ROLL_LEVEL`, 0,05 sin dans
la commande de roulis). Le cube du jeu est si mou pres de l'aplomb qu'un vehicule
restait penche de 2 a 4 degres des secondes apres un virage (banc hors jeu : car-a
encore a -2,0 degres au bout de 10 s, moto a +3,8) : en jeu, on l'aurait pris pour
un defaut. Avec lui : a plat 1,8 s apres le volant lache ; la gite du virage passe
a 22,3 degres (car-a) et 39,8 (moto).

**LES CHOCS.** Une impulsion J au point r change la rotation de r x J / I. Tout
tient donc au POINT du choc :
- contre un autre vehicule, le centre de la zone ou leurs boites se recoupent
  (`VehicleImpacts.contact`) ;
- contre le decor, la face de la boite qui a bute la premiere
  (`VehiclePhysics.move` le note, axe par axe ; `VehicleImpacts.wall`) ;
- une explosion, le point du vehicule le plus proche d'elle (`VehicleImpacts.blast`).

Heurte de flanc sous son centre de masse, le vehicule gite ; de face, il pique du
nez ; de biais, il vrille et repart dans l'angle du rebond. Seule la part de
l'impulsion qui passe vraiment compte pour la rotation : 1 / (1 + m (r x n)2 / I),
le terme de rotation d'un choc de corps rigides -- touche au coin, un vehicule
tourne plus qu'il ne recule.

Banc hors jeu (`VehicleAttitude`, `VehicleSpec` et `VehicleDynamics` se compilent
seuls avec le JDK, comme au §56) :

| Essai | car-a | car-c | moto |
|---|---|---|---|
| virage a gauche pilote, roulis tenu (calcul) | -22,0 (-22,3), pic -27,3 | -21,0 (-21,2) | -39,7 (-39,8), pic -53,4 |
| volant lache : sous 2 degres apres | 1,8 s | 1,8 s | 4 s |
| choc de flanc a 1 bloc/tick (20 m/s), roulis extreme | 34,7 | 12,8 | 28,9 |
| choc de flanc a 2 blocs/tick, roulis extreme | 57,2 | 22,7 | 47,7 |
| mur de face a 2 blocs/tick, tangage extreme, retour sous 2 degres | -13,3, 0,65 s | +3,3, 0,35 s | -16,5, 2,4 s |
| mur de biais a 45 degres, 2 blocs/tick : vrille totale | 90 | 89 | 54 |

La car-c ne pique pas : sa boite de collision a son centre AU-DESSUS de son
centre de masse (0,09 m), le choc la cabre a peine (+3,3 degres). Contre un mur
aborde a 45 degres, la vrille totale fait 90 degres : la voiture repart a angle
droit, dans l'angle du rebond, comme une bille.

**QUI SIMULE, QUI VOIT.** L'equilibre se simule la ou se simule le vehicule : le
client du conducteur pour sa voiture (VehiclePhysics.tick), le serveur pour le
trafic (`stepTrafficAttitude`, en voie haute, sans pilote) et les vehicules sans
conducteur. Il est publie dans deux donnees d'entite (tangage, roulis) : le
serveur les pose pour ce qu'il simule, le client du conducteur les envoie
(`VehicleAttitudePayload`, a chaque dixieme de degre) et le serveur les pose apres
avoir verifie que l'expediteur conduit -- borne a 75 degres, NaN refuse. Quand un
cote reprend la simulation (conducteur qui monte ou descend), il part de
l'equilibre publie. Le souffle d'une explosion sur la voiture d'un joueur part a
son client (`VehicleImpulsePayload`) : le serveur ne touche jamais la vitesse d'une
voiture conduite (§64).

**LE DESSIN.** JakVehicleRenderer incline le modele autour du centre de masse,
apres le lacet : XP(-tangage), ZP(roulis) -- XP d'un angle positif fait PLONGER le
nez chez JOML. Le trafic garde sa gite visuelle des virages (il n'a pas de pilote
pour se coucher) ; un vehicule pilote n'a que la vraie. Les PASSAGERS sont dessines
penches avec leur vehicule (RenderLivingEvent, meme pivot, conjugue par le lacet) :
une moto couchee a 40 degres sous un pilote reste droit, sinon. La camera ne
roule pas.

Planche : `python tools/vehicle_attitude_plate.py` -> `build/jak/vehicles/equilibre.png`
(les modeles cuits, inclines par les memes matrices que le rendu). Elle a confirme
les sens avant le jeu : virage a gauche, GAUCHE en bas ; mur de face, NEZ en bas.

**CE QUI NE CHANGE PAS** : la hauteur, la vitesse et la route (VehicleDynamics),
reglees depuis des semaines. L'equilibre n'y touche que par la vrille. Les boites de
collision restent droites -- Minecraft ne les tourne pas. Les chocs lineaires du
§73 sont au chiffre pres les memes (percutee 1,362, percutante 0,672, moto -0,233).

Banc vehicules, en jeu (`planBalance`, en mer, simule par le serveur) :

| Essai | Mesure |
|---|---|
| virage a gauche pilote, volant a fond | car-a couchee a -22,1 degres (calcul -22,3), -27,3 au plus bas ; moto -39,8 (-39,8), -53,4 au plus bas |
| volant lache, 5 s apres | 0,52 et 0,56 degre |
| choc de flanc, car-a contre car-a a 2 blocs/tick | la percutee gite a 58,4 degres, a plat (0,47) 7 s apres ; la percutante pique de 6,8 degres |
| mur de face | nez a -13,0 degres, a plat 3 s apres |
| mur aborde a 30 degres de sa normale | vrille de 80,5 degres en 1,5 s, sans volant, loin du mur |
| souffle du Plasmite a 3 blocs du flanc gauche | poussee a 0,30 bloc/tick, soulevee a 0,18, gite de 34,3 degres (flanc souffle en haut), a plat 7 s apres |
| publication | le serveur publie exactement ce qu'il simule ; l'equilibre du client conducteur : NaN refuse, borne a 75 degres, jamais retouche par le serveur |

### 74.2 La meche de la grenade

La meche de proximite du jeu (`check-should-explode`) faisait eclater la grenade
au passage PRES d'un monstre ; de loin, le joueur la voyait sauter dans le vide.
Il la veut au contact, avec un compte a rebours sonore sinon. Desormais :

- **AU CONTACT** : une creature -- monstre, habitant, animal -- ou un vehicule
  (ses boites de collision), sur le chemin de la tique OU contre elle quand elle
  est posee : un monstre qui marche dessus la fait sauter (une boite qui
  CONTIENT deja la grenade compte ; `AABB.clip` ne voit pas un depart dedans).
  Jamais un joueur. La meche de proximite est retiree.
- **LE COMPTE A REBOURS** : des le premier contact avec le decor (au plus tard a
  1,5 s de vol, pour que la vie de 3 s du jeu tienne), 1,5 s de bips (le « bit »
  des blocs musicaux) de plus en plus serres et aigus -- l'intervalle vaut le quart
  de ce qui reste, deux tiques au moins : dix bips --, puis l'explosion.
- **LE SOL LA POSE** : un rebond vers le haut sous 0,15 bloc/tique la couche au
  sol, ou elle glisse et s'arrete ; le bruit de rebond ne sonne que pour un vrai
  choc, pas deux en 0,3 s (played-bounce-time du jeu). Avant, une grenade au sol
  sautillait a chaque tique en tintant.
- **LE SOUFFLE** pousse, souleve et fait giter les vehicules proches (10 blocs),
  comme celui du Peace Maker (8) et de la Super Nova (40) ; le trafic touche perd
  le volant.

Banc armes (`plasmiteFuse`, trois grenades posees a la main sur un plancher) :

| Essai | Mesure |
|---|---|
| grenade qui file a 2 blocs d'un monstre | continue sa route, monstre a 20 / 20 PV (l'ancienne meche l'aurait fait sauter) |
| grenade posee, deja en compte a rebours, un monstre vient dessus | explose a la tique suivante, monstre tue |
| grenade posee, personne a toucher | compte a rebours parti a sa 3e tique (le sol), explosion a la 33e, dix bips |
| grenade visee sur un monstre a 25 blocs | explose au contact, 48 PV (inchange) |

### 74.3 Les mods et le shader

Telecharges de Modrinth avec l'accord du joueur (numero de version exact, filtre
Minecraft 1.21.1 OBLIGATOIRE -- un meme numero existe pour Minecraft 26.x --,
empreinte sha512 verifiee), installes en dev ET dans le profil « Mode Arcencium » :

| Mod | Version | Note |
|---|---|---|
| Grassier Grass | 1.4.5 | herbe en brins ; style fige sur TAPERED dans `config/grassiergrass-client.toml` (c'est aussi son defaut) |
| Wakes (Reforged) | 1.4.1 | sillages dans l'eau |
| Streams Reflowing | 2.13.8 | rivieres qui coulent ; rien a Haven (monde plat, biome a nous, sans riviere) |
| Distant Horizons | 3.3.1 | remplace 3.2.0-b (garde en .disabled) |
| Euphoria Patcher | 1.10.5-r5.9.3 | remplace 1.6.4 (garde en .disabled) |
| Complementary Unbound | r5.9.3 | le patcher en fait « ComplementaryUnbound_r5.9.3 + EuphoriaPatches_1.10.5 » au premier lancement, renomme l'ancien en « Outdated… » et repointe Iris dessus |

Essai du client de dev : chargement complet jusqu'a l'ecran titre, pipeline du
shader compile sans erreur, patch Euphoria applique, `iris.properties` repointe.
Le profil (NeoForge 21.1.174, Embeddium) n'a pas pu etre essaye sans le joueur.

POUR L'EXPORT DU MODPACK : Grassier Grass et Streams Reflowing sont « tous droits
reserves ». `tools/export_modpack.py` embarque dans overrides/mods tout jar que
CurseForge ne connait pas (absent de minecraftinstance.json) : il faut les ajouter
par l'application CurseForge pour qu'ils soient references par leur identifiant, et
non recopies. `SHADERPACK` pointe sur le nouveau pack.

Les six bancs apres ce lot : vehicules 149 (l'equilibre, 14 controles neufs),
armes 178 (la meche, 4 neufs), invasion 47 (le trafic qui penche), haven 11,
salles 26, vote 36, aucun KO.

## 75. L'atelier de la ville : retoucher Haven partout, et le rendre au mod *(21 sept. 2026)*

> « Il faut qu'on trouve un moyen que je te fasse des ameliorations dans Haven City.
> Je vais mettre des meubles, corriger des petits details. Il y a encore quelques
> trous dans les murs. Donc je vais faire des changements un peu dans toute la map.
> [...] Peut-etre tu pourrais me creer un monde qui contient uniquement Haven City,
> dans lequel je peux me connecter en mode dev pour le corriger, et ensuite tu le
> recuperes tel quel. »

### 75.1 Ce qui existait, et ce qui manquait

Le releve des SALLES (§ amenagement des appartements) faisait deja le plus dur :
`JakDiff` compare chaque cellule d'une salle au VOLUME du port (ctyport.jakv, relu a
la demande), garde l'etat complet des cellules changees -- une fois normalise --, le
NBT de leurs entites de bloc et les decors-entites (cadres, tableaux,
porte-armures) ; `tools/jak_zone_apply.py` copie le releve dans
`data/emeraldweapons/jak/zones/ctyport/`, et `JakOverlay` le rejoue a chaque pose de la
ville. Aucune salle n'avait encore ete relevee.

Il manquait : la ville ENTIERE (le joueur retouche partout), un monde ou retoucher sans
l'invasion dans les jambes, et un releve qui ne depende pas d'une salle choisie.

### 75.2 L'atelier (`HavenAtelier`)

Un drapeau du monde, sauvegarde avec lui (`HavenState.atelier`) :
- tout OPERATEUR y est en chantier d'office (`HavenRules.chantier`) : creatif,
  protections levees, libre de sortir de la grille, sans Morph Gun, sans vote ;
- la ville y est VIDE : `HavenInvasion.cityOpen` est faux, donc ni monstres, ni
  habitants, ni trafic, ni eco, et rien ne se casse aux armes ;
- on y arrive DEVANT LE BAR, pas dans un appartement (`HavenArrival.arrive`) ;
- a la connexion, un message dit comment rendre son travail, commande cliquable.

`/arcencium haven atelier [on | off | releve]`.

LE MONDE (`run/saves/haven_atelier`, « Haven - atelier ») est cree par un serveur
d'essai lance avec `EMERALDWEAPONS_ATELIER=creer` sur un monde neuf : la ville s'y pose
comme dans tout monde neuf (HavenSite), le monde passe en atelier, le serveur s'arrete.
Le dossier est deplace dans run/saves, et son level.dat recoit un nom, les commandes
(le joueur y est donc operateur, donc batisseur) et le mode creatif. La configuration
`atelier` de build.gradle l'ouvre directement (`--quickPlaySingleplayer haven_atelier`).

### 75.3 Le releve de la ville entiere (`JakCityCapture`)

Meme regle que les salles, sur toute la grille (1227 x 158 x 695, 135 millions de
cellules), appartements compris. Le fichier a le format d'une salle, sous le nom
« ville » et la grille entiere pour boite : `JakOverlay` le rejoue sans rien de neuf.

- ETALE COMME LA POSE : les 3 388 troncons de la grille sont tenus par un ticket
  (etat FINI, sans tiquer), on attend leurs entites, puis on lit 25 ms par tique.
- RAPIDE : la reference se lit par RANGEE (`JakVolume.row` : une recherche, puis les
  plages) et le monde par SECTION ; une cellule egale a sa reference -- la quasi-totalite
  -- ne coute qu'une comparaison, la normalisation n'est faite que sur les autres.
- JAMAIS RELEVES : la borne du QG et le bouton de l'invasion, que le mod pose et retire
  lui-meme ; les figer les ressusciterait a leur ancienne place.
- LA VILLE REMPLACE LES SALLES : si `ville.nbt` est dans le mod, les salles relevees a
  part ne sont plus rejouees (plus anciennes ou redondantes, elles defairaient ce que la
  ville a de plus recent).
- LE RELEVE AUTOMATIQUE : `EMERALDWEAPONS_ATELIER=releve ./gradlew runAtelier` ouvre le
  monde, releve, et ferme le client (`HavenAtelierClient`) : je recupere le travail du
  joueur « tel quel », sans qu'il ait a taper la commande.

### 75.4 Verifications

Banc `EMERALDWEAPONS_AUTOTEST=atelier` (`HavenAtelierAutotest`) :

| Essai | Mesure |
|---|---|
| la ville reposee sans aucun amenagement, relevee entiere | 0 cellule, 0 decor (3 cellules de la borne et du bouton ignorees) : la reference et la normalisation tiennent sur toute la grille |
| la duree d'un releve complet | 3 388 troncons en 4,5 s (103 tiques) ; 5,3 s avec des retouches |
| l'atelier ouvert | ville fermee a l'invasion, 0 monstre, 0 habitant ; un faux joueur n'y batit pas |
| retouches : coffre garni, escalier retourne, trou bouche, bloc du mod, mur perce (rue du bar), appartement 1, cadre garni et tableau | le releve porte les 6 cellules et elles seules, avec leur etat complet, le coffre a 2 piles, les 2 decors |
| deux poses qui rejouent le releve, avec une salle relevee a part | seule la ville est rejouee ; les 6 cellules retrouvees, le coffre garni, cadre et tableau a leur place, pas un decor de plus |

En fin de banc, la ville du serveur d'essai est rendue au volume : ses retouches sont
dans la rue du bar, ou roulent les voitures des autres bancs.

`tools/jak_zone_apply.py ville` controle et copie le releve (sha1 du port, origine,
boite egale a la grille, blocs d'autres mods absents du dev signales).

## 76. A definir ensemble : le parcours du joueur dans Haven *(idees du joueur, 21 sept. 2026)*

Note pour plus tard, telle que le joueur l'a dictee ; rien n'est code. « Il faudra
qu'on discute de tout ça pour definir clairement le systeme. » Elle rejoint le plan des
quetes du 19 sept. (§71 : Torn, Sig, Tess, Keira, Samos ; bonus du Defi) et les idees
du §66 (Defi plus dur, vendeurs payes en quetes).

### 76.1 Ce que le joueur veut

1. **PREMIERE ARRIVEE : UNE VILLE PAISIBLE.** Haven est en mode passif, avec ses
   villageois. Les joueurs n'ont PAS le Morph Gun.
2. **LE BOUTON DU QG EST VERROUILLE.** Passer la ville en invasion ou en paisible
   demande un droit : avoir termine toutes les quetes et debloque toutes les armes.
   Sans ce droit, le bouton ne repond pas.
3. **LE DEFI RAMENE A HAVEN.** A la fin du Defi -- reussi ou mort --, les joueurs
   reapparaissent dans Haven. Reussi : un PORTAIL apparait, qui les mene a la ville.
4. **DEUXIEME ARRIVEE : LA VILLE A ETE ENVAHIE.** Un message les envoie au QG, ou un
   COFFRE aux objets individuels leur donne la premiere arme rouge, niveau 1 (le
   Scatter Gun).
5. **LES QUETES.** Un ou plusieurs PNJ (a definir) proposent des quetes. CHOISIR une
   quete fait passer la ville en invasion, pour qu'on puisse la remplir ; la quete
   finie, la ville repasse en paisible, avec ses villageois.
6. **GUIDER LE JOUEUR, TOUJOURS.**
   - premiere arrivee : un livre (« Vous aviez rendez-vous au quartier general »), ou
     un message en haut au centre de l'ecran ;
   - deuxieme arrivee : un message qui dit que la ville a ete envahie et qu'il faut
     aller chercher une arme au QG ;
   - un message quand des PNJ apparaissent avec des quetes.
7. **LE MODE LIBRE** : un moyen de FABRIQUER le portail de retour a Haven, pour qui le
   souhaite.

### 76.2 Questions a trancher avec le joueur

- L'ordre des premiers pas : la premiere arrivee (paisible, sans arme) est-elle le
  lobby actuel, ou le vote du regime se fait-il ailleurs ? Le depart vers le Defi part
  toujours du QG ?
- Mort pendant le Defi : que garde-t-on (inventaire, experience, progression) en
  revenant a Haven ? Le Defi est-il alors perdu ?
- Le portail de fin de Defi : ou apparait-il, combien de temps, pour qui (chaque joueur,
  ou l'equipe) ?
- Le coffre du QG : un par joueur (a la maniere de Lootr, deja dans le modpack), une
  seule fois par joueur, ou a chaque retour ?
- Les quetes en multijoueur : si un joueur choisit une quete, toute la ville passe-t-elle
  en invasion pour tous ? Que se passe-t-il si deux joueurs ont des quetes differentes ?
- Le droit du bouton : par joueur ; toutes les quetes ET les douze armes ? Et les
  joueurs qui ne l'ont pas voient-ils pourquoi le bouton refuse ?
- Les PNJ : un par couleur d'eco (le plan du 19 sept.) ou moins au debut ? Ou
  apparaissent-ils, et comment le joueur l'apprend-il (message, carte, livre FTB) ?
- Le guidage : livre, titre a l'ecran, ou les deux ? Le Carnet (livre FTB Quests d'ATM10)
  peut-il porter les etapes ?
- Le portail du mode libre : sa recette, ses materiaux, et ou il mene (devant le bar, a
  l'appartement) ?

## 77. Des forets plus vraies : Dynamic Trees, feuilles, sons, et moins d'arbres fruitiers *(21 sept. 2026)*

> « Je me retrouve avec des arbres parfois tres petits, ça bloque les chemins et les
> forets ne sont pas du tout immersives. [...] Des arbres de differentes tailles, des
> forets beaucoup plus immersives, et eventuellement des petits effets realistes. »

### 77.1 D'ou viennent les petits arbres

- les CHENES DU JEU DE BASE : tronc de 4 a 6 blocs, feuilles a hauteur de tete ;
- les CINQUANTE ARBRES FRUITIERS de Pam's HarvestCraft 2 - Trees : tous
  `straight_trunk_placer` 4 + 1..2, une chance sur 90 par troncon chacun, dans les
  forets de leur climat ;
- Productive Trees n'en seme aucun dans la nature (aucun modificateur de biome).

### 77.2 Les choix du joueur

| Choix | Ce qui est pose |
|---|---|
| les arbres : Dynamic Trees | `dynamictrees` 1.7.2 et `dynamictreesplus` 1.3.2 : arbres vivants de toutes tailles, qui poussent, se ressement et tombent d'un bloc |
| les feuilles qui tombent | `fallingleavesplus` 21.1.2 (+ Puzzles Lib 21.1.60) : feuilles propres a chaque arbre, glands, pommes de pin |
| les sons de la nature | `ambientsounds` 6.3.8 (+ CreativeCore 2.13.46) : oiseaux, vent, insectes la nuit |
| les fruitiers de Pam : les rarefier | `tools/pam_trees_rarity.py` : trois fois plus rares, memes forets |

Telecharges de Modrinth avec l'accord du joueur, sha512 verifies ; licences libres
(MIT, MPL, LGPL) : l'export du modpack peut les embarquer.

**LES EXTENSIONS DE DYNAMIC TREES POUR NOS DEUX MODS DE BIOMES NE PASSENT PAS.**
`dtbwg` (Oh The Biomes We've Gone) veut NeoForge 21.1.208 et OTBWG 2.5.0 -- une version
« Breaking Changes » (31 oct. 2025) : le biome `skyrise_vale` devient `skyris_vale`
(dans les troncons deja generes, F3 l'appelle « plaines » et `/locate` ne le trouve
plus), la commande de mise a niveau des villageois disparait, et la 2.4.0 avait refait
biomes et villages (coutures au bord des anciens troncons). *Correction du 21 sept. au
soir : j'avais d'abord ecrit que la 2.5.0 renommait tous ses blocs et casserait les
mondes -- c'est faux, relu dans son journal (Modrinth, 2.5.0-NeoForge).* `dtru`
(Regions Unexplored) veut NeoForge 21.1.187 et RU
0.6.2, la refonte « The Next Chapter ». Le profil a NeoForge 21.1.174, OTBWG 2.3.13, RU
0.5.6.1. On s'en passe : DYNAMIC TREES NE TOUCHE QU'AUX BIOMES DU JEU DE BASE (ses
regles choisissent `minecraft:.*`, ses annulations aussi) -- les forets des deux mods
gardent leurs propres arbres, ni vides ni doublees. A revoir si le profil passe un jour
a ces versions.

### 77.3 Les fruitiers de Pam, trois fois plus rares

Sans toucher aux fichiers de Pam : un modificateur de biome RETIRE ses cinquante
elements places ; pour chaque arbre, un element place a nous (sa copie, rarete 90 ->
270) et un modificateur qui l'ajoute aux MEMES biomes (`data/emeraldweapons/.../
pam_rarete/`). Tout porte `neoforge:mod_loaded pamhc2trees` : sans Pam (le dev, le
serveur d'essai), rien ne se charge. Le script relit le jar de Pam a chaque passage.

### 77.4 L'automate de photos (`util/PhotoAutomaton`)

Pour REGARDER un terrain avant de le livrer : le run `photos` entre dans le monde
jetable « photos » ; avec `EMERALDWEAPONS_PHOTOS="nom@biome[@hauteur];..."` (et
`EMERALDWEAPONS_PHOTOS_ORIGINE="x,z"`, loin de l'explore), il met le mode Arcencium en
pause, fige midi et le beau temps, place le joueur en spectateur dans chaque biome --
au sol, ou en hauteur le regard plonge --, laisse le monde se generer et se dessiner,
et le client prend la capture dans `run/screenshots/`, sans interface. Puis il ferme le
jeu.

LES PHOTOS (dev, avec Oh The Biomes We've Gone, Regions Unexplored et Pam's Trees
copies du profil le temps de l'essai, shader Complementary + Euphoria), a 50 000 blocs
de tout ce qui etait explore :

| Prise | Ce qu'on voit |
|---|---|
| foret, au sol | des chenes aux troncs epais, des bouleaux ramifies, des arbres de toutes les tailles, et un sous-bois ou l'on passe |
| foret, d'en haut | des couronnes de tailles variees, plus de mur de feuilles uniforme |
| foret de bouleaux | des troncs blancs aux vraies branches |
| foret sombre | de grands troncs, une canopee haute, un sous-bois degage |
| taiga geante, d'en haut | coniferes et bouleaux de toutes tailles le long d'un ruisseau |
| foret fleurie | un chene au tronc epais et ramifie au bord de l'eau |
| coniferes d'OTBWG, erables de RU | intacts : leurs propres arbres, ni vides ni doubles |

Les premieres series n'avaient montre que le ciel, des brins d'herbe flottants et un
talus : l'automate prenait les branches pour le sol et n'attendait pas le dessin des
troncons neufs. Il cherche desormais le vrai sol sous les arbres, une place hors des
troncs et la direction la plus degagee, et attend que le client ait tout dessine
(`LevelRenderer.hasRenderedAllSections`, que Sodium tient aussi) -- deux a neuf secondes
selon la prise.

Poses dans le profil « Mode Arcencium » et en dev (sans les mods de biomes, que le dev
n'a pas) ; notre jar porte la rarete des fruitiers. Banc haven 11 OK sans Pam's Trees :
aucune erreur de donnees, les conditions tiennent.

## 78. Des animaux partout, et des meubles pour Haven *(demandes du joueur, 21 sept. 2026)*

> « Le fameux mod qui permet d'ajouter plein de nouveaux animaux, car actuellement il
> n'y en a pas assez. [...] Il y avait beaucoup d'animaux dans l'eau, dans les airs,
> dans les differents biomes. » -- « Des mobiliers : des canapes, des televisions, des
> bureaux, des lumieres qui ne soient pas des torches, mais des vraies lumieres de
> differentes sortes. »

### 78.1 Ce que le joueur veut

1. **PLUS D'ANIMAUX DANS LE MONDE** : dans l'eau, dans les airs, dans chaque biome. Il
   pense au « fameux mod » d'un jeu recent, dont il a oublie le nom (un mod, ou un
   modpack).
2. **DES MEUBLES** : canapes, televisions, bureaux, et de vraies lumieres de plusieurs
   sortes, pas des torches -- pour meubler Haven dans l'atelier (§75).
3. **DES ANIMAUX DANS HAVEN AUSSI** -- « il faudra qu'on decide lesquels » :
   - des chats et des chiens, « sans trop en abuser » ;
   - des oiseaux dans le ciel ;
   - dans l'eau, differentes sortes de poissons, et d'autres animaux marins ;
   - des QUETES qui demandent d'aller prendre des poissons dans l'eau ;
   - des DANGERS dans l'eau : des requins, ou d'autres choses de ce genre.

   A reprendre avec le parcours du §76 : les quetes des PNJ peuvent porter la peche.

### 78.2 Ce que le profil a deja (inventaire du 21 sept.)

**Les animaux.**

- `livingthings` 2.2.0 (Living Things, venu d'ATM10) : elephants, girafes, lions,
  koalas, singes, autruches, flamants, paons, pingouins, ratons laveurs, chouettes (qui
  volent), escargots, crabes, hippocampes, raies mantas et REQUINS (ils attaquent, 6 de
  degats), plus trois creatures du Nether et de l'End.
- `Aquaculture` 2.7.14 : 29 poissons qui nagent vraiment (thon, piranha, arapaima,
  poisson-chat, truites...), des meduses et trois tortues. Ils apparaissent par
  etiquettes de biomes (`#c:is_ocean`...), donc aussi dans les biomes des mods.
- ceux du jeu de base : chats, loups aux neuf robes de la 1.21, perroquets...

**POURQUOI ON EN CROISE SI PEU.** La config de Living Things (`config/livingthings/
*.json`) n'accepte que des NOMS de biomes -- pas d'etiquettes (`SpawnData` : « Ignoring
invalid biome ») -- et ses 89 entrees ne citent que des biomes du jeu de base. Or les
regions d'Oh The Biomes We've Gone et de Regions Unexplored pesent 44 contre 10 pour
celles du jeu de base (TerraBlender : 3 x 8, et 11 + 8 + 1) : dans leurs biomes a eux,
aucun animal de Living Things n'apparait. Et le biome de Haven n'a aucune apparition
(`haven.json` : `spawners` vides).

**Les meubles et les lumieres : DEJA LA, venus d'ATM10.**

| Mod | Ce qu'il apporte |
|---|---|
| `refurbished_furniture` 1.0.12 (MrCrayfish) | canapes, TELEVISION, ordinateur, bureaux, chaises, tables, tabourets ; cuisine (frigo, four, micro-ondes, grille-pain, hotte, evier) ; salle de bain (baignoire, toilettes, lavabo) ; plafonniers, lampes, ventilateurs de plafond, interrupteurs -- 448 blocs |
| `handcrafted` 4.0.3 | canapes, fauteuils, bureaux, etageres, lits, coussins |
| `mcw-furniture` 3.3.0 (Macaw's) | bureaux et chaises modernes, tables basses et en verre, cuisines, bibliotheques -- 600 blocs |
| `mcw-lights` 1.1.2 (Macaw's) | 37 sortes : plafonniers, lustres, lampadaires de rue, appliques, lampes a lave, lampions, lumieres de jardin |
| `simplylight` 1.5.3 | panneaux, barres, colonnes et bandeaux lumineux en 16 couleurs -- les plus proches de Haven |
| `luminax`, `additional_lights`, `bibliocraft` | blocs lumineux, lampes de pierre, lampes et horloges anciennes |

MAIS LE DEV N'EN A AUCUN : `run/mods` n'a ni ces meubles, ni Living Things, ni
Aquaculture -- et l'atelier de Haven tourne en dev. Les plafonniers, les lampes et la
television de Refurbished veulent de l'electricite (un generateur relie par des cables),
sauf avec l'option `everythingIsPowered` de `refurbished_furniture.server.toml`. Un bloc
de meuble releve dans l'atelier puis rejoue la ou le mod manque est journalise et saute
(`JakOverlay`, « etat illisible ») : Haven se charge, sans ce meuble.

### 78.3 Pistes pour les animaux de Haven (a trancher avec le joueur)

- **Chats et chiens** : ceux du jeu de base (onze robes de chats, neuf de loups depuis
  la 1.21), en PETIT NOMBRE FIXE, poses par le mod a des endroits choisis (pres des
  appartements, du marche) plutot que par le biome -- « sans trop en abuser ».
- **Oiseaux** : Jak 3 en a deja -- des mouettes tournent autour du palais
  (`levels/palace/cable/palcab-part.gc`, `group-palcab-birds`, texture `seagull-wing`).
  Les chouettes de Living Things volent ; le mod d'animaux retenu peut en apporter
  d'autres.
- **L'eau du port** : les poissons d'Aquaculture et du jeu de base, ajoutes au biome de
  Haven par un modificateur conditionnel, comme les fruitiers de Pam (§77.3).
- **La peche en quete** : Aquaculture sait donner un POIDS a chaque poisson
  (`aquaculture-common.toml`, « Enable weight for fish », eteint aujourd'hui). Une quete
  a la maniere du pecheur de Jak 1 (« 200 livres de poisson ») devient possible, dans
  le Carnet FTB ou chez un PNJ du §76.
- **Les dangers** : les requins de Living Things mordent (6 de degats) et suivent les
  bateaux ; Jak 1 avait son requin Lurker, qui avalait Jak s'il nageait trop loin.

### 78.4 Les meubles, en dev aussi *(accord du joueur, 21 sept.)*

« Oui, copie les meubles dans le jeu de dev. » Copies du profil dans `run/mods`, memes
jars (sha1 identiques), sans rien telecharger :

| Jar | Pour |
|---|---|
| `refurbished_furniture` 1.0.12 + `framework` 0.9.6 | MrCrayfish : television, canapes, cuisine, salle de bain, plafonniers |
| `handcrafted` 4.0.3 + `resourcefullib` 3.0.12 | canapes, fauteuils, bureaux, etageres |
| `mcw-furniture` 3.3.0, `mcw-lights` 1.1.2 | Macaw's : meubles modernes, 37 sortes de lumieres |
| `simplylight` 1.5.3 | panneaux et bandeaux lumineux |

La config serveur de Refurbished vient aussi du profil : ATM10 l'a retouchee (16
d'electricite par tique de combustible, 8 par defaut), le dev se comporte donc comme
le profil. `run-server/mods` reste vide : le jour ou le releve de la ville
portera des meubles, le serveur des bancs les sautera (« etat illisible ») -- il
faudra alors lui donner les memes jars (ils tournent aussi cote serveur).

**L'ELECTRICITE DE REFURBISHED.** Plafonniers, lampes, television, ventilateurs ne
s'allument qu'alimentes : un generateur (combustible) relie par des cables a la cle.
L'option `everythingIsPowered` de `refurbished_furniture.server.toml` alimente tout, sans
generateur. **CHOIX DU JOUEUR : TOUT ALIMENTE** (« Oui, active l'option qui alimente
tout ») -- mise a `true` dans `run/config` et dans le `config` du profil, qui part avec
l'export du modpack (`tools/export_modpack.py` copie tout `config`). Le fichier est
global (type SERVER de Framework), aucun monde n'en a de copie. Le generateur ne sert
plus a rien ailleurs : c'est le prix, accepte, d'une Haven eclairee sans cables.
Verifie en dev : un datapack jetable (monde « photos ») pose un plafonnier
`light_ceiling_light[powered=false]` sans generateur ; trois secondes plus tard il est
`powered=true` (« VERIF_REFURBISHED ALIMENTE » au journal), et le fichier garde `true`
apres le passage du jeu. Datapack retire ensuite.

Verifie le jour meme : le client de dev (run `photos`, une seule prise) charge les
sept jars, entre dans un monde, prend la photo et se ferme (code 0). Aucune erreur ni
aucun avertissement de ces mods au journal ; les seuls viennent d'autres mods, deja
la avant, et du verificateur de mises a jour de Refurbished, qui recoit une page web
au lieu de sa reponse.

### 78.5 Alex's Mobs, par son portage « Continued » *(accord du joueur, 21 sept.)*

Le « fameux mod » etait bien **Alex's Mobs** (« oui c'est lui »). L'officiel s'arrete a
la 1.20.1 (1.22.9, sept. 2024) ; deux portages non officiels existent en 1.21.1 :

| Portage | Etat |
|---|---|
| **Alex's Mobs Continued** (Lynk / CodxIO) | les 89 animaux, 38 versions depuis juillet 2026, corrections presque chaque jour ; GPL/LGPL ; demande CodxLib ; compile sur NeoForge 21.1.216 mais sans minimum (`[1,)`) |
| Alex's Mobs (Unofficial Port), Raguto | celui de Better MC 5 ; ABANDONNE depuis janvier 2026, 46 problemes ouverts (plantages, potions, IA) : ecarte |

Pose, depuis Modrinth, sha512 verifies : `alexsmobs-2.2.2-neoforge+1.21.1.jar` (27,5 Mo)
et `codxlib-1.6.1-neoforge+1.21.1.jar` (0,19 Mo, CC-BY-NC-ND : redistribuable tel quel,
sans usage commercial), en dev et dans le profil. Ses apparitions passent par des
ETIQUETTES de biomes, et ce portage traduit les anciennes `forge:` en `c:`
(`SpawnBiomeData`) : ses animaux vivent aussi dans les biomes d'OTBWG et de RU.

VERIFIE EN DEV : chargement sans erreur (seulement des avertissements du mod lui-meme :
une table de butin du phoque, des categories d'apparition), et une VITRINE -- un
datapack jetable pose 19 animaux immobiles devant la camera (monde « photos ») -- :
elephant, gorille, tigre, kangourou, elan, rhinoceros, raton laveur, gazelle, emeu...
et, en l'air, pygargue, toucan, corbeau, geai bleu, colibri, mouette. Modeles et
textures justes sous Sodium + Iris + Complementary (`run/screenshots/alexsmobs_vitrine.png`).
Pour Haven : les MOUETTES (Jak 3 en a autour du palais) et le COLIBRI (la tente d'Onin
en a un, `onintent-part.gc`).

### 78.6 Living Things dans les biomes des mods *(accord du joueur, 21 sept.)*

`tools/livingthings_biomes.py` : chaque entree d'apparition gagne les biomes d'OTBWG et
de RU de la meme famille que ses biomes du jeu de base (foret, taiga, savane, jungle,
plage, riviere, ocean, marais, neige, plaine, champignons), familles lues dans les
etiquettes des jars ; un biome ne rejoint qu'une entree par animal (pas de double
poids), souterrains ecartes, poids et groupes inchanges. Relancer ne double rien ;
`--retirer` rend la config d'origine ; ancienne config sauvee dans
`<profil>/sauvegardes_arcencium/` (hors de l'export). A relancer si les mods de biomes
changent de version (noms de biomes).

Resultat : 97 biomes de surface sur 114 ont au moins un animal ; elephants, girafes,
lions et autruches passent de 3 a 9 biomes, chouettes de 10 a 48, ratons laveurs de
8 a 56, escargots de 9 a 70. Tous les noms verifies dans les jars.

VERIFIE EN DEV (les jars du profil -- OTBWG, RU, Living Things et leurs bibliotheques
-- copies le temps de l'essai, config etendue) : dans une savane de baobabs d'OTBWG
generee loin de tout (13 x 13 troncons charges de force), 3 lions et 3 koalas de Living
Things, TOUS hors des biomes du jeu de base (comptage `execute ... unless biome
minecraft:...`) ; 4 girafes nees dans une savane du jeu de base voisine montrent que le
comptage distingue bien. Aucun « Ignoring invalid biome » au journal. Jars et datapack
retires ensuite ; la config etendue reste en dev, identique au profil.

### 78.7 NeoForge : faut-il monter ? (proposition du 21 sept.)

La recherche (21 sept.) : ce n'est PAS NECESSAIRE -- tous les mods du profil tournent
sur 21.1.174 -- mais c'est UTILE.

- Derniere version pour la 1.21.1 : **21.1.251** (18 sept. 2026). ATM10 8.1 est en
  21.1.249 ; notre base est ATM10 3.2 (juin 2025, 21.1.174). La ligne 21.1 reste
  compatible pour les mods : ATM10 est passe de 174 a 249 avec quelque 500 mods.
- Ce que ca apporte ici : la sauvegarde automatique ne fige plus le serveur sur les
  gros modpacks (189) ; moins de lag aux sauvegardes de troncons (227) ; les routes de
  village ne sont plus posees sur les arbres et les maisons apres rechargement
  (MC-308222, 231 -- nos villages) ; une faille reseau fermee (229) ; des plantages
  corriges. Le profil et le dev enfin alignes (le mod est compile en 193 et joue en
  174) ; Alex's Mobs Continued est compile en 216 ; Naturalist (>= 21.1.234) deviendrait
  possible.
- LE RENDU : le profil fait tourner Embeddium 1.0.15 (abandonne depuis janvier 2025)
  avec Iris 1.8.8, qui le declare incompatible (« Please use Sodium 0.6 instead »). Ca
  passe aujourd'hui (journal du 12 sept. : shader actif une heure et demie), mais
  Sodium 0.6.13 -- celui du dev, deja la -- est le couple sur ; a faire en meme temps.
- LES EXTENSIONS DE DYNAMIC TREES demanderaient en plus OTBWG 2.6 et RU 0.6.2 (avec
  Lithostitched 1.7.9) : coutures entre anciens et nouveaux troncons, Skyris Vale en
  « plaines » dans les vieux troncons, biomes de RU retires ou renommes (relancer
  `livingthings_biomes.py`), `dtbwg` seulement en beta et `dtru` qui cite encore
  d'anciens noms de RU. A part, plus tard, si le joueur le veut.
- Quitter la 1.21.1 (NeoForge 26.x, Minecraft 26.3) : All the Mods 11 en beta, OTBWG
  pas porte, notre mod a porter sur deux ans d'API : non.

PROPOSITION : NeoForge 21.1.251 dans le profil (le joueur change la version dans
l'application CurseForge) et en dev (`neo_version`, Gradle retelecharge NeoForge),
Sodium 0.6.13 a la place d'Embeddium dans le profil, essai sur une copie du monde,
bancs en dev. **DECISION DU JOUEUR : « Pas maintenant »** -- on reste en 21.1.174 ; a
reproposer si un mod voulu exige plus recent (Naturalist, extensions de Dynamic Trees).

## 79. Proposition : le parcours du joueur dans Haven *(preparee le 21 sept. 2026, a valider)*

Reponse au §76 (idees du joueur du 21 sept.). Elle reprend le plan des quetes du §71
(valide le 19 sept.), les idees du §66 (Defi plus dur, vendeurs payes en quetes) et
les animaux du §78.3. Rien n'est code : chaque point est une RECOMMANDATION a valider.

### 79.1 Ce qui change par rapport a aujourd'hui

| Aujourd'hui | Propose |
|---|---|
| on arrive en INVASION, avec les DOUZE armes (`GunForm.ARRIVAL_MASK`, pour les essayer) | premiere arrivee PAISIBLE et SANS arme ; le Scatter Gun au coffre du QG a la deuxieme arrivee ; les autres armes par les quetes |
| n'importe quel joueur bascule toute la ville au bouton du QG | le bouton est VERROUILLE jusqu'a la maitrise (toutes les quetes et les douze armes) ; ce sont les QUETES qui basculent la ville |
| l'arme appartient a la partie (`MorphGunData`, par lobby) | la progression appartient au JOUEUR et le suit de partie en partie (modele : `SpecializationStore`) |
| fin du Defi : titre VICTOIRE ou DEFAITE, puis `/arcencium stop` | fin du Defi : retour a Haven, avec une porte a la victoire |

### 79.2 Le parcours, pas a pas

1. **PREMIERE ARRIVEE.** Reveil dans son appartement (garages du bras ouest), voiture
   garee devant. La ville est PAISIBLE : habitants, trafic volant, chats et chiens.
   Pas de Morph Gun. Un titre au centre, « Vous aviez rendez-vous au quartier
   general », puis l'objectif reste affiche en haut, dans le panneau du mode
   (`GameHudClient`) : « Rejoindre le QG, le bar du Hip Hog ». Le Carnet (le livre
   FTB Quests) ouvre un chapitre « Haven » qui suit les etapes.
2. **LE QG.** Torn, au comptoir, accueille par une carte cliquable dans le chat (comme
   le choix du regime, §41) et explique le Defi. La borne, devant l'entree, lance la
   partie : vitre rouge pour le Defi, vitre bleue pour le Monde ouvert tant qu'il n'est
   pas masque (§66). Le bouton de la ville est la, verrouille : un clic dit ce qui
   manque.
3. **LE DEFI**, comme aujourd'hui (village, ancres, boss), en attendant sa refonte
   (§66 : plus dur, un monde neuf a chaque tentative).
4. **LE RETOUR A HAVEN, TOUJOURS AVEC TOUT** : inventaire, equipement, runes, rarete,
   Specialisation, niveau Heros (§66).
   - VICTOIRE : a la mort du boss, une PORTE PRECURSEUR s'ouvre au centre de l'arene
     pour toute l'equipe et mene a l'appartement de chacun. Elle reste ouverte tant
     qu'il reste quelqu'un dans le Defi ; au bout de 5 minutes, les retardataires y
     sont ramenes.
   - DEFAITE (la Maree a tout recouvert) : tout le monde revient a Haven apres le titre.
   - MORT d'un joueur : voir 79.3, question 2.
5. **DEUXIEME ARRIVEE : HAVEN A ETE ENVAHIE.** La ville est en invasion. Titre « Haven
   a ete envahie », objectif « Au QG : une arme t'attend ». Le bar est une zone sure.
   Le COFFRE DU QG, individuel et donne une seule fois, remet le Morph Gun avec sa
   seule forme rouge de niveau 1, le Scatter Gun, et de l'eco. Torn donne la premiere
   quete, « Reprendre les rues » (la patrouille des 12 points d'eco du §71). Finie, la
   ville redevient paisible, et un titre annonce « Des habitants ont besoin de toi ».
6. **LES QUETES DES HEROS** (plan du §71) : Sig, Tess, Keira et Samos apparaissent a
   leurs places ; ils brillent la premiere fois, et le Carnet les liste. CHOISIR une
   quete (carte cliquable) passe la ville en invasion ; la finir la rend paisible.
   Recompense : une forme du Morph Gun et un bonus pour le Defi ; les armes de rang 3
   apres six quetes. Suivi de la quete dans le panneau du mode.
7. **LES CONTRATS ET LES VENDEURS** (§66 et §71). Apres le premier retour du Defi,
   des VENDEURS s'installent au marche du port avec les bonus du Defi : sceaux de
   reussite garantie (amelioration, rarete, Specialisation), provisions de depart,
   rune garantie. Leur prix n'est pas une monnaie mais un CONTRAT : defendre le port,
   tenir une minute, passer les anneaux en temps limite, tuer telle creature, pecher.
   Les contrats sont repetables, et eux aussi passent la ville en invasion le temps
   de les remplir. Les contrats de Torn (§71) deviennent cette liste de prix.
8. **LA MAITRISE.** Toutes les quetes des heros faites et les douze armes debloquees :
   le bouton du QG s'ouvre a ce joueur, qui bascule la ville a volonte, hors quete en
   cours. Titre : « Haven est a toi ».
9. **LE MODE LIBRE.** Une PORTE DE HAVEN a fabriquer (recette en Arcencium, a ajuster).
   Posee dans son monde, elle mene a son appartement ; la porte de l'appartement
   ramene a celle qu'on a posee. Les armes de Jak restent dans Haven (confinement
   actuel).

La ville est COMMUNE a tous les joueurs du serveur : l'invasion de la deuxieme arrivee
vaut pour tous ceux qui sont la ; un nouveau venu arrive dans la ville telle qu'elle
est, a l'abri dans son appartement.

### 79.3 Les neuf questions du §76, et ce que je recommande

1. **Premiers pas** : la premiere arrivee EST le lobby actuel (appartement, QG, borne) ;
   le Defi part toujours de la borne du QG.
2. **Mort pendant le Defi** : le joueur mort revient a Haven avec tout ; SA tentative
   s'arrete, les autres continuent ; le Defi est perdu quand tous sont revenus, ou au
   bout du chrono. En attendant, il peut faire des quetes : « deux gameplays ».
   Autre choix : garder la regle d'aujourd'hui (§65 : la tombe, le retour au village),
   et seule la fin du Defi ramene a Haven.
3. **Porte de fin** : a la mort du boss, au centre de l'arene, pour toute l'equipe ;
   ouverte tant qu'il reste quelqu'un ; rapatriement automatique apres 5 minutes.
4. **Coffre du QG** : individuel, a la maniere de Lootr (deja dans le modpack), une
   seule fois par joueur ; ensuite, l'arme fait partie de sa progression.
5. **Quetes a plusieurs** : la ville reste envahie tant qu'une quete est en cours ; un
   joueur qui choisit une quete la PROPOSE aux autres (carte « Rejoindre »), et la
   reussite compte pour tous ceux qui l'ont rejointe ; une quete a la fois par joueur.
   Autre choix : chacun pour soi.
6. **Droit du bouton** : par joueur -- toutes les quetes des heros ET les douze armes ;
   le bouton dit ce qui manque ; pendant une quete en cours, il ne rend pas la paix.
7. **Les PNJ** : les cinq du §71 ; Torn d'abord, puis les quatre mentors ensemble apres
   la premiere quete. Le joueur l'apprend par le titre, la carte du chat et le Carnet.
8. **Le guidage** : les deux. Un titre aux moments cles, l'objectif qui reste affiche
   en haut (panneau du mode), et le Carnet qui garde la trace ; le livre « Vous aviez
   rendez-vous au quartier general » devient la premiere page du chapitre Haven.
9. **Le portail du mode libre** : la Porte de Haven du 79.2, point 9.

### 79.4 Les animaux de Haven (§78.3)

- des chats et des chiens du jeu de base, peu nombreux (une dizaine en tout), pres des
  appartements et du marche, en ville PAISIBLE seulement : pendant l'invasion, ils se
  cachent comme les habitants ;
- des MOUETTES (Alex's Mobs) au-dessus du port et autour du palais, comme dans Jak 3 ;
- des POISSONS dans le bassin du port (Aquaculture et jeu de base), toujours ;
- des REQUINS (Alex's Mobs ou Living Things) AU LARGE, hors du bassin : qui nage trop
  loin se fait mordre, comme avec le requin Lurker de Jak 1 ;
- la PECHE : un nouveau PNJ, le PECHEUR, sur le quai (clin d'oeil a Jak 1), donne une
  canne et des contrats -- « 200 livres de poisson » grace au poids d'Aquaculture,
  « un thon », « sans te faire mordre » -- payes en bonus du Defi.

### 79.5 L'ordre de construction propose

1. **La progression par joueur et la premiere arrivee** : etapes du joueur gardees de
   partie en partie, arrivee paisible sans arme, titres et objectif affiche, chapitre
   Haven du Carnet, bouton verrouille. Remplace `ARRIVAL_MASK`.
2. **Le retour du Defi** : mort, defaite, victoire et sa porte ; deuxieme arrivee
   envahie, coffre du QG, premiere quete de Torn.
3. **Les PNJ et les quetes des heros** (§71) : l'entite, les cartes de dialogue, le
   suivi, la bascule de la ville, les recompenses.
4. **Les contrats et les vendeurs** : les bonus du Defi.
5. **Les animaux de Haven, la peche et les requins.**
6. **La Porte de Haven** du mode libre.

A part : la refonte du Defi (§66 : un monde neuf a chaque tentative, des ameliorations
plus dures, le mode libre masque), qui se branche sur l'etape 4 du parcours.

### 79.6 Ce que le joueur a decide *(21 sept. au soir)*

- **Le parcours est valide TEL QUEL** (« Oui, tel quel »), dans l'ordre de construction
  du 79.5 : on commence par le lot 1.
- **La mort pendant le Defi : COMME AUJOURD'HUI** -- la tombe et le retour au village
  (§65) ; seule la FIN du Defi, victoire ou defaite, ramene a Haven. La question 2 du
  79.3 est donc tranchee contre ma recommandation ; le point 4 du 79.2 perd son
  troisieme tiret.
- **Les quetes a plusieurs : EN EQUIPE** -- celui qui choisit une quete la propose aux
  autres (carte « Rejoindre ») et la reussite compte pour tous ceux qui l'ont rejointe.

### 79.7 Pour le lot 3 : les quetes, les PNJ et la monnaie *(idees du joueur, 21 sept. au soir)*

> « Il faudra qu'on definisse combien de quetes on met a disposition et a quel PNJ on
> les donne. [...] L'idee, c'est de faire voyager les joueurs un peu partout sur la map
> pour qu'ils la visitent. »

A DEFINIR ENSEMBLE une fois les lots en cours finis : le nombre de quetes, leur PNJ,
leurs recompenses, et les places des PNJ.

- **LES PLACES.** Un PNJ dans la SALLE DE TIR -- « actuellement elle ne sert a rien » :
  une raison d'y aller (c'est Tess, l'armuriere, au stand de tir du §71). Un PNJ SUR UN
  BATEAU, dans l'eau de la ville : une raison d'aller dans l'eau (le Pecheur du §79.4 ?).
  Les autres PARTOUT dans la ville, pas trop proches les uns des autres.
- **LA MONNAIE : LES ORBES PRECURSEURS.** Les quetes paient en orbes -- « la fameuse
  monnaie de Jak, les gemmes orange rondes qu'on est cense recuperer pour debloquer des
  secrets ». Au lieu des secrets, les orbes ACHETENT LES ARMES, puis plus tard des
  AMELIORATIONS (a definir ; exemple du joueur : les munitions illimitees). Cela change
  le plan du §71, ou la quete donnait l'arme elle-meme.
- **DES ORBES PARTOUT DANS LA VILLE**, a ramasser, pour pousser a explorer. Toutes les
  armes achetees, ils restent la monnaie des ameliorations, en plus des quetes.
- **RAPPEL** : les PNJ n'apparaissent qu'a la DEUXIEME arrivee ; la premiere, on va au QG
  lancer le mode (normal ou Defi).
- **DES QUETES DE PLUSIEURS STYLES** (ajout du joueur) : la CONDUITE des vehicules, le
  COMBAT contre les monstres, l'EAU -- aller sous l'eau, rapporter du poisson -- avec des
  DANGERS dans l'eau, « pas seulement des requins, plein de choses dangereuses ».
- **LES MOUETTES** : une quete qui consiste a en tuer ; et une reaction drole -- des
  qu'une mouette est touchee, UNE ARMEE DE MOUETTES s'envole dans tous les sens et
  attaque parfois les joueurs (comme les cocottes de Zelda).

- **LA BOUTIQUE** (le joueur, « encore une meilleure idee ») : terminer une quete paie
  en orbes ; les orbes ACHETENT, au choix, des ARMES, des AMELIORATIONS, ou des BONUS
  pour le mode Defi ou le mode libre. Les achats se font dans la SALLE DES ARMES, chez
  un PNJ VENDEUR : « le shop de la map ». Trois sortes de PNJ, donc : le vendeur, les
  donneurs de quetes, et les simples habitants. Cela remplace les vendeurs du §66 (au
  marche, apres une defaite) et la quete qui donnait l'arme (§71). **La salle des armes
  EST la salle de tir** (confirme par le joueur) : le stand de tir du §71, ou l'on mettait
  Tess, l'armuriere -- elle ferait une vendeuse toute trouvee.

Mes propositions, a trier avec lui :

- conduite : le TAXI (un habitant a deposer a l'autre bout de la ville, en temps
  limite -- nos voitures ont des places passager) ; ARRETER UN CHAUFFARD (une voiture
  du trafic marquee, a percuter trois fois : les chocs existent deja) ; la LIVRAISON
  fragile (un colis qui casse au premier choc trop fort) ;
- combat : NETTOYER UN QUARTIER (tous les monstres d'une zone), TENIR le port une
  minute, une ELITE a abattre (§71) ;
- tir : les EPREUVES DE LA SALLE DE TIR avec medailles BRONZE, ARGENT, OR, comme les
  parcours de tir de Jak 3 (`levels/gungame`) -- l'or paie plus d'orbes ;
- eau : PLONGER pour des orbes ou des coffres engloutis au fond du port ; les dangers
  -- requins (Alex's Mobs, Living Things) ; des MEDUSES et des PIRANHAS existent deja
  (Aquaculture ; rien ne dit qu'ils mordent : a rendre dangereux) ; des courants qui entrainent ; et le
  large garde par un requin geant, comme le Lurker de Jak 1 ;
- mouettes : les mouettes d'Alex's Mobs VOLENT DEJA la nourriture des mains : une
  quete « rattraper la mouette voleuse » va de soi ;
- ville : RETROUVER LES CHATS PERDUS d'un habitant (les chats de Haven, §79.4), et la
  PATROUILLE des douze points d'eco (§71).

## 80. Lot 1 du parcours : la premiere arrivee, le guide, le bouton verrouille *(21 sept. 2026)*

Le lot 1 du §79.5, code le soir de la validation du parcours.

### 80.1 La fiche de parcours, et l'arme qui la suit

- **`haven/journey/HavenProgress`** : une fiche par joueur, DANS LE MONDE
  (`<monde>/emeraldweapons/haven_parcours.json`), comme la Specialisation : les formes
  debloquees du Morph Gun, la premiere arrivee faite, le QG rejoint, les departs, les
  quetes faites (lot 3). Elle survit a la partie. Les cobayes des bancs ont une fiche
  TEMPORAIRE, jamais ecrite.
- **L'arme appartient au joueur, plus au lobby** (`MorphGunKeeper`). `ARRIVAL_MASK`
  n'existe plus (`GunForm.ALL_MASK`, les douze, reste pour les cobayes et l'operateur) :
  un joueur sans forme n'a PAS d'arme (retiree s'il en avait une) ; les formes de
  l'arme suivent celles de la fiche a chaque passage du gardien, dans les deux sens
  (`MorphGunData.syncOwned` : une forme tenue perdue ramene au Scatter Gun, sans
  transformation a jouer).

### 80.2 La ville paisible, le bouton verrouille

- **PAISIBLE PAR DEFAUT** : un etat neuf, et chaque reouverture du lobby. Un monde
  d'avant (envahi, sans la marque « Parcours » dans `HavenInvasionState`) repasse UNE
  fois en paisible a la lecture : on n'y reviendrait pas sans arme au milieu d'une
  invasion.
- **LE BOUTON DU QG n'obeit qu'a la MAITRISE** : les douze armes, et plus tard les
  quetes des heros (`HavenProgress.REQUIRED_QUESTS`, vide au lot 1). Le refus le dit
  (« il t'en manque 12 »), avec un « non » de villageois, sans consommer le delai ;
  l'operateur en chantier passe outre. Les messages d'arrivee ne presentent plus le
  bouton a tout le monde.

### 80.3 Le guide

`haven/journey/HavenJourney` :

- **premiere arrivee** : deux secondes apres la teleportation (le terrain se charge
  d'abord), le titre « Bienvenue a Haven », sous-titre « Vous aviez rendez-vous au
  quartier general », un carillon ; une seule fois par joueur et par monde. UN TITRE
  NE REVIENT PAS A LA LIGNE et s'ecrit quatre fois plus gros que le texte (le
  sous-titre, deux fois) : a l'echelle d'interface 4 du joueur, la phrase deborde en
  titre (~230 points de police x 4) et tient en sous-titre ; la distance et la
  direction sont dans la barre, dont chaque texte fait moins de 360 points (426 de
  large a l'echelle 6, 2560 pixels) ;
- **l'objectif en haut au centre** -- une barre a lui, le centre etant libre dans
  Haven (ni siege ni Maree ; le chronometre est en haut a gauche) :
  « Objectif : rejoindre le QG, le bar du Hip Hog -- N blocs vers X » (bleue, se
  remplit en approchant) ; au premier pas dans le Hip Hog, un message et une cloche,
  puis « lancer la partie a la borne, au bout du comptoir -- vitre rouge : le Defi »
  (rouge) ; apres son vote, « la partie part quand tout le monde a vote » (jaune).
  Rien en chantier, dans l'atelier ni ville fermee ; la barre part avec le joueur ;
- **le Carnet** : un chapitre « Haven » dans le livre de FTB Quests, avant celui du
  mode (`tools/quests_book.py`, `haven.snbt`) -- « Vous aviez rendez-vous au quartier
  general » (le livre voulu par le joueur au §76), « Le quartier general », « Le
  depart » -- coche par les succes caches `carnet/haven_arrivee`, `haven_qg`,
  `haven_depart`.

### 80.4 Les commandes, et ce que ca change en jeu

`/arcencium haven parcours [joueur]` (la fiche), `... armes <joueur> toutes|aucune|scatter`,
`... maitrise <joueur>`, `... remise <joueur>` (nouveau venu, succes du Carnet retires).

**TANT QUE LES LOTS 2 ET 3 N'EXISTENT PAS**, un joueur sans fiche arrive SANS ARME
dans une ville paisible, et personne ne peut encore gagner d'arme : le coffre du QG
est au lot 2, les quetes au lot 3. Pour essayer les armes et l'invasion :
`/arcencium haven parcours <joueur> maitrise`.

### 80.5 Les bancs

Tous verts le 21 sept. au soir : **parcours 23** (nouveau), haven 11, vote 36,
salles 26, atelier 17, vehicules 149, **invasion 48** (un controle de plus : le clic
d'un joueur sans la maitrise est refuse, la ville reste envahie), armes 178. Le banc
des armes n'a pas bouge : ses cobayes recoivent une fiche temporaire aux douze formes
(`MorphGunKeeper.addSubject`). Premiere version du banc du parcours : KO sur un chemin
sans dossier parent (`server.getServerDirectory()` est relatif sur le serveur
d'essai) -- l'ecriture passe maintenant par le chemin absolu.

### 80.6 Vu a l'ecran, et ce que ca a change

Deux prises nouvelles de l'automate de photos, INTERFACE VISIBLE (« haven:accueil »,
« haven:qg ») dans une copie jetable du monde du serveur d'essai
(`EMERALDWEAPONS_PHOTOS_MONDE=haven_photos`) : le joueur de dev y arrive comme un
nouveau venu.

1. **Le titre ne se voyait pas.** La photo d'arrivee montrait « Chargement du
   terrain... » plus de huit secondes apres l'arrivee : le titre, envoye a deux
   secondes, se jouait SOUS l'ecran de chargement. Le titre est maintenant un message
   a nous (`HavenTitlePayload`) que le client joue une fois l'ecran ferme, apres trois
   secondes de monde (`client/HavenJourneyClient`), le carillon compris.
2. **En plein ecran a l'echelle 6** : sous-titre coupe aux deux bords, fin de la barre
   sous la minicarte de JourneyMap. Titre « Bienvenue a Haven », sous-titre « Rendez-vous
   au quartier general » (la phrase entiere reste le titre de la page du Carnet), barre
   sans « Objectif : » -- « Le QG, bar du Hip Hog : N blocs vers X », « La borne du
   comptoir : vitre rouge pour le Defi », « Vote enregistre : depart quand tous ont vote »
   -- et la ligne « Rejoins le QG » au-dessus de la barre d'objets, doublon de la barre,
   retiree.
3. **A l'echelle 4 du joueur** (`options.txt` du profil) : tout tient, rien ne se
   chevauche -- titre et sous-titre au centre, chat en bas a gauche, barre en haut,
   minicarte a droite. Le Hip Hog est tres sombre : les lumieres de l'atelier (§78.4)
   le changeront.

## 81. Lot 2 du parcours : le retour du Defi, la ville envahie, le ratelier du QG *(plan du 21 sept. au soir)*

Le lot 2 du §79.5, choisi par le joueur juste apres l'installation du lot 1 (« Lot 2
d'abord »). Ce qu'il fait :

1. **LE RETOUR DU DEFI.** Aujourd'hui, une partie finie ne ramene nulle part : il faut
   `/arcencium haven ouvrir`. Desormais, en mode Defi :
   - DEFAITE (le chrono a zero) : apres le titre, tout le monde revient a Haven ;
   - VICTOIRE (le boss tombe) : une PORTE s'ouvre au centre de l'arene pour toute
     l'equipe ; qui y entre rentre a Haven ; quand tous sont rentres, ou au bout de
     cinq minutes, le lobby se rouvre et chacun retrouve son appartement.
   La mort pendant le Defi reste comme aujourd'hui (§79.6). Le Monde ouvert ne change
   pas : sa victoire relance un cycle, et sa porte de retour est le lot 6.
2. **LA DEUXIEME ARRIVEE.** Au premier retour d'un joueur, la ville est ENVAHIE. Titre
   « Haven a ete envahie », sous-titre « Une arme t'attend au QG » (joue par le client,
   comme celui du lot 1) ; objectif en haut : le QG.
3. **LE RATELIER D'ARMES DU QG** (choix du joueur : pas un coffre de Minecraft) : aux
   textures du Hip Hog -- celles du socle de la borne --, le Morph Gun pose dessus.
   Un clic donne le Scatter Gun, une seule fois par joueur (sa fiche de parcours) ;
   avant le premier depart, il reste ferme. Place : DERRIERE LE COMPTOIR, pres de la
   borne et du bouton (le joueur pourra le deplacer dans l'atelier). RENDU MONTRE AU
   JOUEUR AVANT LA POSE.
4. **REPRENDRE LES RUES** (choix du joueur) : objectif en haut, 25 monstres a tuer EN
   EQUIPE ; atteint, la ville redevient paisible, et le titre annonce la suite (les PNJ
   du lot 3). Au lot 3, Torn le donnera comme premiere quete.

A regler en chemin : l'allure de la porte de victoire (rendu a montrer aussi) ; le kit
de depart qui REMPLACE l'inventaire au depart suivant (contraire au « on garde tout »
du §66) reste pour la refonte du Defi.

### 81.1 Ce qui est fait *(21 sept., nuit)*

- **LE RATELIER** (`HavenGunRackBlock`, `HavenRack`, rendu `HavenGunRackRenderer`) : le
  modele « sur pied » choisi par le joueur sur photos, pose par le mod comme la borne et
  le bouton (ville finie, phase ACCUEIL) en cellule (331, 69, 166), sur le socle
  d'andesite colle derriere le comptoir, deux cellules a l'ouest du bouton, tourne vers
  les clients -- place lue sur une vue du dessus du Hip Hog. Clic droit : ferme avant
  le premier depart (« il s'ouvrira a ton retour du Defi »), puis le Scatter Gun une
  fois (fiche de parcours), puis « deja avec toi ». Etape du Carnet `haven_arme`.
  ECART : sa place est FIXE, comme la borne ; le releve de l'atelier l'ignore
  (`JakCityCapture.managed`). Le deplacer demande de changer `HavenRack.CELL`.
- **LE RETOUR** (`HavenReturn`, branche dans `Finale.defeat` et `Finale.victory`), pour
  un Defi parti de la ville (phase PARTI) : defaite -> 130 tiques (le titre de fin se
  lit), puis la reouverture du lobby -- celle de `/arcencium haven ouvrir`, EN GARDANT
  les appartements. Victoire -> la PORTE PRECURSEUR (`HavenGateBlock`) la ou le boss
  est tombe (sol libre a 8 blocs au plus ; un boss mort en l'air : pres du joueur le
  plus proche), tournee vers ce joueur ; qui
  s'en approche a 1,4 bloc rentre dans son appartement et attend ; le dernier a entrer,
  ou les cinq minutes, rouvrent le lobby. Rappel de la porte (distance, direction,
  temps restant) dans la barre d'action. ECART : « au centre de l'arene » est devenu
  « la ou le boss est tombe » -- au coeur du combat, la ou l'equipe se tient. Rien
  n'est sauvegarde : au demarrage, un Defi fini dans un monde parti de la ville rouvre
  le lobby, et une porte orpheline s'efface d'elle-meme.
- **LA DEUXIEME ARRIVEE** (`HavenJourney.reopenMode`, `HavenInvasion.reopened`) : a toute
  reouverture du lobby, la ville est ENVAHIE si un joueur present revient d'un Defi
  sans avoir repris les rues, PAISIBLE sinon -- applique AVANT le placement, puisque
  l'arrivee lit le mode pour son titre. Titre « Haven a ete envahie » / « Une arme
  t'attend au QG » (clairon), une fois (fiche : `envahie`).
- **LES OBJECTIFS** : « Ton arme, au QG : N blocs vers X » (barre rose ; dans le bar :
  « Ton arme : le ratelier, derriere le comptoir »), puis « Reprendre les rues : n / 25
  monstres » (barre rouge). Les monstres de Haven tues par un joueur comptent tant
  qu'un joueur present attend la reprise (compte de la ville, `HavenInvasionState`,
  garde d'une partie a l'autre). A 25 : chaque joueur present a repris les rues (fiche
  `reprise`, Carnet `haven_reprise`), titre « Les rues sont a vous » / « Des habitants
  ont besoin de toi », la ville redevient paisible. Ensuite, les objectifs du lot 1.
- **LA MAITRISE A LA COMMANDE** comprend desormais les rues reprises : un joueur a qui
  l'operateur l'a donnee ne voit pas la ville envahie. Nouvelle commande
  `/arcencium haven parcours retour <joueur>` : le joueur tel qu'il revient de son
  premier Defi (puis `haven ouvrir`), pour essayer le lot 2 sans jouer un Defi.
- **BANC** `parcours` : 40 OK (23 du lot 1, 17 du lot 2 : ratelier, mode a la
  reouverture, titre une fois, objectifs, 25 monstres, invasion au bouton qui ne compte
  pas, maitrise, defaite, porte -- attente, dernier entre, cinq minutes --, Monde ouvert).

### 81.2 La porte choisie, et deux transports pour plus tard *(21 sept., nuit)*

Trois modeles montres en photos (de biais le jour et la nuit, puis chacun de pres,
shaders actifs) : l'anneau, le portail du warp gate, l'arche. Le joueur :

> « L'anneau, mais il est un peu petit, il faudrait l'agrandir de 20 %. Garde les deux
> autres modeles de portes. L'arche permettrait par exemple de passer d'un bout de la
> ville a l'autre (avec un cooldown pour eviter les spams abuse) et le portail
> permettrait de monter aux etages superieurs des deux tours de la ville. »

- **L'ANNEAU est la porte de la victoire**, agrandi de 20 % (`RING_SCALE` : 3,7 blocs de
  haut et de large ; on la passe a 1,4 bloc de son centre ; sa place demande quatre
  cellules d'air).
- **L'ARCHE et le PORTAIL restent** dans le bloc (`STYLE`), pour deux transports a
  faire plus tard dans Haven : l'arche relie les deux bouts de la ville, avec un delai
  par joueur contre les abus ; le portail monte aux tours et en redescend.
- **Les « etages » des tours**, mesures dans le volume de la ville (`ctyport.jakv`,
  coupes verticales du 21 sept.) : les deux tours du large, reliees par le pont, sont des
  COQUES CREUSES de Jak 3 -- aucun etage a l'interieur, le jeu ne les faisait pas
  visiter. On peut s'y tenir a quatre hauteurs (cellules du volume ; monde = + 5) : le
  quai au pied (65), une corniche etroite a mi-hauteur (101, deux a trois blocs), la
  grande terrasse en croix (122, quatre bras d'une vingtaine de blocs -- la plate-forme
  de Samos du §71) et le rebord du sommet (155). Les deux fleches hautes du nord, pres du
  bras central, sont des aiguilles decoratives, sans palier. Un portail-ascenseur aurait
  donc trois arrets utiles par tour : le pied, la terrasse, le sommet.

## 82. Les transports de Haven : l'arche et le portail *(21 sept., nuit)*

> « Fais l'arche et le portail pour que je teste le tout. »

`HavenGates` pose et fait marcher les deux modeles de porte gardes au §81.2 :

- **L'ARCHE**, une a chaque bout du fer a cheval : a la pointe nord du bras ouest (cellule
  60, 62, 100, pres des appartements) et a celle du bras est (1180, 62, 100), tournees vers
  le sud. On la traverse A PIED (en vehicule : « Descends de ton vehicule ») et l'on
  ressort deux blocs devant l'autre, dos a elle. Recharge de VINGT SECONDES par joueur
  (`ARCH_COOLDOWN`), dite dans la barre d'action. En s'approchant, la barre d'action dit
  ou elle mene.
- **LE PORTAIL**, un plateau a chaque arret des deux tours du large : quai du pied
  (cellule y 66), terrasse en croix (123), anneau du sommet (156), tous au nord de la
  tour, cote ville. Debout dessus, on REGARDE EN HAUT une seconde pour monter a l'arret
  suivant, EN BAS pour descendre (la barre d'action le rappelle) ; a l'arrivee il faut
  detourner le regard avant de repartir. La dalle du plateau porte (3,5/16) ; montants de
  2,3 blocs, au-dessus de la tete ; la colonne de lumiere ne se dessine pas quand la
  camera est dedans (elle teintait toute la vue). Dans Haven, seuls les monstres
  blessent : tomber de la terrasse ne coute rien.
- Poses et retires comme la borne et le ratelier (ville finie, phase ACCUEIL), ignores par
  le releve de l'atelier. L'operateur en chantier ne les declenche pas.
- Places choisies sur les cartes du volume (`ctyport.jakv`) : sol plein sous 3 x 3 (5 x 5
  pour les arches), quatre ou cinq cellules d'air. Verifiees en jeu (photos du 21 sept. :
  les deux arches, les plateaux du pied, de la terrasse et du sommet ; le vrai client
  passe l'arche et monte au portail). Banc `parcours` : 43 OK.

## 83. Les retours du 22 septembre : agenda, Battue, Aurore, forge, coffres, bouclier, ailes, voitures

> « J'ai conduit un vehicule et meme en etant dans les airs, des fois, il y avait des
> collisions avec rien du tout [...] il y a un peu trop de messages dans le chat quand
> j'arrive [...] j'aimerais qu'on mette en place un systeme de quete, entre guillemets
> [...] la cible ne fuit pas du tout, et personne ne la defend [...] on voit tous les
> monstres, un peu comme un wall hack [...] j'ai pu passer en un seul evenement mon arbre
> de +1 a +10 [...] un bouclier avec notre nouveau materiau [...] je n'ai pas le vol en
> mode elytra. »

Choix du joueur (22 sept.) : l'Aurore devient **le Grand Froid** ; la forge prend les
**deux options** (chances et Heure Doree, metal perdu) ; les coffres suivent **l'avancee** ;
la barre d'objectif **reste**, reliee a l'agenda.

### 83.1 L'agenda de Haven, et l'equipe au QG

- **Plus de messages a l'arrivee** (`HavenArrival.arrive`) : l'appartement, la distance du
  QG et l'etat de la ville ne s'ecrivent plus dans le chat, qui couvrait le titre du
  centre. L'appartement et le prochain rendez-vous sont dans l'agenda ; le seul
  avertissement qui reste (difficulte Paisible, qui empeche l'invasion) passe APRES le
  titre, par la file des messages differes de `HavenJourney` (`later`, `AFTER_TITLE` =
  260 tiques).
- **L'agenda** (`HavenAgenda`, objet `haven_agenda`) : donne a la premiere arrivee A LA
  PLACE du dictionnaire des animaux d'Alex's Mobs, rendu a chaque arrivee s'il manque.
  Clic droit : l'ecran de livre du jeu (`HavenAgendaPayload`), deux pages -- le prochain
  rendez-vous (« Rendez-vous au quartier general, le bar du Hip Hog, pour discuter avec
  l'equipe », puis attendre l'equipe, choisir le mode, l'arme, la reprise) et le carnet
  de route coche. Alex's Mobs donne son livre a la connexion si le drapeau
  `PlayerPersisted.alexsmobs_has_book` manque : on le pose, et l'on retire le livre s'il
  etait deja la (la pose dans l'appartement se fait une tique apres la connexion).
- **L'equipe au QG** : dans le bar, l'objectif est « l'equipe arrive (n sur N) » (barre
  jaune) tant que toute l'equipe n'y est pas passee dans ce lobby ; ensuite « la borne du
  comptoir : Defi ou Monde ouvert » (barre violette), sans pousser l'un plus que l'autre.
  Quand tous sont dans le bar ENSEMBLE (et que personne n'a vote), le titre « L'equipe est
  reunie -- Quel mode voulez-vous jouer ? » et une ligne qui rappelle les deux vitres. On
  compte ceux deja passes au QG, pas ceux presents : un joueur seul qui ressortait lisait
  « l'equipe arrive (0 sur 1) » (banc parcours).
- La borne votait deja les deux modes (vitre bleue : Monde ouvert, rouge : Defi).

### 83.2 La Battue : seule la Proie brille, de pres, et elle se defend

- **Plus de detourage general** : tout ce qui vivait brillait a travers les murs, en
  blanc ou en rouge (monstres, animaux, villageois), et pendant un sanctuaire on ne
  distinguait plus les gardes a tuer. `WeatherEffects.tickBattue` ne pose plus de lueur ;
  `BattueScene.paint` ne range plus que la Proie, dans l'equipe d'or. Le critique
  d'embuscade reste (le tambour le prepare) ; les monstres gardent toute leur vue (plus
  de -70 % de portee de detection).
- **La Proie ne brille qu'a moins de 24 blocs** d'un joueur (`BattueHunt.PREY_SIGHT`) ; son
  nom ne s'affiche plus en permanence (il se lit en la visant) ; plus de losange a
  l'ecran (`VeinMarkerClient` saute `KIND_PREY`). De loin, le seul repere est la ligne
  « Proie » du panneau de gauche.
- **Elle fuit et se defend** : 80 PV (60), fuite a 32 blocs et plus vite, PANIQUE quand
  on la touche (PanicGoal) avec une poussee de Vitesse II a chaque coup, et une **garde
  de quatre monstres** de la phase (vivier des sieges, equipement de phase, casque de cuir
  contre le soleil de l'aube, sans chance de le lacher) qui la suit a dix blocs et
  disparait a la fin.
- **Plus de monstres, plus pres** (`Prowl`) : pendant la Battue, trois fois le vivier, a
  24-48 blocs au lieu de 48-96, quatre poses par passe.
- Les lueurs laissees par les anciennes Battues s'eteignent quand leur troncon se
  recharge ; une Proie ou un garde d'une Battue finie ne revient pas (`BattueHunt.onJoin`).
  Les yeux des Echos gardent leur lueur.

### 83.3 L'Aurore : le Grand Froid

Dehors (lumiere du ciel entiere) pendant l'Aurore, on gele : le gel de la neige poudreuse
du jeu (`AuroreCold`), qui monte d'une tique toutes les deux -- quatorze secondes pour
geler tout a fait --, avec le givre a l'ecran et le pas qui ralentit a mesure ; gele, un
coeur toutes les deux secondes (le cuir ne protege pas). Sous un toit, sous terre, ou a
trois blocs d'un feu (feu de camp allume, feu, lave, magma, four allume), il fond. Le
souffle fume, et une ligne au-dessus de la barre d'objets dit ou s'abriter (a mi-gel,
puis gele, au plus toutes les dix secondes). L'annonce : « Le Grand Froid tombe : dehors,
on gele. Descendez miner, les filons se montrent. »

### 83.4 La forge : les trois derniers crans

- Chances vers +8, +9, +10 : **18, 9 et 4 %** (26, 18, 10) ; l'Heure Doree n'y ajoute plus
  que **5 points** (15 avant, 15 toujours en dessous).
- **Un echec vers +8, +9 ou +10 emporte le metal** (diamant, netherite, Arcencium) en plus
  de la Pierre ; jusqu'a +7, il est toujours rendu. Message et infobulle le disent.
- Simulation (20 000 montees ; `/arcencium upgrade sim 10` rejoue la meme loi en jeu) : un +10 en
  partant de zero demandait 29 Pierres en mediane (18 a l'Heure Doree), 11 diamants,
  2 netherite et 6 lingots d'Arcencium ; il en demande **47** (30 a l'Heure Doree), et en
  moyenne **43 diamants, 22 lingots de netherite et 148 lingots d'Arcencium** (34, 14 et 67
  a l'Heure Doree). Un +10 redevient un evenement ; si c'est trop, c'est la table ODDS et
  `Upgrade.HARD_FROM` qu'on touche.

### 83.5 Les coffres des sanctuaires suivent l'avancee

Le palier d'un coffre venait de l'ordre de POSE des ancres : le premier sanctuaire visite
pouvait etre le plus riche. Une seule table, `chests/sanctuary` (`tools/sanctuary_loot.py`),
dont chaque tirage porte la condition `emeraldweapons:sanctuaries_taken`
(`SanctuariesTakenCondition`) lue a l'ouverture, pour chaque joueur (Lootr) :

- **aucun sanctuaire pris** : le palier MODESTE -- l'ancien palier 1, fer et or divises
  par huit, diamant et Eclats du Destin par quatre ;
- **un pris** : l'ancien palier 2 ; **deux ou plus** : l'ancien palier 3, le plus riche ;
- un cycle fini du monde ouvert compte pour trois ; les anciennes tables
  `sanctuary_tier1..3` renvoient a la nouvelle (coffres deja poses).

Moyennes par coffre (banc, 400 tirages) : premier visite -- fer 0,83, or 0,26, diamant
0,07, Eclats 1,78 (environ 23 fer, 8 or, 2 diamants et 50 Eclats par sanctuaire de 28
coffres, contre environ 166, 66, 7 et 196) ; deuxieme -- diamant 3,4, Eclats 7,6 ;
troisieme -- diamant 4,3, netherite 1,25, Arcencium 2,2. Les six Eclats garantis par
coffre (12 sept.) etaient ecrits a la main dans les tables : le generateur les porte.

### 83.6 Le bouclier d'Arcencium

`arcencium_shield` (`ArcenciumShieldItem`) : la silhouette du bouclier du jeu en modele
JSON (les boites de `ShieldModel` retournees comme le fait `scale(1, -1, -1)`, et les
transformations d'affichage de `item/shield.json`), une texture de l'atlas des objets qui
s'anime -- la matiere de l'armure (`refs/arcencium_material_ref.png`), fissures qui
tournent, gemme prismatique au centre (refait au §118). Recette : `A F A / A S A
/ . A .` (cinq lingots, une fibre de Prisme, un bouclier ordinaire). Trois choses de plus
que le bouclier de bois, aucune ecrasante :

- **parade immediate** : il pare des qu'il est leve (le jeu attend cinq tiques ; l'usage
  commence avec cinq tiques d'avance, `LivingEntityUseItemEvent.Start`) ;
- **riposte prismatique** : un coup de melee pare renvoie un coeur de degats et une
  poussee, au plus une fois par seconde ;
- **deux fois plus solide** (672), repare a l'Arcencium. La hache le desarme comme les autres.

### 83.7 Les ailes +20 : le vol d'elytre

Au +20, apres le double saut, un second appui sur Saut en l'air deploie les ailes : le vrai
vol d'elytre du jeu, fusees comprises (`ArtifactInputClient` demande `WINGS_FLIGHT`,
`WingsFlight.start` verifie). Le jeu coupe ce vol a chaque tique si la piece de torse ne
sait pas voler (`LivingEntity.updateFallFlying`) : `WingsFlight` le retablit a la fin de la
tique du joueur tant qu'il est en l'air, et le laisse tomber au sol, dans l'eau, en selle
ou en levitation. La chute reste effacee (+15). En vol, les ailes s'ouvrent en grand et
planent sans battre. Le message du passage a +20 le dit.

### 83.8 Les voitures : les chocs contre rien

Enquete (agent, 22 sept.) : le seul son de choc (`VehicleImpacts.watch`) se jouait sur le
SERVEUR, a partir du deplacement recu du conducteur, qui vaut zero sur une tique ou aucun
paquet n'arrive (les horloges derivent) -- un choc en plein ciel, n'importe ou. Trois
corrections :

- **le client du conducteur entend les chocs de sa voiture** (`watchDriver`, sur la
  vitesse de sa simulation) et les annonce (`VehicleCrashPayload`) ; le serveur verifie
  qu'il conduit, borne la force et la cadence, et joue son et eclats pour tous ;
- **cote serveur, la voiture d'un joueur ne bute plus contre les autres vehicules**
  (`canCollideWith`) : le serveur revalidait chaque deplacement contre ses positions du
  trafic, quelques blocs en avance sur ce que voit le client, et renvoyait la voiture en
  arriere. Les chocs entre vehicules restent (`VehicleImpacts.vehicles`) ;
- **le bord de la ville se sent** : le rideau de barrieres du bord de la grille arretait
  net une voiture lancee. Dans les douze derniers blocs, la vitesse vers le rideau est
  bornee a celle qui s'arrete pile avant lui (0,2 bloc par tique au carre, sous le seuil
  d'un choc) et le rideau scintille devant la voiture (`VehiclePhysics.cushion`).

Restent, connus et vrais : les toits pris dans la voie haute (bar du Hip Hog, plateformes
des tours, bouts des jetees) se touchent reellement, sous le ventre de la voiture.

### 83.9 Essais

Nouveau banc `partie` (`ArcenciumAutotest`, serveur d'essai sans les mods du pack) :
forge, coffres par avancee, ailes +20, bouclier (parade immediate, riposte, durabilite),
Grand Froid (dehors, sous terre, feu de camp), Battue (lueur de pres, garde de quatre,
fin, lueurs d'avant eteintes) : 16 OK. `parcours` : section 11 (agenda, equipe, reunion),
48 OK. `vehicules` : aucun choc fantome sur 150 tiques de paquets en desordre, aucune
collision serveur avec un autre vehicule, le coussin du bord en calcul.

## 84. Les portails redessines, le depart par une arche, et ou en sont les quetes *(22 sept., apres-midi)*

> « Je n'aime pas du tout les portails. Ils sont moches, mal faits et pas pratiques a
> prendre. Pareil pour les portails de teleportation et les portails qui permettent de
> remonter a la surface quand on a la meteo aurore [...] Parfois, j'ai besoin de les
> contourner et je ne sais pas quelle partie je dois contourner. Il faut les faire en
> beaucoup plus beaux. Concernant l'heure doree, le portail qui ramene a la ville, il ne
> faut pas qu'il ramene pile sur les forges. »

### 84.1 Ce qui n'allait pas

La Porte doree (Heure Doree), les Brumes etoilees et la Brume de rappel (Aurore) etaient
SIX CUBES TRANSLUCIDES EN CROIX (cinq au sol, un dessus), une texture de 16 pixels sans
animation : aucun bord lisible, et chaque bras de la croix emportait. La porte du
village se posait sur le premier sol degage au centre de l'atelier -- le DESSUS de
l'Etabli a sertir, ses bras a hauteur de tete entre la Forge et l'Autel : on la prenait
en se servant des etablis.

### 84.2 Les arches d'Arcencium

Trois formes ont ete dessinees et photographiees en jeu (vrai client, shaders), en trois
teintes : l'ANNEAU (une porte ronde debout), l'ARCHE (deux piliers et une voute en plein
cintre) et le PLATEAU (un disque au sol et sa colonne de lumiere). Metal noir de la
matiere de l'Arcencium (`refs/arcencium_material_ref.png`), fissures qui s'allument d'un
arc-en-ciel qui COURT le long du metal, voile anime a la couleur du role : OR pour
l'Heure Doree, NUIT ETOILEE pour les brumes par paires, AUBE pour le rappel.
**Le joueur a choisi l'ARCHE pour tous** (« la plus lisible : on voit exactement ou
passer »).

- `ArcPortalBlock` (formes et teintes), `ArcPortalRenderer` (dessin, outils communs dans
  `PortalMesh`, partages avec la porte de Haven), `tools/arc_porte_textures.py`
  (textures).
- `ArcPortals` : SEUL LE VOILE EMPORTE -- les pieds entre les piliers, sous la voute, a
  moins de 0,4 bloc du plan de l'arche. A cote, derriere, contre un pilier : rien. Une
  arche ne se pose que la ou elle TIENT : un passage de trois blocs sur quatre, un sol
  sous ses trois blocs, de quoi se tenir devant et derriere. On ressort 1,7 bloc devant
  l'arche d'arrivee, le dos tourne a elle.
- Poses par le jeu, les arches sont TEMPORAIRES : a l'ARRET DU SERVEUR, elles s'en vont
  toutes AVANT la sauvegarde (Heure Doree, Aurore, depart) ; et une arche que plus rien
  ne connait s'efface d'elle-meme des qu'un joueur passe pres d'elle (une entite de bloc
  ne tique pas dans un troncon sans joueur : c'est pourquoi le retrait a l'arret compte).
  La borne du vote ecarte aussi une arche orpheline posee a sa place, et l'Aurore que
  l'arret finit ne pose pas de rappel (il serait taille dans la roche pour rien). Les
  anciens cubes d'un monde d'avant s'effacent au hasard des tiques.
- HEURE DOREE (`GoldenGate`) : l'arche des champs a dix ou quinze blocs du joueur, tournee
  vers lui ; l'arche du village AU BORD DE LA DALLE de l'atelier, jamais a moins de
  quatre blocs d'un etabli, tournee vers l'atelier.
- AURORE (`AuroreCaves`) : une paire ne se leve que si ses deux arches tiennent (a deux
  blocs pres de leur lieu) ; le rappel se pose a deux ou trois blocs du joueur, ou se
  taille dans la roche naturelle devant lui (passage de trois sur quatre, jamais un
  minerai ni un bloc pose). La Chambre d'Aurore creuse sa poche contre le filon sur
  quatre de haut, pour l'arche.

### 84.3 Le depart par une arche

> « Plutot que de juste les teleporter quand ils ont choisi le defi, il faudrait faire
> apparaitre un portail qui les permettra de se teleporter dans le village de depart. »

`HavenDeparture` : a la fin du compte a rebours du vote, la borne s'en va et une arche
s'ouvre dans le Hip Hog, a sa place ou tout pres -- ROUGE pour le Defi, BLEUE pour le
Monde ouvert, les couleurs des vitres de la borne. Chacun la passe quand il est pret et
arrive au village (kit, annonce du village). Elle se referme quand toute l'equipe est
passee ; au bout de trois minutes, ceux qui trainent partent d'eux-memes. L'agenda dit
« traversez l'arche du QG », le Carnet aussi (quete « Le depart »). Sans place pour l'arche, le depart se fait d'un coup, comme
avant.

### 84.4 Ou en sont les quetes, et les animaux (question du joueur)

- Lots 1 et 2 du parcours faits, puis les transports (§82) et l'agenda (§83).
- **Lot 3 (les PNJ, leurs quetes, les orbes precurseurs, la boutique de la salle des
  armes) : pas commence** -- son contenu est a definir ensemble (§79.7 : combien de
  quetes, quels PNJ, ou, et ce qu'elles paient).
- **Lot 5 (les animaux de Haven, la peche, les requins) : pas commence** -- chats et
  chiens en ville paisible, mouettes, poissons, requins au large, le Pecheur (§79.4).

### 84.5 Monde ouvert, puis Defi : que se passe-t-il ? (question du joueur)

- On ne revient pas du Monde ouvert a la ville sans commande : seule la fin d'un Defi
  ramene a Haven ; la Porte de Haven du mode libre est le lot 6.
- Revenue par la commande et votant le Defi, l'equipe joue DANS LE MEME MONDE : meme
  carte, meme village, meme Lame (GameManager.setup la replante), les trois sanctuaires
  retires au sort ailleurs, a 900 blocs ; ce qui a ete mine ou bati reste. Au depart, le
  kit de depart remplace l'inventaire ; le personnage (niveau de Heros, ailes) est garde,
  lui, par monde. Le monde neuf a chaque Defi (§66) n'est pas fait.

### 84.6 Les outils

- La fenetre noire : le client lance par l'automate de photos (et le releve de l'atelier)
  se bloquait a la fermeture, apres celle de JEI, fenetre noire ; le joueur devait le
  tuer au gestionnaire de taches. `AutomatonExit` : si la fermeture normale n'a pas fini
  en trente secondes (quatre-vingt-dix pour l'atelier, dont le monde se sauvegarde),
  le processus s'arrete.
- L'automate de photos : prises EN MAIN (`nom@main:vue`, objet `EMERALDWEAPONS_PHOTOS_MAIN`
  : premiere personne, leve, de face, inventaire ouvert, livre ouvert -- un ecran qui met
  le jeu en pause est pris cote client), et la vitrine EN DIRECT
  (`EMERALDWEAPONS_PHOTOS_VITRINE_DIRECT=1` : l'estrade a la premiere prise, les blocs a
  la suivante, joueur deja la).
- Un piege mesure : des portails invisibles sur la vitrine venaient de la VITRINE (estrade
  videe et regarnie dans la meme tique, ou troncon pas encore dessine a une origine
  neuve), pas du jeu -- pose en direct devant la camera, l'arche et la porte de Haven
  s'affichent. Toujours regarder que l'ESTRADE elle-meme est a l'image avant de conclure.

## 85. Les quetes definies, et les animaux de Haven d'abord *(22 sept., soir)*

### 85.1 Les quetes : ce que le joueur a decide

A la question « et pour les quetes ? », la proposition complete du lot 3, tiree de ses idees
du 21 sept. (§79.7) : six personnages, dix-sept quetes, les orbes pour monnaie, la boutique
de Tess.

| Personnage | Ou | Style | Quetes |
|---|---|---|---|
| Torn | comptoir du QG | la ville | Reprendre les rues (existe) ; la patrouille des 12 points d'eco ; tenir le port une minute (se refait) |
| Tess | salle des armes | boutique et tir | la boutique ; 3 epreuves de tir chronometrees, bronze, argent, or |
| Sig | place du bras ouest | combat | la chasse (25 monstres) ; les brutes (3 en armure) ; nettoyer le marche |
| Keira | cour du bras central | conduite | les anneaux ; le taxi (un habitant a deposer, chronometre) ; le chauffard (percuter 3 fois une voiture marquee) |
| Samos | terrasse de la tour ouest | eco | les quatre ecos sans mourir ; tenir la plate-forme 60 s ; trois vagues et une elite |
| Le Pecheur | bateau dans le port | eau | la peche (200 livres) ; les coffres engloutis ; l'armee de mouettes |

Les ORBES : un compteur par joueur (pas un objet : au depart du Defi, le kit remplace
l'inventaire), garde de partie en partie ; 30 a 80 par quete, l'or double ; environ 150
caches dans la ville. Chez Tess : les onze armes, puis les ameliorations et les bonus du
Defi.

**Reponses du joueur** :
- la liste : « Oui, mais avant les quetes je veux que tu fasses les animaux dans la ville »,
  puis « Fais d'abord les animaux » ;
- les prix : PAR COULEUR -- rouge 40, jaune 80, bleu 120, sombre 200 orbes (environ 1 300
  pour les onze) ;
- l'invasion : SEULEMENT LES QUETES DE COMBAT (Torn, Sig, Samos) ; la conduite, le tir et
  l'eau se font en ville paisible ;
- l'ordre : TOUT D'UN COUP -- les six personnages et les dix-sept quetes en une livraison.

### 85.2 Les animaux de Haven

Le plan du §79.4, les ajouts du §79.7 (« pas seulement des requins, plein de choses
dangereuses », l'armee de mouettes). `haven/fauna/HavenFauna` : six roles, chacun a sa
place, peuplee comme la ville (un quota par troncon, compte par troncon de naissance,
persistant, etiquete de la generation, refuse au rechargement s'il n'est plus de la ville
d'aujourd'hui), avec un plafond de ce qui est charge par role.

| Role | Especes | Ou | Combien |
|---|---|---|---|
| Compagnons | chats, chiens (jeu de base) | six lieux : rue des appartements, devant le Hip Hog, place et arcades du bras ouest, cour du bras central, place du bras est | 13 en tout, EN VILLE PAISIBLE seulement |
| Mouettes | Alex's Mobs | tous les quais | une pour 150 cellules de quai ; 40 chargees au plus |
| Poissons | morue, saumon, poissons tropicaux ; poisson volant, ctenophore, homard, poulpe mimetique (Alex's Mobs) ; hareng, lieu, merou, thon, fletan (Aquaculture) ; hippocampe, raie manta (Living Things) | le BASSIN du port | un pour 160 colonnes, en bancs ; 110 charges au plus |
| Rivage | phoques (Alex's Mobs), crabes (Living Things) | les pontons bas du bassin | un pour 30 cellules de ponton ; 12 charges au plus |
| Dangers | requin marteau, requin lutin, squelette de poisson (Alex's Mobs) ; requin (Living Things) ; meduse (Aquaculture) | le LARGE seulement | un pour 2 048 colonnes ; 30 charges au plus |
| Armee | les mouettes de la colere | autour de qui a frappe | 18 par armee |

- COMPAGNONS : chiens apprivoises (collier de couleur au hasard, les neuf robes de loup),
  chats apprivoises deux fois sur trois (les autres, errants, s'ecartent des joueurs).
  Invulnerables ; a l'invasion, ils rentrent comme les habitants, et reviennent a la paix,
  hors de la vue des joueurs. Un compagnon trop loin de son lieu (48 blocs) s'en va et
  revient chez lui.
- LE LARGE : les dangers ne visent qu'un joueur DANS L'EAU DU LARGE, a moins de 24 blocs --
  « qui nage trop loin se fait mordre » ; au bassin, on est a l'abri ; un joueur qui sort
  de l'eau ou rentre au bassin est lache. Un danger qui passe sous le pont des tours et
  entre au bassin est ramene a sa derniere place au large -- de meme s'il se glisse sous un
  quai ou un ponton DU BASSIN (eau couverte, le bassin a quatre blocs et le large nulle
  part : un requin s'y cachait, vu au banc). Le requin marteau TOURNE
  autour de sa proie dix-huit a vingt-deux secondes avant de mordre (le but d'Alex's
  Mobs) : on voit l'aileron, on a le temps de rentrer ; le requin de Living Things et le
  squelette de poisson attaquent tout de suite. Les meduses piquent (2 points et un
  ralentissement). Le joueur qui entre au large en est prevenu dans la barre d'action,
  une fois par minute. Les dangers se tuent (les armes du Morph Gun les visent aussi).
- L'ARMEE DE MOUETTES (`SeagullArmy`) : qui frappe une mouette voit arriver dix-huit
  mouettes de tous les cotes ; elles tournent autour de lui a trois ou six blocs et, tour
  a tour, l'une fonce sur lui : elle le BOUSCULE et le pique (un demi-coeur). La limite
  est celle du joueur : « les mouettes doivent pouvoir bousculer, et pas plus de trois
  coups toutes les 1,5 secondes » -- au plus trois coups sur toute fenetre de trente
  tiques ; un coup qui ne porte pas (invulnerabilite d'un demi-coeur) ne compte pas.
  Vingt secondes, ou jusqu'a ce qu'il se mette a l'abri (appartement, Hip Hog) ;
  puis elles repartent vers le large, et trente secondes de repit. Invulnerables, comme les
  cocottes de Zelda ; les autres mouettes du coin s'envolent. Le vol est celui des
  mouettes d'Alex's Mobs, sans leurs buts, menees par leur controle de vol.

Deux choses vues en photo (vrai client, shaders), corrigees :

- UN ANIMAL APPRIVOISE SANS MAITRE RESTE ASSIS POUR TOUJOURS : le but « assis sur
  ordre » du jeu (SitWhenOrderedToGoal) fait asseoir un animal apprivoise quand son maitre
  est introuvable -- le chien restait assis au milieu de la rue. Les compagnons perdent ce
  but (a la naissance et a chaque rechargement) : ils se promenent, colliers visibles ;
  les chats gardent l'envie de s'asseoir sur un coffre ou un four.
- LES MOUETTES DE L'ARMEE BOUSCULENT : en photo, elles ont pousse le joueur de deux
  blocs, et il est tombe par un trou au bord de la rue de l'arc. Je les avais mises dans
  une equipe sans collision ; le joueur l'a refusee le soir meme (« les mouettes doivent
  pouvoir bousculer »), en fixant en meme temps la limite des coups (trois en 1,5 s). Elles
  foncent de nouveau droit sur la tete ; l'equipe, si elle traine dans un monde, est
  retiree a la premiere armee. Reste de cette photo : l'envol se replie plus pres (8 a 14
  blocs, puis au-dessus du joueur) entre les murs d'une rue etroite, ou dans un coin a
  peine charge.

### 85.3 La carte de l'eau

`tools/haven_fauna_map.py` lit le volume pose (ctyport.jakv) et ecrit
`data/emeraldweapons/jak/haven_fauna.json`, avec une image de controle
`build/jak/faune-carte.png`. L'eau libre : la surface (cellule 57) que rien ne couvre a
moins de vingt cellules -- les pontons et le pont des tours (cellules 58 a 74) couvrent,
les cables et les rails de glisse (86 a 106) non : sans cette limite, le cable de la tour
ouest coupait le bassin en deux. Le BASSIN : la plus grande etendue qui ne touche pas le
bord (214 553 colonnes) ; le LARGE : tout ce qui touche le bord (408 852 colonnes ; le
rideau de barrieres noyees occupe la premiere et la derniere colonne). Toute l'eau a six
blocs de fond (le generateur plat). Les QUAIS : les cellules de pieds de la carte de
l'invasion a trois colonnes au plus d'une eau libre, jusqu'a douze cellules au-dessus
(8 704 au bord du bassin, 10 540 au bord du large) ; les pontons bas (quatre cellules au
plus) portent les phoques et les crabes.

### 85.4 Les regles

- Degats sur un animal : compagnons, rivage et armee n'en prennent aucun ; les poissons
  seulement le sechage (un poisson echoue meurt, un autre le remplace) ; une mouette
  seulement d'un joueur ; les dangers tout. Ni butin, ni experience, ni petits.
- Degats sur un joueur (`HavenRules.playerMayBeHurt`) : les dangers du large et l'armee
  blessent, comme les monstres ; jamais dans une zone sure.
- Les vehicules ne renversent aucun animal de la ville, sauf les dangers : ils les
  ecartent, sans un point de degat.
- Ni seau, ni laisse, ni nourriture, ni apprivoisement : on regarde les animaux de la
  ville.
- Les especes d'un mod absent sont sautees (sans Alex's Mobs : ni mouettes ni armee).

### 85.5 Le banc de la faune

Le serveur des bancs tourne sans les mods du modpack (build.gradle). Le banc de la faune a
besoin d'Alex's Mobs, d'Aquaculture et de Living Things : `tools/dev_mods.py --server`
les pose dans `run-server/mods` le temps du banc, `--server --clean` les retire (les autres
bancs gardent leur ville a un seul mod). Aquaculture et Living Things ont aussi ete copies
du profil dans `run/mods` (le client de dev).

## 86. Les quetes des heros, les orbes et la boutique *(22 sept. 2026, nuit)*

Le lot 3 du parcours (§79.5), tel que le joueur l'a arrete au §85.1 : six personnages,
dix-huit quetes, les orbes pour monnaie, la boutique de Tess -- et TOUT D'UN COUP. Tout
tient dans le paquet `haven/quest` (et `haven/quest/runs` pour le deroulement de chaque
quete) ; rien n'est sauvegarde dans le monde, sauf la fiche du joueur (`HavenProgress`).

### 86.1 Les heros et le bateau

`HavenNpcs` pose SIX heros (`HavenHero`), une entite a nous (`HavenNpcEntity`, un
PathfinderMob et non un villageois : les zombies l'ignorent, et aucun metier ne s'y
accroche), invulnerable, jamais poussee, jamais sauvegardee, nommee au-dessus de la tete.
Le rendu (`HavenNpcRenderer`) est le modele de villageois du jeu, avec un type de biome et
un metier par heros -- l'armurier pour Torn, le clerc pour Tess, le forgeron d'armes pour
Sig, le forgeron d'outils pour Keira, le bibliothecaire pour Samos, le pecheur pour le
Pecheur.

| Heros | Place (cellules) | Style |
|---|---|---|
| Torn | comptoir du QG, 334 69 166 | la ville, combat |
| Tess | salle des armes, 778 66 101 | boutique et tir |
| Sig | place du bras ouest, 152 66 298 | combat |
| Keira | cour du bras central, 628 62 118 | conduite |
| Samos | terrasse de la tour ouest, 477 123 593 | eco, combat |
| Le Pecheur | sur son bateau, dans le bassin | l'eau |

Ils ne sont la QU'A PARTIR DE LA DEUXIEME ARRIVEE (« les PNJ n'apparaissent qu'a la
deuxieme arrivee », le joueur, §79.7) : il faut qu'un joueur de la ville soit revenu d'un
Defi. Toutes les vingt tiques, chaque heros dont le troncon est charge est pose s'il
manque, et ramene a sa place s'il s'en ecarte.

LE BATEAU DU PECHEUR (`HavenBoat`) : « un PNJ sur un bateau, dans l'eau de la ville, pour
donner une raison d'aller dans l'eau » (le joueur, §79.7). Cinq blocs sur neuf, coque et
pont de chene noir, bastingage de sapin, un mat et sa lanterne, deux tonneaux ; amarre au
pied de l'escalier qui descend dans le bassin sous l'arc nord, poupe ouverte sur la marche
du bas. Sa place se recalcule a l'identique depuis la carte de l'eau (§85.3) ; le retrait
rend l'eau sous la surface et l'air au-dessus.

### 86.2 La carte de dialogue, et les jetons

Un clic droit sur un heros ecrit sa carte dans le chat : son mot d'accueil, puis une ligne
par quete -- ✓ faite (avec sa medaille), ⟳ en cours, ▶ a faire, ✗ fermee tant que la
precedente n'est pas faite -- et ce qu'elle paie. Chez Tess, une ligne `[Boutique]` ; sur
la quete en cours, `[Abandonner]`.

LES BOUTONS DU CHAT SONT DES JETONS (`HavenCards`). Un ClickEvent ne sait lancer qu'une
commande, et `/arcencium` est reservee a l'operateur : chaque bouton pose un jeton au
hasard -- (joueur, action, expiration) -- et lance `/carte <jeton>`, commande OUVERTE A
TOUS mais qui ne fait rien d'autre que retrouver le jeton. Un jeton n'appartient qu'a un
joueur, vaut cinq minutes (une minute pour « Rejoindre »), et ne sert qu'une fois.

### 86.3 Le deroulement d'une quete

`HavenQuests` tient les quetes en cours ; chaque quete a sa sous-classe de `QuestRun`.

- UNE QUETE A LA FOIS par joueur, et un seul deroulement de chaque quete a la fois : qui
  arrive pendant qu'elle court la REJOINT (carte « Rejoindre » proposee a toute la ville
  quand quelqu'un accepte).
- L'INVASION SEULEMENT POUR LE COMBAT (choix du joueur) : les quetes de Torn, Sig et Samos
  envahissent la ville le temps de la faire, et le bouton du QG ne rend pas la paix tant
  qu'une quete de combat court. La paix revient a la fin, si c'est la quete qui avait
  envahi.
- LA BARRE D'OBJECTIF du guide (`HavenJourney`, objectif `QUETE`) montre la quete, son
  heros et son avancement tant qu'elle dure.
- LES REPERES (`QuestMarkers`, paquet `QuestMarkersPayload`, rendu `QuestMarkersClient`) :
  colonne de lumiere, anneau oriente, cercle de zone, dessines a travers les murs comme la
  pulsation des ancres. Ils ne partent qu'au changement, et s'effacent a la fin.
- LES RECOMPENSES, en orbes : la premiere reussite paie ; le contrat du port se refait et
  paie a chaque fois ; un coup de main sur une quete deja faite paie DIX orbes ; les
  epreuves de tir paient a la medaille, et refaire mieux paie la difference.
- LES ECHECS ont leur mot : le temps, la zone lachee, une mort, un score trop bas, le
  client perdu, la carte manquante, l'abandon. Un arret du serveur, la fermeture de la
  ville ou un depart annulent tout et retirent ce qui avait ete pose.

### 86.4 Les dix-huit quetes

| Heros | Quete | Orbes | Limite | Ce qu'elle demande |
|---|---|---|---|---|
| Torn | rues | 40 | -- | les rues reprises du lot 2, comptees ici (et payees au retour) |
| Torn | patrouille | 60 | 10 min | passer aux douze points d'eco |
| Torn | port | 25, se refait | -- | tenir la place du port une minute (vagues toutes les 8 s) |
| Sig | chasse | 40 | -- | 25 monstres au Pulvérisator, et a lui seul |
| Sig | brutes | 60 | 6 min | trois brutes en armure de diamant, 60 PV, glowing |
| Sig | marche | 50 | 5 min | dix-huit monstres poses au marche |
| Keira | anneaux | 50 | -- | dix anneaux sur la voie haute, 2 min 30 a partir du premier |
| Keira | taxi | 40 | 10 min | un habitant d'une place a l'autre, 3 min de trajet |
| Keira | chauffard | 50 | 3 min | percuter trois fois une voiture du trafic |
| Tess | tir1 | 30 a 60 | 5 min | cibles fixes, une minute |
| Tess | tir2 | 30 a 60 | 5 min | cibles mobiles |
| Tess | tir3 | 30 a 60 | 5 min | cibles lointaines, plus breves |
| Samos | ecos | 60 | 8 min | les quatre couleurs d'eco sans mourir |
| Samos | plateforme | 60 | -- | tenir la terrasse une minute (avec des phantoms) |
| Samos | elite | 80 | -- | trois vagues, puis une elite de 200 PV en netherite |
| Pecheur | peche | 50 | -- | deux cents livres de poisson |
| Pecheur | coffres | 50 | 10 min | six coffres au fond, trois au bassin, trois au large |
| Pecheur | mouettes | 40 | -- | dix mouettes des quais |

LA PECHE a ses propres poids : Aquaculture ne pese pas ses poissons dans le profil, donc
chaque espece a ses deux bornes (la morue cinq a seize livres, le thon jusqu'a deux cent
cinquante), tirees plus souvent pres de la petite ; ce qui n'est pas un poisson ne pese
rien. La canne du Pecheur (Appat III, Chance de la mer I) est remise a qui n'en a pas.

LES COFFRES sont des coffres gorges d'eau poses au fond reel de la colonne, tires dans la
carte de l'eau (cinq a quatorze blocs de fond, quarante blocs entre eux, et au large a
moins de quarante blocs d'un quai) ; ils ne sont poses que quand leur troncon est charge,
et le nettoyage rend l'eau. Ouvrir un coffre paie CINQ orbes a qui l'ouvre. Le Pecheur
prete son souffle : respiration aquatique tant qu'on est dans l'eau.

LES MOUETTES : la quete rend les mouettes visables par le Morph Gun (`GunImpacts.isTarget`),
et le coup d'une arme -- qui n'a pas d'auteur, mais laisse le tireur en dernier agresseur --
appelle l'armee comme un coup de poing (§85.2). « Une quete qui consiste a en tuer, et une
reaction drole » (le joueur, §79.7).

ET L'ARMEE S'ABAT, ELLE AUSSI, PENDANT CETTE QUETE-LA. Ailleurs, la colere des mouettes ne
se combat pas : on la subit, on se met a l'abri (§85.2). Mais la quete du Pecheur EST celle
de l'armee : le banc l'a montre en cherchant dix mouettes autour du port -- il n'y en a que
quatre a la fois, et la chasse tournait a l'attente. Les dix-huit mouettes que le premier
coup fait venir sont donc la vraie reserve de cibles : elles se tirent, elles comptent, et
la quete devient la bataille que son nom annonce.

### 86.5 Les cibles du stand de tir

Les epreuves de Tess se tirent sur LES CIBLES DE JAK 3, pas sur des disques inventes : le
niveau `lgunnorm` (les parcours de tir du jeu) porte `gun-kg-target-b/c/d` (les gardes KG
en carton), `gun-kg-target-bonus` (le KG dore) et `gun-cit-a/b/c/d` (les civils). Les huit
sont cuits par `tools/jak_gun.py` dans l'atlas du Morph Gun, qui passe a 1024 x 1024
(`Glb` sait lire un autre niveau que `common`). Un garde vaut un point, le dore trois, un
civil en coute deux : c'est la regle du jeu, et elle rend le tir vivant.

LE CHAMP DE FORCE NE SE CUIT PAS (`SKIP_TEXTURES`) : les cibles KG portent devant elles une
silhouette orange, translucide dans le jeu, opaque chez nous (l'alpha PS2 vaut 128). La
premiere photo ne montrait que deux taches orange a la place des gardes.

Une cible (`HavenTargetEntity`) est une entite vivante -- pour que les armes la visent --
debout face au tireur, qui se dresse sur sa charniere en un quart de seconde, glisse de
cote dans la deuxieme epreuve, et s'en va au bout de deux a quatre secondes. Elle ne
compte QUE les vrais tirs : une arme du Morph Gun, une fleche, un coup de joueur ; la
suffocation ou le vide la retirent sans point.

Trois cibles a la fois, dans un eventail de cent quarante degres autour du regard qu'avait
le tireur AU SIGNAL (et non de son regard du moment : sinon elles naitraient toujours
devant lui). Elles demandent un sol libre et un trait libre depuis ses yeux -- avec un
FILET DE SECURITE trouve au banc : adosse a un mur, le tireur ne voyait aucune place, et
l'epreuve restait vide ; au bout de trois secondes sans cible, le tour s'ouvre en entier et
le trait libre n'est plus demande.

### 86.6 Les orbes precurseurs

La monnaie des quetes (§85.1), et de quoi explorer : CENT CINQUANTE orbes caches dans la
ville (`tools/haven_orbs_map.py` -> `jak/haven_orbs.json`, graine 86) -- 72 dans les rues,
28 sur les toits, 10 autour des stations des tours, 25 dans le bassin, 15 au large.

L'ORBE EST L'OEUF ROSE DU JEU (`collectables-skill`, l'oeuf de Ndi Madman), cuit comme les
projectiles ; il tourne, flotte et porte une couronne de lumiere (`HavenOrbRenderer`).

CE POINT S'EST JOUE EN DEUX TEMPS. Jak 3 n'a pas d'orbe precurseur dans ce qui est extrait :
ses collectables sont cet oeuf et la gemme a tete de mort (`collectables-gem`, couchee et
plate). Lisant « les gemmes orange rondes de Jak » (§79.7), j'ai d'abord juge qu'aucun des
deux ne faisait l'affaire et dessine une sphere doree. Le joueur a tranche le soir meme, en
voyant la photo : « pour les collectables, je voulais justement que tu reprennes l'oeuf rose
du jeu original ». C'est donc l'oeuf -- et la lecon tient en une ligne : quand une piece du
jeu existe, on la montre avant de la remplacer par un dessin.

Chaque orbe est une ENTITE, posee quand son troncon est charge, et qui NE SE MONTRE QU'A
QUI NE L'A PAS PRIS (`broadcastToPlayer`) : celui qui le ramasse recoit le paquet de
retrait, les autres le voient encore. La bourse, les orbes trouves et les medailles sont
dans la fiche du joueur, donc gardes de partie en partie ; un compteur en haut a droite
(`HavenOrbsHud`) et une page de l'agenda les rappellent.

### 86.7 La boutique de Tess

« Le shop de la map » (§79.7), dans la salle des armes, ouverte par la carte de Tess et
seulement a portee de voix d'elle. L'ecran (`HavenShopScreen`, sur le modele de la fiche
du Heros) ne decide de rien : le serveur envoie le catalogue et le solde, l'achat repart en
paquet, et le serveur revalide tout.

- LES ONZE ARMES, au prix de leur couleur -- rouge 40, jaune 80, bleue 120, sombre 200
  (environ 1 300 orbes pour les onze) --, la premiere d'une couleur avant la deuxieme ; le
  Pulvérisator reste au ratelier du QG.
- L'ECO ILLIMITE d'une couleur (150, 200, 250, 400) : la reserve de la famille est remplie
  a chaque tique dans la ville, ce qui couvre TOUS les debits du Morph Gun sans les
  toucher un a un.
- LES BONUS DU DEFI, qui s'accumulent et servent une fois : les PROVISIONS (40) et la RUNE
  GARANTIE (50), remises au depart (`HavenArrival.toVillage`, apres le kit) ; le SCEAU DE
  FORGE (60), qui change un echec en reussite a la forge d'Arcencium ET a l'etabli ; le
  SCEAU DE RARETE (60), qui fait monter d'un rang un Eclat du Destin qui n'aurait rien
  donne ; le SCEAU DE SPECIALISATION (60), qui fait reussir une tentative ratee. Les sceaux
  NE PARTENT QUE QUAND ILS SERVENT.

### 86.8 Ce que le lot change ailleurs

- LA MAITRISE demande desormais les douze armes ET les dix-sept quetes des heros (le
  contrat du port, qui se refait, n'en est pas) : le bouton du QG dit ce qui manque des
  deux.
- LES RUES REPRISES (lot 2) sont la premiere quete de Torn : elles sont comptees et payees
  au moment de la reprise, et rattrapees a la premiere visite pour qui les avait deja
  reprises.
- L'AGENDA gagne trois pages une fois les rues reprises : les quetes des trois premiers
  heros, celles des trois autres, et la bourse (orbes, orbes caches trouves, achats).
- `GunEco.pickup` previent les quetes de Samos AVANT le remplissage : toucher un eco compte
  meme la reserve pleine.
- `GunImpacts.isTarget` accepte les cibles du stand, et les mouettes pendant la quete.
- `HavenFauna.onDamage` accepte le coup du Morph Gun sur une mouette (il n'a pas d'auteur).
- `VehicleImpacts` previent la quete du chauffard a chaque choc entre voitures, et epargne
  les heros comme les animaux.

### 86.9 Le banc des quetes

`EMERALDWEAPONS_AUTOTEST=quetes ./gradlew runServer` (avec les mods des animaux, comme le
banc de la faune) joue le lot entier avec deux cobayes : le livre des quetes, les six heros
et le bateau, la carte du chat CLIQUEE PAR SON JETON, l'epreuve de tir jusqu'a la medaille,
la peche au poids, les coffres engloutis, la chasse aux mouettes au Morph Gun, la
patrouille, la tenue du port et l'invasion qui va avec, les orbes caches, la boutique
(armes, eco illimite, sceaux, provisions, rune) et le menage. Rapport dans
`run-server/quetes_autotest.txt`.

LES PHOTOS (§84 : on regarde avant de livrer) ont trouve le reste, et l'automate a gagne
ses prises `haven:quete_*` -- les six heros, le bateau, l'orbe, les cibles, les reperes,
l'ecran de la boutique et le compteur d'orbes :

- LE CHAMP DE FORCE des cibles KG, opaque, cachait entierement les gardes (§86.5) ;
- L'OEUF ET LA GEMME de Jak, montres en photo, ont fait choisir l'oeuf rose au joueur (§86.6) ;
- LE COMPTEUR D'ORBES etait en haut a droite, sous la minicarte de JourneyMap : il est passe
  en bas a droite ;
- UN HEROS REGARDAIT LE MUR : sa place est maintenant la plus DEGAGEE des environs, et son
  cap suit le plus grand vide (`HavenNpcs.openness`, `facing`) ;
- « Quete de Le Pecheur » : le debut d'une quete se dit « %s te confie une quete : %s ».

Ce qu'il a trouve du premier coup :

- LE TIREUR ADOSSE A UN MUR ne voyait aucune place libre, et l'epreuve restait vide : d'ou
  le filet de securite du §86.5 ;
- SUR UN SERVEUR, RIEN N'EST TRADUIT (les langues sont des ressources du client) : le banc
  cherche les cartes par leur cle, pas par leur libelle ;
- un orbe pris n'est pas retire du monde -- il reste pour les autres joueurs : c'est le
  paquet de retrait, et lui seul, qui l'efface chez celui qui l'a pris.

## 87. Le cycle d'ouverture des meteos *(24 sept. 2026)*

« Quand on debute une partie, en mode defi ou en mode normal, on commence par
l'Aurore. Apres, c'est la Battue. Apres, je voudrais que ce soit l'Heure
Doree. Et apres, une meteo un peu plus agressive : la Nuit d'Arcencium. »

Les quatre tombent dans cet ordre, une fois par partie, avant le tirage au
sort (`WeatherManager.OPENING`). L'ordre apprend le mode dans le bon sens :
la mine, la chasse, la forge, puis le premier danger. Le cycle passe avant la
phase : la Nuit tombe meme si la Montee n'est pas encore ouverte. Avec les
ecarts actuels (une minute avant la premiere, puis cinq minutes de meteo, une
Embellie d'une minute et deux a quatre minutes de ciel clair), on attend
l'Aurore vers 1 min, la Battue vers 10, l'Heure Doree vers 20 et la Nuit vers
30 -- juste apres l'ouverture de la Montee (27 min), ou elle etait deja
prevue.

**Le pas du cycle est sauvegarde avec la partie** (`GameState.opening`, cle
`Opening`). Le drapeau d'avant, « la premiere est l'Aurore », vivait en
memoire : une partie reprise apres une relance du serveur rejouait l'Aurore.
Avec quatre meteos imposees, elle aurait rejoue tout le debut. Le cycle
repart de zero au debut d'une partie et a la remise a zero, pas aux cycles
du Monde ouvert. Chaque debut de meteo s'ecrit maintenant dans le journal
(« Meteo : <id> pour <s> s »).

Banc (`EMERALDWEAPONS_AUTOTEST=partie ./gradlew runServer`, epreuve 8) :
les quatre premiers tirages rendent aurore, battue, heure_doree, nuit ; la
partie sauvegarde `Opening = 4` ; les quarante tirages suivants restent dans
le vivier de la phase. 24 OK, 1 KO : l'arche de l'Heure Doree pres de
l'atelier, qui echouait deja sur le code d'avant (21 OK, 1 KO sur 2ef8d75).

## 88. L'Eclipse, la meteo d'horreur *(24 sept. 2026)*

« Une meteo un peu speciale avec le theme horreur, durant laquelle il ferait
sombre avec un brouillard. Des monstres avec un theme horreur, qui
n'apparaitront que pendant cette meteo. Nulle part ailleurs. Une ambiance
effrayante et glauque, aussi au niveau des sons. Des portails sombres, et on
supposerait que les monstres passent a travers ; les joueurs ne pourraient pas
les utiliser. » Apres proposition, le joueur a valide le nom, refuse les
« bouches » (« rien de vivant, de vrais portails d'horreur »), garde la
fermeture d'un portail contre des Eclats et l'implosion finale, et choisi un
seul mod a telecharger : The Graveyard.

### A. Le mod : The Graveyard -- Resurrected

Le portage The Graveyard (Unofficial Port) 2.6.2 exige NeoForge 21.1.233 et
GeckoLib 4.8.4 ; le profil tourne en NeoForge 21.1.174 avec GeckoLib 4.7.5.1.
L'autre portage, **The Graveyard -- Resurrected 1.0.1** (Modrinth `graveyard`,
GPL-3.0, 13,6 Mo, SHA-512 verifiee), a les memes douze creatures et se
contente de NeoForge 21 et GeckoLib 4.7 : c'est lui qui est installe (dev et
profil, `graveyard-resurrected-1.0.1.jar`). Sa config (`config/graveyard.toml`,
copie dans `modpack/config/`) coupe ses dix-sept structures, ses hordes et
ses apparitions naturelles.

### B. Ce qui se passe (`weather/Eclipse`)

- **Quand** : des la Montee, comme la Nuit d'Arcencium ; cinq minutes, comme
  toutes. Minuit d'une nuit sans lune (jour 4 d'un cycle de 8).
- **Trois portails par joueur**, a 26-44 blocs de lui, jamais a moins de 48
  du village, a 12 blocs l'un de l'autre (place trouvee comme les arches :
  `ArcPortals.find`). Bloc `eclipse_portal`, efface de lui-meme des que
  l'Eclipse ne le connait plus (fin, ou redemarrage).
- **La vague** : une horreur toutes les 1,5 s, quatre a la Montee, six a la
  Pression, sept a l'Assaut ; a partir de la Pression, la derniere est une
  elite (Faucheuse, Cauchemar, Farseer). Horreurs communes : goule, revenant,
  squelette-creeper, spectre, acolyte, illageois corrompus, Murmur.
- **Fermer** : la vague morte, le portail implose et laisse **4 Eclats du
  Destin**, plus 40 d'experience Heros aux joueurs a moins de 32 blocs. Pas
  referme en 75 s, il lache une autre vague (dix horreurs vivantes au plus).
- **Ne pas traverser** : qui entre dans le vide est rejete du cote d'ou il
  vient, perd un cœur et demi (une fois par demi-seconde) et prend
  l'Obscurite. A moins de 20 blocs d'un portail ouvert, l'Obscurite revient
  par bouffees.
- **La fin** : les portails ouverts implosent sans rien laisser, les horreurs
  se dissolvent en fumee.
- Pendant l'Eclipse, la Traque et la pression des tempetes se taisent : seules
  les horreurs des portails rodent. Elles paient comme les monstres de
  tempete (tag `TAG_STORM`).

**Le verrou.** Le tag `emeraldweapons:eclipse_horrors` (Graveyard : dix
monstres dont la liche ; Alex's Mobs : Murmur, Farseer, Skreecher). Toute
apparition de ces types est annulee (`FinalizeSpawnEvent`), pendant
l'Eclipse comme en dehors, sauf : les portails, la commande et l'oeuf (pour
les essais), et pendant l'Eclipse ce qu'une horreur appelle elle-meme. Une
horreur d'Eclipse sauvegardee dans un troncon ne revient pas au rechargement.

### C. Ce qu'on voit et ce qu'on entend

- **Le portail** (`client/EclipsePortalRenderer`, textures de
  `tools/eclipse_portal_textures.py`) : un vide noir en ogive, un cadre de
  vingt-deux blocs de pierre noire disjoints dont les fissures rougeoient
  chacune a son rythme, deux chaines de fer en croix devant le vide, des
  eclats de pierre en orbite, de la cendre au sol ; il s'ouvre en une seconde
  et demie depuis un point. Rien de vivant.
- **Le brouillard** : quatre coupoles gris-violet tres sombres, de loin en
  pres (56 blocs opaque, puis 38, 24, 14 de plus en plus legeres) ; le noir
  s'epaissit avec la distance.
- **Le son** (`client/EclipseClient`) : la musique se coupe ; la boucle de la
  Vallee des ames jouee grave ; les bruits de grotte du jeu en plein air ; des
  cris lointains places derriere le joueur ; un battement de cœur quand une
  horreur approche a moins de 20 blocs, de plus en plus rapide. Le son n'a pas
  pu etre ecoute au banc : il est a juger en partie.

### D. Verifie

Banc de la partie, epreuve 9 (serveur des bancs avec The Graveyard et
Alex's Mobs) : goule naturelle refusee, goule de commande acceptee ; trois
portails a 36-45 blocs ; pas d'apparition naturelle pendant l'Eclipse ; douze
horreurs (goule, revenant, squelette-creeper, spectre, acolyte, Murmur),
toutes marquees ; la vague du premier morte, il se referme et laisse 4
Eclats ; a la fin, les deux autres implosent sans rien laisser et aucune
horreur ne reste. 32 OK, 1 KO (l'arche de l'Heure Doree, deja en echec
avant).

Photos (automate, Complementary actif, terrain neuf) : cinq series. Ce
qu'elles ont corrige :
1. une fente rouge dessinee pour reperer les portails de loin faisait un
   neon au milieu du vide, puis passait devant les arbres : retiree, les
   fissures rouges suffisent a travers la brume ;
2. le vide etait bordeaux uniforme : les couches emissives allumaient la
   couleur des pixels transparents (textures maintenant premultipliees), et
   surtout Complementary eclairait le vide dessine en pleine lumiere -- il
   est dessine sans lumiere, et il est noir ;
3. le cadre faisait des confettis rouges : vingt-deux blocs plus gros qui se
   chevauchent, fissures a l'echelle du bloc ;
4. le brouillard noir sur nuit noire ne cachait rien : gris-violet, plus
   epais.
La fumee qui tourne dans le vide ne ressort pas sous Complementary.

## 89. Un bestiaire par meteo, sans horreur *(24 sept. 2026)*

« J'aimerais aussi qu'on augmente la variete de monstres. » Puis, a la
proposition : « est-ce que c'est des monstres d'horreur ? Je n'ai pas envie
qu'on mette des monstres d'horreur en dehors de la meteo d'horreur. »

**La cause mesuree.** La Traque et les quatre meteos agressives piochaient
toutes dans les trois memes listes (`SiegeRoster.forTier`, 8 a 12 monstres),
alors que le profil compte quelque deux cent vingt creatures dans dix-huit
mods.

**Ce qui change** (`game/Bestiary`) :

| meteo | theme | exemples |
| --- | --- | --- |
| Nuit d'Arcencium | les morts | draugr, druide squelette, pourrissants de l'Undergarden, necromancien |
| Meteores | le ciel qui brule | creteors, revenants et berserkers embrases, blazes |
| Dechirure | le vide | endermapteres, enderiophages, golem de l'End |
| Orage | golems et mages | golems de carminite, cryomancien, chevalier antique, archevoker |
| Battue | les betes | loups de brume et d'hiver, araignees de Twilight, ours-gouttes, centipedes |

Deux fois sur trois, une tempete pioche dans son theme, une fois sur trois
dans le vivier commun. La Battue ajoute ses betes, comptees double, au vivier
de la Traque. Partout ailleurs, une fois sur quatre, la Traque pose la
VARIANTE DU BIOME : le creeper de Creeper Overhaul du lieu (jungle, bambou,
desert, badlands, savane, champignons, marais, neige, plage, taiga, bouleau,
foret noire, collines, cavernes, grottes a stalactites) ou le zombie ou
squelette de Variants & Ventures (gele, marecageux, sylvestre, verdoyant).
Rien de ce qui est spectre, loup-garou, esprit ou sculk ; et tout type du tag
`eclipse_horrors` est ecarte au tirage.

**Banc** (epreuve 10, serveur des bancs avec les onze mods concernes, plus
LionfishAPI et ResourcefulLib que Cataclysm et Creeper Overhaul demandent sans
le declarer) : 75 monstres sur 75 presents, tous ennemis, aucune horreur.
Le premier passage en a ecarte quatre, neutres (rat zombifie, golem de pierre
sombre, serpent a sonnette, brute de l'Undergarden), et corrige deux
identifiants : `alexsmobs:centipede_head` et `irons_spellbooks:citadel_keeper`.

**A signaler, non corrige** : le vivier du siege (`SiegeRoster.forTier(2)`)
cite `irons_spellbooks:keeper`, qui n'existe pas -- le Chevalier antique n'y
est donc jamais apparu. Le siege a ete equilibre sans lui ; on ne le corrige
qu'avec l'accord du joueur.

## 90. Trois sanctuaires *(24 sept. 2026)*

« Peu importe si c'est le premier ou le deuxieme ou le troisieme, les monstres
sont toujours les memes. Chaque sanctuaire devrait etre different, au moins au
niveau des monstres et au mieux aussi au niveau du visuel. [...] Il faut
absolument qu'on traite cet aspect-la. » Puis : « N'hesite pas a augmenter la
variete de monstres selon les differents sanctuaires. Et bien sur, chaque
sanctuaire doit etre plus difficile que le precedent. »

**La cause mesuree.** Les trois garnisons piochaient dans la meme liste
(`SiegeRoster.forTier(2)`), les trois sieges d'ancre aussi (au palier pres),
et les trois forteresses posaient les memes briques de gangue autour de la
meme Pyramide maudite.

**Choix du joueur** : meme plan, trois matieres, trois garnisons ; les themes
tires au sort a chaque partie, la difficulte suivant le rang de prise.

### A. Les trois themes (`game/SanctuaryTheme`)

| | Sables | Givre | Braises |
| --- | --- | --- | --- |
| muraille | gres clair, pilastres d'or | glace tassee, pilastres de glace bleue | pierre noire polie, pilastres de magma |
| tours | gres rouge baguees d'or | ardoise baguees de glace bleue | pierre noire baguees de magma |
| cour | damier gres clair et gres rouge | damier neige et ardoise | damier basalte lisse et pierre noire |
| pyramide dehors | gres rouge au pied, gres clair au faite | pierre givree de Cataclysm, chapeau de quartz | pierre noire, aretes de brique rouge |
| pyramide dedans | son gres | calcite, diorite, glace | pierre noire, magma a la place des pieges de feu |
| brume | poussiere doree, sable qui tombe | blanc bleute, cendre blanche | rouge braise, gouttes de lave |

Les garnisons (61 monstres cites, aucun commun a deux sanctuaires au meme
palier, quatre especes au moins par palier) :

| palier | Sables | Givre | Braises |
| --- | --- | --- | --- |
| 1 | momifie, squelette, araignee, kobold, koboleton, pourrissant | vagabond, gelide, draugr, Freeze, gardien des neiges | cube de magma, scarabee de feu, petit creteor, moustique pourpre |
| 2 | momifie, koboleton, wadjet, kobold, druide squelette, squelette de Lonestar, guster, marcheur de la soif | draugr, draugr d'elite, vagabond, loup d'hiver, cryomancien, gardien des neiges, Freeze, coeur de glace | revenant embrase, blaze, zoglin, cube de magma, scarabee de feu, creteor, vautour des ames, moustique pourpre |
| 3 | kobolediateur, wadjet, koboleton, marcheur de la soif, druide squelette, necromancien, bete pourrie | draugr royal, draugr d'elite, aptrgangr, loup d'hiver, cryomancien, yeti, gardien des neiges, coeur de glace | berserker embrase, revenant embrase, blaze, Wither squelette, zoglin, creteor, vautour des ames |

Ecartes : les creepers (ils feraient sauter la forteresse), les brutes piglins
(elles deviennent des piglins zombifies, neutres, dans l'Overworld), le Sculk
(reserve a l'arene finale), toute horreur de l'Eclipse, et le froststalker
d'Alex's Mobs, neutre (le banc l'a vu).

**La matiere passe par une table.** Le chantier pose toujours ses blocs
canoniques, et chaque pose est traduite au dernier moment : `Sanctuary.set`,
le rhabillage, le calque du joueur, et la pyramide elle-meme par un processeur
de structure (`SanctuaryThemeProcessor`, pas de second passage sur ses sept
cent mille cases). Le registre de la Sonde garde le bloc canonique : une
correction relevee dans un sanctuaire de glace vaut pour les trois. Deux
tables plus etroites : la PEAU de la pyramide (sinon elle prendrait la pierre
de la muraille) et l'ENCEINTE -- muraille, tours, portes --, ou l'arcencium
des pilastres et des bagues prend l'accent du theme. La couronne de l'ancre,
le tombeau et l'escalier du faite gardent l'arcencium : c'est la marque du
mode. L'or des Sables est celui des decors du Crepuscule
(`twilightforest:fake_gold`) : il brille comme l'autre et ne rend rien a la
pioche -- une muraille d'or vrai se serait demontee lingot par lingot. Rien de
glissant ni de brulant la ou l'on marche : la glace et le magma restent aux
parois.

### B. Le tirage, les rangs et les renforts

A la mise en place (et a chaque cycle du Monde ouvert), chaque ancre recoit
un theme, les trois dans un ordre tire au sort (`GameState.assignThemes`,
cles `AnchorThemes` et `GarrisonRanks`). Le theme suit l'INDICE de l'ancre,
qui ne change pas quand l'ancre monte coiffer sa pyramide.

Tous les sanctuaires se batissent au debut de la partie, avant qu'on en ait
pris un seul : ils sont garnis au premier palier, sans equipement. A
l'approche (150 blocs de l'ancre), le nom s'affiche une fois --
« Sanctuaire du Givre », « Garnison du palier 2 » -- et si des ancres ont ete
prises depuis, des RENFORTS du palier du prochain rang arrivent : vingt-huit
au deuxieme (tours, chemin de ronde, cour), quarante-deux au troisieme, tous
ARMES comme les vagues de siege de leur palier (`MobGear`). Un renfort ne
charge pas de chunk. Chaque sanctuaire pris est donc plus dur que le
precedent : meme garnison de depart, plus nombreuse et mieux armee a chaque
rang, et un siege d'ancre qui puise dans les monstres du theme au palier du
rang de prise (`Siege.themed`). Les gardes morts-vivants sont coiffes : sans
casque, les vagabonds et les gelides du Givre brulaient a midi sur leurs
tours.

La liste des ancres dit le nom du sanctuaire (« Ancre 2 -- x, y, z --
Sanctuaire des Braises »). A l'essai : `/arcencium sanctuary <palier>
[sables|givre|braises]` (sans theme, tire au sort).

### C. Verifie

**Banc de la partie**, epreuve 11 (memes mods que l'epreuve 10) : 61 monstres
presents et ennemis, aucune horreur, quatre especes au moins par palier, aucun
monstre commun a deux sanctuaires au meme palier ; la brique de gangue devient
trois blocs, la forme des escaliers, dalles et murets est gardee, l'ancre non
touchee ; trois ancres, trois themes, gardes apres la montee de l'ancre et au
rechargement avec les paliers de garnison ; sur 90 parties, chaque theme tombe
sur chaque ancre ; les gardes viennent de leur theme, les morts-vivants sont
coiffes. 47 OK, 1 KO (l'arche de l'Heure Doree du village, deja en echec
avant). Corrige au passage : l'essai des arches laissait sa dalle en l'air, et
chaque passage posait la sienne trente blocs plus haut -- apres six bancs,
hors du monde. Vu une fois, pas reproduit : la vague d'un portail de l'Eclipse
tuee sans que le portail se referme (selon les horreurs tirees).

**Photos** (automate, prises « sanctuaire:<theme>_vol|porte|cour|tour ») :
quatre series. Ce qu'elles ont corrige :
1. les pilastres et les bagues gardaient l'arcencium gris fonce sur les trois
   matieres, et les Sables n'avaient pas d'or : table de l'enceinte ;
2. la cour des Sables etait une etendue claire uniforme : tours et second
   dallage en gres rouge, damier clair et rouge ;
3. la pyramide du Givre etait noire : table de la peau, pierre givree et quartz ;
4. l'automate lui-meme : bati sous la camera, le client recevait chaque bloc et
   la fenetre a gele (Windows l'a fermee) ; bati au loin, les lointains de
   Distant Horizons -- la foret d'avant le chantier -- recouvraient la cour.
   La camera reste au loin pendant le chantier, puis attend quarante-cinq
   secondes au-dessus de la cour.

## 91. L'arene du boss : Spargus *(24 sept. 2026)*

« Une fois qu'on a fini les trois sanctuaires, on a un autre probleme, c'est
le boss. Il apparait sur une zone qui est un pilier de un de largeur et qui
est tres haut dans le ciel, ce n'est pas du tout logique ni realiste.
Peut-etre que nous devrions faire une vraie arene pour le boss. Par exemple,
l'arene de Jak 3 avec la lave. »

**La cause.** L'arene etait la Prison Givree de Cataclysm (§ du 12 sept.) et
`Finale.summitOf` posait le boss sur le point le plus haut pres de son centre :
une fleche. **Choix du joueur** : l'arene de Spargus de Jak 3 (niveau
`wasstada`), SOL PRATICABLE avec fosses et rigoles de lave (pas la fosse a
plates-formes du jeu), les murs invisibles et les echafaudages de WASSTADB
retires ; le boss toujours tire au sort (Ignis, Gardien de l'Ender, Liche --
revu plus bas : des geants, sans la Liche).

### A. La conversion (`tools/jak_arena.py`)

1. La collision de WASSTADA, a deux metres par bloc : deux cents metres de sol,
   cent quarante blocs de diametre. Rien de WASSTADB.
2. Les murs invisibles retires : on ne garde de la collision que ce qui est a
   moins d'une cellule du decor visuel (6 115 voxels retires, des parois de
   cent trente metres devant les rochers et les gradins).
3. **Le decor aussi.** Le premier essai, collision seule, donnait un sol et des
   gradins en etageres flottantes : la couronne de mesas qui ferme l'arene n'a
   pas de collision -- les murs invisibles empechent Jak d'y monter. Le decor
   visuel (`wasstada-background.glb`) est pose avec elle : c'est lui qui fait
   l'arene, jusqu'a soixante-dix blocs de haut, avec l'arche de rocher du nord.
4. Un bloc par surface : un plat de la collision est un SOL (gres clair : le
   sable de l'arene, les gradins), un plat du decor seul un TOIT (gres rouge :
   le dessus des mesas), le reste un MUR (terre cuite).
5. L'assise : tout est plein sous le sol de l'arene ; a la pose, la boite est
   remplie de terre cuite sous le niveau du sol et videe au-dessus.
6. La lave : un ANNEAU de rigoles a 46 % du rayon, un bloc et demi de large,
   coupe de quatre passages de six blocs aux quatre points cardinaux (on marche
   droit de la porte au boss) ; HUIT FOSSES rondes a 74 % du rayon, entre les
   passages, sauf ou elles toucheraient un rocher. Une rigole est une tranchee
   d'un bloc, la lave au fond : on la voit briller, on l'enjambe. Le centre,
   dans le tiers du rayon, reste libre.
7. Le volume (`data/emeraldweapons/jak/arene_spargus.jakv`, 170 x 72 x 159
   cellules, 100 Ko) et ses reperes (`arene_spargus.json` : niveau du sol,
   place du boss, seize places de gardes, sha1 du volume).

### B. En partie (`Finale`)

La troisieme ancre tenue, l'Arc-en-ciel se leve comme avant (a 300 blocs du
village, entre deux sanctuaires) ; l'arene se pose par le chantier des
quartiers (`JakBuilder`), le centre de son sol sur le sol du monde, en une
quinzaine de secondes (100 000 blocs, 3,3 s de fil serveur etalees sur 230
tiques). Les betes et les objets de la boite sont retires avant la pose. Le
boss nait AU CENTRE DU SOL, dix gardes du Sculk aux places de la couronne ; les
renforts du Sculk ne naissent jamais dans une rigole. Sans le volume (ou s'il
ne correspond pas a ses reperes), la butte de secours d'avant.

### C. Verifie

**Banc de la partie**, epreuve 12 : le volume et ses reperes vont ensemble (meme
sha1) ; le boss nait sur le gres du sol, a l'air libre, la lave la plus proche
a 23 blocs ; les 626 blocs de lave sont tenus (ni air a cote ni dessous) ; les
quinze places de gardes sont sur le sol degage ; on marche de la porte sud au
boss sans lave. Le premier passage a vu deux fautes : la lave posee sous chaque
colonne a sa propre hauteur -- le sol ondule d'un bloc -- touchait l'air de la
tranchee voisine et aurait coule au ras du sol (chaque rigole et chaque fosse a
maintenant une seule nappe, sous sa plus basse colonne) ; une place de garde
tombait sur un eclat du decor. Tout le banc : 53 OK, 0 KO -- l'arche de
l'Heure Doree du village passe aussi, maintenant que les dalles de l'essai des
arches ne s'empilent plus.

Acces : depuis le centre, on sort a pied de tous les cotes (645 cellules du
bord atteintes), par les trouees entre les mesas.

**Photos** (automate, prises « arene:vol|sol|gradins|lave », l'Arc-en-ciel leve
pour de vrai avec Ignis) : deux series. La premiere, collision seule, montrait
les gradins en etageres flottantes et un sol de gres rouge ou la lave se
perdait : d'ou le decor visuel et le sol clair, sur lequel les rigoles
brillent.

### D. Les boss geants

« Celui-ci me parait vraiment petit. Est-ce que c'est vraiment un boss ?
Quelle est sa taille reelle par rapport aux joueurs ? [...] Compare a l'arene,
il parait vraiment ridicule. » Mesure au serveur des bancs (boite de
collision, points de vie) : joueur 0,6 x 1,8 ; Ignis 2,25 x 3,5, 450 PV ;
Gardien de l'Ender 2,5 x 3,8, 333 PV ; Liche 0,8 x 2,5, 100 PV ; Monstruosite
de Netherite 3 x 5,75, 600 PV ; Reste Ancien 4,35 x 5, 450 PV ; Yeti alpha
3,8 x 5, 200 PV. Plus grands, l'Hydre (16 x 12) et l'Ur-Ghast (14 x 18) sont
lies a leur repaire (corps en pieces ancrees, vol) ; le Leviathan veut de
l'eau.

**Choix du joueur** : des boss GEANTS tires au sort, les deux colosses de
Cataclysm en plus -- puis « supprime la liche de la liste des boss ». Quatre
boss, agrandis par l'attribut d'echelle du jeu (`Finale.giant`) : Ignis x2,5
(8,8 blocs de haut), Gardien de l'Ender x2,5 (9,5), Monstruosite de Netherite
x1,7 (9,8), Reste Ancien x1,8 (9 blocs, 7,8 de large) ; six cents points de
vie au moins. Les modeles de Cataclysm suivent l'agrandissement (photos
« arene:tailles » et « arene:geants » : le rang des boss a cote d'un mannequin
de la taille d'un joueur).

**Verifie que les geants frappent encore.** L'agrandissement grossit la boite,
le modele et la portee, mais les attaques de Cataclysm partent de points ecrits
en dur. Trois essais :
1. contre un golem de fer (banc serveur) : inutilisable -- trois boss sur quatre
   ne le regardent meme pas, a leur taille d'origine non plus (ils dorment tant
   qu'aucun joueur n'approche) ; banc retire ;
2. contre le vrai joueur du client de dev, mille points de vie : Ignis a sa
   taille d'origine l'a tue en moins de vingt secondes -- les boss de Cataclysm
   frappent en proportion de la vie de leur cible ;
3. contre le vrai joueur, chaque coup compte puis annule (prises
   « arene:combat0 » a « combat7 ») : en vingt secondes, Ignis 7 coups (143 PV)
   a sa taille d'origine, 9 (190) geant ; Gardien de l'Ender 10 (204), 14 (216) ;
   Monstruosite 36 (534), 26 (515) ; Reste Ancien 22 (403), 8 (290). Les quatre
   geants touchent. A noter : les deux colosses frappent deux a trois fois plus
   fort qu'Ignis ; l'equilibrage se jugera en partie.

Banc de la partie, epreuve 12 : les quatre boss agrandis comme en partie font
huit blocs de haut au moins et six cents PV. 53 OK, 1 KO (l'arche de l'Heure
Doree du village, l'ancien echec, qui passe une fois sur deux).

## 92. Des chantiers poses dans le paysage *(24 sept. 2026)*

« Il s'agit de la structure sur laquelle on pose nos sanctuaires. [...] Ils ne
sont pas vraiment integres dans le decor. Ils ecrasent le decor, ca ne fait
pas du tout naturel, ce n'est pas beau. » Puis, pour l'arene : « fais-le aussi
si c'est necessaire ».

**La cause.** Le chantier aplanissait un carre de 210 blocs : il tranchait la
colline a la verticale jusqu'au ciel, et comblait le creux, sur douze blocs,
d'un socle de briques du theme a bords droits -- le grand bloc orange ou noir
des photos. L'arene faisait pareil sur sa boite de 170 x 159 : terre cuite
dessous, air dessus, d'un bord a l'autre.

**Choix du joueur** : un BON SITE et des TALUS NATURELS (`game/SiteTerrain`).

1. **Le site.** Autour de la place prevue -- a 72 blocs pour un sanctuaire, 48
   pour l'arene, loin des sanctuaires et du village (point 7) --, l'endroit le
   plus plat. Les hauteurs se lisent au GENERATEUR (`getBaseHeight`), sans generer
   un seul troncon ; chaque candidat est note par l'ecart moyen a sa mediane,
   l'eau sous son emprise et un peu sa distance. Le sol du chantier se pose a
   la hauteur MEDIANE du terrain : on tranche autant qu'on comble. La commande
   d'essai garde la place du joueur.
2. **L'emprise seule est aplanie** : la cour et ses murs, les tours d'angle, les
   tourelles et le porche des portes (`Sanctuary.inFootprint`) ; pour l'arene,
   les colonnes ou son volume a un bloc -- videes au-dessus de sa base, fondees
   dessous dans la roche du lieu.
3. **Le raccord.** Autour, le terrain est remodele en pente douce, de la hauteur
   du chantier au pied des murs (un bloc sous le sol de l'arene, au pied de ses
   rochers) jusqu'au terrain d'origine. La largeur de la pente suit la
   denivelee -- un sur deux au plus, six blocs au moins, 48 blocs au plus (40
   pour l'arene) --, et le bord ondule. Chaque colonne garde ses matieres :
   son dessus (herbe, sable, neige), sa sous-couche, sa roche, et ce qui y
   poussait ; un peu d'herbe sur l'herbe. On ne creuse jamais sous l'eau.
4. **Par paquets de douze troncons.** Le premier essai tenait d'un coup les
   quatre cents troncons d'un raccord : leur generation simultanee a sature la
   machine et le client de photos a cesse de repondre. Un joueur l'aurait senti
   au debut de la partie. Le raccord en demande douze a la fois, et seulement
   ceux ou il a quelque chose a faire.
5. **Au bord de l'eau** (deuxieme serie de photos). Un point mouille comptait
   pour le FOND du lac : l'arene des photos, posee a une place imposee, a ete
   batie noyee. Il compte pour la SURFACE : le chantier se pose au moins a fleur
   d'eau. Et sur l'eau, la pente vise la surface, pas le fond : seule la BERGE
   qui en sort est comblee, des matieres de la TERRE FERME d'alentour (le dessus
   sec le plus courant, compte a une premiere lecture de chaque paquet) ; le
   reste du lac, du ruisseau, reste tel quel. Comblee avec les matieres du fond
   -- gravier, argile, pierre --, une berge faisait des gradins gris au bord du
   lac du Givre ; visant le fond d'un ruisseau, la pente portait bien plus loin
   que celle de ses rives, et une rigole a parois droites entaillait le talus
   devant une tour des Sables.
6. **Un pilier de sable** colle a une tour des Braises : l'emprise des tours
   d'angle deborde de dix blocs et demi des coins, le deblaiement s'arretait a
   neuf. La pointe de chaque tour gardait son terrain. Il couvre desormais toute
   l'emprise (`FOOTPRINT_HALF`).
7. **Plus loin si tout est mouille.** L'automate de photos choisit desormais le
   site de l'arene comme en partie -- et la troisieme serie l'a dressee en
   pleine mer, sur un anneau de sable : a 48 blocs, tous les sites etaient dans
   l'eau. Tant que le meilleur site a plus d'un cinquieme d'eau sous son
   emprise, le rayon double, jusqu'a 256 blocs ; au-dela, on garde le moins
   mouille. L'arene reste a 300 blocs au moins des sanctuaires (200 suffisaient
   a l'ancienne enceinte de 67 blocs ; talus compris, un sanctuaire deborde de
   154 blocs de son centre, l'arene de 125) et a 240 du village, plat et sec,
   le site reve.
8. **Une lecture par point, en parallele.** Mesure dans le journal : une
   hauteur lue au generateur coute deux millisecondes et demie avec les mods de
   terrain. Deux lectures par point tous les seize blocs figeaient le serveur
   2,6 s par site (3,8 s pour le premier), trois fois au debut d'une partie, et
   5,4 s pour l'arene quand la recherche s'elargissait. L'eau se deduit du niveau
   de la mer, la grille est de trente-deux blocs, les hauteurs deja lues ne se
   relisent pas, et les points se lisent sur tous les coeurs a la fois (le
   generateur le permet : il sert deja aux fils de la generation). 121 hauteurs
   en 50 a 190 ms ; 289 en 104 ms pour l'arene cherchee a 192 blocs.

### Verifie

Six series de photos (`sanctuaire:*_vol`, `*_tour`, `arene:dehors`, `vol`),
chacune sur une copie neuve du monde des photos, jetee apres.

- **Deuxieme serie** (la premiere a gele le client, point 4) : plus de socle,
  la foret et l'herbe viennent jusqu'aux murs. Restaient les gradins gris du
  Givre, le pilier des Braises et l'arene noyee (points 5 a 7).
- **Troisieme a sixieme** : chaque correction a ete vue. Sites retenus a la
  derniere : Sables (7636, 70, -5396), 10 958 colonnes raccordees ; Givre
  (8486, 78, -5320), sur une butte d'herbe entre deux lacs restes intacts ;
  Braises (9804, 69, -5244), dans le desert au pied des collines rocheuses ;
  arene (9994, 64, -4912), a 249 blocs de la place prevue et 8 % d'eau,
  24 333 colonnes preparees, posee en une seconde, sur la terre ferme.
- Recherches de site : 121 hauteurs en 50 a 326 ms (la premiere de la partie
  paie le demarrage du generateur), 289 en 149 ms pour l'arene.
- **Une rigole** entaille encore le talus devant une tour des Sables : un
  ravin d'origine, a moitie comble. La pente d'un creux profond porte plus loin
  que celle de ses bords, et le comble donc davantage ; une largeur commune aux
  voisines le rendrait plus profond pres des murs, pas moins. Garde tel quel.
- Banc de la partie : 53 OK, 1 KO (l'arche de l'Heure Doree, l'ancien echec).
- Les avertissements « Tried to load a DUMMY block entity » du journal viennent
  de la generation (Alex's Mobs) : deja la sans raccord, plus nombreux parce que
  plus de troncons sont generes.
- Automate de photos : le client attend les troncons a neuf troncons du
  joueur, le premier plan n'est plus casse ; `sables_vol` part encore parfois a
  l'echeance (1 200 tiques), un bord de la vue incomplet. Les « Can't keep up »
  de deux a sept secondes qui restent suivent la generation des troncons d'un
  chantier neuf, pas la recherche du site.

## 93. Le Faisceau d'Arcencium, apres l'arc-en-ciel et le Vortex *(24 sept. 2026)*

« L'arc-en-ciel autour de l'arene n'est vraiment pas beau, ni realiste. Il
faudrait qu'on trouve une autre idee ou un autre concept ose et innovant et qui
donne un effet "WOWW C'est magnifique !!" -> Propose-moi des concepts. »

### A. Le Vortex, rejete

Quatre concepts proposes : l'aurore en vortex, le Prisme, la Couronne
d'eclats, l'Oeil du ciel. Choix du joueur : l'AURORE EN VORTEX
(`client/VortexSkyRenderer`, retire depuis) -- cinq rideaux d'aurore en spirale
logarithmique a 230 blocs au-dessus de l'arene, du vert-turquoise au violet,
un puits de lumiere dessous, le tout en ADDITIF (de la lumiere qui s'ajoute au
ciel, `ModRenderTypes.glow`). Le nom « Aurore » etant deja une meteo du mod, le
phenomene s'appelait le Vortex. Fait, photographie en trois series, livre sur
photos -- et juge par le joueur : « il n'y a rien d'impressionnant, et en plus
de jour on ne le voit meme pas, et de nuit ce n'est vraiment pas incroyable, ca
ne donne pas envie d'y aller parce qu'on ne sait pas qu'il faut aller la-bas
tellement c'est peu visible ». Il avait raison, et les photos le montraient :
une lumiere qui s'ajoute a un ciel de jour deja clair ne se voit pas (la lueur
du jour etait « discrete », ecrivais-je) ; et les dents de scie des rideaux,
que j'avais attribuees au nombre de troncons (monte a 720 par bras), avaient
une autre cause (voir C).

### B. Le Faisceau

Quatre nouveaux concepts, penses pour se voir de jour comme de nuit : le
vaisseau des Dark Makers de Jak 3 au-dessus de l'arene, le vaisseau precurseur,
l'oeil de la tempete, le Faisceau (les deux vaisseaux ont ete montres au joueur
en images de controle, tires des fichiers du jeu). **Choix du joueur : le
Faisceau d'Arcencium.** `client/ArcenciumBeamRenderer` remplace le Vortex :
- LE COEUR : une colonne blanche de dix blocs de large dans un halo de
  dix-huit, du sol de l'arene a neuf cents blocs, qui s'efface dans ses deux
  cents derniers ; des bandes plus claires la remontent a vingt-quatre blocs
  par seconde ;
- LA SPIRALE : sept rubans des couleurs de l'Arcencium, de quatre blocs de
  haut, enroules a treize blocs de l'axe, un tour tous les 96 blocs, qui
  tournent : les couleurs montent ;
- LA COURONNE : a 230 blocs au-dessus du sol de l'arene, les sept couleurs en
  anneaux fondus du violet (dedans) au rouge (dehors), de 20 a 170 blocs de
  l'axe, le bord efface, trois lobes plus clairs qui tournent, et toutes les
  cinq secondes une onde blanche qui s'en echappe jusqu'a 420 blocs.
- EN FONDU ALPHA, en couleurs pleines, et non en additif : c'est ce qui le fait
  voir de jour (`ModRenderTypes.beam`, qui remplace `glow` : position et
  couleur, melange translucide, sans brouillard, tri a l'envoi).
- DE LOIN, il garde sa largeur a l'ecran : la colonne et la spirale
  s'elargissent pour ne jamais paraitre plus etroites qu'un demi-degre.
- VISIBLE DE PARTOUT : tout point plus loin que 0,9 fois le plan lointain
  (quatre fois la distance de rendu) est ramene sur la sphere de ce rayon.
- PRES DE L'ARENE, il palit jusqu'a moitie et son pied s'efface sur soixante-dix
  blocs : il marque le chemin, il ne doit pas cacher le combat.
- Seulement dans le monde normal, entre la levee et la fin de la partie ; la
  ligne du panneau des objectifs retrouve les sept couleurs qui tournent.

Les textes : « Le Faisceau d'Arcencium jaillit », « Quelque chose attend a son
pied », « ... a 539 m, vers l'E : suis la lumiere », « Faisceau leve : boss » ;
le Carnet et le guide suivent. Les cles de langue gardent leur nom
(`game.emeraldweapons.rainbow`).

### C. Un quad, une couleur

Sous un shader, un triangle ne fond pas les couleurs de ses sommets : il prend
celle d'UN seul. Un quad plus clair d'un cote que de l'autre se coupe alors en
un triangle clair et un triangle sombre -- les dents de scie du Vortex, et
celles de la couronne a la deuxieme serie de photos du Faisceau (zoom en
pleine resolution : un triangle jaune, un triangle sombre, par quad). Chaque
quad est desormais d'une couleur et d'une opacite uniformes (la moyenne de ses
coins), et les degrades se font en decoupant plus fin : des etages de douze
blocs, cinq anneaux par couleur.

### D. Verifie

Photos `arene:faisceau_*` (l'automate pose l'arene et la partie gagnee a trois
ancres, choisit l'heure par le suffixe « @13000 » et garde la camera au-dessus
du relief) : au pied, au bord de l'arene, a 860, 1 600 et 2 500 blocs, de jour
et de nuit.
- Premiere serie : la couronne en bandes tranchees a bord net faisait une cible
  de tir a l'arc (les couleurs se fondent depuis, le bord s'efface) ; a 1 600
  blocs la colonne n'etait plus qu'un trait sur l'horizon (la largeur minimale
  a l'ecran) ; pres de l'arene elle palissait jusqu'au quart (jusqu'a moitie
  depuis).
- Deuxieme serie : les dents de scie de la couronne (C).
- Troisieme serie, regardee en pleine resolution : plus de denture. De jour,
  depuis le bord de l'arene, la colonne blanche monte des rochers dans sa
  spirale de couleurs jusqu'a la couronne, bien visible sur le bleu du ciel,
  l'onde blanche au large ; de nuit, la couronne arc-en-ciel et son onde
  dominent tout le ciel. Du pied, la colonne file vers le haut dans sa spirale,
  la couronne vue de dessous. A 1 600 et 2 500 blocs, de jour, une ligne de
  couleurs se dresse au-dessus de l'horizon, dans la direction de l'arene : on
  sait ou aller.

## 94. Les cables du port : des chaines dessinees *(24 sept. 2026)*

« Dans la ville Haven, les cables qui relient les tours devraient etre plus
fins, il faudrait des barres de fer ou quelque chose de fin semblable a ca. »
Trois matieres proposees : les chaines, les cordes de Supplementaries, les
barreaux de fer. **Choix du joueur : les chaines.**

**Le probleme.** Le voxeliseur pose les cables des tours, les deux catenaires
et les rails de glisse en lignes de blocs pleins de la classe mur (lecon 12 de
`jak_voxelize.py`) : des cables d'un metre d'epaisseur.

**On ne touche pas au volume.** Changer `ctyport.jakv` changerait son sha1, et
tout ce qui s'y accroche serait a refaire ou a reposer : le releve de l'atelier
du joueur, les salles, la faune, l'invasion, et la ville deja posee dans chaque
monde. `tools/jak_cables.py` lit le volume TEL QUEL et retrouve les cellules
que le voxeliseur a posees le long des cables (les axes relus dans le decor
comme au voxeliseur, les segments tires en cellules de la meme facon ; une
cellule est un cable si le volume y a un mur qui ne tient a rien d'autre qu'a
la ligne) : 2 240 cellules, 16 attaches gardees la ou le cable entre dans une
tour.

### A. Le premier essai, en blocs, rejete

`haven/HavenCables` posait un bloc de chaine sur l'axe principal de chaque
troncon, dans ces cellules. Livre sur photos. Le joueur, capture a l'appui :
« elles ne sont pas reliees entre elles verticalement, on dirait qu'elles
flottent dans le vide, ce n'est pas beau du tout ». La ou le cable monte ou
descend, il avance en escalier : chaque marche etait un bout de chaine
horizontal decale d'un bloc du suivant. C'etait visible sur ma propre photo, et
je l'avais decrite comme des chaines « qui pendent dans le ciel ».

### B. Des chaines le long de la vraie ligne

Un bloc de chaine est droit et centre : un cable en biais ne se dessine pas
avec. Desormais :
1. La ville posee VIDE les cellules des cables (murs du volume et chaines du
   premier essai) : apres chaque pose, avant les releves du joueur, et une fois
   au demarrage sur une ville deja posee (l'etat de Haven garde la version, 2).
2. `jak_cables.py` recoud les tubes du decor de Jak 3 bout a bout -- 12 cables
   entiers : 6 cables des tours de 210 a 232 blocs, 6 rails de glisse (leurs
   tubes sont separes de 1,8 a 2,2 m : recousus jusqu'a 2,5 m ; au-dela le rail
   s'interrompt vraiment) -- et donne a chaque bout un BLOC TEMOIN, la cellule
   pleine de la tour ou il s'accroche (`haven_cables.json`, 65 Ko).
3. `client/HavenCableRenderer` dessine chaque cable comme le bloc de chaine de
   Minecraft l'est -- deux plans croises de trois pixels, a sa texture -- mais le
   long de sa ligne, en biais s'il le faut, la texture repetee a chaque bloc de
   long, eclairee comme l'air qu'elle traverse. Un cable ne se dessine que si le
   bloc temoin d'un de ses bouts est la chez le client (la ville est posee, son
   troncon charge) ; au-dela de 256 blocs, une chaine de trois pixels ne fait
   plus un pixel.
4. Le releve de l'atelier ignore ces cellules, comme la borne et le bouton.
Les lignes serviront au JET-Board pour glisser.

### C. Verifie

Banc de la ville : les 2 240 cellules sont vides apres la pose, chacun des 12
cables a son bloc temoin, l'etat est a la version 2. Photos `haven:camera`
(le monde des photos de Haven, ou la ville avait les chaines du premier
essai : « 2240 cellules de cables videes, version 0 -> 2, en 676 ms » au
demarrage) :
- Les catenaires entre les tours : une chaine continue qui pend en courbe, sans
  marche ; les cables qui descendent des tours : une chaine continue en biais.
- Les rails (quatre vues, cameras posees le long de leur vrai trace) : une
  chaine continue qui longe les murs des tours, epouse leur courbe, monte et
  redescend sans marche. Dans l'ombre des tours elle parait bleu nuit, au
  soleil gris clair : elle est eclairee comme l'air qu'elle traverse. La ou le
  rail de Jak 3 longe une corniche, la chaine passe contre sa face.
- De loin, Distant Horizons garde les lointains qu'il a calcules quand les
  cables etaient des murs pleins, jusqu'a ce que le joueur repasse pres des
  tours.

## 95. Les portes de Jak 3 *(24 sept. 2026)*

« J'aimerais implementer les portes de Jak 3 en porte Minecraft et qu'elles
s'ouvrent de la meme facon que dans le jeu original. » Choix du joueur : les
trois -- la porte du Hip Hog de trois sur quatre (d'office aux appartements et
au QG, et a poser dans l'atelier), une petite porte d'un sur deux, et le grand
sas du port.

### A. Ce que fait le jeu

`goal_src/jak3/engine/common-obs/airlock.gc` : une porte s'ouvre quand Jak
arrive a quelques metres, devant ou derriere, et se referme derriere lui, deux
fois plus vite qu'elle ne s'ouvre. `hip-door-a` : deux battants de bois dans un
cadre, 3,45 x 4,17 m, qui coulissent de 1,57 m chacun dans le mur en 1,67 s ;
`com-airlock-outer` : 12 x 12 m et 4 m d'epaisseur ; dans ses cinq secondes,
les trois barres glissent en travers et tournent pendant les deux premiers
tiers (il se deverrouille), puis les deux battants s'ecartent de 4 m chacun.
Les positions : `ctyport-actors.json` (une porte au Hip Hog, en biais de 33,6
degres ; une autre en (792, 66, 156), la ou le joueur a mis une porte en cuivre
dans son atelier -- non posee ; le sas en (583, 62, 148)).

### B. Ce qui est fait

- `tools/jak_door.py` cuit les deux modeles (format des voitures, un atlas) et
  ECHANTILLONNE leur animation en 24 pas : pour chaque os qui bouge, la matrice
  qui l'amene de la porte fermee au pas voulu. Piege : OpenGOAL ecrit le repos
  des articulations en matrice ; sans la lire, la porte fermee paraissait
  ouverte (premiere cuisson, vue sur les images de controle).
- `block/HavenDoorBlock` : une cellule par bloc de la porte, sur toute son
  epaisseur (un bloc ; quatre pour le sas, qu'on ne contourne pas par le cote) ;
  fermee, un bloc plein qui barre le passage ; ouverte, rien. Invisible : le
  controleur (`HavenDoorBlockEntity`) porte le centre de la porte et son lacet,
  guette les joueurs (pas les spectateurs), ouvre et referme. Casser une
  cellule casse la porte entiere.
- LE PASSAGE SUIT LES BATTANTS : une cellule ne s'ouvre que quand le bord des
  battants s'en est ecarte assez pour laisser passer un joueur, et toutes se
  referment des que la porte se referme. Le bord avance lineairement depuis la
  course ou les battants bougent (0 pour la porte du Hip Hog, 0,66 pour le sas)
  -- en dessous de la vraie courbe du sas, qui accelere puis ralentit : on ne
  traverse jamais une porte qui a l'air fermee. Grand ouvert, chaque battant du
  sas couvre encore deux metres de l'ouverture : ses deux cellules de bord de
  chaque cote restent pleines, le passage fait huit blocs. (Premier jet : tout
  le passage s'ouvrait a mi-course -- au sas, cela laissait traverser une porte
  encore verrouillee ; ce sont les donnees de l'animation qui l'ont montre.)
- `client/HavenDoorRenderer` dessine le modele, chaque triangle deplace par la
  matrice de son os au pas de la porte (interpolee entre deux pas).
- `haven/door/HavenDoors` pose d'office : la porte du Hip Hog aux trois
  appartements (leurs ouvertures de 3 x 4), au bar (en biais, comme dans le
  jeu), et le sas du port -- apres chaque pose de la ville, APRES le rejeu des
  releves (une porte ne prend que des cellules restees libres), et une fois au
  demarrage sur une ville deja posee (version 2 : une porte d'office qui a
  bouge d'une version a l'autre est remplacee). Le releve de l'atelier ignore
  ces cellules ; celles des portes que le joueur pose, il les releve.
- LE VOLUME N'EST PAS JAK 3 AU CENTIMETRE. Au bar, le voxeliseur a pose le sol
  une cellule au-dessus de celui du jeu (le seuil, en y 66) et l'escalier du mur
  en biais ne laisse que 2,1 blocs libres le long de la lame, decales de 0,33 :
  la porte s'y tient sur le seuil, au milieu de ce qui est libre, ses bords et
  son haut dans le mur (au premier jet, elle voulait le seuil et six de ses
  douze cellules etaient prises : elle n'etait pas posee). Au port, l'ouverture
  du mur fait douze cellules, centree en z 148 et non 148,4 : le sas decentre
  laissait voir le ciel sur une demi-cellule, il s'y centre.
- Trois objets pour l'atelier : Porte du Hip Hog, Petite porte de Haven, Sas du
  port (clic droit sur le sol : la porte se dresse de face, tournee vers le
  joueur).

### C. Verifie

Banc de la ville : chaque porte d'office a son controleur, fermee, qui barre le
passage ; le bar et le sas s'ouvrent pour qui reste devant -- tout le passage
libre, les bords du sas pleins -- et se referment derriere lui ; une petite
porte et une porte du Hip Hog posees a la main sur la rue tiennent toutes leurs
cellules, et partent entieres quand on en casse une : 17 OK, 0 KO. Banc de
l'atelier : 17 OK, 0 KO -- le releve de la ville nue reste vide, 2 870 cellules
du mod ignorees (cables vides et portes d'office compris) ; une petite porte
posee a la main entre au jeu d'essai : relevee (ses deux cellules, l'entite du
controleur), puis rejouee a sa place, centre et lacet gardes, par deux poses.

Photos `haven:porteN` (de face et de biais, `_dos` de derriere, `_mi` la porte
tenue ouverte jusqu'au milieu de la course de ses battants, `_ouverte` le vrai
joueur devant elle), sur le monde des photos qui avait les portes de la
version 1 (« porte SAS deplacee, l'ancienne s'en va », « 5 portes posees ») :
- Appartement : fermee, les deux battants de bois a poignees de metal dans leur
  cadre remplissent l'ouverture ; a mi-course ils coulissent dans le mur et
  l'appartement parait entre eux ; de l'interieur, le cadre entier et ses pieds ;
  devant elle, le vrai joueur la fait ouvrir, le passage est libre. Aux coins du
  haut, le cadre chanfreine du jeu laisse deux petits triangles d'ombre dans
  l'ouverture carree.
- Bar : la porte tient dans l'etroite ouverture du mur en biais comme si elle y
  avait toujours ete, sur le seuil ; a mi-course elle s'ouvre sur l'interieur du
  QG, de dedans sur la rue et ses passants.
- Sas : centre, il remplit son ouverture ; a la premiere serie, les barres
  glissaient et tournaient a « mi-course » mais les battants restaient fermes
  -- c'est ainsi que le jeu l'anime, et c'est ce qui a montre que le passage
  s'ouvrait trop tot. Corrige (la prise « _mi » tombe desormais au milieu de la
  course des battants) : de face, les battants s'ecartent et laissent voir le
  tunnel du port ; devant lui, le vrai joueur le fait ouvrir en grand. De
  derriere, c'est une masse de metal de quatre metres posee contre le mur,
  trois plaques de barres sur le dos, et ses battants glissent a l'air libre de
  part et d'autre : le mur du volume n'a qu'un bloc d'epaisseur, pas de
  logement pour eux.
- Petite porte, posee seule sur la rue : le modele du Hip Hog a un bloc sur
  deux, ses deux battants s'ecartent.

## 96. Regles et ailes : plumes en recompense, ailes +20, l'equipement du dehors en ville, l'usure sans casse *(24 sept. 2026)*

Le joueur, le 24 sept. au soir, pendant la fin du §95 : « Les objets qui
changent l'apparence des ailes [...] il faudrait qu'on puisse les obtenir en
recompense quand on finit le boss final ; chacun en obtient une aleatoirement
quand le mode Defi est reussi. Sinon, 2 ou 3 % de chance quand on finit un
sanctuaire. Mais plus dans les coffres. » -- « A partir de +15 elles ne
changent pas ; les +20 seraient environ 20 % plus grandes, et quelque chose en
plus, sans exagerer. » -- « Les niveaux heroiques, les statistiques et tous
les equipements qu'on obtient en dehors de la ville n'ont aucun impact sur les
degats des armes dans la ville ; on ne peut pas utiliser les equipements ni
les armes dans la ville, a part les ailes. » -- « Il faut empecher la
destruction des equipements ; uses au minimum, on les rend extremement
nerfes, et il faut les reparer. » Choix du joueur : pour les ailes +20, les
reflets d'Arcencium, la trainee en vol et la poussee d'envol (pas
l'atterrissage amorti) ; l'ordre : ces regles d'abord, puis les vehicules, le
JET-Board et les vitres.

### A. Les plumes d'ailes : une recompense

Ce que le joueur croyait, et ce qui etait : AUCUN coffre n'avait de plume
d'apparence (aucune table de butin ; le §28 promettait « les coffres rares »,
jamais branches -- le Rubis ne s'obtenait donc nulle part en survie). Elles
tombaient a 35 % des monstres de trois cents points de vie et plus, boss final
compris ; la victoire donnait en plus le Souverain Astral, une fois sur trois,
a tous. Desormais
(`SkinFeatherItem.pickReward` et `reward`) :
- VICTOIRE DU DEFI : une plume pour chaque joueur (`Finale.awardWingSkins`), au
  hasard parmi les apparences qu'il n'a pas encore, parmi toutes s'il les a
  toutes (il peut la donner) ; jamais le Prismatique, qu'on a d'office. Le
  monde ouvert n'en donne pas a la victoire : sa partie repart.
- PRISE D'UN SANCTUAIRE : trois chances sur cent pour chacun.
- Plus aucun monstre (`RuneDrops`).

### B. Les ailes +20

- PLUS GRANDES : +4 % par palier de +16 a +20, un cinquieme de plus a +20
  (`WingsLayer.sizeFor`).
- LES REFLETS D'ARCENCIUM, SUR LE BORD. Premier jet : les sept couleurs en
  bandes sur toute l'aile. Invisibles de dos d'abord (decales vers le corps,
  comme la lueur des apparences de lumiere : la matiere les cachait, seuls
  leurs bords depassaient) ; poses des deux cotes de l'aile, ils ont recouvert
  la peinture d'un arc-en-ciel neon. Le joueur : « ca denature totalement les
  couleurs des ailes et leur theme ; mets-le uniquement sur les bordures ».
  Desormais le masque de chaque apparence (`WingMasks`, refait a chaque
  rechargement) est son LISERE : la distance de chaque pixel au bord de la
  forme (chanfrein 3-4), blanc sur un quatre-vingt-cinquieme de la largeur,
  fondu vers l'interieur. Les sept couleurs y glissent de la racine a la pointe,
  une bande plus claire le parcourt, emissif (il luit la nuit, adouci apres une
  premiere nuit trop neon). « Ca me va pour les ailes, c'est mieux comme ca. »
- LA TRAINEE (`WingsTrail`) : en vol d'elytre, deux rubans aux couleurs de
  l'Arcencium suivent le bout des ailes et s'effacent en une seconde. Le bout
  vient de WingsLayer au moment ou il dessine le monde (pas l'inventaire, ni une
  ombre de shader, a moins de huit blocs du joueur) ; les rubans font face a la
  camera, une couleur par troncon ; un saut de plus d'un bloc et demi d'une
  image a l'autre (un teleport, un demi-tour) coupe le ruban au lieu de le
  tirer en travers du ciel (deuxiemes photos).
- LA POUSSEE D'ENVOL : au deploiement, huit tiques de la formule de la fusee
  du jeu, au client (une demi-fusee) ; au serveur, le souffle d'une fusee et un
  eclat de prisme pour tous.

### C. Des ailes vivantes

« J'ai l'impression qu'elles ne sont pas vivantes, que c'est juste du papier
qu'on a sur le dos. Est-ce qu'on pourrait legerement animer les ailes, comme
les armes ? » Une aile etait un seul plan qui pivotait d'un bloc. Desormais
(`WingsLayer.Shape`), une grille de dix colonnes sur six rangees : au-dela de
la racine, chaque troncon s'incline d'une vague qui suit les ondes du battement
et arrive a la pointe un quart de battement plus tard -- la pointe suit, comme
un vrai battement ; l'aile est un peu bombee de haut en bas ; le bout des
plumes frissonne, plus fort en vol. La matiere, la lueur, les reflets et la
trainee lisent la meme forme.

Verifie par des RAFALES : trente images, une toutes les deux tiques (une prise
dont le nom finit par `_rafale`, PhotoClient). Au repos, les ailes Obscures et
Prismatiques plient, se balancent et changent de forme d'une image a l'autre ;
en vol, les rubans ondulent avec le frisson du bout des ailes. Une premiere
rafale de vol faisait rouler le joueur et zigzaguer les rubans : l'essai
dirigeait la vitesse vers le point suivant du cercle, et la position que le
serveur connait a une tique de retard sur le client. Tangente et reguliere, le
vol est net.

### D. En ville, l'equipement du dehors ne sert a rien

Deja vrai : le Morph Gun blesse sans attaquant, donc sans aucun bonus du dehors
(`GunImpacts.source`), et les voitures aussi. Faux jusqu'ici : une epee ou un
arc du dehors blessait les monstres de la ville, une armure protegeait. Dans
Haven desormais (`HavenGear`) :
- un coup porte par un joueur ne blesse personne -- arme, outil, fleche,
  trident, sort, potion ; seul le POING reste (main vide, ou un objet qui n'est
  ni arme ni outil), d'un point au plus, sans bonus : de quoi lever l'armee de
  mouettes de Jak 3 (§85), pas de quoi se battre ;
- l'armure et ses enchantements ne protegent plus un joueur, d'ou qu'elle
  vienne ; un bouclier ne pare pas ;
- les artefacts (`Artifacts.wearing`) et les runes (`RuneEvents.apply`) de
  l'equipement se taisent. La Semelle de Prisme et le Lest de Gangue, qui
  passaient par les attributs de la piece (une piece ne sait pas qui la porte),
  deviennent des attributs du porteur, renouveles toutes les demi-secondes ;
- restent les ailes -- double saut, vol plane, vol d'elytre, bonus
  d'apparence -- et les coeurs des niveaux heroiques.

### E. L'usure sans casse

Aucun evenement de NeoForge ne retient une piece du jeu ou d'un mod qui se
casse : le mod a son premier greffon, `mixin/ItemStackMixin` (sur
`ItemStack.hurtAndBreak`, `emeraldweapons.mixins.json`). `GearWear` refait le
chemin du jeu pour un EQUIPEMENT -- arme, piece d'armure, bouclier, les
familles des etablis (`GearEligibility`) --, sans la derniere marche : l'usure
s'arrete a un point de la fin. La, il est USE (un message, une ligne rouge dans
l'infobulle) et ne garde que le dixieme de sa force : ses coups (au corps a
corps, par ses fleches -- une fleche connait son arc --, par les pouvoirs qui
passent par son porteur), son armure (ses modificateurs, bonus de rarete
compris), ce qu'un bouclier pare ; celui d'Arcencium ne riposte plus. Repare,
il retrouve tout. Les outils (pioche, pelle, houe) se cassent encore.

### F. Verifie

- Banc de la partie : 59 OK, 1 KO (l'ancien : l'arche de l'Heure Doree). Les
  plumes : dix apparences tirees en quatre cents, jamais le Prismatique ; toutes
  debloquees sauf le Rubis, c'est lui qui vient ; la plume arrive dans le sac ;
  3 %. L'usure : une epee de fer a 249/250, un plastron d'Arcencium a 719/720,
  un bouclier a 335/336, jamais casses ; une pioche se casse ; le plastron use
  compte 0,9 d'armure au lieu de 9 ; une epee usee fait 0,94 contre 9,84 reparee
  (rapport 0,096) ; un bouclier d'Arcencium use laisse passer 3,54 d'un coup de
  4, sans riposte, et ne se casse pas.
- Banc de la ville : 18 OK. En ville : l'epee ne blesse pas, le poing fait
  0,94, le Morph Gun 20 -> 13,2 ; l'armure, ses enchantements et le bouclier ne
  protegent plus ; un artefact se tait.
- Banc de l'invasion : 47 OK, 1 KO (un tirage : l'apparition la plus proche a
  24,0 blocs, pile a la limite). Deux corrections du banc lui-meme : le zombie
  meurt au Morph Gun (un coup de joueur ne blesse plus en ville) ; le joueur du
  bouton recoit aussi les quetes de la maitrise -- depuis le lot 3 (§86) elle
  les demande, le bouton refusait, et six epreuves tombaient.
- Banc de la faune : 31 OK (la mouette frappee a la main leve l'armee) ; des
  quetes 51 OK, du parcours 51 OK, des vehicules 152 OK, des armes 178 OK.
- Photos des ailes (`ailes:dos`, `dos_nuit`, `vol`, `vol_nuit`, l'apparence
  apres la barre, le palier en hauteur de prise ; l'automate tourne le joueur
  en rond au-dessus de l'estrade, le regard dans le sens du vol) : +15 contre
  +20 (Prismatiques, Obscures) ; le lisere de jour et de nuit (Obscures,
  Prismatiques, Braise) ; en vol, les deux rubans qui suivent la courbe.

## 97. Chaque apparence d'ailes s'anime, et la lueur se voit de dos *(24 sept. 2026)*

Le joueur, sur les photos du §96 C : « C'est deja pas mal pour les ailes. Mais
tu as anime le squelette. Moi, je voulais que tu animes chaque skin des ailes,
un peu comme on a anime avec des frames l'epee. » Et, a la question sur la
lueur des apparences de lumiere, cachee de dos : « Oui, qu'elle se voie de
dos. » Le battement souple du §96 C reste ; la peinture de chaque apparence
s'anime par-dessus.

### A. Vingt images par apparence

`tools/wing_anim.py` fait, pour chacune des onze apparences, une bande de vingt
images (256 x 256 chacune, `textures/wings/anim/<apparence>.png`) de ce qui
BOUGE dans sa peinture, tire de la peinture elle-meme -- ses parties claires,
ses couleurs, ses cristaux, ses veines --, a ses couleurs : rien ne denature
une apparence (le refus du §96 B). Comme la vague de l'epee, ce qui court va
de la racine vers la pointe. Les recettes :

- Prismatiques et Rubis : un reflet qui balaie l'aile en diagonale, des eclats
  qui scintillent chacun a son tour ;
- Aurore : deux vagues de teinte qui courent le long des voiles, en sens
  contraire de couleur, des eclats ;
- Pierres precieuses : un eclat d'or qui court sur le filigrane, les pierres
  qui s'allument tour a tour ;
- Braise : les flammes qui vacillent (deux bruits doux qui montent vers la
  pointe), une braise qui court de l'omoplate a la pointe, des escarbilles qui
  s'envolent en s'eteignant ;
- Tempete : un reflet froid, trois eclairs par boucle qui claquent en double
  coup sur les traits clairs et rayonnent, des etincelles ;
- Emeraude : une lueur verte qui court vers la pointe, des eclats ;
- Obscures : deux ondes a la fois dans les veines, un coeur qui bat ;
- Givre : un reflet de glace, du givre qui scintille ;
- Papillon : un reflet nacre, une irisation, quelques points qui brillent ;
- Souverain Astral : les nervures d'or qui s'allument en onde, la nebuleuse
  qui change de teinte, les etoiles qui scintillent.

Chaque effet porte sur toute l'aile -- un plancher sur la forme, plus fort sur
ses parties --, avec un halo, et rien ne deborde de la forme. PREMIERE97

### B. Au jeu : comme une texture animee fondue

Une peinture d'ailes n'est pas dans l'atlas des objets : le jeu ne l'anime
pas de lui-meme (le `.mcmeta` de l'epee ne sert qu'aux sprites de l'atlas).
`WingAnims` fait ce que fait le jeu pour une texture animee fondue : a chaque
tique, l'image du moment et la suivante, melangees d'un tiers, dans une
texture a part (trois tiques par image, une boucle de trois secondes). Le
melange suit l'opacite -- une etincelle qui s'eteint palit, elle ne noircit
pas --, et un pixel transparent sort noir. La bande se charge a sa premiere
apparition a l'ecran, se relit a chaque rechargement des ressources.

`WingsLayer` la pose des deux cotes de l'aile, sur la meme forme que la
peinture (elle plie et frissonne avec elle) : en lumiere pour les apparences
de lumiere, elle luit la nuit ; eclairee par le monde pour les Obscures et le
Papillon, comme leur peinture.

### C. La lueur de dos

La passe de lueur des apparences de lumiere etait decalee vers le corps : de
dos -- la vue de tout le monde en troisieme personne --, la matiere la
cachait. Elle se pose maintenant des deux cotes, comme les reflets (§96 B).

### D. Verifie

- Trois series de rafales de dos (automate, Complementary actif, trente
  images a deux tiques d'ecart) : la premiere, effets trop sages ; la
  deuxieme, visibles, balayages trop blancs sur les ailes claires ; la
  troisieme, gardee : Braise, Tempete, Obscures, Souverain Astral, Aurore,
  Prismatiques, Emeraude de jour ; Braise, Souverain Astral, Emeraude,
  Obscures de nuit ; Prismatiques +20 de nuit. On y voit les flammes, les
  veines, la vague verte, les etoiles et les eclats bouger pendant que l'aile
  bat.
- La lueur de dos : de nuit, vues de dos, les apparences de lumiere luisent
  (Braise, Emeraude, Souverain Astral, Prismatiques +20), la ou elles etaient
  sombres ; de jour, elles sont aussi un peu plus claires de dos -- comme
  elles l'etaient de face. Les Obscures restent sombres la nuit, comme leur
  peinture.
- En vol d'elytre, la camera voit les ailes par la tranche : ces rafales ne
  montrent pas la peinture.
- Une premultiplication de la couleur (le remede du §88) a ete essayee puis
  retiree : le lisere des ailes +20, blanc jusque dans ses pixels
  transparents, reste net sous Complementary -- le piege du §88 ne touche pas
  ce rendu --, et premultiplier eteignait les halos.

## 98. Les vehicules s'abiment, explosent, et l'on tire de son siege *(24 sept. 2026)*

Le joueur, le 24 sept. au soir : des etats pour les vehicules -- « parfait,
bon, moyen, mal, detruit » --, de la fumee des « moyen », de plus en plus
noire, et une explosion ; « la destruction aussi par les coups et les armes » ;
« pouvoir utiliser les armes en conduisant » ; « en premiere personne, dans les
gros vehicules, le capot bouche la vue ». Jusqu'ici, tous les vehicules etaient
indestructibles (`hurt` rendait faux), et on ne tirait pas a bord. Tout est
repris de Jak 3 (le code GOAL : vehicle.gc, vehicle-util.gc, vehicle-states.gc,
vehicle-effects.gc, hvehicle.gc).

### A. La sante et les etats

`VehicleDamage` : la sante est une part, de 1 (neuve) a 0, comme dans le jeu.
Chaque coup en retire ses points de Jak divises par ceux du vehicule -- 24
pour une voiture, 15 pour une moto --, et un quart de moins quand un joueur
conduit. Les etats : PARFAIT (neuve), BON (des 0,75), MOYEN (0,5 a 0,75), MAL
(sous 0,5), DETRUIT (0). Ils se lisent a la fumee (`VehicleDamageClient`, les
deux points du jeu, a l'arriere d'une voiture, a l'avant d'une moto) :
- MOYEN : des bouffees blanches de temps en temps ;
- MAL : une fumee grise continue, qui noircit avec les degats ; sous 0,25, le
  feu -- la flamme du jeu, en grand, qui vire a l'orange puis au noir --, une
  fumee presque noire et, parfois, des etincelles electriques qui gresillent ;
- et, au volant, l'indice du conducteur dit l'etat, en couleur.
Pas de reparation : le jeu n'en a pas. La sante se sauvegarde (« Sante »).

### B. Ce qui abime

- LES CHOCS : la vitesse perdue d'un coup (`VehicleImpacts.crash`, le seul
  point ou passent tous les chocs qui s'entendent), remise a l'echelle du jeu
  -- Jak 3 compte la vitesse changee, rebond compris --, puis les paliers du
  jeu : sous 25 m/s presque rien, 25 cinq points, 32 dix, 70 la mort. Un mur
  pris a pleine vitesse vaut dix points : trois ou quatre pour la voiture d'un
  joueur.
- LES COUPS : un coup de poing, quatre points, un toutes les demi-secondes, et
  seulement a mains nues -- en ville, rien du dehors ne blesse (`HavenGear`,
  §96). Un coup sur une des boites de la voiture est un coup sur elle.
- LES ARMES : les points de chaque tir, les memes que contre un monstre -- ce
  sont ceux du jeu (Blaster 2, Scatter Gun 3 de pres, Vulcan Fury 2, Beam
  Reflexor 1,5, Gyro Burster 2, Peacemaker 16) --, sauf la ou Jak 3 compte
  autrement : la grenade Plasmite detruit d'un coup (36), l'onde du Wave
  Concussor vaut 8 fois sa charge, l'Arc Wielder 5 par accroche, la Super Nova
  detruit tout ce qu'elle souffle. Les rayons s'arretent sur un vehicule, le
  Beam Reflexor aussi ; les explosions abiment ce qu'elles soufflent
  (`VehicleImpacts.blast`, memes rayons).

### C. Detruit

Sous zero : les occupants sautent (2,5 blocs), le pilote du trafic
disparait, le vehicule tombe ; sa sante coule d'une demi-part par seconde et
il EXPLOSE a -0,25 -- tout de suite apres un coup mortel. L'explosion (7,5 m
pour une voiture, 5,6 pour une moto) blesse ce qui est pres de deux points de
Jak -- un quart de sa vie pour un joueur, comme Jak --, repousse, et souffle et
abime les autres vehicules : les explosions en chaine sont possibles.
L'epave, noircie au quart de ses couleurs, saute, tourne, retombe, brule et
fume noir cinq secondes, puis disparait ; une voiture d'appartement revient
alors neuve a sa place (`HavenCars`, a la verification suivante). On ne monte
pas dans une epave, et elle ne revient pas a sa place si elle tombe a l'eau.

### D. On tire de son siege

Le Morph Gun marche a bord d'un vehicule de Haven, au volant comme passager
(`GunClient`, `GunFire.refusal`, la barre des munitions) ; sur tout le reste
(cheval, bateau), toujours pas. Ses propres tirs ne touchent jamais le
vehicule ou l'on est (vehicle.gc:1140-1145) : ni ses rayons, ni ses
projectiles, ni ses explosions, et la grenade Plasmite ne se declenche plus
sur lui.

### E. La vue du conducteur

Premieres photos (`vehicule:<modele>/conducteur`, nouvelle prise de
l'automate, joueur assis) : la coque de cara remplissait l'ecran, la traverse
du toit de carc le barrait ; carb genait a moitie, les motos pas du tout. Ce
n'etait pas seulement le capot : la camera ne penche pas avec la voiture, et
la voiture penchee vers le poids du conducteur lui montait devant les yeux.
Desormais, en premiere personne, depuis une voiture :
- sa voiture est dessinee DE NIVEAU (`JakVehicleRenderer`) ; les autres
  joueurs et la troisieme personne la voient toujours pencher ;
- la camera monte, a l'aplomb des yeux, juste assez pour que la carrosserie
  devant reste dix degres sous le regard (`JakVehicleClient.cockpit`, le
  second greffon du mod, `CameraMixin`) : un tiers de bloc environ. A huit
  degres, on voyait le paysage mais pas la route (photos).
Un premier essai -- ne pas dessiner ce qui passe au-dessus du regard -- ne
suffisait pas : le long capot de cara ne monte pas jusqu'a l'oeil, il cache la
route jusqu'a deux degres sous l'horizon, et la traverse de carc a une
doublure plus basse. Les motos ne changent pas.

### F. Verifie

- Banc des vehicules : 162 OK. Nouvelles epreuves : les etats ; un tir de
  Blaster sur une des boites (sante 0,9167, deux points sur vingt-quatre) ; un
  rayon d'arme s'arrete sur la voiture, un occupant ne vise pas la sienne ; les
  coups de poing (quatre points, un seul par demi-seconde, rien avec une epee) ;
  les paliers des chocs (0,23 -- 5 -- 10 points) ; la destruction (l'occupant
  saute, l'explosion apres huit tiques, l'epave) ; l'explosion blesse un husk a
  cinq blocs et demi (7,9 PV : huit, moins son armure) et abime la voiture
  voisine de deux points ; l'epave disparait apres 99 tiques ; la grenade
  Plasmite detruit d'un coup ; la sante se sauvegarde et se relit ; le mur pris
  a pleine vitesse retire dix points (etat MOYEN).
  Le premier passage : 147 OK, 15 KO. Les essais de physique (murs, virage
  serre, plafond, montee) reprenaient le meme vehicule, que leurs chocs
  abimaient jusqu'a le detruire -- et l'epave, qui ne butait qu'avec sa boite
  centrale, entrait dans les murs : chaque essai de physique part desormais
  d'un vehicule neuf, et l'epave bute avec toutes ses boites, en sous-pas
  (`VehiclePhysics.move`). Le coup de poing etait refuse : voir plus bas. Le
  husk : un monstre de l'invasion hors de la grille est retire a la
  demi-seconde (`HavenInvasion.sweep`), le premier cobaye avait disparu avant
  l'explosion.
- UN DEFAUT D'AVANT, TROUVE LA : `now - Long.MIN_VALUE` deborde en negatif.
  Depuis le 22 sept. (§83), tous les chocs annonces par le client du
  conducteur etaient refuses (`VehicleImpacts.reported`, garde de quatre
  tiques) : la voiture d'un joueur ne faisait ni fracas ni eclats pour les
  autres. Les deux gardes (choc annonce, coup de poing) partent maintenant de
  `Long.MIN_VALUE / 2`.
- Banc des armes : 178 OK (les rayons, le Blaster, le Reflexor, la grenade qui
  voient les vehicules). Banc de la ville : 18 OK (la regle du poing, partagee).
- Photos (`vehicule:cara/dos@<sante>`, Complementary actif) : les cinq etats,
  de jour et de nuit ; l'explosion en rafale (`/dos_explosion`, une carb posee
  a cote -- posee devant, au-dela de l'estrade de quinze blocs sur dix, elle
  tombait dans le vide avant la rafale) : la carb noircit, saute, tourne,
  retombe sur le flanc, brule et fume ; la voiture d'a cote est repoussee. La
  fumee, d'abord opaque et grossissant de 3,5 % par tique, faisait un gros
  nuage de paves sur l'arriere : elle est a demi transparente, grossit a peine
  et monte en deux colonnes ; le feu, fait de volutes teintees, faisait des
  taches jaunes, puis trop petit se perdait derriere la fumee : c'est la
  flamme du jeu, plus grande, dessinee apres la fumee. La vue du conducteur :
  avant et apres, les trois voitures.
- L'automate de photos : une rafale suivie d'une prise simple repartait pour
  un tour et prenait le nom de la suivante (`PhotoClient`, la rafale finie ne
  repart plus).

## 99. On vole les vehicules du trafic *(24 sept. 2026)*

La suite de l'ordre choisi par le joueur (§96) : apres les degats des
vehicules (§98), « voler un vehicule du trafic ». Jusqu'ici on ne montait pas
dans le trafic (`canAddPassenger` refusait les joueurs).

### A. Comme dans Jak 3

On prend un vehicule du trafic en y montant : un clic droit, comme sur une
voiture d'appartement (`JakVehicleEntity.board` -> `HavenTraffic.hijack`). Le
trafic vole en voie haute, a neuf blocs de la rue : on y arrive en volant avec
les ailes, ou depuis un pont ou une terrasse.
- LE PILOTE DESCEND et redevient un habitant qui marche (vehicle-rider.gc:134-
  160) : il perd la marque de pilote, retrouve son intelligence, garde les
  marques des habitants de la ville d'aujourd'hui. Pose au sol s'il y en a a
  portee (la descente des joueurs) ; sinon -- au-dessus de l'eau --, il saute a
  cote du vehicule et tombe : la descente du jeu le posait sur le toit (banc).
  Un habitant ne se blesse pas en tombant (`HavenRules`).
- LE VEHICULE QUITTE LE TRAFIC -- sa voie, son pilote, sa marque -- et devient
  VOLE (marque `emeraldweapons.haven_vole`). Il GARDE SON ELAN ET SA VOIE HAUTE :
  la sortie d'un conducteur remet la voie a zero et reprend la vitesse du joueur
  qui conduisait (`removePassenger`, hvehicle.gc:1113) ; la premiere photo
  montrait la voiture volee redescendue au rase-sol, arretee.
- Le trafic ne le compte plus : un autre vehicule nait ailleurs.
- LAISSE VIDE, SANS JOUEUR A MOINS DE 64 BLOCS, CINQ SECONDES, IL S'EN VA
  (`HavenTraffic.abandoned`, chaque seconde) -- les cinq secondes hors de vue du
  jeu (vehicle-states.gc:250-307) --, sinon les vehicules pris et laisses la
  s'entasseraient. Vide et gele -- parti seul sur son elan hors de la zone qui
  tique --, ou sorti de la ville, il s'en va a la seconde (`HavenTraffic.update`,
  comme un vehicule du trafic gele) : son compte d'abandon ne tourne que s'il
  tique (banc). Il part aussi au depart vers le village, comme les autres.
- Le chauffard de Keira (§86) : si un joueur le vole, ce n'est plus lui ; un
  autre vehicule du trafic prend sa place.
- Il s'abime et explose comme tout vehicule (§98), et l'on y tire de son siege.

### B. Verifie

- Banc de l'invasion : 50 OK. Le vol : le vehicule quitte le trafic, garde son
  elan et sa voie haute, n'est plus compte ; son pilote descend (pose au sol,
  1,8 a 10 blocs plus bas) et redevient un habitant qui marche ; laisse seul,
  il est retire dans les dix secondes. Deux passages l'ont corrige : le
  premier voyait le pilote pose sur le toit et le vehicule redescendre a
  l'arret ; le deuxieme, le vehicule vole parti sur son elan hors de la zone
  qui tique, jamais retire.
- Banc des quetes : 51 OK (le chauffard).
- Photo (`haven:vol`, nouvelle prise : la ville passe en paisible, le joueur
  est pose sur le vehicule du trafic le plus proche et y monte comme d'un clic
  droit) : au volant d'une car-a prise au trafic, en voie haute au-dessus du
  port ; l'ancien pilote tombe vers la rue. La premiere montrait la voiture
  redescendue au rase-sol -- d'ou le correctif de l'elan et de la voie.

## 100. Le JET-Board *(25 sept. 2026)*

La suite de l'ordre choisi par le joueur (§96) : « JET-Board : il s'obtient a
l'achat comme les armes ; il donne acces aux zones sur les chaines (les rails) --
y mettre des recompenses ; eventuellement un defi pour l'exploiter ; il va sur
l'eau ». Ses choix (24 sept.) : 200 orbes chez Tess ; une trentaine d'orbes le
long des rails ; la course de Tess -- enchainer les deux chaines en passant des
anneaux, chronometre, bronze, argent et or comme le stand de tir, quatrieme
quete de Tess, facultative, rejouable ; et, s'etant ravise sur la sortie, « un
nouvel emplacement expres pour lui, un peu comme les artefacts, et une touche
pour l'activer et le desactiver ».

### A. La planche

Le modele est celui du jeu (`levels/common/board-lod0.glb` de l'export OpenGoal,
cuit par `tools/jak_gun.py` avec les armes : `jak_gun/jet_board.bin`, 244
triangles). TOUT VIENT DU JEU (engine/target/board, target-board.gc), en blocs et
en tiques -- 1 m = 1 bloc, 20 tiques par seconde. Dans Jak 3 la planche n'a pas
de physique a elle : c'est le controleur de Jak avec les reglages de la planche.
- AU SOL ET SUR L'EAU (qu'elle prend comme de la pierre, sans ralentir) : 25 m/s
  bouton tenu, 10 m/s lachee -- elle glisse encore, le jeu n'a pas de frein --,
  35 au plus ; 18,75 m/s2 d'acceleration ; S freine (31,25 m/s2). On dirige
  comme au baton de Jak, par rapport au regard. Elle plane a un demi-bloc du sol,
  a huit dixiemes sur l'eau, et monte seule une marche d'un bloc : le jeu ne fait
  monter une marche qu'a ce qui est pose au sol, et la planche, qui plane,
  butait contre la premiere marche de l'escalier du quai ouest (banc de la
  course) ; elle se dit donc posee pendant son pas quand elle plane.
- BOUTON LACHE, ELLE AVANCE ENCORE, meme partie de l'arret : la poussee du jeu
  garde 40 % sous un stick lache (`lerp-scale 0.4 1.0` de son amplitude,
  target-board.gc:1199). Garde tel quel ; S tenu la retient (la premiere serie
  de photos l'a montre : la planche posee pour la prise etait partie seule).
- LE SAUT se charge en tenant Espace, avec la barre de saut du cheval : d'un
  bloc a six et demi. La vitesse de depart est celle qui met le sommet a la
  hauteur voulue AU PAS D'UNE TIQUE (la racine de 2gh depassait de 0,7 bloc).
  Gravite du jeu : 60 m/s2, chute limite 40 m/s.
- SUR UN RAIL, elle s'accroche d'elle-meme quand on y retombe (le jeu demande le
  bouton carre tenu), garde sa vitesse, freine un peu (3,75 m/s2 lente, 0,75 a
  pleine vitesse), gagne a la descente et perd a la montee ; Z pousse (+10 m/s2),
  S freine. Au bout, elle s'envole droit devant ; Espace saute du rail ; sous un
  demi-metre par seconde, elle tombe de cote.
- Le joueur est DEBOUT dessus, le corps dans l'axe de la planche. Pas de chute
  qui blesse : on retombe de toute hauteur, comme Jak (le jeu passait sinon la
  chute de la planche a son passager).
- QUI SIMULE : le client du joueur dessus, comme les vehicules ; le serveur recoit
  ses positions.

### B. Sa case et sa touche

- L'achat chez Tess (200 orbes, avec les armes) donne la planche ; elle va
  aussitot dans SA CASE CURIOS (`jet_board`, gardee a la mort), sinon dans le
  sac. Jetee, elle disparait au sol et revient : celui qui l'a achetee la
  retrouve chaque seconde dans Haven (`JetBoardKeeper`).
- LA TOUCHE est `;` (a droite du L ; M sur un clavier AZERTY) : toutes les
  lettres sont prises dans le profil du joueur. Elle sort la planche sous les
  pieds, avec l'elan du joueur, ou la range. Seulement dans Haven.

### C. Monter sur les rails : les tremplins

Les six rails de Jak 3 (city-port-smallpipe-straight-grind, `HavenCables`,
lignes « rail ») pendent sous les arcades, de QUATORZE A TRENTE BLOCS au-dessus
de la rue, et RIEN N'Y MENE : pas de plancher d'ou sauter (le plus haut est
douze blocs dessous ; le saut en fait six et demi), et depuis la baie les
piliers des arcades barrent toutes les trajectoires essayees (des centaines,
simulees tique par tique contre la ville posee). D'ou TROIS TREMPLINS
d'eco bleu (`JetBoardPads`) au pied des chaines : on y passe en planche, elle
part sur le rail, trois blocs apres son bout ; a pied, rien. Un cercle bleu qui
bat, une spirale, une colonne de lumiere, des etincelles (`JetBoardPadRenderer`).
- A L'EST, sous le bout bas du rail 6. LA CHAINE EST NE SE FAIT QU'EN MONTANT
  (6, 7, 8) : dans l'autre sens, aucun saut ne retombe sur le rail suivant, a
  aucune vitesse ni aucune charge (simule). Elle finit en l'air, trente blocs
  au-dessus de la baie. Son elan est le plus long (quinze blocs : la planche
  arrive a 20 m/s) : le saut de quatorze blocs vers le rail 7 demande alors 80 %
  de charge, ce que la barre du cheval garde quand on tient Espace (a 16 m/s, il
  fallait la charge pleine au dixieme de seconde pres).
- A L'OUEST, sous le bout du rail 9 (cote centre) et sous celui du rail 11 (au
  bout de la ville) : la chaine ouest, sauts de huit blocs, se fait dans les deux
  sens, a toute vitesse, sauts a mi-charge.
- Le saut du tremplin est calcule comme celui de la planche : sommet a 0,8 bloc
  au-dessus de la hauteur de glisse, a l'aplomb du point vise. La planche ne se
  dirige pas pendant le vol ; il faut etre sorti du tremplin pour qu'il relance.

### D. Les orbes des rails

TRENTE ORBES au-dessus des six rails, un tous les onze blocs et demi, a hauteur
des hanches de celui qui glisse (`tools/haven_orbs_map.py --rails`) : on ne les
prend qu'en planche (ou avec les ailes +20). Ils s'AJOUTENT apres les 150 caches
-- le numero d'un orbe est son rang, et les fiches des joueurs retiennent les
numeros trouves : le tirage des 150 ne se relance pas. Le compteur passe a 180.
Un orbe regarde desormais s'il est pris A CHAQUE TIQUE : a 25 m/s on parcourt
cinq blocs en quatre tiques, et l'on passait entre deux verifications.

### E. La course de Tess

Quatrieme quete de Tess (`course`, apres le tireur d'elite), sur la planche
(sans elle, la carte dit « il faut le JET-Board »), facultative (hors de la
maitrise) et rejouable : bronze 40, argent 60, or 80 orbes, et la difference si
l'on fait mieux. LE TRACE (`JetBoardCourse`, 47 anneaux) va d'est en ouest :
1. le tremplin est (le chrono part), les rails 6, 7 et 8 en montant ;
2. LE PLONGEON du bout du rail 8 dans la baie, trente blocs plus bas (seize a
   quarante blocs plus loin selon la vitesse, a cote du cargo amarre) ;
3. LA BAIE vers l'ouest, au large des quais, de la jetee du centre et du bout du
   bras ouest : un demi-kilometre d'eau libre (verifie tous les demi-blocs, a
   deux blocs de marge) ;
4. L'ESCALIER du quai ouest -- les quais sont a huit blocs au-dessus de l'eau,
   une planche tombee dans la baie ne remonte que par des marches d'un bloc, en
   diagonale ici --, puis la rue jusqu'au tremplin ouest, a l'ouest de deux bacs
   de deux blocs de haut (chemin cherche cellule par cellule : marches d'un bloc
   au plus, voisines comprises, la planche fait 0,9 bloc de large) ;
5. les rails 9, 10 et 11 ; l'arrivee au bout du rail 11.
Les anneaux des rails sont a la hauteur du torse, tous les douze blocs ; ceux des
sauts au milieu du vide, et ils se passent a toute la hauteur des arcs qui
retombent sur le rail suivant : qui a saute est passe. LES TEMPS : la planche
fait le trace seule en 40,3 s au banc (bouton tenu, droit sur chaque anneau,
sauts lances au bout des rails a la bonne charge) ; l'or a 48 s (un cinquieme
au-dessus), l'argent a 65 s (de quoi rater un saut ou deux), le bronze pour qui
finit dans les trois minutes.

### F. Verifie

- Banc des vehicules : 173 OK. La planche : sur l'eau 23,6 m/s apres 5 s a
  0,80 bloc ; lachee 9,9 m/s ; freinee a l'arret en 1 s ; sauts de 6,51 et
  1,01 blocs ; 0,50 bloc au-dessus de la rue ; un rail pris, suivi, quitte au
  bout. LES TROIS TREMPLINS, dans le monde tel qu'il est (meubles de l'atelier
  compris) : chacun accroche son rail a la quatorzieme tique, a 3,0 a 3,3 blocs
  du bout. LA COURSE, faite par la planche seule : 47 anneaux en 40,3 s -- la
  chaine est en 7 s, la baie en 20, l'escalier et la rue en 2, la chaine ouest
  en 10. Le premier passage s'etait arrete au pied de l'escalier, a l'arret :
  la planche ne montait pas les marches (elle se dit desormais posee pendant son
  pas, voir A) et le trace passait sur un bac de deux blocs (d'ou l'escalier pris
  en diagonale et la rue a l'ouest des bacs).
- Photos (`haven:board_*`, monde de photos de Haven) : le tremplin -- la
  premiere prise le montrait a peine, un disque pale en plein jour ; plus grand
  et plus opaque, avec une colonne de quatre blocs et demi et un coeur de sept,
  il se voit --, les reperes du depart de la course, la planche de dos et de
  face (le nez devant, les deux ailerons de Jak 3 derriere, le joueur debout au
  milieu), l'ecran de Curios avec la planche dans sa case, et une rafale bouton
  tenu : le tremplin, le vol contre la facade, la glisse sous les arcades, un
  orbe ramasse en passant. Le rail, dessine en chaine fine, se voit mal de la
  rue ; les orbes et la colonne du tremplin le signalent.
- L'AGENDA DEBORDAIT : une page de livre tient quatorze lignes, et les trois
  heros par page n'y tenaient pas deja avant la course (photo : Keira coupee a
  sa premiere quete, le Pecheur absent). Deux heros au plus par page, Tess seule
  (quatre pages de quetes) ; photographie vide et pleine, l'argent partout.
- Banc des quetes : 58 OK (7 de plus) -- dix-neuf quetes, la course apres le
  tireur d'elite, a la medaille, rejouable et hors de la maitrise ; 180 orbes
  dont les 30 des rails apres les 150 ; la course refusee sans la planche ; les
  47 anneaux passes : l'or et 80 orbes, puis refaite, rien de plus ; les seuils
  des medailles. Le cobaye y est « sur » la planche sans y monter : un joueur
  factice de NeoForge ne monte sur rien (`FakePlayer.startRiding` refuse
  toujours) -- trois KO du premier passage venaient de la, et du serveur qui
  traduit les textes du mod en anglais (on teste la cle).

### G. Choix du joueur (25 sept.)

- Les TREMPLINS, ajout de ma part (Jak 3 n'en a pas a ces rails, mais rien n'y
  mene dans la ville posee) : GARDES.
- La planche qui repart seule bouton lache, comme dans le jeu : GARDEE.
- Livre : commit, push et installation au profil.
- Reste a voir : les rails, en chaine fine, se voient mal depuis la rue.

## 101. Les vitres de Jak 3 *(25 sept. 2026)*

La derniere demande de la liste du 24 sept. (§96) : « des vitres de Jak 3, style
futuriste comme les portes, bordure tres legere, vitre au centre ; elles se relient
entre elles comme les vitres ; clic droit : la bordure se referme sur la vitre en
ellipse -- un iris qui se rejoint au centre --, re-clic : elle se rouvre. Masque ou
montre l'exterieur. » Son choix (24 sept.) : UN IRIS PAR FENETRE -- un cadre fin autour
de toute la fenetre reliee, une seule ellipse qui se resserre en son centre, et un clic
sur n'importe quelle vitre ferme ou rouvre toute la fenetre.

### A. La vitre

Un bloc, « Vitre de Jak 3 » (`haven_window`, `HavenWindowBlock`), dans l'onglet du mod,
pour l'atelier (§87) ; cassee, elle tombe. Une vitre fine au milieu du bloc, tournee
selon le mur : posee face au joueur. Elle se RELIE a ses voisines du meme axe, a gauche,
a droite, en haut et en bas, et ensemble elles font UNE FENETRE : le verre -- un bleu
pale translucide, deux reflets en biais -- est d'un seul tenant (ni tranche ni cadre
entre deux vitres reliees), et le CADRE, deux pixels, ne borde que le pourtour. Les
metaux sont ceux des portes de Jak 3 (§95), tires de leur atlas par
`tools/haven_window.py` : le cadre, l'acier brosse clair de la porte du Hip Hog ;
l'iris, l'acier sombre des panneaux du sas du port. Une vitre en main, un clic sur une
vitre en pose une autre contre elle au lieu de fermer la fenetre.

### B. L'iris

- UNE ELLIPSE par fenetre, centree sur son rectangle (moins le cadre) : grande ouverte,
  elle le contient tout entier (racine de 2 fois ses demi-axes) ; elle se resserre
  jusqu'a rien en 24 tiques, une seconde et un cinquieme, en douceur aux deux bouts.
  Chaque vitre dessine sa part (`HavenWindowRenderer`), PIXEL PAR PIXEL -- seize par
  bloc, comme les textures --, et un LISERE d'acier clair borde le verre qui reste.
- DEVANT LE VERRE, des deux faces, en retrait dans l'epaisseur du cadre.
- En pleine course, un clic fait demi-tour d'ou il est (courbe symetrique). Un piston
  qui sort a la fermeture, qui rentre a l'ouverture.
- Fermee, la fenetre MASQUE l'exterieur ; la LUMIERE, elle, passe toujours (voir C).

### C. Les fenetres

`HavenWindows` : une fenetre, ce sont les vitres reliees de proche en proche (512 au
plus). Un clic les accorde toutes : l'etat voulu, la tique de depart, le rectangle. Une
vitre posee prend l'etat de la fenetre qu'elle rejoint, et la fenetre s'agrandit ; une
vitre cassee la reduit, ou la coupe en deux, chaque morceau reprenant ses bornes. Chaque
vitre garde tout cela dans son entite (sauve, envoye au client, releve par l'atelier
avec la vitre).

### D. Verifie

- Banc de la ville : 22 OK (4 de plus) -- une fenetre de trois sur deux devant le bar :
  reliee, le cadre sur son seul pourtour ; un clic la ferme toute, l'iris clos au bout
  d'une course ; une vitre ajoutee a la fenetre fermee se ferme avec elle et l'agrandit ;
  la colonne du milieu cassee, deux fenetres, et la gauche se rouvre seule.
- Photos (`haven:vitre_*`, une fenetre de quatre sur trois posee sur le quai est, la
  baie derriere), trois series :
  1. l'iris au milieu du verre, et la fenetre fermee qui arretait la lumiere : la teinte
     et les reflets du verre passaient sur l'acier, qui ressemblait a du verre depoli, et
     a la fin de l'iris tout s'assombrissait d'un coup -- un bloc qui arrete la lumiere
     est noir pour lui-meme. D'ou l'iris devant le verre, et la lumiere qui passe : le
     joueur avait demande de masquer l'exterieur, pas de faire le noir ;
  2. l'iris devant le verre : juste, mais fermee, la fenetre montrait une grille de
     carreaux -- le chanfrein du panneau du sas, repete a chaque bloc ;
  3. l'acier pris dans le panneau, son degrade ote (brossage garde) : un seul panneau
     d'acier qui se referme en ellipse, le lisere autour de l'ouverture, fermee des deux
     cotes.

### E. Choix du joueur (25 sept.)

- La lumiere qui passe, fenetre fermee : GARDEE.
- Livre : commit, push et installation au profil.

## 102. L'atelier mis a jour, et le bateau du Pecheur qui n'y touche plus *(25 sept. 2026)*

Le joueur meuble et corrige la ville dans l'atelier (§75) : c'est SA version qui deviendra
la ville de toutes les parties, quand il dira avoir fini. Deux questions du 25 sept. : ses
retouches sont-elles dans le mod, et l'atelier a-t-il les nouvelles portes de Jak 3 ?

### A. L'atelier mis a jour

- Ses retouches : oui -- le releve du 24 sept., 363 cellules, est dans le mod.
- Les portes : non -- le vidage des cables et les portes d'office (§94, §95) ne passent
  qu'au demarrage d'une ville deja posee. Sauvegarde de l'atelier
  (`run/atelier_sauvegardes/haven_atelier-avant-portes-20260925-1022`, et le releve
  d'avant), puis une ouverture automatique (`EMERALDWEAPONS_ATELIER=releve`) : cinq
  portes de Jak 3 posees, 2 240 cellules de cables videes. La seconde porte du Hip Hog
  ne l'est pas : la porte de cuivre du joueur tient sa place, et elle reste.
- Le releve refait redonne les memes 363 cellules que le fichier du mod : rien a
  rejouer.

### B. Le rangement du bateau

`HavenBoat.remove` passe a chaque arret du serveur, bateau pose ou non -- c'est voulu
(§86) : un bateau reste d'un arret brutal part au suivant. Mais il rendait l'eau et l'air
a TOUTE la place du bateau, cinq blocs sur neuf, au pied de l'escalier du bassin sous
l'arc nord -- aussi dans l'atelier, ou le bateau n'est jamais pose (la ville y est
fermee). Ce que le joueur y aurait bati aurait ete efface a la fermeture, puis perdu au
releve suivant. Rien n'a ete perdu : aucune de ses 363 cellules n'est la.

Le bateau lui-meme ne change pas (le joueur, inquiet : « n'enleve pas le bateau du
pecheur ! ») : amarre des que la ville est ouverte, le Pecheur a bord, range a l'arret.
Seul le rangement change :
- il ne rend l'eau ou l'air qu'aux cellules ou se trouve un bloc du bateau (planches de
  chene noir, barrieres de sapin, lanterne, tonneaux) ;
- dans l'atelier, il ne fait rien -- sauf a un bateau pose juste avant que le monde passe
  en atelier.

### C. Verifie

- Banc de l'atelier : 18 OK (un de plus) -- la place du bateau chargee, des planches de
  chene noir posees sur l'eau (celles de la coque, le pire cas) et une lanterne dessus
  restent apres le rangement ; le banc rend ensuite les deux cellules.
- Banc des quetes : 55 OK, 1 KO -- le bateau amarre et le Pecheur a bord, puis l'eau qui
  revient. Le KO, ce sont les mouettes : le serveur des bancs tourne sans Alex's Mobs
  (voulu, `dev_mods.py --server` ne les pose que le temps du banc de la faune).

### D. Le QG (demande du joueur, a proposer)

Le QG, le bar du Hip Hog, est fait de blocs de pierre sans texture (la collision du bar,
un bloc par surface) : « on ne peut pas le laisser comme ca ». Le joueur est d'accord
pour le rendre fidele au bar de Jak 3. Le decor entier du bar est la
(`levels/hiphog/hiphog-background.glb` : 44 001 triangles, 113 textures, la lumiere cuite
du jeu dans les couleurs de sommet) et tombe sur l'emprise du QG. 37 cellules du joueur
sont dans le bar (19 bandes de lumiere, 17 escaliers, un ventilateur) : elles doivent
rester. A proposer en images avant tout travail.

## 103. Le QG en blocs : le bar du Hip Hog de Jak 3 *(25 sept. 2026)*

La demande (25 sept.) : « si tu arrives a faire en sorte que le quartier general soit fidele
au bar de Jak 3, pourquoi pas ? Mais tu as juste mis des blocs sans aucune texture [...] c'est
juste des blocs de pierre, on ne peut pas le laisser comme ca. » Le QG etait la collision du bar
posee en trois pierres (un bloc par surface, §41). Ses choix, sur une planche de rendus du vrai
bar :
- LE VRAI DECOR, « mais en version Minecraft, car ca denature trop le jeu quand ce n'est pas en
  blocs » ;
- fait AVANT qu'il meuble le QG dans l'atelier ;
- le bar GARDE SON BIAIS dans le port (tourne de 33,6 degres sur la grille : les bords droits
  font des marches de trois sur deux) ;
- ON ENTRE dans les alcoves.

### A. Le vrai bar

`levels/hiphog/hiphog-background.glb` : 44 001 triangles, 113 textures de 128 pixels, sans la
lumiere cuite du jeu (couleurs de sommet a zero). Il tombe pile sur l'emprise du QG. Son plan,
mesure dans son repere (u le long, du comptoir a l'entree ; v en travers) -- le joueur l'a
rappele sur les premieres images (« tu as mal compris le bar de Jak ») :
- AU CENTRE, un carre rouge (l'anneau de moquette et de marches, 26 sur 16 m) autour d'un fond en
  metal ; dedans, la table ronde (6 m) et deux caisses dans un coin ;
- SUR LES COTES, huit alcoves, quatre par long mur : une petite salle a l'entree ronde, une table
  au milieu, des banquettes sur les cotes, une lampe bleue ;
- TOUT AU FOND, le bar : comptoir, tabourets, etageres de bouteilles, cartes et affiches ;
- une charpente en A jusqu'au faitage (20 m au-dessus du sol), seize lampes suspendues, cinq
  arches (piliers entre les alcoves).

### B. Ce que les maquettes et les photos ont appris

Maquettes en Python pur (textures du jeu, ombre de coins de Minecraft), puis photos en jeu sans
vision nocturne -- les neuf lecons de `tools/jak_bar.py` :
1. LA FORME RESTE, LA MATIERE CHANGE : la collision du bar est sa forme ; tout ce qui s'y appuie
   (la porte, Torn, le ratelier, le bouton, la borne, les cellules de l'atelier) reste juste.
2. CONVERTI AU BLOC PRES, LE DECOR EST DU BRUIT : sur une grille de biais, une pente fine fait
   une marche a chaque colonne, une poutre d'un metre sort en troncons. Toiture EN PALIERS (cinq,
   de deux blocs), unie, au vrai faitage (cellule 85) : le bar est plus haut, et se voit
   de la rue (aucune voie du trafic au-dessus).
3. LES OBJETS FINS SONT DES BLOCS DESSINES : tabourets, tabourets hauts, tables hautes ; les
   bouteilles, des rangs de flacons sur le mur jaune du bar (sur du metal sombre, le mur passait pour
   une bibliotheque). Les lampes du jeu sont de grands caissons poses sur la toiture : a plat dans le
   toit, deux blocs sur deux de lampe ambre (les petites lampes suspendues laissaient la voute noire,
   a cote du rendu du jeu) ; la table ronde, un disque bleu lumineux cercle d'acier, comme son ecran.
   La lampe suspendue reste un bloc de l'onglet, pour l'atelier. Les cubes que la collision
   donnait aux tabourets et aux poteaux du bar, devant le comptoir, restaient en blocs pleins de
   chrome ou de moquette (photos) : otes, les tabourets posent sur le sol. Une seule table par
   alcove (deux cellules voisines en posaient deux).
4. LES ALCOVES : un cercle de cinq blocs dans le mur, le bas sur l'allee ; baties entieres (la
   collision n'en donnait ni le fond ni tout le plafond), murs d'un metre trois.
5. UN BLOC PAR ROLE : 26 matieres et 4 objets, pas 99 textures.
6. CHAQUE ELEMENT SE RECONNAIT : la matiere se choisit par role et par region du plan (le fond en
   metal, l'anneau de moquette releve d'une demi-marche, l'allee, les murs -- socle rouge, mur
   jaune, piliers et leurs capsules rouges --, les alcoves, le comptoir et le mur de bouteilles) ;
   la texture la plus proche de chaque bloc noyait tout.
7. LA LUMIERE DESCEND : les lampes sont a dix blocs du sol, comme dans le jeu, et le bar etait
   noir. Cinquante lumieres invisibles de Minecraft, trois blocs au-dessus de l'allee : sous
   chaque caisson, une grille tous les six metres, les alcoves, la table, le comptoir, l'entree.
8. L'ENVELOPPE EST FERMEE : les murs de la collision avaient des vides, la grille de biais sautait
   des rangees d'une bande trop mince, et vider les cubes d'un tabouret ouvrait un puits dans
   l'allee. Longs murs pleins sur plus de deux metres, meubles qui ne vident jamais leur sol ;
   l'outil refait un remplissage de l'air, porte bouchee, et s'arrete sur une fuite. Ce qui n'est
   pas un bloc plein (meubles, chaine, dalle, siege, verre) y compte pour une ouverture : une lampe
   suspendue posee dans la contremarche entre deux paliers ouvrait un jour sur le ciel, que le
   premier controle, qui la comptait pleine, n'avait pas vu.
9. CE QUI BRILLE ET CE QUI PEND : le chrome du jeu, en aplat gris clair, passait pour un miroir
   aux shaders -- les cercles des alcoves montraient le ciel, comme des trous. Ce n'en etait pas :
   la sauvegarde avait tous ses blocs (lue case par case, puis dessinee de la meme camera, une
   couleur par bloc : c'etaient les blocs de chrome). C'est l'acier brosse des portes du Hip Hog.
   La toiture qui monte laissait flotter la lampe-ventilateur du joueur, pendue au plafond plat :
   une chaine l'y rattache. Ses cellules ne sont jamais touchees.
Le comptoir n'existait pas : la collision ne gardait du bar qu'un sol plat et les cubes des
tabourets, ou reposaient Torn, le bouton et le ratelier. Il est bati, un bloc de haut ; le
ratelier et le bouton se posent dessus, Torn se tient au sol devant.

### C. En jeu

- 30 blocs (`HipHogBlocks`, onglet du mod) : 26 matieres, dont trois lampes (bleue, rouge, ambre,
  a pleine clarte), la dalle de moquette et le siege de banquette (un escalier) ; les meubles
  (`HipHogFurnitureBlock`) ont la forme de leur modele. Textures, modeles, etats et butins : ecrits
  par l'outil. Noms dans les quatre langues.
- `HavenBar` : `haven_bar.json`, chaque cellule que le bar change (etat voulu, etat du volume) --
  11 685 ; pose apres la ville (avant le rejeu des releves du joueur, qui passent par-dessus) et
  au demarrage d'une ville deja posee (etat de Haven a la version 1). Une cellule ne change que si
  le monde y a encore l'etat du volume. Le volume n'est pas touche (son sha1 tient tout).
- Le releve de l'atelier compare chaque cellule du bar a l'etat voulu, pas au volume
  (`JakCityCapture`) : sans cela, le bar entier passait pour des retouches du joueur.
- La camera des photos peut se passer de vision nocturne (`EMERALDWEAPONS_PHOTOS_VISION=0`) : pour
  juger la lumiere d'un lieu.

### D. Verifie

- Banc de la ville : 24 OK (deux de plus) -- les 11 685 cellules du bar a leur etat apres la pose ;
  la porte libre, Torn au sol devant le comptoir, le ratelier et le bouton sur le comptoir, la
  borne sur son sol.
- Banc de l'atelier : 18 OK -- le releve de la ville nue reste VIDE avec le bar.
- Parcours 51 OK (ratelier, arche du depart dans le bar), vote 36 OK, quetes 55 OK et 1 KO (les
  mouettes : pas d'Alex's Mobs au serveur des bancs, voulu).
- Photos en jeu sans vision nocturne, sept vues, cinq series ; la planche les met chacune a cote du
  rendu du jeu, de la meme place et au meme champ (77 degres en hauteur : celui du spectateur).
- Reste, si le joueur le veut : les affiches et les cartes, les rideaux de deux alcoves, le verre
  bleu des entrees rondes, les poutres de la voute.

### E. Choix du joueur (25 sept.)

- Sur la planche (le jeu et le QG en jeu, de la meme place) : le QG convient, pose dans l'atelier
  -- une ouverture automatique, comme pour les portes (§102), tout avant qu'il le meuble.
- Livre : commit, push et installation au profil.

### F. L'atelier : le bar pose, et trois marches rendues

La premiere ouverture pour le bar donnait 366 cellules au lieu des 363 du joueur : trois marches
d'andesite noyees au pied de l'escalier du bassin nord, sous la poupe du bateau du Pecheur. C'etait
le rangement du bateau d'avant §102 B, a la fermeture de l'ouverture automatique de 10 h 22 : le
releve avait charge toute la ville, le troncon du bateau l'etait encore, et l'ancien code rendait
l'eau a toute sa place. Le releve montrait que le joueur n'avait rien retouche depuis. Reparation :
l'atelier d'avant 10 h 22 (son dernier etat) remis, puis rouvert une fois -- portes, cables et bar
se posent au demarrage, et le rangement corrige ne touche plus a l'atelier. Les deux etats
intermediaires sont gardes dans `run/atelier_sauvegardes/`.

## 104. Les monstres s'alignent sur les joueurs, et la Breche *(25 sept. 2026)*

« Au fur et a mesure que le joueur evolue, les monstres apparaissent de facon
equilibree : un joueur en arme et armure +3, avec des runes de rarete 2,
rencontre des monstres de rarete 0 a 2, en +0 a +3, runes de rarete 1 a 2, et
d'un niveau egal au sien ou de 10 a 15 % plus faible, au hasard. Le boss
final : equipement de rarete 8, de +8 a +10, niveau 99 reparti a parts egales,
runes de rarete 8 a l'arme et a l'armure, sans casque. » Puis : « s'il y a
plusieurs joueurs, une moyenne entre le plus faible et le plus fort ».
Le constat du joueur : « je les one-shot les plus faibles, et les plus forts
c'est entre 2 et 3 coups », en +7 au premier sanctuaire.

### A. Ce qu'il y avait

`MobGear` habillait les monstres selon l'HORLOGE (temps ecoule, ancres,
palier), jamais selon ce que portait le joueur ; vers la 35e minute : +1 a
+2 sur l'arme, +0 a +1 sur l'armure, rarete 0 a 2. Les runes (`RuneEvents`)
et la fiche du Heros (`HeroEvents`, `HeroCombat`) ne s'appliquaient qu'aux
joueurs. L'amelioration et la rarete, elles, passent par les attributs des
objets (`RarityStats`) et valaient deja pour un monstre qui les porte.

### B. Ce qui change (`game/MobScaling`)

- **La reference**, relue au plus une fois par seconde : pour chaque joueur
  hors de Haven, sa meilleure arme du sac (amelioration, rarete, degats d'un
  coup), son armure portee (amelioration et rarete moyennes, points
  d'armure), le rang de ses meilleures runes, son niveau Heros ; en groupe,
  pour chaque grandeur, le MILIEU entre le plus faible et le plus fort.
- **Tout monstre hostile** qui apparait pendant une partie (prologue compris,
  hors Haven) est habille UNE fois, a la tique suivante (les autres systemes
  ont fini de le poser et de le marquer) ; les systemes qui posent leurs
  monstres (siege, garnisons, Traque, Echos, Battue) passent par
  `MobGear.equip`, qui habille tout de suite. Ce qu'un joueur a invoque ou
  apprivoise n'est pas touche.
- **L'equipement** (`MobGear.dress`) : casque toujours (un mort-vivant brule a
  midi), plastron toujours, jambieres et bottes 85 % ; l'arme a qui n'en a
  pas. Rarete de 0 a la reference, amelioration de +0 a la reference, une rune
  de rang 1 a la reference sur chaque piece (runes d'arme a l'arme et au
  casque, d'armure au reste). La matiere suit l'armure des joueurs, un cran en
  dessous (cuir 7, maille 12, fer 15, diamant 20 points). Les monstres sans
  mains recoivent le meme equipement, invisible (choix du joueur). Il peut
  tomber a la mort, 1,5 % (choix du joueur).
- **Le niveau** : de 85 a 100 % de la reference ; les points qu'un joueur
  aurait gagnes jusque-la, achetes au prix du joueur dans les quatre voies,
  AUTOUR de l'equilibre (poids tires au hasard : des costauds, des offensifs
  -- choix du joueur). La fiche s'applique comme celle du joueur :
  `HeroEvents.applyPaths` (attaque, armure, points de vie), et `HeroCombat`
  pour l'esquive, le critique, la reduction des critiques et la resistance.
  Les runes des monstres habilles comptent aussi (`RuneEvents` : attributs,
  critique, esquive, effets au toucher, reductions).
- **Les points de vie qui suivent le joueur.** Le miroir seul ne suffisait
  pas, et c'est le banc qui l'a dit (voir D) : un zombie habille comme un
  joueur en +7 mourait en 1,8 coup, parce qu'un +7 frappe 18 et qu'un zombie a
  vingt points de vie -- la fiche ne lui en ajoute que deux ou trois, et
  l'armure plafonne. Les PV visent donc `HITS_TO_KILL` = 6,4 coups BRUTS du
  joueur apres l'armure du monstre (les critiques, l'element et les
  declenchements en font environ quatre vrais), a proportion du niveau, un
  peu plus pour la Vitalite et pour les grandes especes (racine des PV de
  base). On n'abaisse jamais.
- **Les boss des autres mods** (tag `c:bosses`, ou 150 PV de base et plus) :
  le niveau seul, ni equipement ni PV en plus (choix du joueur).
- **Le boss final** (`Finale.TAG_BOSS`) : netherite, rarete 8, +8 a +10, une
  rune de rang 8 a l'arme et a chaque piece, PAS DE CASQUE, niveau 99 a parts
  egales (45 dans chaque voie) ; ses PV restent ceux de `Finale.giant`, plus
  sa Vitalite.

### C. La Breche (`item/Breach`)

La proposition du joueur contre le plafond d'armure : « sur chacune des
armes, une probabilite entre 10 et 20 % d'ignorer une partie de la defense,
uniquement pour les boss ». Nos armes (celles qui ont un profil : epee,
glaive, sceptre, arc) : 10 % au rang 0, +1,25 % par rang de rarete, 20 % au
rang 8. Le coup qui perce ignore LA MOITIE de l'armure du boss, calcule comme
la Percee des runes. Ligne dans l'infobulle de l'arme.

### D. Banc (epreuve 13 du banc de la partie, 67 OK sur 67, deux passages)

- a deux joueurs (+3 rang 2 runes 2 niveau 30 ; +7 rang 6 runes 6 niveau 70),
  la reference est le milieu : +5, rang 4, runes 4, niveau 50 ;
- 300 zombies sous un joueur +3 rang 2 runes 2 niveau 40 : rien au-dessus,
  niveaux 34 a 40, une centaine de costauds et autant d'offensifs ;
- le boss final : sans casque, +8 a +10, rarete 8, runes 8, voies [45, 45, 45,
  45] ;
- le Wither, reconnu boss, ne recoit que le niveau ;
- la Breche au rang 4 : 12 a 17 % des coups sur un boss (15 attendus), zero
  sur un monstre ordinaire ;
- un zombie qui APPARAIT en pleine partie est habille a la tique suivante ;
- les coups pour tuer, contre un joueur en +7 (epee rang 4, diamant +7 rang
  4, runes 2, niveau 40 : 18,1 degats par coup, 21 d'armure) :

| monstre | avant | miroir seul | miroir + PV |
| --- | --- | --- | --- |
| zombie | 1,5 coup | 1,8 | 3,8 |
| vindicateur | 1,4 a 1,6 | 1,9 | 4,1 a 4,6 |
| coups du zombie pour tuer le joueur | 16 a 21 | 7,1 | 6,7 |

Deux pieges de l'epreuve de l'Eclipse, vus en route : le spectre de The
Graveyard est IMMUNISE contre tout ce qui ignore l'armure (`/kill`, et meme
les degats generiques) et contre les fleches -- a l'epee, il meurt comme un
autre ; et les horreurs tuees par un joueur lachent aussi le butin des
monstres de tempete, d'ou plus de 4 Eclats au pied du portail.

**A regarder en partie** : un joueur au pur arc peut avoir du mal a refermer un
portail qui garde un spectre ; l'Eclipse finit de toute facon au bout de cinq
minutes. Si le joueur trouve les monstres trop durs ou trop tendres, un seul
chiffre : `MobScaling.HITS_TO_KILL`.

## 105. L'atelier : une porte cassee par megarde, et les retouches du 26 sept. *(26 sept. 2026)*

« J'ai accidentellement casse la porte du quartier general. Est-ce que tu peux la remplacer ? Et
d'ailleurs, je l'ai ajoute quelques meubles et quelques changements, il faudrait que tu les
recuperes pour que ce soit le monde par defaut. » Puis : « J'ai aussi ajoute des fenetres dans
les differentes salles, ainsi que des lits et des lumieres. » (le joueur, 26 sept.)

### A. La porte

Casser un bloc d'une porte de Jak 3 la retire entiere (§95), et le mod ne pose ses portes d'office
qu'une fois sur une ville deja posee (l'etat de Haven garde la version) : dans l'atelier, la porte
du bar ne revenait pas. Dans la ville par defaut rien ne change, elle est posee apres chaque pose,
apres les releves.
- `/arcencium haven atelier portes` : les portes d'office qui manquent reviennent
  (`HavenDoors.replaceMissing`) ; celles qui sont la ne bougent pas, et une ouverture ou le joueur a
  mis un bloc a la place du controleur reste a lui. Le message dit combien de chaque.
- `EMERALDWEAPONS_ATELIER=portes ./gradlew runAtelier` : la meme chose, puis le releve, et le
  client se ferme.
Dans l'atelier du joueur : 1 porte reposee (celle du bar, en 361,115 72 197,413), 4 deja la.

### B. La sauvegarde coupee

La premiere ouverture a coupe l'ecriture du monde. Le garde-fou de fermeture (`AutomatonExit`,
l'ecran noir du 22 sept.) comptait ses vingt secondes des la demande de fermeture ; ce jour-la,
apres un releve qui charge toute la ville (41 s), la sauvegarde en demandait plus, et l'arret force
est tombe au milieu. Le releve etait deja ecrit, mais le monde de l'atelier pouvait etre abime. Il a
ete remis tel que le joueur l'avait laisse (copie prise juste avant), puis rouvert : la porte
revient, le releve redonne les memes 686 cellules, et le monde s'ecrit en entier.

Le garde-fou attend maintenant que le serveur integre ait fini d'ecrire (son fil s'arrete apres la
sauvegarde ; dix minutes au plus) avant de compter ses vingt secondes. Le meme sert aux photos.
Copies gardees dans `run/atelier_sauvegardes/`.

### C. Les retouches

Le releve passe de 363 cellules a 688, dont 84 avec entite de bloc (66 vitres, 18 moities de lit).
Compare cellule par cellule a celui de la veille :
- les trois appartements : 215 cellules nouvelles, les memes dans chacun (22 vitres de Jak 3,
  13 appliques, 3 lits), et un mur de briques de 92 blocs dans l'appartement 1 ;
- le bar et son vestibule : l'entree retouchee -- 48 blocs du bar retires (29 de mur jaune, dont
  les deux du linteau au-dessus de la porte, voir D ; 13 de metal gris, 5 de sol, une caisse),
  7 sols de metal et 9 dalles poses, 6 blocs de mur poses ou changes -- et 45 bandes de lumiere,
  dont 3 juste dehors ; 3 bandes de la veille retirees, 2 tournees ;
- le reste de la veille : 356 cellules, inchangees.
Les releves de 00 h 41 et de 00 h 45 ont donne les memes 686 cellules ; celui de 01 h 20, avec la
regle de D, les memes plus le linteau. `jak_zone_apply.py ville` l'a ecrit dans le mod
(`zones/ctyport/ville.nbt`) : c'est la ville de toute partie neuve, et d'un monde deja fait apres
`/arcencium haven rebuild`. Le banc de la ville compte a part les cellules du bar que le releve du
joueur rejoue par-dessus.

La grande vitre du fond des appartements 1 et 2 a l'iris ferme dans l'atelier (celle du 3 est
ouverte) : le releve garde l'etat de chaque fenetre, elles seront fermees au depart. A rouvrir
dans l'atelier si ce n'est pas voulu.

### D. Les portes d'office dans les releves

Le banc des salles, qui n'avait pas tourne depuis les portes (§95), trouvait 12 cellules en trop
apres chaque repose : la porte d'office de l'appartement 1 (trois sur quatre), qui est dans
l'enveloppe de la salle. Le releve de la ville ignorait deja les portes d'office ; celui d'une salle
les comptait comme un amenagement du joueur, et la remise a zero d'une salle les retirait.

Puis la ville par defaut, comparee bloc par bloc a l'atelier : 0 ecart dans les trois appartements
(14 175 cellules) et dans le vestibule du bar, 2 au QG -- les deux blocs jaunes du linteau, au-dessus
de la porte du bar. Le joueur les avait retires, la porte reposee avait pris leurs cellules, et le
releve, qui ignorait toute cellule d'une porte d'office, avait perdu le retrait : la ville reposee
les remettait, et la porte s'ouvrait sous deux blocs jaunes.

Une seule regle maintenant pour les deux releves (`JakDiff.forCapture`) :
- la borne, le bouton de l'invasion, le ratelier et les grilles, un cable vide : au mod, jamais
  releves ;
- une porte d'office : la porte est au mod, la cellule au joueur. Un bloc de porte y compte pour ce
  que la cellule aurait sans elle -- la reference si la porte la prend telle quelle (air, eau), de
  l'air sinon, puisque la porte ne prend que des cellules libres. Autre chose qu'une porte, dans
  l'ouverture, est releve tel quel ;
- la remise a zero d'une salle (`/arcencium haven salle <n> reset`) laisse sa porte, et la repose
  si elle manque ; ce que le joueur a mis dans l'ouverture s'en va.
La ville nue se releve toujours vide (banc de l'atelier), avec les memes 2 870 cellules du mod
ignorees.

### E. Vu a l'ecran

Les premieres photos de la ville par defaut (une copie du monde du serveur des bancs, reposee par
le banc de la ville) n'avaient pas une applique : « tu n'as pas recupere les lights que j'avais mis
sur les murs » (le joueur). Elles etaient dans le releve ; le serveur des bancs, qui tourne sans les
mods du modpack, avait saute les 103 blocs de Simply Light et celui de Macaw's Lights (« etat
illisible » dans son journal). `dev_mods.py --server simplylight mcwlights` les lui a donnes le temps
de la verification : 686 blocs rejoues, 0 saute, et les photos montrent les 13 appliques de
l'appartement 1 (6 sur le mur de la porte, 7 autour de la grande vitre), ses lits, ses vitres, et
les bandes de lumiere autour de la porte du bar. Dans le profil, ces mods sont la.

Apres la regle de D, la meme comparaison bloc par bloc : 0 ecart sur 66 210 cellules (les trois
appartements, le QG, le vestibule), et la porte du bar entiere, vue des deux cotes.

### F. Les bancs

Sans les mods du modpack, comme toujours :
- `haven` : 25 OK -- dont une porte d'office cassee qui revient par la commande, les quatre autres
  sans bouger ; les portes des trois appartements, du bar et du sas fermees sur 620 cellules (2 de
  plus qu'avant : le linteau) ; le bar du Hip Hog hors des 73 cellules du joueur ;
- `salles` : 27 OK -- dont la porte de l'appartement 1, cassee avant la remise a zero, qui revient,
  puis 15 cellules relevees pour 15 posees et deux reposes identiques ;
- `atelier` : 18 OK -- la ville nue toujours relevee vide, 2 870 cellules du mod ignorees ;
- `parcours` : 51 OK ; `vote` : 36 OK ; `quetes` : 55 OK, 1 KO attendu (les mouettes d'Alex's
  Mobs, absent du serveur des bancs) -- passes avant la regle de D, qui ne touche que les releves.

## 106. Le Portail de Haven : quitter le Defi, rentrer du Monde ouvert *(27 sept. 2026)*

« Il faudrait aussi permettre aux utilisateurs, parce qu'ils ont lance un defi, de pouvoir
l'arreter. Moi, je propose qu'on leur permette de fabriquer le portail a travers lequel ils
pourraient revenir en ville, tout comme dans le mode normal sans le defi. » (le joueur, 27 sept.)

Le portail du « mode normal » n'existait pas : la Porte de Haven du mode libre, prevue au §79.2
(point 9, lot 6), n'avait jamais ete faite ; en Monde ouvert, seule une commande ramenait en
ville. **Choix du joueur** : un seul objet pour les deux modes ; en Defi, chacun rentre quand il
veut ; la recette moyenne. Il s'appelle PORTAIL de Haven : « Porte de Haven » est deja le nom de
la porte coulissante de Jak 3 (§95).

### A. L'objet

- Recette : 4 lingots d'Arcencium en croix autour d'une perle de l'Ender (`haven_portal`).
- Clic droit sur le sol : l'anneau precurseur de la victoire (`HavenGateBlock`, style ANNEAU,
  dessin inchange) se dresse, la face vers le joueur ; il faut un sol et quatre cellules libres.
  Refuse a Haven, et dans un monde sans ville.
- Un portail par joueur : en poser un autre retire le premier (son tronçon est charge pour cela)
  et rend son objet. Accroupi, les mains vides, un clic droit a son pied le reprend ; un
  operateur peut reprendre celui de n'importe qui. Incassable autrement. Tout le monde peut le
  passer.

### B. L'arrivee, toujours au QG ; le Monde ouvert

Premiere version : l'arrivee dans son appartement, devant un anneau jumeau au milieu de la piece.
« Je ne veux pas que le portail apparaisse dans une des salles de repos des joueurs », « qu'il soit
toujours au meme endroit » (le joueur, 27 sept.) ; proposes : le sommet ou la terrasse d'une tour,
la rue devant le QG, le QG. **Choix du joueur : le QG.** L'ANNEAU DE LA VILLE se pose a la place de
l'arche du depart (HavenDeparture.place, la meme a chaque partie), tourne comme elle vers le centre
du bar -- quatre blocs devant elle si elle est encore ouverte ; on ressort 2 blocs devant lui.

En Monde ouvert, repasser l'anneau de la ville ramene devant le portail d'ou l'on vient, le dos
tourne a lui. La partie continue ; la reapparition n'est pas touchee. L'anneau est temporaire : il
s'en va quand plus personne venu par un portail n'est en ville, et au retour du lobby (la borne
reprend sa place).

### C. Defi : le quitter

Rester deux secondes dans l'anneau (40 tiques, un compte a rebours dans la barre d'action : un pas
de travers ne suffit pas) fait quitter le Defi : le QG, la reapparition dans son appartement, et
l'on attend l'equipe comme a la porte de la victoire ; les autres sont prevenus. L'anneau de la
ville ne ramene pas dans le Defi (il le dit). Le Defi continue pour
eux ; quand plus personne n'y joue (HavenReturn.remaining vide), il finit et la ville rouvre
comme apres une defaite (HavenReturn.bringBack). Pas de retour dans le Defi. Apres la victoire
ou la defaite, le portail ne fait plus rien : le retour du lot 2 s'en charge.

### D. Ce qui est garde

`HavenPortal.Data` (sauvegarde du monde) : le portail de chacun, le portail d'ou vient celui qui
est chez lui (Monde ouvert), et qui a quitte le Defi en cours. Un redemarrage ne renvoie donc pas
au village celui qui attend en ville (HavenReturn.holding), et n'oublie aucun portail. Un portail
qui n'est plus le sien (remplace pendant que son tronçon dormait) s'efface a son reveil.

### E. Vu, et essaye

- Photos de la premiere version (`anneau_fond`, `anneau_porte`) : l'anneau jumeau dans
  l'appartement 1, entre les lits et les appliques du joueur -- refuse ensuite pour le QG ; photos
  de l'anneau de la ville (`anneau_qg_face`, `anneau_qg_biais`, prise `haven:anneau_villeN` de
  l'automate) : il se dresse dans le bar, a la place de l'arche du depart, face a la salle ; au
  lobby la borne est encore a cote de lui (le monde des photos), en partie elle est retiree.
- Icone de l'objet tiree des textures du warp gate (metal, glyphes, voile).
- Banc `parcours` : recette ; pose, deplacement, refus a Haven et sans place ; anneau de la ville
  au QG, dans aucun appartement ; aller du Monde ouvert et anneau de la ville retire ensuite ; Defi quitte apres
  40 tiques et continue pour les autres ; le dernier parti, la ville rouvre ; reprise refusee a un
  autre, accordee a son maitre -- 58 OK. `haven` 25 OK, `vote` 36 OK, `quetes` 55 OK (et les
  mouettes, absentes du serveur des bancs).

## 107. Les appartements a amenager : le coffre sans fond, et deux quetes avant le QG *(27 sept. 2026)*

« Quand les joueurs apparaissent dans la ville apres avoir lance le jeu pour la premiere fois, on
pourrait ajouter des quetes obligatoires avant d'aller au QG. Dans chacune des salles des joueurs,
des coffres qui contiennent enormement de materiaux de construction de Jak 3, plein de lumieres et
d'autres meubles en grande quantite, des blocs en tres grande quantite, pour qu'ils decorent la salle
comme ils le souhaitent. La premiere quete, ce serait d'ouvrir les fenetres de Jak 3 -- d'ailleurs,
elle etait deja ouverte quand j'ai lance le jeu pour la premiere fois. La deuxieme, placer quelques
meubles dans leur salle, juste un ou deux. » (le joueur, 27 sept.)

**Choix du joueur** : un coffre d'amenagement SANS FOND (plutot que de vrais coffres remplis une
fois) ; on ne casse QUE CE QU'ON A POSE (plutot que tout l'appartement).

### A. Construire chez soi (`haven/furnish/HavenApartments`)

Dans Haven, les joueurs sont en aventure : on n'y pose ni n'y casse rien. Dans la boite d'air de SON
appartement, le joueur passe en survie (regarde toutes les 10 tiques), en aventure des qu'il en sort.
- Poser : permis dans la boite de son appartement, sur une place libre (air ou remplacable) ; un lit
  ou une porte (EntityMultiPlaceEvent) comptent chacune de leurs cellules. Chaque cellule posee est
  notee par appartement (sauvegarde du monde, `emeraldweapons_haven_apartments`).
- Casser : seulement une cellule notee ; elle s'en va sans rien lacher (le coffre en redonne). Les
  murs, le sol, les vitres, la porte et les meubles de la ville -- ceux du releve du joueur --
  restent.
- Un clic sur un bloc protege (lit, pot) avec un bloc en main, chez soi : la pose passe.

### B. Le coffre d'amenagement (`haven/furnish/HavenFurnish`, `block/HavenFurnishChestBlock`)

Un par appartement, pose par le mod deux cellules derriere la place d'arrivee du milieu, face a la
porte (x 103 dans les trois appartements), s'il y a la place ; incassable, jamais releve
(JakCityCapture.managed). La caisse du Hip Hog cerclee de metal, un fermoir et un voyant cyan.

Le catalogue se dresse a la premiere ouverture, depuis le registre des objets -- rien que des blocs :
- Jak 3 : les 30 blocs du bar du Hip Hog, la vitre de Jak 3 ;
- lumieres : Simply Light, Macaw's Lights, Additional Lights, et celles du jeu de base ;
- meubles : Macaw's Furniture et Holidays, Handcrafted, Refurbished, et ceux du jeu de base ;
- portes, fenetres, toits : les Macaw's (portes, fenetres, trappes, clotures, toits, escaliers,
  chemins, ponts), et le jeu de base ;
- tapis, laine, lits, bannieres ;
- blocs de construction du jeu de base ;
- variantes (Chipped).
Supplementaries n'y est pas (certains de ses blocs agissent) ; du jeu de base sont ecartes ce qui
agit, blesse ou tombe (TNT, pistons, minerais, redstone, dripstone pointu...). Les onglets des mods
absents sont vides : le coffre suit le modpack.

Un menu de coffre du jeu de base (9 x 6), mene cote serveur : cinq rangees de catalogue ; en bas la
page precedente, les sept onglets (le choisi brille), la page suivante -- accroupi, dix pages. Un
clic : une pile entiere en main ; accroupi : dans l'inventaire ; un objet du coffre repose sur le
catalogue y retourne. Les cases du catalogue n'acceptent rien.

**Les objets du coffre restent a Haven** : marques (CustomData), ils quittent l'inventaire au
changement de monde -- sinon le Defi recevrait des materiaux gratuits.

### C. Les deux quetes

A la premiere arrivee, avant le rendez-vous au QG (HavenJourney : objectifs FENETRES puis MEUBLES,
barre verte ; l'agenda les dit ; le sous-titre de l'arrivee devient « Installe-toi dans ton
appartement ») :
1. OUVRIR SES FENETRES : a l'arrivee d'un nouveau venu, toutes les fenetres de son appartement se
   ferment (c'etait le defaut vu par le joueur : elles etaient ouvertes) ; un clic sur une vitre de
   chez lui qui l'ouvre fait la quete.
2. POSER DEUX OBJETS chez soi (apres la premiere).
Le QG n'est pas compte tant qu'elles ne sont pas faites, et la borne ne prend pas le vote. La fiche
de parcours garde `fenetres` et `meubles`. Les joueurs deja passes au QG n'ont rien a refaire.

### D. Vu, et essaye

- Photos (`coffre_piece`, `menu_meubles`) : le coffre dans l'appartement 1, contre le mur du fond,
  a cote des appliques du joueur ; en y entrant, la survie et « Chez toi : tu peux poser et reprendre
  ce que tu as pose ». L'ecran du coffre rendu dans le jeu : les blocs du Hip Hog et la vitre, la
  rangee des onglets, les fleches et l'aide au survol. Avec les mods du dev, le catalogue compte
  330 lumieres et 1 350 meubles. L'automate de photos perd le menu quand il en ouvre plusieurs de
  suite (pas le coffre : son outil) ; la mecanique du menu est donc essayee au banc, sur un vrai menu.
- Banc `parcours` : 65 OK -- catalogue sans mods (Jak 3 31, lumieres 30, meubles 36, menuiserie 84,
  tissus 65, blocs 336, rien de dangereux) ; objets du coffre retires en quittant la ville ; le menu
  clique comme un joueur (onglets, pages, pile entiere et marquee, rendue, rangee, depot refuse) ;
  un coffre par appartement (x 103) ; fenetres fermees a l'arrivee puis ouvertes ; poser chez soi et
  pas dehors ; casser ce qu'on a pose et pas un mur. Les cobayes des autres essais ont leurs quetes
  d'appartement faites (HavenProgress.temporary) ; a la borne, un cobaye n'y est pas tenu.
- `vote` 36, `salles` 27, `haven` 25, `atelier` 18 OK ; `quetes` 55 OK (et les mouettes).

## 108. L'Eclipse, deuxieme version *(27 sept. 2026)*

« L'espece de cercle autour de moi qui est cense mettre une ambiance sombre, je le vois tres
facilement, et au loin j'ai l'impression de voir des lignes, comme un quadrille. C'est vraiment pas
beau. J'entends quand meme les bruits de la nature, alors que dans ce genre de moment les oiseaux se
taisent et tous les animaux se cachent ; le vent, ca c'est normal, l'eau aussi. La variete de
monstres n'est pas assez effrayante : a part un monstre qui avait une tres longue tete et qui me
suivait tres loin, la plupart ressemblent a des zombies normaux. Il faut plus de variete, comme des
abominations, des choses stressantes et dangereuses. Et ca manque de son inquietant -- je croyais
qu'on avait telecharge des mods expres pour ca. C'est a refaire, en tout cas a ameliorer. » (le
joueur, 27 sept., apres une Eclipse jouee)

### A. Le noir, sans rien dessiner

**D'ou venaient le cercle et le quadrille.** Le brouillard du §88 etait fait de quatre coupoles
(SkyVeilRenderer) : la ou chacune coupait le terrain, un cercle au sol ; au loin, leurs facettes
dessinaient un quadrille dans le ciel. Elles sont parties : l'Eclipse ne dessine plus rien
(SkyVeilRenderer ne fait rien pour elle, WeatherClient ne lui donne plus de voile ; la couleur de
brouillard reste).

**Ce qui les remplace.** L'Obscurite du Gardien, gardee sur le joueur par le client seul (sans icone
ni particules), et DOSEE : Iris lit sa force par `MobEffectInstance.getBlendFactor`, que le greffon
`mixin/MobEffectInstanceMixin` (cote client) fait passer par `EclipseClient.darkness`.
Complementary (DoDarknessFog des EuphoriaPatches) en fait un noir qui monte en douceur avec la
distance, sans bord ni facette ; sans shaders, le jeu de base en fait un brouillard.
- Force 0,50 hors danger, qui RESPIRE de 0,07 sur dix secondes ;
- elle SE REFERME jusqu'a 0,90 quand une horreur approche (18 blocs), ou un portail (24 blocs,
  aux quatre cinquiemes) ;
- elle suit la force de la meteo (montee, fin), et glisse de 5 % par tique vers sa cible.
Le serveur ne donne plus l'Obscurite par bouffees pres des portails ; le rejet d'un portail la
donne toujours.

### B. Le silence de la nature

- **AmbientSounds** : ses 54 sons d'animaux (oiseaux, grillons, cigales, grenouilles, hiboux,
  loups) sont refuses pendant l'Eclipse (`PlaySoundEvent`) ; ses boucles lancees avant sont
  arretees au debut, puis toutes les cinq secondes.
- **Les animaux du jeu et des mods** : les sons de la categorie « neutre », quand une creature
  vivante et paisible est la ou le son part. Les vehicules, wagonnets et bateaux gardent leur voix
  -- les chocs, l'explosion de nos voitures et les tremplins du JET-Board sont aussi « neutres ».
- Restent le vent, l'eau, la pluie et les grottes. La musique se tait (comme avant).
Les animaux eux-memes sont toujours la : on les croise, muets.

### C. Les sons inquietants (`client/EclipseClient`)

Puises dans les mods d'horreur du modpack ; un son absent est saute (en dev, les 38 sont connus) :
- **le fond**, continu : la boucle de la Vallee des ames jouee grave, et l'abime de l'Undergarden ;
- **des cris** lointains (21 : liche, Cauchemar, Faucheuse, spectre, goule de The Graveyard ;
  Stalker et Shattered de Deeper Darker ; crane et haine des Tangled, Monstruosite lunaire
  d'Eternal Starlight ; esprit vengeur d'EvilCraft ; regards d'Enderman Overhaul ; Murmur et Farseer
  d'Alex's Mobs ; ghast, enderman, hurleur de sculk et wither, graves), toutes les 7 a 16 s, a 20-38
  blocs, six fois sur dix dans le dos ;
- **des chuchotements** tout pres (2,5 a 5 blocs), toutes les 20 a 40 s ;
- **des pas** qui approchent dans le dos, quatre a six, puis plus rien, toutes les 30 a 55 s ;
- **une cloche** tres loin (50 a 64 blocs), trois secondes apres le debut, puis toutes les 60 a
  100 s ;
- **un souffle haletant** quand un ennemi est a moins de 10 blocs, et le battement de coeur a
  moins de 20 ;
- cote serveur, **les portails grondent** (le grondement des portails de Deeper Darker, a defaut
  celui du Nether) toutes les cinq secondes environ, entendus a 48 blocs : dans le noir, on les
  trouve a l'oreille ; **une elite sort dans un rugissement** (celui du Gardien, grave).

### D. Le bestiaire

Les vagues puisent maintenant dans cinq mods (poids entre parentheses) :
- ordinaires : Shattered de Deeper Darker (4), Tangled d'Eternal Starlight (4), Murmur d'Alex's
  Mobs (3), spectre de The Graveyard (3), Enderman du chene noir d'Enderman Overhaul (2),
  Stranghoul d'Eternal Starlight (2), squelette-creeper (2), acolyte et illageois corrompus (1
  chacun) ;
- elites, a partir de la Pression : Stalker de Deeper Darker (3), Cauchemar (3), Faucheuse (2),
  loup-garou d'EvilCraft (2), Farseer (2).
**Ecartes** : la goule et le revenant (des zombies a peine changes, justement ce que le joueur
reprochait ; le revenant fait le mort puis se releve, et les coups ne le touchent plus entre-temps
-- sa vague, et son portail, trainaient), l'esprit vengeur d'EvilCraft (les coups d'un joueur ne le
tuent pas : il faut les armes de son mod), l'Enderman des cavernes d'Enderman Overhaul (a ciel
ouvert, il se teleporte de lui-meme sous un bloc, meme sans IA : il fuirait sa vague -- vu au
casting en photo, et lu dans son code). Aucune n'est dans les bestiaires des autres meteos.

Chaque horreur sortie **chasse** aussitot le joueur le plus proche (56 blocs), meme un enderman,
d'ordinaire neutre.

**Le verrou s'etend** (choix du joueur : l'horreur, « seulement pendant l'Eclipse »). Le tag
`eclipse_horrors` (The Graveyard, dont la goule et le revenant ; le Murmur, le Farseer et le
Skreecher) range aussi les nouvelles venues : Shattered, Stalker, Tangled, Stranghoul, Enderman du
chene noir, loup-garou. Leurs apparitions naturelles sont refusees partout, le Deep Dark,
l'Otherside et les dimensions d'Eternal Starlight compris ; le banc verifie que chaque creature des
vagues porte le tag.

**Le loup-garou d'EvilCraft ne nait pas d'une apparition.** Un villageois frappe par la foudre a une
chance sur deux de devenir villageois loup-garou (`EntityStruckByLightningEventHook`), et celui-ci
se change en loup-garou chaque nuit, en passant par `addFreshEntity`, sans apparition : le verrou ne
le voit pas. Avec les eclairs de la Nuit d'Arcencium et de l'Orage, ce serait frequent. La config
d'EvilCraft ferme la porte : `[mob.werewolf] convertOnLightning = false`, dans le dev et dans le
profil, copie suivie dans `modpack/config/evilcraft-common.toml` (celle du profil, seule cette
ligne changee).

Mods du dev : undergarden, eternal_starlight, evilcraft et endermanoverhaul ajoutes a `run/mods`
(avec cyclopscore, geckolib, resourcefulconfig, resourcefullib), copies du profil.

### E. Les guetteurs (`weather/EclipseWatchers`)

Ce qui avait le plus saisi le joueur : le Murmur, sa tete au bout d'un cou sans fin, qui le suivait
de loin. Un guetteur est une silhouette -- le Stalker de Deeper Darker, le Cauchemar de The
Graveyard, l'Enderman du chene noir ; l'enderman du jeu a defaut -- qui se tient au bord du noir, a
15-24 blocs, de 40 a 75 degres du regard (on le devine du coin de l'oeil), tourne vers le joueur :
sans IA, muet, invulnerable, dans aucune vague. Il s'en va quand on le regarde en face (a moins de
11 degres, une demi-seconde) -- fumee, encre, un bruit de teleportation, et une ame qui s'echappe
si on le regardait --, quand on s'en approche a moins de 12 blocs, ou au bout de 14 s. Un par
joueur, toutes les 25 a 50 s.

**Il faut le voir.** La premiere photo le montrait noir sur une colline noire, a 22 blocs :
invisible sans eclaircir l'image. Il essaie donc douze places et garde la plus lisible : jamais
derriere un arbre ou une colline (rien entre les yeux du joueur et sa tete, ou au moins son buste),
decoupe sur le ciel si possible, sinon devant le noir du lointain, a defaut devant un talus ; rien
de possible, il reessaie trois secondes plus tard.

### F. Vu, et essaye

- Photos (automate, Complementary, monde `eclipse_photos`) :
  - `ecl_apres_brume` : plus de cercle ni de quadrille, un noir qui monte avec la distance ;
  - `ecl_apres_vague` : les fissures rouges des portails a travers le noir ;
  - `ecl_loin`, a 60 blocs des portails : sombre, mais le sol se lit et un arbre se decoupe ;
  - `ecl_guetteur` : un Stalker sur une crete, decoupe sur le ciel, ses yeux pales ;
  - `ecl_cote` : le meme, du coin de l'oeil, au bord de l'image.
- Journal du client : « sons connus -- cris 21/21, chuchotements 7/7, pas 4/4, cloches 2/2,
  souffle 1/1, fonds 3/3 » ; « 54 sons d'animaux d'AmbientSounds a faire taire » ; des chants
  d'oiseaux, de grillons et de cigales tus.
- Banc `partie` : 69 OK, 0 KO. L'epreuve de l'Eclipse cree chaque creature du bestiaire (15
  installees), verifie qu'elle se laisse tuer par les coups d'un joueur (c'est ainsi que le
  revenant a ete trouve), puis une vague de douze, la fermeture, un guetteur (en vue, immobile,
  parti des qu'on le regarde) et la fin. Les mods du serveur des bancs :
  `python tools/dev_mods.py --server graveyard alexsmobs twilightforest cataclysm irons_spellbooks
  undergarden eternal_starlight creeperoverhaul variantsandventures lionfishapi resourcefullib
  deeperdarker evilcraft endermanoverhaul`, puis `--server --clean`.
- Pas entendu : l'automate ne peut pas ecouter. Le son se juge en partie.

## 109. Les abominations de l'Eclipse : Born in Chaos et Mutant Monsters *(27 sept. 2026, soir)*

« As-tu reellement ajoute des monstres plus effrayants et plus inquietants ? Parce que celui que tu
as mis, je l'ai vu, il est sympa, mais j'avais vu des choses plus effrayantes, par exemple des
abominations. Est-ce que c'est le genre de choses qu'on a dans nos mods ? » (le joueur, 27 sept.)

### A. Ce que le modpack avait : un casting en photo

La reponse honnete etait non : la deuxieme version (§108) avait pris ce qui etait deja en dev. Les
cles `entity.*` des fichiers de langue des 446 jars du profil donnent 1 539 creatures dans 65 mods ;
37 candidates ont ete photographiees par l'automate, une par une, dans un STUDIO
(`nom@casting:mod.creature`, `PhotoAutomaton.placeCasting`) : une dalle noire a 200 de haut, a
minuit, la creature sans IA eclairee par des lumieres invisibles, la camera a une distance faite a
sa taille. La premiere serie, au bord d'un lac en plein jour, ne valait rien : creatures petites et
dans l'eau, morts-vivants en feu, loup-garou d'EvilCraft encore villageois ; la deuxieme brulait
(l'Afrit d'Occultism met le feu autour de lui : `doFireTick` coupe, feu et restes nettoyes entre deux
prises).

Verdict, montre au joueur sur planche : de l'inquietant (les hommes-poissons Deepling de Cataclysm,
le Ver hurleur et le Mille-pattes de sculk de Deeper Darker, le Pendu sans nom), aucune abomination.
Le Rejeton de Shub-Niggurath d'Occultism, seule horreur lovecraftienne, fait une demi-case et sert un
familier. Ailleurs, pour NeoForge 1.21.1 : Fungal Infection: Spore (119 Mo, une infection qui se
propage), Mutant Monsters, Born in Chaos ; Scape and Run: Parasites n'existe qu'en 1.12.2.

**Choix du joueur** : ni mes favorites du modpack, ni Spore ; TELECHARGER Mutant Monsters v21.1.1
(Modrinth, 1,3 Mo, demande Puzzles Lib, deja la) et Born in Chaos 1.7.6 (Modrinth, 11,8 Mo). Tailles
et SHA-512 verifiees contre Modrinth ; NeoForge 21.1.21+ et 21.1.65+ : le profil (21.1.174) et le dev
(21.1.193) conviennent.

### B. Le bestiaire (`weather/Eclipse`, troisieme version)

Casting des deux mods (35 creatures). Les vagues :
- ordinaires : Rodeur des cauchemars (3 ; invisible, deux yeux qui luisent), Chiens de l'effroi (3),
  Essaim (2 ; un homme fait de mouches), Squelettes siamois (2), Voleur de vie (2), Esprit sans
  repos (2), Persecuteur ecarlate (2), Squelette cogneur (1), Chevalier a la porte (1) ; et de la
  deuxieme version : Shattered (3), Murmur (3), spectre (2), Tangled (2), Enderman du chene noir
  (2), Stranghoul (1), squelette-creeper (1) ; Creeper fantome (2, ajoute a la demande du joueur :
  il explose, mais le terrain ne bouge pas) ;
- elites : Enderman mutant (3), Zombie mutant (2, ajoute a la demande du joueur), vraie forme du
  Voleur de vie (2), Chef de meute (2), Mere des
  araignees (1), Esprit du chaos (1), Chevalier du chaos dechu (1), squelette mutant (1) ; et
  Stalker (2), Cauchemar (2), Faucheuse (1), loup-garou (1), Farseer (2).
**Sortis** : l'acolyte et les illageois corrompus (des humains). **Pas pris** : le creeper mutant
(vert vif, il ne fait pas peur dans le noir), la famille des citrouilles et le Krampus (Halloween,
Noel), les mouches et asticots seuls (trop petits). J'avais aussi laisse le zombie mutant et le
Creeper fantome ; le joueur, sur la planche : « il manque le phantom creeper et le mutant zombie,
ajoute-les ».

### C. Le verrou, et les portes derobees

- Le tag `eclipse_horrors` compte 105 types : tout Born in Chaos (sauf ses projectiles) et les
  mutants s'y ajoutent. Leurs apparitions naturelles, leurs structures et leurs evenements (les
  « invasions » de Born in Chaos, le Rodeur qui traque la nuit) sont refuses hors de l'Eclipse.
- **Ce qui entre sans apparition** (`EntityJoinLevelEvent`) : hors de l'Eclipse, une horreur qui
  n'est pas passee par l'apparition -- une invocation, un evenement du mod, une transformation --
  est refusee ; la commande, l'oeuf et nos propres apparitions passent (`ALLOWED`, note a
  l'apparition, relu a l'entree). Seule exception, le loup-garou d'EvilCraft (§108).
- **Pendant l'Eclipse**, ce qu'une horreur fait naitre (les mouches de l'Essaim, la meute du Chef,
  la vraie forme du Voleur de vie, les deux moities des Squelettes siamois) recoit la marque, et se
  dissout avec elle a la fin.

### D. Le monde n'est pas abime

L'Enderman mutant arrache des blocs pour les lancer. Les horreurs de l'Eclipse ne touchent plus au
monde (`EntityMobGriefingEvent` refuse pour tout ce qui porte la marque, et pour les projectiles
qu'elles tirent) : ni bloc arrache, ni terrain explose. Elles restent dangereuses pour le joueur.

### E. Les guetteurs

S'ajoutent le Rodeur des cauchemars -- de loin, deux yeux dans le noir --, le Voleur de vie
encapuchonne, et le Missionnaire, qui porte un pendu au bout d'une perche.

### F. Vu, et essaye

- Banc `partie` (serveur des bancs avec les deux jars) : 28 creatures installees, puis 30 ; premier passage
  68 OK, 1 KO : la vraie forme du Voleur de vie et l'Esprit du chaos « ne mouraient pas ». Elles ont
  une ENTREE EN SCENE : le banc frappait 40 fois sans leur laisser vivre une tique. Avec cinq tiques
  de vie entre deux coups, toutes meurent : 69 OK, 0 KO ; de meme avec le Zombie mutant et le Creeper
  fantome (30 creatures, 69 OK). Le guetteur est sorti en Missionnaire, puis en Voleur de vie, en
  vue, et parti des qu'on l'a regarde.
- Photos : le casting des deux mods (studio, vignettes eclaircies) ; les nouvelles dans le noir de
  l'Eclipse, a sept blocs (`nom@eclipse:horreur/mod.creature`) : on voit surtout des YEUX (le
  Rodeur, le Chef de meute, la vraie forme du Voleur de vie, la Mere des araignees) et des formes ;
  eclaircies, elles y sont toutes, a moitie dans les herbes d'un sous-bois. Pres d'une horreur, le
  noir se referme a 0,75 (§108) : c'est voulu, mais peut-etre trop pour se battre -- a juger en
  partie ; `EclipseClient.CLOSED` est le seul reglage.

## 110. Les modeles de Jak en cubes : l'essai du JET-Board *(27 sept. 2026, soir)*

« Actuellement, on a les voitures originales du jeu Jak. Pareil pour l'arme, et pour toutes les armes
de Jak 3, et pour le JET-Board. D'apres toi, est-ce que ce serait difficile de les faire en version
Minecraft ? Je trouve que ca deconnecte un petit peu de la realite du jeu, qui est cense etre
cubique. » (le joueur, 27 sept.) Reponse : faisable ; essai sur le JET-Board d'abord (accepte).

### A. L'outil (`tools/jak_cubes.py`)

Il relit un .bin du dossier `jak_gun` tel que le mod le lit, et en fait des cubes de 1/N bloc :
1. chaque triangle est parcouru en points serres (un tiers de cube), avec la couleur que le mod
   dessinerait (texel de l'atlas x couleur de sommet) ; un texel transparent est un trou ;
2. la palette (16 couleurs) se fait sur les points ; chaque cube prend la MOYENNE de ses points,
   ramenee a la couleur la plus proche de la palette, eclaircie d'un gain de 1,3 ; un cube dont aucun
   voisin ne partage la couleur prend celle de ses voisins (les points isoles s'en vont, les traits
   d'eco bleu restent) ;
3. seules les faces a l'air libre sont gardees, fusionnees en rectangles de meme couleur.
La grille est faite OS PAR OS : les pieces qui bougent bougent avec leurs cubes (c'est ce qui
permettra le Morph Gun, dont les douze armes sont douze poses d'un seul squelette). Os, poses et
transformations sont recopies octet pour octet. Chaque face vise un texel blanc de l'atlas et porte
sa couleur en couleur de sommet : ni atlas nouveau, ni rendu nouveau.

Sortie : `jak_gun/cubes/<modele>_c<N>.bin`. L'ESSAI : avec `EMERALDWEAPONS_JAK_CUBES=16` (ou 32), le
mod lit la version en cubes quand elle existe (`JakGunModel.load`) ; sans la variable, rien ne change.

### B. Ce que les essais ont appris

1. La couleur la plus frequente d'un cube tombait sur les jointures sombres de la texture ; la
   moyenne brute faisait des taches boueuses. La moyenne ramenee a la palette garde la clarte et des
   couleurs franches.
2. En jeu, meme a couleur egale, les cubes sortent plus sombres que le modele de Jak (le pont mesure
   36-42 contre 73 sur les photos) : leurs faces sont droites la ou Jak a des pentes tournees vers le
   ciel, et le pack de shaders ombre les creux entre les cubes. Le gain (1,3) en rattrape une partie.
3. JET-Board : 244 triangles de Jak ; en 1/16 de bloc, 2 895 cubes et 7 866 triangles ; en 1/32,
   10 627 cubes et 22 736 triangles. Une planche seule les porte sans peine ; une voiture (4 a 5 blocs)
   devra rester en 1/16.

### C. Vu

Photos en jeu (monde `haven_board_photos` copie, vues `haven:board_face` et `haven:board_planche`),
le modele de Jak, puis les cubes de 1/16 et de 1/32 : la forme passe (le rebord dore, les ailerons a
l'arriere, les eclats cyan) ; les cubes restent un peu plus sombres.

**Choix du joueur** : les cubes de 1/16 (le pixel de Minecraft) ; puis les voitures, les motos et le
Morph Gun, dans cet ordre, photos a chaque etape. La version de 1/32 est retiree du mod.

### D. Les vehicules : le poids

Les voitures de Jak font 8 blocs de long ; en 1/16, 134 cubes. Premier essai : 82 000 triangles et
9 Mo pour la seule cara (celle de Jak : 1 189 triangles), un quart d'heure de calcul. Trois
remedes, dans l'outil :
1. l'ECHANTILLONNAGE suit le cote le plus court de chaque triangle (un pas unique, sur le plus long,
   couvrait une languette de 4 m sur 5 cm comme un triangle plein) : cinq secondes par voiture ;
2. le DEDANS FERME est rempli (ce que l'air du dehors n'atteint pas, os par os) : les parois
   cachees de la carrosserie ne comptent plus ; un habitacle ouvert reste vide ;
3. les couleurs sont LISSEES (deux passes : un cube prend la couleur d'au moins quatre de ses six
   voisins de face) : les grandes faces deviennent unies, donc de grands rectangles.
Et dans le format : un rectangle s'ecrit en UN enregistrement (drapeau 4, trois coins ; le mod deduit
le quatrieme, c0 + c2 - c1) -- moitie moins de sommets. La cara passe a 19 712 rectangles (2,2 Mo).

C'est encore seize fois Jak, redessine a chaque image : plusieurs voitures du trafic feraient ramer
Haven. D'ou deux NIVEAUX DE DETAIL (`JakCubes.FAR_DISTANCE`, 24 blocs) : de pres -- sa propre
voiture, celles d'a cote -- les cubes de 1/16 ; au loin, ou la difference ne se voit plus, ceux de
1/8 (5 888 rectangles pour la cara). Les six vehicules : 10 Mo pour les deux tailles.

Le modele de Jak reste celui du JEU : la camera du conducteur y mesure encore son capot
(`JakVehicleClient.cockpit`) ; `JakVehicleModels.drawn` donne ce qui se dessine. L'atlas des
vehicules n'a pas un texel blanc : leurs cubes annoncent un atlas de 16 x 16, et le rendu leur donne
une texture blanche (`textures/entity/jak_cubes.png`).

### E. Le Morph Gun et ce qu'il tire

42 os en cubes, 3 212 rectangles (Jak : 1 115 triangles). Les poses et les treize transformations
sont recopiees : chaque forme cache les pieces des autres comme avant. Pour un rectangle, le
quatrieme coin se deduit APRES l'habillage (ses coins suivent le meme os). Les couleurs de famille
(chargeurs rouges, jaunes, bleus, violets) sont de petites pieces : 40 couleurs pour l'arme au lieu
de 16, une couleur vive qui couvre le tiers d'un cube l'emporte sur la moyenne, et un point vif isole
n'est plus repeint. Aussi en cubes : les quatre munitions d'eco, la grenade, la soucoupe, le missile
de la Super Nova. Le banc de l'arme mesure toujours le modele de Jak (`JakGunModel.loadJak`) : les
cubes n'en sont que l'image. Restent comme dans Jak 3 : l'oeuf des orbes et les cibles du stand.

### F. Vu

Photos en jeu : les six vehicules de pres, au volant de cara (le capot ne cache pas la route) ; le
Morph Gun au ratelier du QG (`haven:ratelier`), la forme rouge, en Jak 3 et en cubes. Le Morph Gun
en main ne se photographie pas hors d'une partie ouverte de Haven : son gardien le reprend (l'arme
n'existe que dans la ville, lobby ouvert, formes debloquees) ; le ratelier passe par le meme rendu.
`EMERALDWEAPONS_JAK_CUBES=jak` montre tout comme dans Jak 3.

## 111. L'inventaire d'Arcencium : tout sur un ecran, et le sac partout *(29 sept. 2026)*

« Lorsque je veux faire des tentatives d'amelioration, je suis oblige d'ouvrir mon sac, de
recuperer les objets pour les mettre dans mon inventaire, et apres ce qui reste, je dois le remettre
dans le sac. Meme concept quand je veux porter un equipement qui est dans mon sac. Il manque une
interface centralisee : l'inventaire du personnage, le sac, les artefacts equipes, l'apparence du
joueur, ses equipements. Le but, c'est de reduire au maximum le temps que le joueur passe dans les
interfaces. » (le joueur, 27 sept.)

**Choix du joueur** : l'ecran REMPLACE E (un bouton ramene a l'inventaire du jeu) ; un PANNEAU DU
SAC aussi dans la Forge, l'Etabli et l'Autel ; en plus, la grille 2 x 2, une poubelle, le tri de
l'inventaire et du sac. Pas le resume du heros.

### A. L'ecran (`menu/ArcInventoryMenu`, `client/ArcInventoryScreen`, `client/ArcInventoryClient`)

De gauche a droite : les cases d'artefacts de Curios (colonnes de huit), le corps -- la texture de
l'inventaire du jeu telle quelle : le personnage, l'armure, la main gauche, la grille 2 x 2 --, puis
le panneau du sac. Sous la grille : un livre (l'inventaire du jeu, pour le livre de recettes et les
effets), la poubelle, le tri de l'inventaire.
- LES INDEX DE L'INVENTAIRE DU JEU : 0 le resultat, 1-4 la grille, 5-8 l'armure, 9-35 l'inventaire,
  36-44 la barre, 45 la main gauche ; puis 46 la poubelle, les artefacts, les 54 cases du sac.
- LES ARTEFACTS : les cases de Curios elles-memes (CurioSlot : leurs validations, la malediction du
  lien, l'icone du type), decrites par le serveur a l'ouverture ; seuls les types visibles.
- LA TOUCHE E : le jeu ouvre son inventaire cote client ; `ScreenEvent.Opening` l'en empeche (pas
  en creatif, pas un autre ecran qui en herite) et demande le notre au serveur
  (`OpenArcInventoryPayload`). Le livre ferme notre menu et laisse passer une fois celui du jeu.
- Maj+clic depuis l'inventaire : l'armure et le bouclier a leur place, un artefact dans sa case
  libre, le reste dans le sac ; sans sac, de l'inventaire a la barre et retour.
- LE MORPH GUN reste dans l'inventaire (MorphGunKeeper exempte ce menu, comme celui du jeu) : la
  grille, la poubelle et le sac le refusent, comme le JET-Board -- leurs gardiens ne les y
  verraient pas.

### B. Le panneau du sac (`menu/bag/*`, `compat/SophisticatedBags`, `client/BagPanelView`)

Six rangees de neuf, une barre de defilement (molette, glisser), un onglet par sac porte -- le dos
d'abord, la main gauche, l'inventaire ; une boite de Shulker compte ; quatre au plus --, un bouton de
tri. Le serveur fait foi : il lit le sac, envoie la taille, la rangee et les onglets par les donnees
du menu, les icones par un paquet (`BagTabsPayload`) ; defilement, onglet et tri passent par les
boutons de menu du jeu.
- LE CONTENEUR BRUT du sac, pas celui qu'il offre aux autres mods : ce dernier passe par les
  ameliorations a l'entree, et l'amelioration Vide du Sac d'Arcencium y detruit la chair putride et
  les os. On ecrit les cases comme l'ecran du sac lui-meme, apres lui avoir demande si l'objet est
  admis (sacs imbriques, cases memorisees) et combien la case en tient (256 lingots).
- DES COPIES, JAMAIS LES PILES DU SAC (`BagWindow`). Le code des menus modifie en place la pile d'une
  case ; Sophisticated Backpacks n'enregistre que ce qu'on lui ecrit. La fenetre relit le sac au
  debut de chaque clic et a chaque tique, et n'ecrit a la fin du clic que les cases que le clic a
  changees -- rien d'autre, pour ne pas ecraser ce que le sac a ramasse, cuit ou mange entre-temps.
- UNE CASE TIENT PLUS QU'UNE PILE (`BagSlot`) : un clic n'en prend qu'une pile, un clic droit la
  moitie d'une pile au plus ; une case trop pleine ne s'echange pas contre un autre objet ; les
  touches 1 a 9 n'en sortent qu'une pile. On complete une case jusqu'a 256.
- Maj+clic vers le sac range dans TOUT le sac (pas les seules rangees visibles), sur les piles du
  meme objet d'abord ; le client ne le predit pas, le serveur corrige l'ecran a la tique suivante.
- Les nombres au-dela de 99 s'ecrivent en petit : « 256 » prenait toute la case.

### C. La Forge, l'Autel et l'Etabli

Le meme panneau, a droite. Maj+clic sur une piece du sac la pose sur la Forge ; sur une pierre, un
artefact, une rune ou une piece, dans l'Etabli ; le reste va a l'inventaire, et de l'inventaire au
sac. LES RESERVES AFFICHEES (pierres et metal de chaque cran, plumes) sont COMPTEES PAR LE SERVEUR,
sac compris, et envoyees par les donnees du menu : les ecrans comptaient cote client, ou la copie du
sac est vide, et affichaient 0/9 avec neuf lingots dans le sac. Les tentatives puisaient deja dans le
sac (`Stash`) ; l'ecran le dit maintenant.

### D. Tris et poubelle (`item/Sorting`)

- L'inventaire : les 27 cases du milieu, piles fusionnees, dans l'ordre du jeu (celui des objets
  enregistres), puis par nom ; la barre d'action ne bouge pas, ni le Morph Gun ni le JET-Board.
- Le sac : son propre tri (ses reglages, ses cases a ne pas trier) ; une boite, le tri ci-dessus.
- La poubelle prend tout sauf le Morph Gun, le JET-Board et ce qui contient d'autres objets ; un
  second objet detruit le premier ; on reprend avant de fermer ; la fermeture detruit.

### E. Les defauts du sac corriges

- LE JET-BOARD range dans le sac etait compte absent : son gardien en donnait un second a chaque
  passage (`JetBoardKeeper` regarde les sacs et la grille du jeu).
- LES FLECHES DU SAC (`item/BagAmmo`) : un arc sans fleche dans l'inventaire tire dans le sac. Le
  serveur donne a l'arc une COPIE de la case, puis retire du sac ce que l'arc a pris ; le client, qui
  ne voit pas le sac, recoit toutes les secondes les sortes de munitions presentes
  (`BagAmmoPayload`) : sans cela, l'arc ne se bandait pas chez lui.
- LES MEUBLES DU COFFRE d'amenagement quittaient Haven caches dans le sac (`HavenFurnish.strip`).
- LES RELIQUES rangees dans le sac, ou equipees depuis le nouvel ecran, restaient a etudier
  (`RelicResearch` regarde les cases Curios et les sacs).

### F. Les mods d'inventaire du modpack (`client/compat/InventoryModsCompat`)

- INVENTORY TWEAKS trie cote serveur toutes les cases « de conteneur » d'un menu comme un seul
  coffre : sur nos menus, il aurait verse le sac dans les artefacts ou la poubelle. Dans le profil,
  le clic molette est lie a son tri. Sur nos ecrans : ses boutons retires, ses touches de tri
  ignorees.
- TRASHSLOT posait sa case sur le titre du sac ; son API l'eteint par defaut sur notre inventaire
  (sa touche la rallume). La Forge, l'Autel et l'Etabli gardent la sienne.
- Le bouton du livre de recettes du jeu (ImageButton) ne s'affichait pas sur l'ecran : le livre est
  un bouton a nous.
- CURIOS : son constructeur court de CurioSlot laisse la liste des etats actifs vide, et
  `CurioSlot.set` la lit des que le contenu change -- le client plantait a la deuxieme ouverture.
  Le constructeur complet, comme l'ecran de Curios.

### G. Vu, et essaye

- Banc `ecran` (`menu/ArcInventoryAutotest`, avec `dev_mods.py --server sophisticatedbackpacks
  curios`) : 38 OK. Un cobaye porte un vrai Sac d'Arcencium ; de vrais clics : 320 lingots ranges
  d'un Maj+clic (256 puis 64) ; une pile au curseur sur une case de 256, la moitie plafonnee au clic
  droit, la case completee a 192, l'echange refuse, la touche 1, la sortie pile par pile ; la chair
  putride pas detruite ; le Morph Gun, le JET-Board et un second sac refuses ; poubelle et grille ;
  tris sans perte ; defilement jusqu'a la rangee 8 ; l'onglet d'une boite de Shulker, et la boite
  retiree pendant qu'elle est montree ; la Forge, l'Autel et l'Etabli avec ce qui est dans le sac (une
  tentative payee depuis le sac) ; une fleche tiree du sac ; le JET-Board dans le sac ; un meuble du
  coffre retire en quittant Haven. A chaque pas, le compte des objets ne bouge pas.
- Photos (`menu_inventaire`, `_bas`, `_boite`, `menu_forge`, `menu_autel`, `menu_etabli`), client du
  dev en 2560 x 1440 (echelle 6 : un ecran de 426 x 240) : l'ecran tient, 418 de large avec deux
  colonnes d'artefacts ; la Forge montre 6 pierres, 300/4 fer et 2/2 netherite venus du sac, l'Autel
  14 plumes ; le second onglet ; le sac defile jusqu'a sa case 119.
- La premiere serie a montre : le plantage de Curios a la deuxieme ouverture ; les boutons
  d'Inventory Tweaks et la case de TrashSlot sur le panneau ; l'etiquette « Inventaire » sur la case
  du personnage ; « 256 » sur toute la case ; les icones des onglets jamais arrivees a la Forge
  (envoyees des la construction du menu, avant l'ecran : elles partent maintenant a l'envoi du
  menu) ; les reserves du sac debordant sur la colonne voisine (« 14/1030 % »). Tout est corrige et
  revu en photo.
- Le serveur des bancs s'est bloque deux fois sur trois a l'arret, apres le rapport : il tournait
  sans fin dans le dechargement des troncons (un troncon jamais « pret a sauver »). Le banc arretait
  le serveur deux secondes apres son demarrage, pendant que le jeu et Haven chargeaient encore les
  leurs. Il attend maintenant dix secondes, et la fin d'une pose de Haven comme les bancs de la
  ville : deux lancements propres depuis.

### H. Apres coup : le gardien fermait les menus (29 sept., soir)

« J'ai a peine essaye d'ouvrir le coffre pour poser des amenagements dans ma chambre, mais
l'inventaire qu'on a fait se ferme automatiquement : je ne peux pas recuperer d'objets. » (le joueur,
29 sept., dans un monde neuf du dev : premiere arrivee dans Haven)

Le gardien du Morph Gun (`MorphGunKeeper.guard`) fait, chaque seconde, un retrait complet chez un
joueur de Haven qui n'a aucune forme -- un nouveau venu, a sa premiere arrivee --, et ce retrait
fermait tout menu ouvert. L'inventaire du jeu n'etait pas un « menu » pour lui ; le notre en est un :
il se refermait une seconde apres son ouverture, comme le coffre d'amenagement. Le defaut datait du
§107 : les cobayes des bancs ont toutes les formes, et les photos du §111 etaient prises hors de
Haven, ou le gardien ne ferme rien.

Les passages du gardien ne ferment plus qu'un menu qui MONTRE une arme (dans une case ou au curseur) ;
les retraits d'un instant -- depart, mort, connexion, reapparition -- ferment toujours, comme avant.
Banc `armes` : 179 OK, dont l'essai du nouveau venu sans forme (menu garde ; une arme montree dans le
coffre de l'Ender le ferme, et l'arme est retiree).

### I. Le plantage de la ceinture, et des cases pour tous les artefacts (29 sept., soir)

« Lorsque j'ai mis un artefact qui se met a la place de la ceinture, qui permet de faire en sorte
que les enderpearls ne se consomment pas [...] Verifie pourquoi j'ai eu ce crash et s'il y a un
risque que j'ai un crash avec d'autres artefacts. » Puis : « j'aimerais bien qu'on puisse tous les
porter, mais ca necessite d'augmenter l'espace pour chaque slot. [...] Au pire, tu fais en sorte
qu'on doit scroller. » (le joueur, 29 sept.)

**Le plantage** (client du dev, monde g1, 18 h 57 : « Slot 1 not in valid range - [0,1) », serveur,
envoi du menu). Les trois ceintures de Relics ajoutent des cases de CHARME (leur capacite « slots ») :
celle de cuir +1 a +3, celle du chasseur +1 a +2, celle du noye +0 a +2, une de plus par
amelioration. La Warp Drive d'Artifacts posee a la place de la ceinture de cuir, la case de charme en
plus a disparu. La premiere version du panneau faisait une case Curios par case du joueur, a
l'ouverture : celle-la restait dans le menu, et sa lecture a plante. Dans le profil, seules ces
trois ceintures changent le nombre de cases (tous les mods fouilles, 29 sept.) ; une commande de
Curios, un rechargement des donnees ou un mod ajoute plus tard le peuvent aussi.

**La fenetre des artefacts** (`menu/curio/CurioPanel`, `CurioWindowSlot`, `client/CurioPanelView`).
Deux colonnes de douze, sur toute la hauteur de l'ecran, avec une barre de defilement (molette,
glisser) ; le corps et le sac sont centres en hauteur a cote. Les 24 cases du menu sont fixes, et
chacune designe A CHAQUE LECTURE la case Curios de son rang dans la liste du moment : une case qui
disparait se vide, une case qui apparait se montre, sans rouvrir l'ecran, et la fenetre se reborne
si la liste raccourcit. Le serveur relit la liste a chaque envoi du menu et l'envoie au client quand
elle change (`CurioLayoutPayload`) ; cote client, les cases gardent ce que le serveur y envoie et ne
demandent a Curios que l'icone et ce qui s'y pose. Maj+clic sur un artefact le pose dans la premiere
case libre qui l'accepte, montree ou non. Une pile posee sur une case qui vient de disparaitre est
rendue a l'inventaire.

**Des cases pour tous les artefacts** (choix du joueur : autant que d'objets d'Artifacts et de Relics
par type). Curios retient, pour chaque type, la plus grande taille declaree par un mod : le mod
declare (`data/emeraldweapons/curios/slots`) tete 9, collier 12, ceinture 11, mains 13, pieds 17,
charme 9, anneau 3, dos 2, bracelet 2 -- 78 cases, plus celles du JET-Board et du grimoire d'Iron's
Spellbooks, et les charmes des ceintures de Relics par-dessus. Le dos a deux cases : le Sac
d'Arcencium et un autre objet.

**La grille de FTB.** Dans le client du dev (plein ecran, echelle 6 : 426 x 240), la grille de
boutons de FTB Library (quetes, equipe, jour, nuit, mode de jeu, reglages) couvrait les deux
premieres rangees d'artefacts, et prenait leurs clics : FTB prend tous ceux de son cadre, meme sur
une cellule vide. Sur la Forge et l'Autel, elle couvrait deja le haut (le titre, et la case de l'arme
sur la Forge). Elle est
retiree de nos ecrans (inventaire, Forge, Autel, Etabli) quand son cadre chevauche leur image
(`InventoryModsCompat`) ; a l'echelle 4 du profil (640 x 360), rien ne chevauche et elle reste.
L'inventaire du jeu (le livre vert) la garde toujours.

**Vu, et essaye.** Banc `ecran` : 41 OK. Sur le serveur du banc, Curios ne donne au joueur que le dos
et le JET-Board : quarante cases de dos y sont ajoutees ecran ouvert (la fenetre defile jusqu'en bas,
rangee 10/10), puis retirees ; les cases qui les montraient sont lues sans erreur, la fenetre remonte
(0/0) ; le JET-Board se pose d'un Maj+clic. Photos dans le client du dev, avec Artifacts et Relics :
le panneau en haut et en bas, la Forge, et le geste du joueur rejoue -- la ceinture de cuir remplacee
par la Warp Drive, inventaire ouvert (charmes 11 -> 9), vue sur les ceintures puis sur les charmes.
Deux defauts du banc photo corriges au passage : il prenait l'image une seconde apres l'ouverture de
l'ecran (a cause du livre, qui met le jeu en pause), donc avant le remplacement -- la prise attend
maintenant (`holdsScreen`) ; et son equipement ajoutait une echarpe de plus a chaque prise, les cases
etant la.

## 112. Ranger d'un clic : Alt+clic vers le sac, Suppr a la poubelle *(30 sept. 2026)*

« si je veux deplacer des elements dans l'inventaire, je [...] clique gauche en maintenant la
touche Shift et ca les met dans l'inventaire. Parfois, j'aimerais plutot les mettre [...] dans le sac
a dos ou dans la corbeille. Et je suis oblige de le faire a la main. » (le joueur, 30 sept.) Ses choix : Alt+clic vers le sac et Suppr
a la poubelle, partout ou il y a des cases, et Alt+Maj+clic pour tout un objet d'un coup.

**Les touches deja prises dans le profil**, que rien ne recouvre : Ctrl+clic (Inventory Essentials,
un seul objet), Espace+clic (Inventory Essentials, tout deplacer), Maj+clic hors de l'ecran
(Inventory Essentials, tout jeter), Suppr et Maj+Suppr (TrashSlot, la ou sa poubelle est montree),
glisser et molette (Mouse Tweaks). Alt+clic etait libre. Ctrl reste a Inventory Essentials : AltGr,
que Windows envoie comme Ctrl+Alt, ne range donc pas.

### A. Alt+clic et Alt+Maj+clic (`menu/bag/QuickStash`, `client/QuickStashClient`, `network/QuickStashPayload`)

- **Partout** : l'inventaire d'Arcencium, la Forge, l'Autel, l'Etabli (le sac montre, son onglet
  choisi), et tout autre ecran de conteneur -- coffre, tonneau, boite de Shulker, coffre
  d'amenagement, coffres des autres mods -- ou la pile va au premier sac du joueur (le dos d'abord).
  Pas l'inventaire creatif, ni l'ecran d'un sac de Sophisticated Backpacks.
- **Le geste de la main, fait par le serveur** : la pile est prise par un clic du menu lui-meme (il
  applique ses regles), posee dans tout le sac (sur les piles du meme objet, puis les cases vides),
  et ce qui n'y entre pas retourne dans sa case, ou dans l'inventaire. Le curseur est vide avant et
  apres : rien n'est cree, rien n'est perdu. Les cases de resultat (artisanat, four, marchand) ne
  sont pas prises : on ne fabrique pas d'un Alt+clic.
- **Alt+Maj+clic** : toutes les piles du meme objet du meme conteneur. Dans l'inventaire du joueur,
  la barre d'action et le reste vont a part : le butin se range, pas ce qu'on garde en main.
- **Les refus** : le Morph Gun, le JET-Board, le sac montre lui-meme ; ce que le sac n'accepte pas.
  Un mot au-dessus de la barre d'action : « Aucun sac porte », « Le sac est plein », « Cet objet ne
  va pas dans le sac ».

### B. Suppr a la poubelle (`ArcInventoryMenu.BUTTON_TRASH`)

Sur l'inventaire d'Arcencium, Suppr sur une pile la met a notre poubelle, prise d'un clic comme a la
main : une pile au plus d'une case du sac (256 fers : 64 partent). Ce que la poubelle tenait est
detruit, comme quand on y pose un objet ; on reprend le dernier jusqu'a la fermeture. C'est la
touche « supprimer » de TrashSlot (le joueur a pu la changer) ; ailleurs, TrashSlot fait lui-meme
la meme chose avec sa propre poubelle. La poubelle refuse toujours le Morph Gun, le JET-Board et les
sacs.

### C. Vu, et essaye

Banc `ecran` : 51 OK, dont dix nouveaux -- Alt+clic sur 40 pierres de l'inventaire, Alt+Maj+clic sur
trois piles de terre (la barre d'action gardee), le JET-Board et le resultat de la grille refuses, le
sac plein (l'or reste en place), Suppr sur l'inventaire puis sur une case du sac, et dans un vrai
coffre : les diamants, deux piles d'or d'un coup, une pile de l'inventaire du joueur ; un cobaye sans
sac ne perd rien. Photos dans le client du dev, le geste envoye par le client comme par la souris :
un coffre avant et apres un Alt+Maj+clic sur sa pierre et un Alt+clic sur ses diamants (les trois piles de pierre et les diamants partis, le reste en place ; au sac, 165 pierres et 24 diamants), puis l'inventaire apres Suppr sur la viande cuite (a la poubelle, 16).

### D. Des touches a son gre (30 sept., soir)

« Est-ce que tu as fait en sorte qu'on puisse changer ces touches si jamais on a d'autres
preferences, par exemple si on veut les relier a des nouvelles touches du clavier qu'on n'a pas sur
des claviers classiques ou sur des touches specifiques de la souris ? » (le joueur, 30 sept.) Ce
n'etait pas le cas : Alt+clic etait ecrit dans le code, et Suppr suivait la touche de TrashSlot.

Trois commandes du jeu, dans Options > Commandes, categorie « Emerald Weapons : sac et poubelle »
(`client/QuickStashClient`) :
- **Ranger dans le sac** : Alt+clic gauche par defaut. Tenue avec Maj, tout le meme objet -- meme
  choisie sans modificateur : sur un bouton lateral de la souris, Maj+bouton range tout.
- **Ranger tout le meme objet** : aucune touche par defaut, pour qui veut un bouton a part.
- **Jeter a la poubelle** : Suppr par defaut, sur l'inventaire d'Arcencium seul. Son contexte ne
  vaut que la : elle ne se dispute plus Suppr avec TrashSlot, ni en jeu ni dans la liste des
  commandes (pas de rouge).

N'importe quelle touche du clavier -- F13 a F24 des claviers de jeu, et les touches sans nom, lues
par leur code -- ou bouton de la souris, avec ou sans Ctrl, Maj ou Alt. Les boutons de la souris
passent avant les autres mods (Inventory Essentials et Mouse Tweaks agissent des l'appui) ; les
touches du clavier apres eux, pour qu'une barre de recherche qui a la main (celle de JEI) garde ce
qu'on y tape. La ligne d'aide du sac et la bulle de la poubelle disent la touche choisie. Une
commande ne demande que son propre modificateur, quels que soient les autres : AltGr (Ctrl+Alt
sous Windows) range donc desormais aussi, contrairement a ce que disait le A.

**Vu dans le client du dev**, les touches passees par les evenements du jeu comme de vraies touches
(JEI, TrashSlot et Inventory Essentials, presents, les voient aussi), puis les commandes remises a
leur valeur, jamais enregistrees : ranger passe sur le bouton 4 de la souris : une pile de pierre au sac (64, pas les 165), puis remis sur Alt+clic gauche : un clic gauche sans Alt ne range plus rien (les diamants restent). Jeter : Suppr jette les planches (TrashSlot ne prend pas la touche), puis passe sur F13 : Suppr ne jette plus la viande, F13 la jette. Les options du dev inchangees apres coup. Le panneau avec un seul sac : sa ligne d'aide dit « ALT + Clic gauche : ranger de partout », la bulle de la poubelle « Suppr sur une pile l'y jette ».

## 113. La Battue : une Proie qui existe, une boussole, une fuite et une garde *(21 oct. 2026)*

« Quand la Battue arrive, je ne sais meme pas ou est la cible. » « Quand on tapait la cible doree,
celle-ci ne fuyait pas, celle-ci n'etait pas non plus defendue par des monstres. Concretement, il
n'y avait aucun challenge. » (le joueur, 21 oct.)

**La cause premiere, mesuree a la sonde : la Proie n'existait pas.** `onJoin` annule toute bete
marquee Proie qui n'est pas la Proie en cours (les restes d'une Battue passee). Or `spawnPrey` ne
retenait la Proie qu'APRES l'avoir posee dans le monde : la vraie Proie etait annulee a son
arrivee, a chaque Battue depuis le 22 septembre (0f4a492). Sa garde apparaissait seule, sans rien a
garder. La Proie est desormais retenue avant d'entrer dans le monde.

**La boussole** (`client/PreyCompassClient`) : une regle en haut au centre de l'ecran, son milieu
droit devant, ses bords a 90 degres. Un repere dore glisse vers la Proie ; derriere soi, il se
colle au bord avec un chevron (« ou ») qui dit de quel cote tourner. Dessous : « Proie 72 m ▲7 »,
la distance et s'il faut monter ou descendre. Rien ne se dessine dans le monde : la demande du
22 septembre contre l'effet « wall hack » tient toujours. Verifie en photo (`nom@battue:boussole`,
`nom@battue:dos` de l'automate) : devant, le repere au bord droit ; de dos, a gauche du milieu.

**La fuite** : la panique du jeu ne courait qu'a cinq blocs au hasard. Touchee, la Proie detale
maintenant a l'oppose de qui l'a frappee, vingt blocs plus loin (tout droit, puis de biais si le
terrain bloque), et relance sa course tant que l'agresseur est a moins de seize blocs, pendant
cinq secondes apres chaque coup. Le recul du coup la souleve, et le jeu ne cherche pas de chemin
en l'air : elle repart des qu'elle retombe. Sa portee de recherche passe a 32 blocs (16 chez un
cochon : vingt blocs n'aboutissaient pas). Vitesse +3 crans pendant 4 s au lieu de +2 pendant 3 s.

**La garde** : au premier coup, un cor de raid sonne. Chaque garde vivant prend l'agresseur pour
cible et peut le poursuivre jusqu'a 24 blocs de la Proie pendant 15 s (12 au calme). Au calme, un
joueur a moins de 12 blocs de la Proie est pris pour cible d'office : on ne s'en approche plus
sans combattre.

**Au banc** (`partie`) : frappee par le cobaye a 8 blocs, la Proie prend un chemin qui la mene a
28 blocs de lui, et ses 4 gardes le visent. 56 OK, 5 KO (mods absents du banc, comme avant).

## 114. Les blocs redessines : carres, rainures et plantes qui brillent *(23 dec. 2026)*

**Demande.** Les textures de blocs etaient « beaucoup trop moches », puis « tout changer d'un coup
plutot que de faire un par un ». Et pour les plantes : « de base ca devait briller avec des couleurs
arc-en-ciel. Ce qui n'est pas le cas. »

**Les regles, tirees de ses retours.**
- Pas de filons en eclairs (« des spermatozoides colores ») : la couleur vit au fond des creux
  (rainures des planches, fissures de l'ecorce, joints des briques) et glisse lentement.
- Pas de cercle ni d'etoile : « il faut pas qu'on denature le theme de Minecraft, qui est base autour
  des carres, rectangles ».
- Pas de motif qui se repete : plusieurs images par bloc, tirees au hasard par position. Elles sont
  identiques pres des bords et ne divergent qu'au milieu, donc toutes se raccordent.

**Ce qui est refait.** 64x64 pour les blocs, 32x32 pour les plantes et le bar ; huit images et
`frametime` 12 pour ce qui est anime.

| Script | Blocs |
|---|---|
| `tools/planks_texture.py` | planches de cristal (8 variantes) |
| `tools/log_texture.py` | tronc de Prisme, ecorce et coupe (6) |
| `tools/bricks_texture.py` | briques d'Arcencium (8) |
| `tools/chiseled_texture.py` | Arcencium cisele (4) : « quatre dalles et un clou », choisi parmi six concepts |
| `tools/world_textures.py` | bloc et minerai d'Arcencium, gangue polie, pierre veinee, briques corrompues, forge, autel, etabli, sceau de tombeau |
| `tools/plants_texture.py` | herbe, hautes herbes, fleur, pousse, feuilles ; bouteilles, bois et vitre du Hip Hog |

Tous s'installent par `--install` ; sans lui, ils n'ecrivent que des apercus. `block_designer.py`,
`log_from_refs.py` et `jak_bar.py` ne reecrivent plus ces textures. Le seuil des portails
(`arc_porte/socle.png`) suit la gangue polie.

**Les plantes brillent.** Chaque plante a une seconde texture `_glow`, animee, dessinee a pleine
lumiere (`emissivity(15, 15)`, ModBlockStateProvider). Sur les modeles en croix (fleur, hautes herbes,
pousse), Sodium la laissait au niveau de lumiere du bloc -- mesure au coeur de la fleur, cause non
trouvee -- : ces trois blocs ont donc `emissiveRendering`. L'herbe brille mais n'eclaire pas : sinon,
les monstres n'apparaitraient plus dessus.

**Verifie.** En jeu par l'automate de photos, avec et sans shaders, de jour et de nuit pour les plantes ;
seulement sur l'estrade d'essai, pas dans le village ni dans le bar. L'automate gagne
`_VITRINE_MUR=n` (un pan de mur), `_VITRINE_JARDIN=1` (un jardin de Prisme) et la vue `plongee`.

**A surveiller.** Le client de photos est tombe deux fois au chargement, avant le monde, dans le
ramasse-miettes de Java (jvm.dll) ; les memes prises relancees sont passees. Cause inconnue.

## 115. Les meteos : justes, equilibrees, et chacune son ciel *(23 dec. 2026)*

**Demande.** « Oui, fais les quatre etapes, un quart de vie ca me va », et : « selon la meteo, il faut
de meilleurs effets, de meilleures ambiances. Soit plus beau si c'est des bonnes meteos, soit plus
effrayant, plus imposant. »

**Corriger.**
- `StormRules` : rien ne frappe a moins de 48 blocs du coeur du village, 22 d'un sanctuaire, 60 de
  l'arene. Un cratere ne creuse que le terrain naturel : coffres, planches, vitres et minerais restent.
- L'Embellie est calme : les monstres venus de la tempete et de la Traque s'effacent peu a peu (sauf
  ceux que l'on combat), les autres n'attaquent que qui les frappe.
- L'annonce de la Battue dit ce qui se passe.

**Equilibrer.**
- Un coup direct retire un quart de la vie MAXIMALE, armure comprise ; une onde 12 %, un bord 8 %.
  Une meteo ne tue jamais d'elle-meme : elle laisse un demi-coeur.
- Un meteore toutes les 10 a 14 s, plus gros, au lieu d'environ 90 ; trois fois moins d'eclairs la Nuit.
- La Proie a de quoi tenir huit coups du joueur (80 PV au moins). Une seconde, plus grande (quatorze
  coups, six gardes), vient apres la premiere s'il reste 90 s.
- Le tirage favorise ce que la partie n'a pas encore montre. Simule sur 4000 parties : la meteo la plus
  manquee l'est dans 2 % des parties, contre environ 25 % avant.

**La Dechirure fait peur.** Le sol tremble et le ciel s'ouvre pendant 3 s, puis la gravite revient
d'un coup : qui est en l'air est plaque et blesse, de 8 a 25 % selon la hauteur. Au sol, rien.

**Les ciels** (`SkyScenes`).

| Meteo | Heure | Ce qu'on voit et entend |
|---|---|---|
| Aurore | nuit | cinq rideaux fondus, givre en suspension, carillon |
| Battue | aube, tenue toute la chasse | corbeaux en vol etage, plumes, nappes de brume |
| Heure Doree | soir | grains de lumiere, feuilles dorees, harpe |
| Nuit | minuit | eclairs geants a l'horizon, tonnerre retarde, pluie de cristal fine |
| Meteores | crepuscule | roches de magma en feu, etoiles de feu, crateres qui fument |
| Dechirure | crepuscule | ciel fendu, morceaux du vrai sol qui flottent puis retombent |
| Orage | crepuscule | violet sombre, eclairs ramifies |
| Eclipse | minuit | soleil noir et couronne de sang, cendre qui remonte |
| Embellie | matin | double arc-en-ciel face au soleil, oiseaux |

**Lecons de rendu** (`ModRenderTypes.sky`).
- `debugQuads` passe par `gbuffers_basic` du pack, ou la couleur est `flat` : une seule par triangle,
  d'ou un quadrille a l'horizon. Le programme des eclairs, lui, degrade.
- `RenderType.lightning()` ecrit la profondeur : chaque halo percait un trou rond dans le voile.
- Sous Iris, le tampon du jeu ne se vide pas quand on le demande et choisit l'ordre : le ciel a le sien.
- Le voile se dessine avant les particules, sinon leurs bords fondus gardent un lisere de ciel bleu.
- L'Obscurite noircit avec la distance : le soleil noir est dessine a six blocs, sa profondeur
  repoussee au loin (`polygonOffset`) pour que le relief le cache encore.

**Attrape par le banc.** Le serveur dedie ne demarrait plus : le constructeur du mod nommait
`ModClient`, une classe d'affichage. Elle n'est plus touchee que chez le client.

**Au banc** (`partie`, partie 14) : 79 OK, 1 KO (huit creatures du bestiaire de l'Eclipse au lieu de
douze : mods absents du banc). Photos : `nom@meteo:<meteo>`, et les suffixes `_2`,
`_ciel`, `_chute`, `_impact`.

**A juger en jeu.** Les sons, le choc de gravite vu de face et la brume de la Battue (peu visible en
photo) ne sont pas verifies a l'image.

---

## 116. Les ameliorations +1 a +10, en lumiere *(24 dec. 2026)*

**Ce que le joueur a dit.** Une premiere refonte, opaque et mate, a ete rejetee : « c'etait mieux avant ».
Moins voir l'effet le jour est accepte ; les petits carres, qui comptaient le niveau, ne plaisent pas.

- Toujours en pleine lumiere. L'effet s'ajoute a l'arme, il ne la recouvre pas et ne la gonfle pas.
- Chaque niveau a sa couleur : trois bleus (+1 a +3), trois violets (+4 a +6), trois ors (+7 a +9), un rose
  prismatique (+10). Les carres ont disparu.
- `item/UpgradeGlow` (regles), `client/WeaponGlow` (armes, bouclier), `client/UpgradeArmorLayer` (armures).
- Sur la lame, l'effet n'ecrit pas la profondeur : sinon on voyait le paysage au travers.

## 117. La pointe de l'epee *(24 dec. 2026)*

La pointe arrondie est redessinee en pointe taillee (`tools/sword_tip.py`). Le reste de l'epee est intact.

## 118. Le bouclier, refait, et qui eclaire *(24 dec. 2026)*

- Modele et texture sortent de `tools/shield_model.py` : ecu en relief, cadre d'or, acier sombre, une rainure
  arc-en-ciel et une gemme. Le dos, que le porteur voit en permanence, a le meme cadre et la meme rainure.
- **Il eclaire comme une torche tenue en main** (`HELD_LIGHT = 14`). C'est Iris qui porte la lumiere des objets
  en main : sans shaders, une torche en main n'eclaire pas, et le bouclier non plus.

## 119. L'Aurore sous terre : des salles, et un voile ou l'on s'arrete *(24 dec. 2026)*

- **Les salles** (`mine/Geode`) sont des geodes arrondies de dix a treize blocs, avec herbe prismatique,
  fleurs, lanternes et minerais. L'arche est dans une niche au fond : elle ne barre plus le passage.
- **Les passages** : trois blocs de large, un vrai escalier, des lichens lumineux.
- **Le voile n'emporte que si l'on s'y arrete une seconde** (`DWELL`), sans miner ni s'accroupir. Le traverser
  ne fait rien, et l'on ne repart pas en arrivant.
- **Plantage repare**, present depuis le 5 sept. : un passage qui debouchait sur une Poche (une fois sur six)
  modifiait la liste des chantiers pendant sa lecture, et le jeu tombait.

## 120. Les effets des armes *(24 dec. 2026)*

**Demande du joueur** (carte blanche) : les tirs du sceptre sont « basiques et moches » ; plus beaux, plus
magiques, une couleur differente a chaque tir, un clic droit mieux anime, des sons ; puis toutes les armes.

**Le principe.** Le serveur dit ce qui s'est passe (`fx/WeaponFx`, un paquet), le client le dessine
(`client/ArcFx`, `client/FxPen`). Plus de poussiere ni d'eclair blanc du jeu. Les dessins sortent de
`tools/weapon_fx.py`, les sons de `tools/weapon_sounds.py` : rien ne vient d'ailleurs.

| Arme | Ce qu'on voit | Ce qu'on entend |
|---|---|---|
| Sceptre, tir | un cristal dans son sceau, rubans en helice ; sept couleurs, le huitieme arc-en-ciel | une detonation seche ; le huitieme, plus lourde |
| Sceptre, clic droit | un sceau au sol, un cristal par couleur, un rideau d'aurore qui balaie le cercle | une aspiration, puis un souffle grave |
| Epee | un croissant de la couleur suivante a chaque coup ; une forme par effet (flammes, ondes, soleil, serpents, cristaux) ; la foudre arc-en-ciel | l'air fendu, l'acier, le tonnerre |
| Glaive | un croissant plus large et plus rouge a chaque cran de Rage ; trois lames pour la Curee ; un sillage pour la Ruee | plus grave et plus lourd |
| Arc | un cercle par cran devant l'archer ; une trainee en helice ; un eclatement en cristaux | la tension, la corde, l'explosion |

**Des bruits d'arme, pas de musique.** La premiere version jouait une gamme : « il s'agit d'une arme, pas d'un
instrument ». Tout est refait en bruit filtre (claquement, decharge, choc grave), a hauteur tiree au sort a
six pour cent pres. Jamais de note tenue.

**Le geste du sceptre** (`client/ScepterGesture`, `mixin/HumanoidModelMixin`). Il restait statique : chaque tir
l'usait, et le jeu le « ressortait de la poche » par-dessus son balancement (`shouldCauseReequipAnimation`,
corrige sur les quatre armes). Il se cabre, fouette vers l'avant et revient ; pour l'onde, il se leve puis
s'abat. Un tir repart de la pose du precedent ; les autres joueurs voient le bras bouger.

**L'ordre du dessin.** Trois passes apres les particules : cristaux pleins, traits, lumiere. Dessines avant
l'eau, les effets y percaient des trous sombres. Pres de l'oeil, tout s'efface (`FxPen.clear`).

**L'arc bande** ne montre a l'archer qu'un cercle fin, vide au milieu, et un cristal par cran : les cinq
sceaux empiles cachaient la cible. Les autres joueurs les voient toujours.

**Rien ne change aux degats, aux soins ni aux delais.**

## 121. La lanterne *(24 dec. 2026)*

« Coupee a la moitie, avec du vide au milieu. » L'image de la lanterne du jeu empile trois images d'animation
de 16 x 16 ; l'ancien outil les prenait pour un corps, une chaine et un dessus, et chaque face etait lue trois
fois trop bas. `tools/lantern_model.py` ecrit maintenant son propre modele : socle et toit d'acier cercles
d'or, quatre montants, un cristal arc-en-ciel en pleine lumiere, une vraie chaine.

## 122. L'arc, refait *(24 dec. 2026)*

« Petit, et beaucoup moins bien fait que les autres. » `tools/bow_model.py` : deux lames d'emeraude taillee
(l'epee), or ouvrage (le glaive), gemmes (le sceptre). 48 pixels au lieu de 32, affiche une fois et demie plus
grand vu de dehors. Bande, il plie, et ses cinq gemmes s'allument une a une, chacune de la couleur de son cran.

Banc du 24 dec. : 84 OK, 1 KO connu (bestiaire de l'Eclipse, mods absents du serveur d'essai).

## 123. Les ailes : du volume, une vie, un +20 a chacune *(24 dec. 2026)*

**Les regles du joueur.** Rien au-dessus de la tete. Rien d'etire aux bouts, pas de filaments. La peinture reste. Et :
**« ne jamais animer un etre vivant, que ce soit un insecte ou quoi que ce soit d'autre »**. Un effet part de la MATIERE de
l'objet : verre, plume, metal, givre, lumiere.

| Ailes | Le +20 |
|---|---|
| Braise | un front de feu descend l'aile, une plume ardente s'envole et se consume |
| Prismatiques | une lumiere blanche remonte chaque cristal et ressort en couleurs |
| Obscures | la lumiere tombe en spirale vers les griffes, une lueur bat le long des os |
| Givre | une fleur de givre pousse sur chaque plume, puis se brise |
| Souverain Astral | de petits astres suivent le bord des plumes |
| Aurore | trois voiles ondulent, accroches au bord |
| Rubis | a chaque battement, des eclats partent des pointes et reviennent |
| Tempete | des nuees sous les plumes, la foudre d'un bord a l'autre |
| Pierres precieuses | chaque pierre souleve une petite pierre taillee |
| Emeraude | une vague de floraison, puis des feuilles tombent |
| Papillon | un VITRAIL : la peinture s'allume carreau apres carreau, puis les perles du bord noir |

**Jamais dans la tete.** Le volume ajoute ramenait le haut des ailes vers l'avant : le crane passait au travers. La racine,
elle, n'avait pas bouge. `WingsLayer.Shape.clear` repousse derriere la tete, le cou et le dos tout point qui y entrerait, debout
ou accroupi. Vues de controle : `ailes:profil/<apparence>`, `ailes:accroupi/<apparence>`.

## 124. La Foret d'Arcencium *(24 dec. 2026)*

Un biome a nous : quatre arbres, des geants, des nappes de fleurs, des lianes de lumiere. Une tous les deux mille blocs environ,
seulement dans les terres pas encore explorees.

## 125. Haven : conduire, glisser, tirer *(24 dec. 2026)*

- **Conduite.** De l'inertie, un turbo (+35 %) qui s'epuise, une glisse qui le recharge, un moteur qu'on entend, le vent. Un
  bandeau : vitesse, turbo, etat ; les touches ne se disent que dix secondes.
- **JET-Board.** Meme turbo, des figures en l'air, des etincelles sur les rails.
- **Vitres.** Meublee dans l'atelier, dont l'horloge est en avance, une fenetre portait une date a venir : ouverte, elle se
  dessinait fermee. Une date a venir vaut maintenant « arrive ».
- **Morph Gun** (`GunFx`, `tools/gun_sounds.py`). Les douze armes empruntaient l'enclume, la note de bloc, le feu d'artifice.
  Chacune a sa detonation, composee ici ; un eclair au canon, une gerbe a l'impact, une explosion a la couleur de sa famille.
  Degats et cadences inchanges.

## 126. Guider celui qui ne sait rien *(24 dec. 2026)*

« Il faut partir du principe qu'un utilisateur ne connait rien. » Trois niveaux, jamais deux fois la meme chose :

1. **L'objectif** (`guide/Objectives`, `client/guide/ObjectiveHud`) : UN seul, a gauche, avec comment faire, la distance et une
   fleche. Le comment se replie apres treize secondes.
2. **La fiche** (`GuideCards`) : a la premiere rencontre d'un objet, d'un bloc, d'une meteo. Une fois pour toutes.
3. **Le Guide** (F6, `GuideScreen`) : toutes les fiches, par chapitre ; un point bleu pour ce qui n'est pas lu.

Chaque objet dit a quoi il sert dans son infobulle (`use.emeraldweapons.*`). Les coordonnees et les commandes ont quitte le
chat. La premiere Forge demandait une Pierre de Forge sans en donner : elle en offre six.

## 127. Le Defi, revu *(24 dec. 2026)*

**On garde tout, enfin.** C'etait decide depuis le §66, et faux en jeu : le kit de depart vidait l'inventaire a chaque depart, et
a chaque reconnexion avant la fin du siege. Il n'est donne qu'une fois par joueur et par monde ; ensuite on complete seulement
ce qui manque (arme, pioche, nourriture, torches).

**Une terre neuve a chaque tentative** (`WorldSetup.newLand`). L'overworld ne se regenere pas pendant que le serveur tourne : on
part au village le plus proche d'un point a six mille blocs ou plus, different chaque fois. Cinq secondes de preparation, pendant
le retour a Haven.

**Des paliers.** Chaque victoire monte le Defi suivant d'un palier, cinq au plus : par palier, +15 % de vie et +8 % de degats aux
monstres, trois Eclats du Destin de plus. Le palier 1 est l'ancien Defi. En Monde ouvert, le tour de piste joue ce role.

**Un bilan** (`GameReport`) : sanctuaires, monstres, morts, temps et record, recompense, et ce qui change la fois suivante.

## 128. Le Medaillon du Pari *(24 dec. 2026)*

Miser des matieres pour changer l'apparence de ses ailes (+15 ou plus). Un point, un pour cent :

| Matiere | Points |
|---|---|
| Plume d'apparence | 30 |
| Lingot de netherite | 8 |
| Eclat du Destin | 5 |
| Lingot d'Arcencium | 4 |
| Debris de netherite | 2 |
| Diamant, Plume d'Arcencium | 1 |

Au hasard parmi celles qu'on n'a pas : 75 % au plus. En viser une : moitie des points, 50 % au plus. Un pari perdu prend la mise
et ajoute le quart de sa chance au suivant (40 au plus), jusqu'au premier gagne. Seul le necessaire est pris ; revenir a une
apparence gagnee est gratuit. Le tirage est au serveur (`WingWagerMenu`) et s'ecrit des la mise : quitter ne le rejoue pas.
Fabrication : une Plume d'Arcencium, quatre lingots d'Arcencium, quatre lingots d'or. Il ne s'use pas.

## 129. Haven : les quetes au choix, le portail pour but *(24 dec. 2026)*

« Il faudrait les debloquer directement, mais les montrer seulement comme quete secondaire quand on est dans le Haven. Et la
quete principale, ca serait d'aller justement dans la region en prenant le portail. Comme ca, les joueurs choisissent. »
Remplace, pour l'ouverture, le §79.7 (heros a la deuxieme arrivee) et le §86 (quetes apres les rues reprises, l'une apres l'autre).

**Deux barres en haut de l'ecran**, en ville seulement. La premiere est l'objectif PRINCIPAL : l'appartement la premiere fois,
puis partir par le portail (QG, borne, attente). La deuxieme commence par « Au choix » : le heros le plus proche qui a une
quete, l'arme du ratelier, les rues a reprendre, ou la quete en cours. Avant, une quete chassait l'objectif de l'ecran.

**Tout est ouvert des la premiere arrivee**, dans l'ordre qu'on veut : heros et bateau presents, ratelier ouvert. Il ne manque
que l'outil, et la carte dit ou le prendre : le Morph Gun pour le combat, le tir et les mouettes ; le JET-Board pour la course.
Cinq quetes se font les mains vides. Seule exception, « Reprendre les rues » : c'est l'evenement du premier retour.

**L'agenda : une page par heros**, ou il est, ses quetes, et un bouton [Y aller] -- la deuxieme barre donne la distance, une
colonne de lumiere marque la place (`HavenGuide`). Rien ne disait ou etaient les six heros dans une ville de 1 200 blocs.

Trouve en relisant les dix-neuf quetes :
- « Nettoyer le marche » ne pouvait plus finir si un monstre mourait sans tueur (noye, brule) : il est remplace ;
- les rues reprises rendaient la paix en pleine quete de combat, qui restait sans un monstre : la paix attend la fin de la quete ;
- les quetes de conduite ne disaient pas qu'il faut une voiture, ni comment on y monte ; textes refaits ;
- la meme arme s'appelait « Scatter Gun » au ratelier et « Pulverisator » dans les quetes : Pulverisator partout.

**Les animaux** : mouettes, poissons, phoques, crabes et dangers du large sont a leur place (banc `faune`). Chats et chiens
n'etaient qu'aux trois bras : trois lieux de plus sur l'arc, dont des chats au-dessus du bateau du Pecheur. Dix-neuf en tout.

### Retouches apres photos (24 dec., apres-midi)

- **Barres du haut** : quarante caracteres au plus, direction en un mot (« est ») ; la barre d'une quete ne montre
  que son objectif. Les longues passaient sous la minicarte.
- **Carte d'un heros** : « arme requise » sur la ligne, et l'endroit ou la prendre dit une seule fois dessous.
- **180 orbes**, pas 150 : le Guide et le Carnet disaient l'ancien chiffre.
- **Lueur des tirs** (`tools/weapon_fx.py`, dessin GLOW) : bord ondule et grains epars. En seize paliers et bien
  ronde, elle montrait des anneaux nets, parce que le shader jette tout ce qui est sous un dixieme d'opacite.
- **Dards des explosions** : `FxPen.dart`, fins aux deux bouts ; un trait simple finissait coupe a plat.

## 130. Haven : les matieres redessinees au pixel *(24 dec. 2026)*

« On avait fait des textures et des materiaux uniquement pour le Haven, bases sur le vrai jeu. Je trouve qu'ils sont mal
faits. » Et : « n'oublie pas de garder le theme Minecraft. » Ils etaient les images de Jak 3 reduites a 16 pixels par
moyenne : briques, soudures, capiton et tissage y fondaient en taches.

`tools/haven_textures.py` les redessine en 32 x 32, trait par trait : six tons par matiere, releves sur la texture du jeu
(`tools/refs/haven_tones.json`), aretes nettes, lumiere d'en haut a gauche. Vingt-deux matieres du bar, leurs variantes tirees
au hasard sur les grandes surfaces, seize pieces de mobilier (borne, ratelier, coffre d'amenagement, cadre des fenetres) ;
la porte precurseur des tours est ramenee a une grille de pixels.

Lecons : un miroir pose en mur entier fait des rayures de rideau, le chrome est donc une tole brossee ; un marquage ne va que
sur les flancs d'une caisse ; le toit reste sans arete, il doit s'effacer.

## 131. Les contrats, facultatifs *(24 dec. 2026)*

« L'idee des contrats est plutot sympa, oui. » Entre deux sanctuaires, la partie n'offrait que la route et la mine. Un
CONTRAT est un petit objectif en plus, commun a l'equipe, jamais obligatoire : rien a accepter, rien a perdre.

| Contrat | Ce qu'on fait | Au depart, chacun recoit |
|---|---|---|
| chasse | 12 monstres vaincus | 2 Pierres de forge |
| loin | 6 monstres, a dix blocs ou plus | 2 Eclats du Destin |
| serie | 12 monstres sans mourir (une mort remet le compte a zero) | 3 Plumes d'Arcencium |
| filon | 5 minerais d'Arcencium | 4 lingots |
| eclaireur | atteindre un point a 220-300 blocs, vers le prochain sanctuaire | 2 Eclats du Destin |
| forge | une amelioration reussie | 3 Pierres de forge |

Le nombre demande et la recompense montent avec les ancres tenues. Le premier vient a cinq minutes, puis deux minutes et
demie de repos entre deux ; un contrat ignore laisse sa place au bout d'un quart d'heure. Jamais deux fois le meme de
suite, jamais pendant un siege ni une fois le boss leve, et la Forge seulement si quelqu'un porte une Pierre.

A l'ecran : une ligne VIOLETTE sous l'objectif dore, plus discrete, la recompense dessinee a droite. L'explication s'ouvre
treize secondes, jamais en meme temps que celle de l'objectif. Une fiche du Guide dit une seule fois ce que c'est ; le bilan
de fin compte les contrats remplis. Essai : `/arcencium contrat`. Code : `game/Contracts`, `guide/ContractPayload`.

**Les corbeaux de la Battue restent.** La regle, precisee par le joueur : nous ne CREONS aucun etre vivant ; ceux des
autres mods, comme ces corbeaux du Twilight Forest, sont permis.

**Plantage corrige le jour meme.** Sans contrat en cours -- les cinq premieres minutes, puis entre deux contrats --,
`List.of(...).contains(null)` levait une exception : le premier monstre tue fermait le jeu. Le banc n'essayait qu'avec un
contrat actif ; il essaie desormais aussi sans. Trouve par une prise de photos, installe au profil avec l'accord du joueur.

## 132. L'inventaire relu comme un nouveau venu *(24 dec. 2026)*

« Regarde si c'est bien, si c'est suffisamment intuitif, s'il y a les commandes et les explications de facon non
intrusive. » Juge sur photos, comme si on l'ouvrait pour la premiere fois :

| Ce qui genait | Ce qui change |
|---|---|
| la colonne de gauche n'avait pas de nom | elle s'appelle « Artefacts » |
| les artefacts portes etaient perdus parmi 80 cases vides | ce qu'on porte est en tete, puis une case libre de chaque sorte, puis le reste |
| les gestes n'etaient ecrits nulle part, et l'aide du sac disparaissait avec deux sacs | un bouton « ? » les dit tous ; un clic ouvre la page du Guide |
| on ne savait pas ce que ferait un clic | au survol, une ligne sous les panneaux : la touche, puis ce qu'elle fait a CET objet |
| « sac plein » s'affichait derriere l'ecran | le message prend la place de la ligne d'aide |
| ranger tout le sac un clic a la fois | une fleche a cote du tri range tout, sauf la barre d'action |
| on ne savait pas s'il restait de la place | « 25/120 cases », orange a 90 %, rouge plein |

La ligne ne vient qu'apres un quart de seconde, se tait sur une case vide, et dit les VRAIES touches du joueur. L'ordre des
cases d'artefacts ne bouge pas tant que l'ecran est ouvert. Memes aides a la Forge, a l'Autel et a l'Etabli. Deux pages au
Guide : « L'inventaire » et « Ranger d'un clic ». Banc `ecran` : 56 OK. Code : `client/InventoryHints`, `menu/curio/CurioPanel`.

## 133. L'arene du boss : quatre lieux, quatre ciels *(24 dec. 2026)*

« Il faudrait que selon les boss, il y ait une ambiance differente dans l'arene. Qu'on sente le danger, qu'il y ait la lave,
qu'il y ait plein de choses, des effets speciaux. » Et, sur le Faisceau (§93) : « c'est vraiment moche et basique et enfantin
et pas du tout professionnel [...] il faut que ca soit beau avec un effet dramatique et un effet waouh. »

Les deux demandes n'en font qu'une : LE SIGNE QUI MONTRE LE BOSS EST CE QU'IL FAIT AU CIEL. Le Faisceau est supprime.

| Boss | Dans le ciel, de jour comme de nuit | L'arene | Ce qui attaque |
|---|---|---|---|
| Ignis | une eruption : une colonne de cendre et de feu de 300 blocs, des eclairs, des bombes | basalte, coulees de magma, sept chutes de lave | des bombes de lave ; les fosses jaillissent |
| Gardien de l'Ender | un trou noir a 186 blocs de haut, le ciel eteint autour, des blocs aspires | pierre de l'End, amethyste, obsidienne pleureuse | de petits trous noirs tirent, puis eclatent |
| Monstruosite de Netherite | une forge dans un orage, tenu au sol par quatre chaines | ardoise, magma | des fissures de feu bleu a chaque coup de marteau |
| Vestige Ancien | un cyclone de sable de 330 blocs | le desert de Spargus : gres, terre cuite | des tourbillons qui jettent en l'air |

### A. Le combat

Meme plan pour les quatre (l'arene de Spargus, §92) ; la matiere, la lumiere, l'air, les sons et les dangers changent.
Trois regles pour les dangers (`game/ArenaHazards`) : tout S'ANNONCE au sol, une seconde et demie a quatre secondes avant ;
un coup prend 7 a 16 % de la vie maximale et ne tue JAMAIS a lui seul ; le boss et ses gardes n'en souffrent pas. Un repit
de trois secondes et demie en entrant. Aux deux tiers puis au dernier tiers de la vie du boss, le lieu s'emballe : une phrase,
une secousse, des coups plus rapproches. La meteo se tait tant qu'on se bat : deux ciels a la fois ne se lisent pas.

L'entree en scene : une onde de la couleur du boss, son cri, puis une carte (deux bandes noires, son nom, son surnom, deux
traits et son signe) pendant cinq secondes, une seule fois. Les barres de vie et d'objets restent par-dessus. Le panneau
des objectifs porte le meme signe -- flamme, trou noir, marteau, cyclone -- devant la direction et la distance.

La chute (`client/arena/Blast`, huit secondes et demie). Le boss tombe : un coup de tonnerre, le silence ; son ciel se crispe
un peu plus d'une seconde, puis ECLATE. Une onde part du coeur et chasse la fumee, l'orage ou le sable, une bande de lumiere
court dedans avec elle ; un anneau de vapeur file a l'horizontale jusqu'au-dessus du village ; le vrai jour revient dans
l'arene en trois secondes. Les chaines de la forge s'abattent autour des rochers et se consument maillon par maillon. Le trou
noir, lui, se referme cinq secondes avant d'eclater. La premiere version s'eteignait en fondu : la plus belle seconde du
combat passait inapercue.

LA FETE VIENT APRES (`Finale.cheer`). Le titre « VICTOIRE », la fanfare et trois fusees tombaient a l'instant de la mort, au
nez du joueur, par-dessus ce ciel. Ils attendent maintenant une seconde et demie apres l'eclat, et les feux partent du bord
du sable, en quatre salves aux couleurs du boss, pour s'ouvrir au-dessus des gradins.

### B. Un moteur d'images a nous

`client/arena` : `Canvas` (la toile), `Stage` (OpenGL et ses programmes, `assets/.../shaders/arena`), une classe par ciel,
`Strikes` pour les dangers. Il dessine a l'etape AFTER_LEVEL, APRES le shader, en lisant la profondeur du monde et celle de
Distant Horizons : meme image avec et sans shader, de jour comme de nuit, a neuf cents blocs comme au pied. Raison : sous
Iris, tout ce qui brille passe par le programme des « yeux », qui est toujours additif ; rien de sombre ni de plein ne
pouvait s'y dessiner, d'ou des effets pales de jour. Les nuees sont calculees une fois pour toutes (`tools/ArenaClouds.java` :
de la lumiere qui traverse une vraie bouffee en volume), jamais en jeu. Cout mesure en 2560 x 1440 : 0,1 a 2 ms de calcul et
0,3 a 1,6 ms de carte graphique par image.

Sans shader, les nuages plats passaient devant le ciel du boss. Ils s'effacent tant qu'il est la et reviennent dans l'eclat de
sa chute : ceux du jeu par `LevelRendererMixin`, ceux de Distant Horizons par sa valeur d'emprunt (`ArenaFar.clouds`), qui ne
touche pas aux reglages du joueur. Avec un shader, c'est lui qui peint les nuages, et ils restent derriere.

### C. Le banc d'images

`tools/arena_bench.sh` rejoue le moteur dans une fenetre cachee, sur de vraies images du jeu et leur profondeur
(`EMERALDWEAPONS_ARENE_RELEVE=1` pour les relever), en dix secondes au lieu de cinq minutes de jeu :
`bash tools/arena_bench.sh sortie.png 3 860 "f_sol_j@eruption+bombe~0.3"`. Le dernier nombre
est la chute : `"f_loin_j@forge@60@1@0.9@0.22"` (heure, naissance, colere, chute). Prises du vrai jeu : vues `arene:boss`,
`arene:danger`, `arene:carte`, `arene:vrai` (un joueur en survie, les coups comptes) et `arene:fin` ou `arene:finsol` (la
chute, du dehors ou du sable, en dernier). `arene:village_vide/orage` : le ciel d'un autre boss, sous une meteo du mode.

### D. Lecons

- Le boss doit se detacher de son arene, a trente blocs comme a dix. Le Vestige Ancien, un squelette couleur de sable, se perdait
  dans un air de sable : l'air est clair jusqu'a lui, le sable file au ras du sol et ferme le fond. Les ombres du jeu sont
  bleues ; sous un air orange elles viraient a l'olive, d'ou une teinte a part pour elles (`Mood.shade`).
- Les photos se prennent en spectateur : sans joueur a combattre, la meteo reste. En combat elle s'arrete (banc `partie`).
- Une lumiere ajoutee a de la lave deja claire la fait virer au vert si chaque couleur est coupee a part : on ajoute en gardant
  la teinte, et ce qui brille deja n'en prend pas.
- Au coeur d'une explosion, l'image entiere etait blanche un tiers de seconde. L'oeil se ferme maintenant a mesure que la
  lumiere remplit la vue : ebloui, jamais aveugle.
- Un anneau de lumiere egal tout autour du trou noir se lisait comme un cercle trace au compas : c'est un croissant, vif du
  cote ou le disque vient vers nous, eteint de l'autre.
- La fumee noire et pleine cachait le combat : elle est brune, transparente, et partie en une seconde et demie.
- Une lueur additive ne se voit pas de jour. Ce qui se voit de loin et de jour est PLEIN et plus SOMBRE que le ciel.
- Les lianes de la jungle restaient suspendues au-dessus de l'arene : la hauteur du sol les ignore. On nettoie jusqu'a la
  plus haute chose posee (`WORLD_SURFACE`).

## 134. Les meteos : neuf ciels, et de petites failles *(24 dec. 2026)*

« Une meilleure ambiance specifique a chacune des meteos [...] Je veux des beaux effets, un effet wow ou un effet impressionnant,
terrifiant, dramatique, ca dependra des meteos et de ce qu'elles sont censees amener avec elles. » Et : « il y avait l'histoire des
failles [...] des petites failles qui apparaissaient en bas, qu'on pouvait prendre, qui pouvaient nous amener dans des endroits
utiles, ou nous teleporter dans des endroits dangereux [...] j'en ai pas vu beaucoup [...] et que certaines nous fassent
apparaitre en haut, puis on retombe [...] certaines seulement. »

### A. Les petites failles de la Dechirure (`weather/Rifts`, `mine/RiftRooms`, `client/meteo/Gates`)

Il y en avait trois au plus, au hasard jusqu'a trente-cinq blocs, larges de soixante centimetres, et toutes menaient au meme genre
d'endroit. Il y en a desormais jusqu'a CINQ autour de chaque joueur, la premiere devant ses yeux, de trois sortes :

| Couleur | Ou elle mene | Ce qu'on y trouve |
|---|---|---|
| Verte | un lieu utile : devant un sanctuaire a prendre, au village, ou une geode | du chemin gagne, ou un coffre |
| Rouge | un lieu dangereux : un repaire garde, ou la cour d'un sanctuaire avec sa garnison | un combat, et le meilleur coffre |
| Bleue | le ciel : 62 blocs au-dessus du sol, lance 27 blocs plus haut | on redescend doucement, des eclats a cueillir en vol |

ON VOIT AU TRAVERS, et c'est le vrai lieu : il est choisi, charge ou creuse pendant que l'air se fend, puis photographie en blocs
(`RiftSight`) avant que le trou s'ouvre. On arrive exactement la ou l'on regardait. Une FAILLE DE RETOUR s'ouvre toujours a
l'arrivee et ramene d'ou l'on vient ; celle d'un endroit dangereux attend que ses gardes soient morts, ou vingt-cinq secondes.
Une seule ligne d'aide, la premiere fois qu'on approche d'une couleur.

### B. Neuf ciels

| Meteo | Dans le ciel et sur le pays | Ce qu'on doit ressentir |
|---|---|---|
| Orage | une supercellule : un tambour de nuage qui tourne, un ventre vert, un mur de grele a l'horizon | on est petit |
| Nuit d'Arcencium | la voie lactee, et tout autour cinq orages hauts comme des montagnes, eclaires de l'interieur par leur couleur | emerveillement, puis menace |
| Pluie de Meteores | la lune carree s'est ouverte : lave dans ses failles, blocs qui s'en detachent, trainees qui tombent sur la campagne | la fin du monde |
| Dechirure | le ciel fendu comme une vitre, des eclats qui bougent, une lumiere violette derriere | le monde lache |
| Eclipse | la lune se pose devant le soleil ; couronne de sang, horizon rouge tout autour, brume noire aux chevilles | la peur |
| Aurore | des rideaux de lumiere dans tout le ciel ; toutes les quarante secondes une vague y court et la neige en prend la couleur | le froid, la paix |
| Battue | l'aube : un ciel pommele qui prend feu, des rayons, de la brume dans les creux | un depart de chasse |
| Heure Doree | un grand soleil bas, des montagnes de nuages bordees d'or, la lumiere qui tombe entre elles | on souffle |
| Embellie | la tempete s'eloigne : mur d'ardoise au sommet blanc, et devant lui le vrai double arc-en-ciel | on a survecu |

Le paysage suit : la couleur de l'air au loin, la brume dans les creux, la lumiere qui eclaire les faces tournees vers elle, le
contraste. JAMAIS UN BROUILLARD QUI CACHE LA VUE : c'est ce qui avait condamne la Brume. Sous un toit, ce qui est pres garde ses
couleurs ; sous terre, plus rien n'est peint.

Les eclairs lointains et les grosses chutes S'ENTENDENT, d'autant plus tard qu'ils sont loin (340 blocs par seconde), du bon cote.

LA TERRE QUI SE FEND, sous la Pluie de Meteores (`client/meteo/Clefts`, `shaders/arena/cleft.fsh`). Le trou existait et creusait
vraiment le sol, mais la fente qui l'annonce n'avait JAMAIS ete vue (voir les lecons) ; et c'etait un ruban plat pose sur l'herbe.
Elle est desormais peinte SUR LE RELIEF : chaque point du decor regarde a combien il est de la fente, et se peint lui-meme, au
seizieme de bloc. Elle suit donc les marches, descend le long des blocs, et reste au fond du trou.

| Quand | Ce qu'on voit |
|---|---|
| 0 a 0,6 s | elle court dans le sol, du milieu vers les bouts, la terre se craquelle en plaques tout autour |
| 0,6 a 1,5 s | la roche en fusion monte dedans, des cailloux sautillent au bord : IL FAUT PARTIR |
| 1,5 a 2,7 s | le sol cede du milieu vers les bouts : blocs projetes, poussiere, eclat, grondement |
| ensuite | le fond du trou garde ses braises, qui s'eteignent ; celles d'une grande fissure durent jusqu'a ce qu'elle disparaisse |

LA FOUDRE A DIX PAS (`client/meteo/Thunder`), l'Orage et les eclairs de couleur de la Nuit. C'etait la geometrie du jeu, quatre boites
emboitees : de loin un eclair, a cinq pas une colonne plate de deux blocs de large. Le coup est maintenant un trait casse et ramifie qui
bat deux ou trois fois, et surtout il FAIT quelque chose : le pays s'allume de sa couleur, l'electricite s'echappe au ras du sol, des
etincelles giclent et rebondissent, la terre mouillee fume et garde un instant la brulure. L'onde de l'eclair jaune se voit : un
muret d'electricite qui s'elargit en epousant le relief, exactement la ou le serveur frappe, et s'arrete au bord des falaises. Et l'Orage s'annonce sans cercle trace : pendant deux secondes et
demie des aigrettes se dressent dans l'herbe, partout ou le coup va blesser et nulle part ailleurs, de plus en plus nombreuses.
Les arcs qui courent au sol et autour de qui porte la Surcharge passent par le meme trait. L'ancien dessin reste en secours.

### C. Comment

Le moteur de l'arene (§133), une scene par meteo dans `client/meteo` et un programme par ciel (`shaders/arena/<nom>.fsh`), dessines
a l'etape AFTER_LEVEL par `client/WeatherSky`. Chaque ciel est compile a l'annonce de sa meteo, jamais au moment ou il se leve.
Si une carte graphique en refuse un, les anciens effets (`SkyScenes`, `AuroraRenderer`) reprennent la main, pour lui seul. Les
nuages plats du jeu et de Distant Horizons s'effacent le temps d'un ciel peint. Pendant le combat du boss, c'est le ciel du boss.

Les nuages sont des VOLUMES que le regard traverse (`cloud`, `climb` dans `sky.glsl`), a moitie resolution, puis lisses ; ce qui
doit etre net (soleil, lune, etoiles, fissures) est dessine ensuite en pleine resolution. Cout mesure en 2560 x 1440 : 0,6 a 1,6 ms
de carte graphique par image, 1,5 a 2,9 ms pour l'Aurore, l'Embellie et l'Heure Doree ; une fente au sol, un quart de milliseconde.
Une eclaircie reste toujours au-dessus du joueur dans les ciels a nuages : ils font un paysage, jamais un couvercle.

LA METEO NE SORT PAS DU MONDE. Le serveur ne la disait qu'aux joueurs du monde : passe a Haven ou dans le Nether pendant une
tempete, on l'emportait avec soi -- voile, bruits, noir de l'Eclipse -- et plus rien ne l'arretait. Elle est desormais dite a tous,
et chacun ne la voit que dans le monde (`WeatherClient.current`) ; ce qui se CALCULE (les chances de la forge pendant l'Heure
Doree) demande la meteo du monde (`WeatherClient.ofWorld`).

LE SOLEIL PEINT EST A LA PLACE DU VRAI. Le shader du joueur incline sa course de quarante degres (`client/SunPath` le lit dans
Iris) : les ombres du sol et le soleil peint tombent d'accord.

Ce qui vole pres de l'oeil (`arena/Drift` : grains d'or, givre, cendre de sang, braises, poussiere) est dessine par le meme moteur,
par-dessus le ciel.

CE QUI TOMBE S'ARRETE AUX TOITS. Dessine apres le jeu, le ciel peint ne sait rien des maisons : sa pluie tombait dans la cabane, et sa
cendre volait dans la mine. `WeatherSky` releve autour de l'oeil, sur soixante-quatre blocs de cote, la hauteur du premier bloc sous
le ciel (`arena/Roof`, quatre rangs par tique) ; la pluie (`rain.fsh`) et ce qui vole s'y arretent, goutte par goutte. Sous la terre,
les bruits du dehors s'etouffent, et les rails d'une mine ne gresillent plus.

### D. Verifier

`bash tools/arena_bench.sh sortie.png 2 1280 "m_orag@orage@30@1@0@0"` : releve, ciel, heure, naissance, colere, chute. Ciels :
`orage nuit meteores dechirure eclipse aurore battue doree embellie`. Dans le jeu : `nom@meteo:orage`, avec les suffixes `_ciel`,
`_2`, `_sol`, `_abri` (dans une cabane), `_grotte` (sous terre), `_eau` ; `nom@meteo:meteores_fissure`, `_cede`, `_gouffre` (la fente
s'ouvre d'elle-meme sur le sol le plus plat des environs) ; `nom@meteo:orage_charge`, `orage_eclair`, `nuit_eclair`, `nuit_onde` (la
foudre a dix pas) ; et `nom@faille:geode_6_-2/repaire_11_3/ciel_16_-5`. UNE VUE A SUFFIXE NE LANCE PAS SA METEO : elle
photographie celle qui est en cours. Mettre d'abord la vue nue (`a@meteo:orage;b@meteo:orage_eclair`), sinon la foudre tombe d'un ciel
bleu. Au banc, la fente :
`FENTE=largeur:distance:graine:hauteur bash tools/arena_bench.sh sortie.png 1 1600 "f_d30_n@meteores+fente~26@100@1@0@0"`, le nombre
apres `~` etant son age en tiques ; la foudre, `FOUDRE=distance:couleur:graine:hauteur` avec `orage+foudre~3` ou `orage+charge~40`.

Les bancs du serveur, eux, veulent chacun leurs mods (`tools/dev_mods.py --server ...`, puis `--server --clean`) : `ecran` et `armes`,
`sophisticatedbackpacks curios` seuls ; `quetes`, `alexsmobs` (les mouettes de Haven) ; `faune`, `alexsmobs aquaculture
livingthings` ; `haven`, `parcours` et `vehicules`, aucun en particulier ; `partie`, toutes les creatures :
`aquaculture creeperoverhaul cataclysm lionfishapi mutantmonsters undergarden alexsmobs born_in_chaos_v1 deeperdarker
endermanoverhaul eternal_starlight evilcraft graveyard irons_spellbooks livingthings sophisticatedbackpacks twilightforest
variantsandventures curios` (Cataclysm a besoin de `lionfishapi` sans le declarer : sans lui, le serveur ne demarre pas).

### E. Lecons

- Une particule du jeu a demi transparente ecrit sa profondeur : le ciel peint la contourne et laisse autour d'elle un rond de
  l'ANCIEN ciel. Les grains de lumiere passent donc par le moteur ; feuilles, plumes et eclats de terre, pleins, disparaissent en
  taille et non en transparence.
- Un lissage qui ne lit que quatre points sur seize laisse la trame du tirage au sort : une grille fine sur tout le ciel, invisible
  sur une image reduite. Juger un ciel en pleine resolution, et en JPEG : reduite a une palette, une image invente des paliers.
- `fwidth` se calcule avant tout `return` et tout `if` : apres, il rend n'importe quoi au bord des feuilles.
- Un nuage dont la hauteur suit simplement l'epaisseur est un CONE. Des flancs raides, une tete ronde, et seul le coeur d'un banc
  monte haut.
- LA CARTE DES HAUTEURS « SANS FEUILLAGE » N'EXISTE QUE CHEZ LE SERVEUR. Demandee au client, elle repond « le fond du monde », sans une
  erreur. La brume des vallees et les impacts lointains, regles au banc d'images, ne se voyaient donc pas en jeu ; ni, depuis le
  premier jour, la fente qui annonce une fissure des Meteores. Chez le client : `WeatherFxClient.ground`, et rien d'autre.
- Un banc d'images qui choisit lui-meme une valeur (la hauteur du sol) cache que le jeu en donne une autre.
- Le souffle gele du Grand Froid est pour les AUTRES : de ses propres yeux, un flocon a trente centimetres couvre l'ecran.
- Un arc-en-ciel sur un nuage blanc est blanc. Il lui faut son orage sombre derriere : c'est aussi comme cela qu'il existe.
- Un regard qui s'arrete « a peu pres » a la surface d'un nuage laisse, dans ses creux, la trame du tirage au sort : des hachures.
  Quatre pas de plus pour serrer l'endroit exact, et elles disparaissent ; lisser davantage n'aurait rien fait.
- Un effet de sol se peint sur le decor, pas par-dessus : un ruban flotte sur les marches et traverse les herbes.
- Un essai qui fait naitre un monstre NATUREL depend des autres mods : dans la plaine de neige des bancs, Variants & Ventures met une de
  ses creatures a la place de huit zombies sur dix, et rend « rien » a qui l'avait demande. L'essai ne passait que par chance ; il fait
  naitre le sien par EVENT. Trois suppositions fausses avant de faire ecrire a l'essai ce qu'il voyait : commencer par la.
- LE NOIR DE L'ECLIPSE RESTAIT SUR LA METEO SUIVANTE quand la commande les enchaine sans calme : il s'eteignait avec l'intensite,
  commune a toutes les meteos, et la suivante la tenait a 1. Le sol n'avait plus ni couleur ni texture (6 sur 255, contre 44) ; sous
  un pack de shaders cela passait pour une ambiance. Chaque effet a son propre declin (`EclipseClient.ebb`). Et c'est la photo SANS
  shader, mesuree et non regardee, qui l'a montre.
- Un trait casse vu d'en dessous revient sans cesse sur lui-meme : si ses troncons partagent leur bord au coude, il s'y noue en
  papillon. La ou il fait demi-tour, chaque troncon garde le sien (`Lightning.draw`).
