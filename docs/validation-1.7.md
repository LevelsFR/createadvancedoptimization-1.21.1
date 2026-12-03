# Validation locale de Create: Advanced Optimization 1.7

> Ce document conserve les résultats de la campagne initiale sur le candidat intermédiaire `52ede196c811f2d8800166d231219f8f285bd205a2a478ff4561daf35150a3b9`. Le JAR définitif 1.7 (`b06523ae3f565776e95ad60dd33d513bcad34200158ed72d8a214c0b33ee9031`) a ensuite reçu la campagne QA finale du 3 décembre 2026. Pour l'état de release, les 63 exécutions GameTest, les 15 benchmarks serveur et les validations restantes, voir [le rapport QA final](qa-execution-2026-12-03.md). Les mesures ci-dessous restent utiles comme historique de validation du candidat précédent.

## Comparaison des binaires

La référence 1.6 est le JAR publié sur Modrinth (`s6GYZHaW`). Son SHA-256 est `62ec69f6844f7cf025f8f4295bc4351a232a1a02d381f5e926f2d8c0b95a4571`. Chaque campagne copie la référence et le JAR candidat qu'elle vient de construire. Les deux utilisent Minecraft 1.21.1, NeoForge 21.1.233, Create 6.0.10 et Java 21. La troisième variante charge Create et le seul mod de fixtures. [Release 1.6](https://modrinth.com/mod/f3JX8LxI/version/s6GYZHaW)

Les GameTests de parité exercent les mêmes appels Create dans les trois variantes. Certains scénarios vérifient explicitement l'écart de la 1.6 afin qu'une disparition inattendue du cas témoin soit visible. Les GameTests de maintenance vérifient en plus l'application des mixins, les compteurs d'optimisation, le suivi des colis et les trois formats d'export sur le JAR 1.7 construit.

| Système | Scénarios |
| --- | --- |
| Belts | Transfert en attente à l'arrêt, déplacement, inversion, conservation des items et retrait des passagers périmés. |
| Funnels | Rejet exact bloquant, insertion exacte, mode UPTO, rejet latéral et destination pleine. |
| Spouts | Réservoir insuffisant, durée native, sortie produite et volume débité, assemblage séquencé, capacité d'item variable, ingrédient NeoForge à composant, ajout et retrait de recette suivis d'une synchronisation des datapacks. |
| Deployers | Simulation et insertion réelle, limites de capacité, pile déjà surdimensionnée, filtre et composants d'item. |
| Basins | Modification du filtre dans le même tick, nouvelle place en sortie et simulation sans consommation. |
| Mechanical Crafters | Recalcul de chaque grille, recette d'addon à condition et résultat variables, recette mécanique asymétrique. |

Les recettes d'addon et la capacité d'item sont fournies par le mod de test séparé. Les cas dynamiques empruntent `RecipeManager`, les capacités NeoForge et les points d'entrée réellement appelés par Create.

## Résultats fonctionnels

Les **18 GameTests de parité** passent avec Create seul, le JAR 1.6 publié et le JAR 1.7 candidat. Les **8 GameTests de maintenance** passent avec le JAR 1.7. La tâche standard `runGameTestServer` passe les **26 scénarios** dans un même lancement. Le build exécute aussi les **5 tests JUnit**.

Trois écarts de la 1.6 sont reproduits par le même scénario fonctionnel. La 1.7 rejoint le résultat de Create seul dans chaque cas.

| Cas | 1.6 publiée | Create seul et 1.7 |
| --- | --- | --- |
| Deployer avec une main déjà surdimensionnée | Retour anticipé du stack entrant. | Chemin natif de copie et de découpage. |
| Filtre de Basin modifié dans le même tick | La recette précédente reste visible. | Le nouveau filtre est pris en compte. |
| Recette d'addon d'un Mechanical Crafter modifiée dans le même tick | Le résultat précédent reste visible après changement de quantité ou de condition. | La quantité change et la condition devenue fausse empêche l'assemblage. |

Le JAR 1.7 de cette campagne contient les 26 mixins déclarés, les notices et les langues. Les métadonnées conservent Minecraft `[1.21.1]`, NeoForge `[21.1.233,)` et Create `[6.0.10]`. Son SHA-256 est `52ede196c811f2d8800166d231219f8f285bd205a2a478ff4561daf35150a3b9`. Cette archive sert de référence pour la [comparaison CPU et la validation du candidat affiné](cpu-1.7.md).

## Reproduction

```powershell
.\gradlew.bat build
python scripts/validate_servers.py --baseline build/libs/createadvancedoptimization-1.6.jar --eula <chemin-vers-un-eula-accepte> --replicates 3
```

