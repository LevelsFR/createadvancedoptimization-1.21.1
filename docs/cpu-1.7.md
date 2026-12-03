# Répartition CPU de Create: Advanced Optimization 1.7

> Cette analyse CPU conserve les mesures de développement du 30 novembre, dont le candidat affiné avant le JAR définitif. Le JAR validé pour la release est `b06523ae3f565776e95ad60dd33d513bcad34200158ed72d8a214c0b33ee9031`; ses mesures finales de MSPT dédiées, avec et sans profiler, sont dans le [rapport QA du 3 décembre](qa-execution-2026-12-03.md). Les temps CPU de ce banc et ses essais microbench ne doivent pas être lus comme des MSPT d'usine.

## Comparaison

La référence fonctionnelle est le JAR 1.7 de SHA-256 `52ede196c811f2d8800166d231219f8f285bd205a2a478ff4561daf35150a3b9`. La comparaison comporte aussi Create seul, la 1.6 publiée et le candidat 1.7 avec présélection par dimensions. Le runtime reste Minecraft 1.21.1, NeoForge 21.1.233, Create 6.0.10 et Java 21. Les quatre variantes exécutent la même suite de charges avec le profiler au repos.

| Charge | Belts vides et actifs | Recherches spout | Insertions deployer simulées | Recherches Basin | Recherches crafter |
| --- | ---: | ---: | ---: | ---: | ---: |
| Répétitive | 96 paires | 96 | 96 | 96 | 96 |
| Mixte | 32 paires | 48 | 24 | 24 | 64 |
| Logistique | 128 paires | 48 | 128 | 8 | 8 |

Une charge correspond à un tick. Les deux charges non répétitives alternent des grilles 1×1, 1×2, 2×1, 2×2 et 3×1, avec des recettes disponibles et des recherches sans résultat. Les spouts reçoivent quatre types d'items et les Basins alternent deux inventaires. Les opérations portent sur des machines placées sur un serveur dédié isolé, et certains appels sont pilotés directement pour contrôler le travail effectué. Il s'agit de mesures de ces appels et de ces ticks. Le débit d'une usine jouée et le TPS du modpack en production sont des mesures distinctes.

Chaque processus chauffe chaque charge pendant 240 ticks et en mesure 360. L'ordre des binaires est décalé à chaque répétition. Les signatures ordonnées des résultats sont comparées sur tous les ticks. Les mesures par famille comprennent le temps écoulé, les octets alloués sur le thread serveur et le temps CPU de ce thread. Sous Windows, ce dernier est quantifié par pas de 15,625 ms. La comparaison CPU utilise donc la moyenne sur 360 ticks par JVM, puis la médiane des JVM.

## Invariants de la présélection

Dans Minecraft 1.21.1, `ShapedRecipe.matches` délègue à `ShapedRecipePattern.matches`. Celui-ci rejette une différence de dimensions avant de tester les ingrédients. Les dimensions du motif et celles du `CraftingInput` sont stockées dans des champs finaux. La présélection ne retire que les recettes de classe exacte `ShapedRecipe` avec des dimensions incompatibles. Les recettes sans forme, les sous-classes d'addons et les recettes spéciales restent à la même position relative.

Le hook utilise la liste immuable de `RecipeManager` dans le lookup de craft standard demandé par une grille Create sur le thread serveur. La recherche native `matches`, les règles d'automatisation, les tags, les ingrédients personnalisés, et l'assemblage s'exécutent normalement. Les grilles au-delà de 3×3 conservent la liste complète. Les listes de candidats sont construites à la demande dans neuf emplacements par gestionnaire. L'identité de la collection immuable les invalide au remplacement des recettes, y compris sans événement datapack.

Le benchmark charge 1 551 recettes de craft standard. La présélection donne 542 candidats pour 1×1, 574 pour 2×1, 587 pour 1×2, 619 pour 2×2 et 683 pour 3×1. Ces nombres décrivent la liste avant le parcours natif, qui peut s'arrêter dès le premier match.

Les autres pistes ont des contraintes différentes. La taille des ingrédients sans forme est consultée à chaque match et peut varier pour des recettes fournies par du code. Les Basins simulent sorties et tirages, et Create y possède déjà un trie de candidats. Le spout peut exécuter des prédicats fluides et installer un fournisseur de résultat séquencé. Ces chemins gardent leurs évaluations existantes. L'assemblage des grilles Create copie des piles avant de les confier aux recettes. Ces copies préservent l'isolation de l'entrée des machines.

## Résultats du 30 novembre 2026

