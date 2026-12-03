# Audit de maintenance de Create: Advanced Optimization 1.6

## Périmètre

Le code audité est celui du tag `v1.6` (`0608cee473f9f3fec53f4a5f73cd6c4e8554a0c8`) sur `master`. La branche `levelsfr/v1.6-prep` contient les trois commits de préparation intégrés au commit de release. Son arbre est identique à celui du tag. L'historique local depuis les premières releases montre l'introduction des fast paths de belts en 1.4, des exports JSON et du diagnostic unifié en 1.5, puis du garde d'allocation des Diving Boots et de la dépendance Create exacte en 1.6.

Le workspace avait déjà cinq fichiers modifiés, dont `mod_version=1.7` et le wrapper Gradle 9.9.1. Les builds de cet audit utilisent cet état local. Le diff de ces cinq fichiers a la même empreinte Git avant et après l'audit.

| Composant | Version vérifiée |
| --- | --- |
| Minecraft et mappings | 1.21.1, Parchment 2024.11.17 |
| NeoForge | 21.1.233, seule cible du dépôt |
| JDK et Gradle locaux | Temurin 21.0.13, Gradle 9.9.1 |
| ModDevGradle et MixinExtras | 2.0.141, MixinExtras 0.5.3 fourni par NeoForge |
| Create | 6.0.10, Modrinth `LNytGWDc:UjX6dr61` |
| Bibliothèques embarquées dans Create | Ponder 1.0.82+mc1.21.1, Flywheel 1.0.6, Registrate MC1.21-1.3.0+67 |

Le manifeste du JAR Modrinth et le journal de démarrage donnent le même commit Create `ac0c444d9828da3453ae8cc65338e8de063286fb`. Les comparaisons ont été faites avec la source de ce commit et les sources Minecraft/NeoForge utilisées par ModDevGradle. La compilation explicite de Ponder utilise la version déjà embarquée dans Create. La dépendance est `compileOnly` et ne change aucun minimum à l'installation. [Source de Create au commit vérifié](https://github.com/Creators-of-Create/Create/tree/ac0c444d9828da3453ae8cc65338e8de063286fb) · [Release Create 6.0.10](https://github.com/Creators-of-Create/Create/releases/tag/mc1.21.1-6.0.10)

## Constats et décisions

