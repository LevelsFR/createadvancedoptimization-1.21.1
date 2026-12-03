# Préparation QA finale 1.7

**Dernière campagne exécutée : [résultats détaillés du 3 décembre 2026](qa-execution-2026-12-03.md) · [relevé p50/p95/p99 par répétition](qa-execution-2026-12-03.csv).**

## Environnements IntelliJ

Les configurations locales du menu Run sont dans `.run/` : `QA Native`, `QA 1.6`, `QA 1.7`, puis cinq variantes `QA benchmark ...`. Elles démarrent les tâches Gradle ModDev suivantes :

| Profil | Tâche | Mods de comparaison |
| --- | --- | --- |
| QA Native | `runQaNativeServer` / client `runQaNativeClient` | Create 6.0.10, Spark et le mod de fixtures commun; aucun JAR CAO. |
| QA 1.6 | `runQa16Server` / client `runQa16Client` | Même runtime, plus le JAR 1.6 publié. |
| QA 1.7 | `runQa17Server` / client `runQa17Client` | Même runtime, plus le candidat final 1.7. |

Tous utilisent Minecraft 1.21.1, NeoForge 21.1.233, Create `maven.modrinth:LNytGWDc:UjX6dr61` (6.0.10) et le JDK Temurin 21.0.13 du projet. Les clients et serveurs appariés chargent le même `cao_gametest` compilé depuis `src/gameTest`; c’est le harnais de validation, pas le mod CAO. Il est présent des deux côtés pour synchroniser son item de fixture. Spark est le même JAR NeoForge 1.10.124 dans les trois clients et serveurs. Les serveurs QA enregistrent les namespaces `cao_gametest`, `cao_parity` et `cao_performance`, afin que `/test run <nom>` retrouve les GameTests sans démarrer toute la suite automatiquement.

Les fichiers et empreintes d’entrée sont conservés sans rebuild :

| Artefact | Source locale | SHA-256 |
| --- | --- | --- |
| CAO 1.6 publié | `build/validation/published-1.6.jar` | `62ec69f6844f7cf025f8f4295bc4351a232a1a02d381f5e926f2d8c0b95a4571` |
| CAO 1.7 candidat final | `build/validation/validation-e2689014d4/input-1.7.jar` | `b06523ae3f565776e95ad60dd33d513bcad34200158ed72d8a214c0b33ee9031` |
| Spark 1.10.124 NeoForge | `build/qa-final-1.7/artifacts/spark-1.10.124-neoforge.jar` | `647e8a81afbe414dba1df4ba15fd06c5d32d4cb544e68828405e8e074c2e16db` |

Le setup copie les JARs vérifiés dans des `mods/` distincts sous `build/validation/qa17-*`. Native n’y reçoit aucun JAR portant le modid `createadvancedoptimization`; chaque autre profil en reçoit exactement un. Les dépendances Create et le mod de fixtures viennent du même run ModDev dans les trois cas. Les propriétés serveur sont identiques, liées à `127.0.0.1:25565`, en créatif, sur monde plat à graine fixe. Démarrez un serveur puis son client correspondant; arrêtez les deux avant de changer de profil. Le port commun aide à repérer un serveur oublié.

Pour reconstruire l’arborescence locale sans toucher aux mondes ou JARs existants :

```powershell
python scripts/setup_qa_profiles.py --eula "<chemin vers un eula.txt déjà accepté>"
```

Le script refuse toute empreinte différente et n’accepte jamais l’EULA à votre place. Lancez une fois `QA Native` pour générer la nouvelle carte, attendez `Done`, puis envoyez `stop` dans la console IntelliJ. Après arrêt propre, créez les copies indépendantes avec :

```powershell
python scripts/clone_qa_world.py
```

Cela copie uniquement cette nouvelle carte dans les huit profils serveur/benchmark. Le script exclut les verrous, les données joueur, les statistiques et les succès. Il refuse d’écraser une carte déjà présente. Les manifestes enregistrent les empreintes des JARs et du monde.

Pour rejoindre le serveur local, démarrez uniquement le client IntelliJ correspondant et connectez-le à `127.0.0.1:25565`. En console serveur, `op <nom>` donne les permissions de test; `deop <nom>` permet de vérifier les commandes refusées. La carte référence est fraîche et plate. Les GameTests montent automatiquement les machines pour les essais reproductibles, ce qui évite de reconstruire les machines des TP 1 à 3.

## Six travaux pratiques

Pour une exécution headless sans client, utilisez `runValidationServer` avec `caoValidationRun`, `caoValidationSuite` et `caoValidationVersion` comme dans les configurations QA. La console d’un serveur dédié standard accepte `/test run`, mais le batch ne progresse pas dans cet environnement; ne la considérez pas comme une validation. Le chat opérateur reste disponible pour le test manuel en client. Le harnais `cao_gametest` construit ses structures temporaires.