Douze JVM dédiées ont terminé la campagne `cpu-7ac3380c22`, avec trois répétitions des quatre variantes et **12 960 ticks mesurés**. Les signatures correspondent pour chacun des ticks. Les temps écoulés du tableau sont des médianes de p50 par JVM. Les pourcentages comparent les deux JARs 1.7.

| Charge | Create seul | 1.6 publiée | 1.7 validée | 1.7 affinée | Écart 1.7 |
| --- | ---: | ---: | ---: | ---: | ---: |
| Répétitive | 2,198 ms | 0,488 ms | 1,503 ms | 1,004 ms | −33,2 % |
| Mixte | 7,284 ms | 1,248 ms | 8,162 ms | 5,152 ms | −36,9 % |
| Logistique | 0,972 ms | 1,046 ms | 1,088 ms | 0,754 ms | −30,7 % |

Le CPU du thread serveur, moyenné sur chaque phase puis agrégé entre JVM, passe de **1,519 à 0,825 ms** sur la charge répétitive, **7,812 à 4,688 ms** sur la charge mixte et **0,998 à 0,521 ms** sur la charge logistique. Le candidat récupère environ **49 % de l'écart de temps écoulé** entre les versions 1.6 et 1.7 sur la charge répétitive. La 1.6 bénéficie de ses anciens résultats mémorisés dans les charges où une même grille est demandée plusieurs fois dans le tick.

### Répartition des coûts

| Poste, p50 dans la 1.7 validée | Répétitive | Mixte | Logistique |
| --- | ---: | ---: | ---: |
| Belts | 0,020 ms | 0,010 ms | 0,027 ms |
| Spouts | 0,025 ms | 0,066 ms | 0,047 ms |
| Deployers | 0,003 ms | 0,002 ms | 0,005 ms |
| Basins | 0,137 ms | 0,075 ms | 0,021 ms |
| Mechanical Crafters | 1,290 ms | 7,983 ms | 0,966 ms |

Le crafter reste dominant même dans la charge configurée pour davantage de transports. Son p50 passe à **0,670 / 4,991 / 0,653 ms** dans le candidat. Les mesures des autres postes varient selon les JVM sans changement ciblé de leur code.

Les allocations par lot restent proches entre les deux JARs 1.7. Elles passent de 327 192 à 331 800 octets sur la charge répétitive, de 4 963 128 à 4 963 640 sur la charge mixte et de 660 160 à 654 960 sur la charge logistique. Sur la charge mixte, le crafter représente à lui seul environ 4,90 Mo par lot. Après un rechargement, la présélection fait au plus neuf parcours du catalogue, un par dimension effectivement demandée. Les chiffres ci-dessus décrivent le régime après échauffement.

Un relevé JFR séparé (`cpu-allocations-056ce3e5`) attribue **86 % du poids des échantillons d'allocation de la charge** à des piles passant par `ShapelessRecipe.matches` sur le candidat. Les principaux sites sous ce chemin comprennent `IntAVLTreeSet.add` et `allocatePaths` dans la recherche d'ingrédients de `StackedContents.RecipePicker`. Ce résultat identifie la source dominante dans cette charge. Il s'agit d'échantillons pondérés sur les trois phases, indépendants du compteur exact d'octets par lot. L'évaluation sans forme reste native, notamment pour respecter la taille effective des ingrédients et les prédicats personnalisés.

## Validation du JAR retenu

Le build NeoForge réussit avec **5 tests JUnit** et **27 GameTests** sur l'entrée standard. Dans la matrice empaquetée `validation-e2689014d4`, les **18 scénarios de parité** passent avec Create seul, la 1.6 publiée et le candidat 1.7, puis les **9 tests de maintenance** passent avec le candidat. Le nouveau test insère une sous-classe de recette façonnée dont les dimensions déclarées diffèrent de son prédicat réel. Il vérifie sa priorité sur la recette vanilla et sa disparition après un remplacement du catalogue sans synchronisation.

Le SHA-256 du JAR 1.7 retenu est `b06523ae3f565776e95ad60dd33d513bcad34200158ed72d8a214c0b33ee9031`.

## Reproduction

```powershell
python scripts/compare_cpu_workloads.py --eula <chemin-vers-un-eula-accepte> --replicates 3
```

Le script prend les deux références dans `build/validation/` par défaut, vérifie leurs SHA-256 et construit le candidat. Il collecte les CSV et `summary.json` dans une campagne distincte. [Banc de comparaison](../scripts/compare_cpu_workloads.py) · [Validation fonctionnelle initiale](validation-1.7.md)