| Priorité | Zone | Écart vérifié et correction |
| --- | --- | --- |
| Haute | Basin | La clé du cache de résultat omettait l'état du filtre et de la destination des sorties. `BasinRecipe.match` simule les sorties et appelle `rollResults(level.random)`. Un hit sautait ces étapes. Le mixin chronomètre l'appel natif et Create conserve son propre trie de candidats. |
| Haute | Mechanical Crafter | Un hit sautait `GroupedItems.calcStats()`, les règles d'automatisation, `matches` et `assemble`. Les sorties d'une recette d'addon n'ont pas de contrat de pureté. L'évaluation native a été rétablie. Le même réglage historique est lu par les configurations existantes sans activer de mémoïsation. |
| Haute | Spout | Le résultat du lookup assemblé était mis en cache, alors que `SequencedAssemblyRecipe.getRecipes` installe un fournisseur de prochaine sortie. Les clés copiaient les stacks d'item et de fluide, même sur les hits. Le cache ne conserve plus que les candidats des recettes régulières Create avec ingrédients d'item natifs. Il est borné par spout et clé d'item. L'assemblage, les tests fluides, l'ordre entre plusieurs candidats et les capacités restent évalués par les chemins natifs. Le reload invalide le contexte et une connexion joueur ne le vide plus. |
| Moyenne | Deployer | Create retourne immédiatement la pile reçue à capacité exactement nulle. En 1.6, `<= 0` court-circuitait aussi les mains en surpile. Le fast path suit maintenant le test natif. |
| Moyenne | Belts | Le remplacement du lookup d'état est limité aux belts réels et actifs du serveur. `LevelChunk` change l'état de la block entity pour un remplacement compatible et marque l'ancienne entity retirée pour les remplacements incompatibles. La fin de nettoyage des passagers reste évitable sur une map vide. Un inventaire vide évite aussi l'itérateur et les lectures de direction et d'état qui préparaient une boucle vide, après les transferts en attente et les changements de direction. Le diagnostic utilise la vitesse effective et inclut les insertions en file dans le profil de l'inventaire actif. |
| Moyenne | Diving Boots | La branche sans données persistantes conserve son gain d'allocation. Les vérifications `contains/getBoolean` ajoutaient des accès à la map sur les porteurs, et `contains/remove` refaisait un accès sur les marqueurs périmés. Les écritures et les suppressions des tags existants suivent Create. Le tag sentinelle n'est jamais modifié. |
| Moyenne | Profiler | Les durées inclusives de méthodes imbriquées étaient additionnées. Un timestamp partagé pouvait aussi être écrasé par une réentrée ou ignoré lors d'un retour anticipé. Les wrappers ferment les mesures dans `finally`, la pile mesure le temps propre, et seules les mesures des ticks complets du serveur sont agrégées. Les rapports conservent le temps inclusif par méthode, le coût lors des pics et le principal poste instrumenté du tick le plus lent. |
| Moyenne | Rapports et colis | Un export repassait séparément sur toutes les entités pour les chunks et les âges. Un réexport pouvait inclure des nouveaux colis dans une session terminée. Le rapport prend un seul instantané vivant, borne le classement et fige le compteur de joins à la fin de la session. La comparaison saute les exports répétant la même session et normalise le temps propre par tick. Le cooldown d'alerte utilise l'horloge du serveur, commune aux dimensions. |
| Moyenne | Configuration | Les flags des chemins chauds étaient rafraîchis au démarrage et par `/cao reset` seulement. Le chargement, le rechargement et le déchargement de la configuration synchronisent désormais ces flags. La réactivation du monitoring refait un relevé sur le prochain tick serveur. |
| Faible | Reproductibilité | Le pipeline n'avait aucun test JUnit ou GameTest dans les sources de CAO. Le build exécute les tests unitaires. Le serveur GameTest charge des fixtures séparées et utilise un dossier sous `build/`. |

## Revue des mixins et des chemins chauds