### 1. Mechanical Crafter

Sur chacun des trois profils, lancez `crafterevaluateseachgridinthesametick` et `mechanicalcrafterkeepsnonmirroredrecipeshape`. Sur 1.7, ajoutez `crafterreevaluatesaddonrecipeconditionandresult` et `crafterpreservesaddonrecipepriorityandunsyncedreplacement`.

Ces cas couvrent la grille, la recette addon dynamique, sa priorité, les dimensions non symétriques et le remplacement du catalogue sans sync. Pour la passe manuelle, faites une recette shaped dans deux orientations, une shapeless, puis rechargez les datapacks avec `/reload`; relancez les mêmes crafts et comparez quantités et sorties.

### 2. Basin et Spout

Lancez `basinrechecksrealfilterwithinsametick`, `basinrechecksoutputcapacityandkeepssimulationsreadonly`, `spoutwaitsforrequiredfluidandstartsatnativeduration`, `completedspoutconvertsoneitemanddrainsexactamount`, `spoutrequeriescustomcontainercapacity` et `spouthonorscustomingredientanddatapacksync`. Sur 1.7, ajoutez `basinrechecksdynamicmatchinginthesametick` et `spoutkeepsrecipeorderandlivefluidchecks`.

Ces fixtures changent filtres, capacité de sortie, quantité de fluide, capacité de contenant et catalogue de recettes. Pour l’essai visuel, comparez remplissage, mélange, compactage et reprise après insertion/retrait d’items dans le Basin.

### 3. Deployer et Belt Funnel

Lancez `blockingexactfunnelrejectsshortstacktheninsertsexactamount`, `uptofunnelacceptsshortstack`, `lateralexactrejectiondoesnotblocktravel`, `fullfunneldestinationkeepsallitemsonbelt`, `movingbeltretainscountandreverses`, `beltstillremovesstalepassengers`, `deployersimulationandrealinsertionagree`, `deployerhonorsfiltersanditemcomponents` et `overfilleddeployerfollowsnativepath`. Sur 1.7, ajoutez `emptybeltstillappliespendinginsertions` et `deployeronlyrejectsexactlyfullhands`.

Les cas déclenchent destination pleine, insertions en attente, inversion, rejets exacts et simulation. Vérifiez visuellement qu’un transport reprend après avoir vidé l’inventaire et après l’inversion.

### 4. Diving Boots, colis, trains et contraptions

Sur 1.7, lancez `divingbootsavoidemptydataandclearstalemarkers`. Essayez les chaussures avec/sans composant persistent, puis retirez la donnée périmée. Le comptage et le suivi des ticks PackageEntity sont couverts par une fixture; vérifiez en jeu l’acheminement d’un colis sur un réseau logistique, un trajet de train avec deux stations, un train arrêté puis relancé, et une contraption sur Mechanical Bearing traversant une frontière de chunk.

Le JAR Create 6.0.10 contient les identifiants ci-dessous. Depuis le chat en créatif, donnez-vous le kit minimal :

```text
/give @s create:copper_diving_boots 1
/give @s create:chain_conveyor 32
/give @s create:packager 2
/give @s create:package_frogport 2
/give @s create:package_filter 4
/give @s create:track 32
/give @s create:track_station 2
/give @s create:railway_casing 4
/give @s create:controls 1
/give @s create:mechanical_bearing 1
/give @s create:creative_motor 1
/give @s create:shaft 8
/give @s create:super_glue 16
```

Montages courts :

- **PackageEntity** : placez un Packager contre un coffre/baril avec des items, posez un panneau portant l’adresse choisie sur le Packager, puis reliez deux Package Frogports par un petit Chain Conveyor. Configurez l’adresse du Frogport destinataire, expédiez quelques lots, puis bloquez/débloquez le convoyeur et comparez les paquets en transit et reçus.
- **Train** : faites une boucle plate d’une douzaine de rails, placez deux stations près des rails, puis créez deux bogeys avec le Train Casing. Collez quelques blocs en voiture, installez les Train Controls, assemblez depuis l’interface de station et faites un aller-retour avec arrêt puis reprise.
- **Contraption** : placez un Mechanical Bearing près d’une limite de chunk, reliez son axe à un Creative Motor avec un Shaft, puis collez une petite structure 3×3 à sa face. Faites tourner, arrêtez et redémarrez en gardant la zone chargée.
- **Diving Boots** : dans une zone libre, créez un bassin d’eau de 3×3 sur 4 blocs de profondeur, équipez les bottes et comparez la marche, le saut et le déplacement sur un belt avec puis sans les bottes.