Le script accepte Python 3.11 ou ultérieur. Il utilise le cache Gradle local en mode hors ligne. `--suite parity` lance les tests fonctionnels seuls. Pour les mesures dédiées, `--eula` prend un fichier d'acceptation Minecraft existant. Les serveurs utilisent des répertoires neufs sous `build/validation/`, écoutent uniquement sur `127.0.0.1` avec un port éphémère et s'arrêtent à la fin de la mesure. Sans ce fichier, le script utilise le serveur GameTest autonome pour les performances, et marque le type de serveur dans les données.

Le benchmark exécute Create seul, chaque version avec le profiler inactif et actif, puis un témoin 1.7 avec ses sondes retirées. Le témoin est généré à partir du JAR 1.7 par `profilerControlJar` et garde le code des optimisations. La différence entre 1.7 normale au repos et ce témoin isole l'instrumentation inactive. La différence entre 1.7 active et inactive mesure le coût d'une session sur le même binaire. Un GameTest séparé vérifie la création des rapports.

Après 240 ticks d'échauffement par JVM, le banc enregistre 360 ticks. Chaque tick contient 96 lots d'opérations Create sur une paire de belts, un spout, un deployer, un Basin et une grille de Mechanical Crafter. Les variantes tournent en série et décalent leur ordre entre répétitions. Les checksums de résultats doivent être identiques sur tous les ticks et toutes les variantes. `--suite profiler-control` permet de refaire uniquement le témoin.

Le temps de tick est capturé sur le thread serveur entre les événements NeoForge Pre et Post. Le banc mesure séparément les appels du scénario et les allocations du thread avec le compteur JDK. Les percentiles sont agrégés par JVM. Le serveur dédié utilise un monde plat de graine fixe et exécute les ticks sans attendre le délai de 50 ms via le mode sprint. Les temps représentent du travail réellement exécuté par Minecraft et Create sur ce scénario. La cadence soutenue, le débit d'une usine jouée et le TPS en production nécessitent un relevé de charge représentatif.

Les journaux, les CSV par tick, les SHA-256 d'entrée et `summary.json` restent sous `build/validation/`. [Script de comparaison](../scripts/validate_servers.py) · [Clés de configuration inactives](configuration.md#inactive-keys-retained-for-compatibility)

## Mesures sur serveur dédié

Campagnes locales du 30 novembre 2026 sur un Ryzen 9 5900X, Temurin 21.0.13 et un tas JVM de 2 Gio. Les cinq variantes principales ont tourné ensemble en ordre décalé (`validation-23a7d923c0`). Les trois exécutions du témoin ont suivi (`validation-aa487e6bdf`). Les 18 JVM ont produit la même signature de charge et 360 échantillons chacune, soit 6 480 ticks mesurés. Les valeurs sont les médianes des résultats par JVM.

| Variante | Tick p50, ms | Plage des p50, ms | Tick p95, ms | Charge p50, ms | Octets alloués par charge, p50 |
| --- | ---: | ---: | ---: | ---: | ---: |
| Create seul | 1,670 | 1,540–1,839 | 2,884 | 1,498 | 407 064 |
| 1.6, profiler inactif | 0,699 | 0,687–0,719 | 1,163 | 0,463 | 252 472 |
| 1.6, profiler actif | 0,721 | 0,721–0,750 | 1,175 | 0,500 | 250 168 |
| 1.7, profiler inactif | 1,626 | 1,573–2,407 | 2,919 | 1,478 | 322 584 |
| 1.7, profiler actif | 1,653 | 1,480–1,656 | 2,926 | 1,459 | 322 584 |
| 1.7, témoin sans sondes | 1,879 | 1,456–2,872 | 3,330 | 1,589 | 322 584 |

La 1.7 au repos alloue **20,8 % de moins** par charge que Create seul. Les temps de tick de ces deux variantes sont proches au regard de leur dispersion. La 1.6 est plus rapide sur cette charge, qui sollicite 96 fois les mêmes grilles et ingrédients par tick. Les tests fonctionnels montrent pourquoi les caches de résultats qui favorisent ce scénario ne peuvent pas être conservés.

Le passage du profiler 1.7 du repos à l'activité déplace le p50 observé de **+0,026 ms** et le p95 de **+0,008 ms**. Les trois plages se chevauchent entre repos, activité et témoin. Le coût temporel des sondes au repos et l'écart temporel actif restent indiscernables de la dispersion de cette campagne. Le compteur d'allocations du lot de travail donne **322 584 octets** en médiane pour les trois modes 1.7.

## Dernières validations manuelles

- Actions de chat, rendu et interactions en client, dont l'ouverture locale des rapports dans une partie intégrée.
- Réseaux et machines du modpack réel avec addons, joueurs et frontières de chunks, notamment les trains, les contraptions mobiles et les colis interdimensions.
- Profil Spark pendant une session de charge représentative pour vérifier le débit des usines et la tenue du TPS.