| Cible Create ou Minecraft | Injection et conclusion |
| --- | --- |
| `SmartBlockEntityTicker.tick` | Wrapper d'attribution globale. Le dernier paramètre effacé du générique est `BlockEntity`. Le test de démarrage a détecté une erreur de descripteur lors de la première passe, corrigée avant validation. |
| `BeltBlockEntity.tick`, `BeltInventory.tick` | Les injections de gameplay évitent le lookup d'état redondant, le nettoyage vide et la traversée vide. La suite native de la tick d'inventaire après l'itérateur est une seule boucle. La cadence, la mise à jour après inversion et les transferts en attente sont préservés. |
| `BeltFunnelInteractionHandler.checkForFunnels` | Le rejet intervient après le filtre, le suivi de version d'inventaire et le placement de l'item au point de blocage. Le cas non bloquant doit continuer la recherche et le mode `UPTO` garde le chemin natif. L'injection existante par capture locale a été conservée. |
| `FunnelBlockEntity.tick`, `InvManipulationBehaviour.extract` | Chronométrage du tick et de la surcharge à trois arguments. La temporisation redstone, le suivi des capacités et le cache de l'entité qui bloque la sortie appartiennent à Create. |
| `DeployerItemHandler.insertItem`, `DivingBootsItem.affects` | Optimisations d'allocations limitées aux cas équivalents décrits ci-dessus. Le profil inclut les sorties anticipées. |
| `SpoutBlockEntity.onItemReceived/whenItemHeld` | Les quatre points d'appel de `FillingBySpout` sont vérifiés. Les ticks intermédiaires de l'animation reviennent déjà tôt dans Create. Les simulations de capacité, le `FluidStack.copy()` protecteur et `fillItem` restent natifs. |
| `BasinOperatingBlockEntity.getMatchingRecipes`, `RecipeGridHandler.tryToApplyRecipe` | Wrappers diagnostiques. Create 6.0.10 filtre déjà les candidats de Basin via `RecipeTrieFinder` et utilise la recherche de recettes native pour le crafter. |
| `FluidTransportBehaviour.tick`, `PipeConnection.manageSource/manageFlows` | Chronométrage imbriqué. Les phases de changement de pression, la présence du chunk et le cache réseau de Create conditionnent les flux. |
| `PackageEntity.tick` | Chronométrage de l'entité, y compris la physique héritée. La vérification du faux `ItemEntity` par NBT est déjà limitée au premier tick. Le compteur d'alerte dérive des événements NeoForge. Le total vivant dans l'export est recalculé depuis les entités suivies par le monde. |
| `GlobalLogisticsManager.tick`, `ServerChainConveyorHandler.tick`, `RedstoneLinkNetworkHandler.updateNetworkOf` | Wrappers diagnostiques. Les promesses de logistique, la durée de vie des passagers de chaîne et la propagation redstone sont des états mutables. |
| `GlobalRailwayManager.tick`, `Train.earlyTick/tick`, `TrackGraphSync.serverTick`, `TrainMapSync.serverTick` | Mesures de la préparation des trains, du déplacement, de la carte et du graphe. Le gestionnaire conserve l'ordre distinct des trains en attente et en mouvement. La carte saute déjà la préparation de packet sans abonnés. |
| `AbstractContraptionEntity.tick`, `ContraptionHandler.tick` | Séparation du tick des acteurs et du passage de collisions entités. Create 6.0.10 dispose déjà de chemins d'allègement des collisions et de caches géométriques. Les entrées dépendent de la pose, du mouvement et des entités présentes. |
| Accessors `BeltBlockEntity.inventory`, `ChunkMap.getChunks`, `Entity.persistentData` | Lectures ciblées. Les scans n'initialisent pas d'inventaire et ne demandent pas le chargement de chunks. Les accessors de grille et de vitesse brute sont devenus inutiles et ont été retirés. |

## Pistes à mesurer sur un monde représentatif

- **Belts chargés** — `checkForFunnels`, tunnels, traitement et crushers relisent des positions dans les boucles par pile transportée. Mesurer taux de succès, opérations par tick et allocations avant de partager du contexte entre interactions. Des transferts peuvent modifier les états de bloc, les capacités et les piles pendant le même tick.
- **Packages** — mesurer physique, collisions et hooks d'addons avec Spark si le temps propre de `PackageEntity.tick` monte. Les counts de joins peuvent inclure des transferts de dimension. Un âge et une vitesse mesurés à l'instant de l'export ne prouvent pas un blocage durable.
- **Funnels et deployers** — isoler les insertions valides, les rejets exacts et les simulations des handlers. Les filtres et versions d'inventaire natifs sont les limites de sûreté pour éviter de répéter un résultat périmé.
- **Spouts** — comparer le débit et le nombre de candidats sur des recettes régulières, assemblées et personnalisées. Un hit sur plusieurs candidats conserve le tri natif. Le compteur de hits n'est donc pas une mesure directe des recherches évitées.
- **Basins et crafters** — vérifier la part des simulations d'output et des gros grids après le retour à Create. Une optimisation future peut viser le coût de sélection pure des candidats après mesure, en réexécutant les tests et sorties dynamiques.
- **Trains et contraptions** — isoler la recherche du train en collision, la navigation, le mouvement des carriages et le travail de collision par contraption. Le nombre de trains ou de passagers n'établit pas seul la cause. Garder les transitions de chunks, la synchronisation et le trajet natifs dans les comparaisons.
- **Export** — la lecture du monde et l'écriture des trois fichiers restent synchrones sur demande ou en fin de profil. Le nouveau classement réduit le coût de sélection en mémoire. Mesurer séparément l'I/O si un export crée un pic, puis envisager une écriture depuis un instantané détaché si le coût le justifie.

## Reproduction

```powershell
.\gradlew.bat build
.\gradlew.bat runGameTestServer
.\gradlew.bat benchmarkDiagnostics
```