Utilisez `/cao packages top 10`, `/cao belts scan 10` et `/cao diagnose` avant et après. Gardez les mêmes sections chargées et la même durée sur les trois profils. Ces petits montages remplacent une usine complète; les trois comportements n’ont pas encore de fixtures GameTest automatisées.

### 5. Profiler CAO

Sur 1.6/1.7, vérifiez l’accès sans opérateur puis avec opérateur. Les commandes CAO exigent le niveau 2 :

```text
/cao status
/cao profile start 300
/cao profile stop
/cao report last
/cao diagnose
/cao report compare
```

Le dernier export doit comporter TXT, HTML et JSON sous `logs/createadvancedoptimization/reports/`, avec session distincte et statistiques correspondant à la durée. Faites la comparaison avec deux sessions différentes. Sur Native, les commandes CAO doivent être absentes.

Spark est installé dans les trois profils. Son échantillonneur Java de fond démarre automatiquement dans cet environnement. Seules les variantes `profiler actif` démarrent une session CAO; aucune capture Spark ponctuelle n’a été exportée pendant cette campagne. Pour un relevé Spark local de 300 secondes dans une session séparée :

```text
/spark health show
/spark profiler start
... reproduire la charge pendant cinq minutes ...
/spark profiler stop --save-to-file
/spark tps
```

`--save-to-file` conserve le profil localement. Évitez les fonctions d’upload automatique pendant cette QA. Le serveur doit être en ligne, et l’opérateur doit avoir la permission Spark.

### 6. CPU, MSPT et débit

Les cinq configurations `QA benchmark ...` s’exécutent en tâche de fond dédiée puis s’arrêtent automatiquement : Native, 1.6 profiler inactif/actif, 1.7 profiler inactif/actif. Elles réutilisent le GameTest CPU existant, les mêmes fichiers de monde, trois charges (répétitive, mixte, logistique), 240 ticks de chauffe puis 360 ticks mesurés par charge. Chaque variante dispose d’un dossier de sortie distinct. Répétez chaque configuration trois fois en conservant les CSV.

Résumez les ticks mesurés sans rebuild :

```powershell
$profiles = 'qa17-b-native','qa17-b-v16-off','qa17-b-v16-on','qa17-b-v17-off','qa17-b-v17-on'
foreach ($profile in $profiles) {
    python scripts/summarize_qa_performance.py "build/validation/$profile" --output "build/validation/$profile/summary.json"
}
```

Le script calcule MSPT p50, p95 et p99 par charge à partir du CSV brut. C’est une charge GameTest contrôlée, pas le TPS réel d’une usine. Pour la fabrique du monde QA, chauffez deux minutes, comptez entrées et produits sur cinq minutes, puis répétez trois fois sur chaque profil. Mesurez ce débit sans démarrer de capture Spark ponctuelle; l’échantillonneur Java de fond reste commun aux profils. Faites les captures Spark actives dans des sessions séparées. Notez recette, stock de départ, sorties, durée, fichiers de profil et réglage CAO dans un tableau de campagne.

Utilisez [le modèle de relevé manuel](qa-manual-results-template.csv) pour conserver le profil/JAR, la recette, les quantités d’entrée/sortie, le réglage des profilers, la durée et les percentiles. Le relevé TPS de Spark et le fichier de profil doivent correspondre à la même répétition.

Le p50/p95/p99 du GameTest compare les mêmes appels contrôlés. Le protocole de débit mesure des produits réellement fabriqués. Le JFR/CPU synthétique et le débit d’une usine ne sont pas interchangeables. Pour l’interprétation des anciennes campagnes et les limites déjà documentées, voir [validation 1.7](validation-1.7.md) et [répartition CPU](cpu-1.7.md).

## Résultats de l’exécution et validation manuelle restante

Les suites prévues ont été exécutées sans client : 18 GameTests de parité sur Native, 1.6 et 1.7; 9 tests de maintenance supplémentaires sur 1.7. Les trois charges de benchmark ont été répétées trois fois sur chacune des cinq configurations. Les détails, mesures p50/p95/p99, empreintes et limites sont dans [le relevé QA du 3 décembre](qa-execution-2026-12-03.md) et [son CSV par répétition](qa-execution-2026-12-03.csv).

Restent uniquement les gestes qui demandent un joueur pour leur observation ou leur contrôle d’accès : rendu/animations et interactions en client, acheminement des packages/réseaux, trains et contraptions mobiles non couverts par les fixtures (le comptage des PackageEntity l’est), commande `/cao` refusée à un non-opérateur, et débit/produits/Spark sur une usine réelle. Aucun client Minecraft n’a été lancé pendant la passe automatisée.