Le benchmark compare le tri complet au classement borné pour 1 000, 10 000 et 100 000 candidats, en conservant 10 ou 50 entrées. Même jeu de données pseudo-aléatoires, 30 échauffements, 21 mesures alternées, médiane du temps et des octets alloués sur le thread Java. La création des candidats et le parcours du monde sont hors mesure.

Pour une comparaison serveur, préparer deux copies identiques d'un monde de test. Fixer la liste des mods, les zones chargées, le trafic, l'état des machines et la fenêtre Spark. Capturer une phase stabilisée avec CAO 1.6 puis le build candidat, davantage de répétitions si les profils divergent. Comparer MSPT et percentiles Spark, allocations par famille, ticks de blocage et débit par entrée/sortie. Les temps cumulés 1.6 et les nouveaux temps propres ont des définitions différentes.

## Résultats de la seconde passe

**Build NeoForge réussi.** Les cinq tests JUnit et les huit GameTests passent. Les GameTests chargent les mixins en environnement serveur et couvrent les évaluations successives Basin et crafter, le remplissage standard et séquencé, le full-hand et la surpile du deployer, les transferts belt en attente, les marqueurs des bottes, le profil des colis et les trois formats d'export.

Le JAR local embarque 26 classes de mixin déclarées, les notices, les langues et les métadonnées de production. Les fixtures GameTest et les bibliothèques de test et de compilation sont exclues du JAR. Les contraintes Minecraft, NeoForge et Create sont celles du tag. Le lancement serveur émet les avertissements de développement observés pour le refmap Ponder, une annotation JetBrains optionnelle et les ambiguïtés de commandes vanilla. Aucun échec de mixin CAO n'apparaît dans le dernier passage.

| Candidats | Conservés | Tri complet | Classement borné |
| ---: | ---: | ---: | ---: |
| 1 000 | 10 | 0,224 ms · 7 424 octets | 0,072 ms · 480 octets |
| 1 000 | 50 | 0,281 ms · 7 744 octets | 0,077 ms · 1 208 octets |
| 10 000 | 10 | 1,574 ms · 92 320 octets | 0,080 ms · 480 octets |
| 10 000 | 50 | 1,870 ms · 92 640 octets | 0,124 ms · 1 208 octets |
| 100 000 | 10 | 28,237 ms · 861 744 octets | 0,982 ms · 480 octets |
| 100 000 | 50 | 27,224 ms · 862 064 octets | 1,151 ms · 1 208 octets |

Les mesures portent sur la sélection des entrées à exporter. Les gains de TPS, le débit des machines et le coût du profiler sur une usine réelle restent à mesurer.

Les changements se trouvent dans `build.gradle`, le descripteur de mixins, `mixin/`, `optimization/`, `diagnostics/`, `command/CAOCommands.java`, `event/ServerEvents.java`, `config/CAOServerConfig.java`, l'entrée du mod et les utilitaires de signature et de classement. Les tests, le benchmark et les fixtures sont dans `src/test/` et `src/gameTest/`. Les deux guides opérationnels `docs/commands.md` et `docs/configuration.md` reflètent le nouveau comportement.

## Vérifications manuelles ciblées

- Belts en charge, inversion de sens, frontières de chunks, funnels latéraux et bloquants en `EXACT` et `UPTO`, écrasement et passage d'entités.
- Spouts avec vraies lignes séquencées, conteneurs ajoutés par des mods, reload de recettes et connexion de joueurs. Basins avec filtres, sorties bloquées, probabilités et chaleur. Crafters avec recettes personnalisées, feux d'artifice et plusieurs grilles identiques.
- Déployeurs en simulation et insertion réelle avec filtres, sorties pleines et tailles de pile modifiées par un mod.
- Colis sur plusieurs dimensions avec unload/reload, chaînes et frogs. Trains avec signaux, gares et abonnés à la carte. Contraptions avec acteurs, entités proches et passage de frontière de chunk.
- Instance multijoueur représentative avec Spark simultané pour confirmer le débit et les causes des pics. Contrôle des messages et actions de fichiers en client intégré lors d'une session manuelle dédiée.
