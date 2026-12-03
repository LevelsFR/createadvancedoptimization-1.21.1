# Exécution QA finale de Create: Advanced Optimization 1.7

**Date : 3 décembre 2026** · Campagne exécutée sans client Minecraft, sans rebuild du JAR 1.7 et sans modification de code fonctionnel. Voir [préparation des environnements](qa-final-1.7.md).

## Verdict

**SHIP pour passage à la QA manuelle finale; NO-SHIP pour publication publique avant son achèvement.** La porte automatisée est verte : aucun écart 1.7 n’a été reproduit dans les fixtures et les 15 signatures de benchmark concordent. Les vérifications restantes nécessitent un joueur, une usine réelle ou une capture Spark sous charge.

## Fixtures et parité

| Profil / namespace | Résultat | Mod chargé |
| --- | ---: | --- |
| qa17-native · `cao_parity` | 18/18 passés | Native: no CAO line in mod list |
| qa17-v16 · `cao_parity` | 18/18 passés | Create: Advanced Optimization 1.6 (createadvancedoptimization) |
| qa17-v17 · `cao_parity` | 18/18 passés | Create: Advanced Optimization 1.7 (createadvancedoptimization) |
| qa17-v17 · `cao_gametest` | 9/9 passés | Create: Advanced Optimization 1.7 (createadvancedoptimization) |

Total : **63 exécutions GameTest réussies**, sans échec (18 cas `cao_parity` sur chacun des trois profils, puis 9 tests `cao_gametest` sur 1.7, dont Diving Boots, profiler/rapports et application des mixins). Les journaux listent le harnais `CAO Game Tests 1 (cao_gametest)` et les versions réelles chargées. Le serveur QA Native a enregistré `cao_gametest`, `cao_parity` et `cao_performance`; les serveurs 1.6/1.7 ont aussi activé ces trois namespaces.

Les 18 cas de parité passent sur Create seul, 1.6 et 1.7. Les trois divergences déjà connues de 1.6 restent le cas témoin attendu : entrée Deployer surdimensionnée, filtre Basin changé dans le même tick et résultat/condition de recette addon du Mechanical Crafter. **La 1.7 ne montre aucune régression par rapport à Native dans ces cas.** La maintenance vérifie le tick PackageEntity, son compteur figé et le total par chunk. L’acheminement des packages et réseaux logistiques, les trains et les contraptions mobiles ne sont pas couverts. Le journal `qa17-v17-cao_parity.log` montre une exception `RejectedExecutionException` du sampler Spark pendant son arrêt, après `All 18 required tests passed`; le processus retourne 0 et aucune assertion CAO n’échoue.

La console d’un serveur dédié standard a accepté `/test run`, mais le batch ne s’est pas terminé pendant 60 secondes; le serveur a ensuite été arrêté proprement. Les suites headless ont donc été exécutées par la tâche existante `runValidationServer` en `GameTestServer`, pas en présentant cet essai incomplet comme un test réussi. Les temps d’exécution des GameTests ne sont pas des mesures de performance d’une usine.

## Profiler, rapports et permissions

Sur 1.6 et 1.7, RCON a vérifié `/cao status`, `diagnose`, `profile start`, `profile stop`, `report last` et `report compare`. Le profil Native répond `Unknown or incomplete command` à `/cao status`; la réponse RCON est conservée dans `build/qa-final-1.7/profiler/deep-validation/qa17-native/results.json`. Les compteurs de l’usine vide sont à zéro et `diagnose` indique qu’aucun échantillon de hotspot n’est disponible; c’est cohérent avec l’absence de charge.

Les deux sessions lancées avec `cao profile start 300` ont été arrêtées manuellement quelques secondes plus tard; elles n’ont donc **pas** mesuré cinq minutes. Leurs rapports indiquent :

| Version | Durées réelles / échantillons | Comparaison |
| --- | --- | --- |
| 1.6 | 4.03s / 81 ticks; 6.01s / 120 ticks | Create Report [Comparison];  Average MSPT: 0.457 (-1.293);  Maximum MSPT: 1.303 (-42.318);  Lag spikes: 0 (+0);  Profiled Create: 1.801 ms (-12.136);  Top hotspot: Global Railway Tick 0.006 ms/tick;  Reports: report-20261203-014325-792-fb62b8b9-export01.json -> report-20261203-014329-824-aca39934-export01.json;   HTML reports: available on the server host; |
| 1.7 | 4.03s / 80 ticks; 6.01s / 120 ticks | Create Report [Comparison];  Average MSPT: 0.475 (-0.484);  Maximum MSPT: 1.666 (-12.027);  Lag spikes: comparison requires equal sample counts and thresholds;  Profiled Create: 0.032 ms self/tick (-0.164);  Top hotspot: Contraption Collision Tick 0.012 ms/tick;  Reports: report-20261203-014407-748-f2e4190e-export01.json -> report-20261203-014411-779-92956820-export01.json;   HTML reports: available on the server host; |

Ces comparaisons de monde vide sont uniquement un test de commande/export; elles ne mesurent ni le coût du profiler ni les performances du mod. En 1.7, les tailles d’échantillons inégales empêchent le calcul des lag spikes dans la comparaison.

Une seconde passe a testé l’expiration automatique avec une session de 5 s :

| Version | Durée JSON | Échantillons | MSPT moyen / max (ms) | Fichiers vérifiés |
| --- | ---: | ---: | ---: | --- |
| 1.6 | 4.974s | 100 ticks | 1.097 / 21.852 | TXT, HTML, JSON non vides; HTML contient l’ID de session |
| 1.7 | 5.003s | 100 ticks | 0.920 / 12.646 | TXT, HTML, JSON non vides; HTML contient l’ID de session |

Les sessions expirent seules, reviennent à `idle` et enregistrent les rapports. Ces statistiques reflètent un monde vide seulement. La source exige le niveau de permission 2; RCON fonctionne en opérateur. Le refus à un joueur non-opérateur n’a pas été simulé sans client.

## Benchmark synthétique : protocole et résultats

15 JVM dédiées lancées **séquentiellement** (5 configurations × 3 répétitions), dans l’ordre entrelacé par répétition. Chaque profil repart de la copie de référence identique; Java Temurin 21.0.13, Minecraft 1.21.1, NeoForge 21.1.233, Create 6.0.10, tas 2 Gio et les JARs SHA-256 listés dans la préparation. Chaque charge reçoit 240 ticks de chauffe puis 360 ticks mesurés; chaque CSV d’exécution a 1 080 lignes, soit 360 par charge; les trois répétitions donnent 3 240 lignes par configuration. L’ordre des cinq variantes est resté fixe dans chaque bloc de répétition : Native, puis 1.6 désactivé/activé, puis 1.7 désactivé/activé. Le JAR 1.6, le candidat 1.7, Spark et les copies staged ont conservé leurs empreintes. Une tentative initiale de démarrage 1.7 s’est interrompue au code Windows `1073807364` avant l’entrée dans le monde et sans CSV; le journal est conservé séparément, puis cette répétition a été relancée avec succès et comptée une seule fois.

Le banc dédié appelle `helper.succeed()` puis arrête le serveur avant que `GameTestRunner` n’écrive sa ligne de synthèse finale. Les 15 répétitions ont donc été acceptées sur les preuves combinées suivantes : batch démarré, Gradle exit 0, CSV complet de 1 080 échantillons et signature stable; elles ne sont pas présentées comme ayant une ligne finale de succès du runner. Les valeurs MSPT sont des durées murales du tick serveur (`System.nanoTime`), pas un profil CPU et pas des TPS d’usine. Les percentiles ci-dessous sont calculés sur les 1 080 ticks des trois répétitions, avec p95/p99 nearest-rank. « Charge mesurée » est le temps mural des itérations de voies synthétiques dans le GameTest. Les comptes CSV sont des itérations de boucle, pas des appels Java : une itération de voie BELTS appelle deux fois `BeltInventory.tick()`. Chaque répétition est aussi conservée séparément dans le CSV.

### Répétitive — 480 itérations de voies par tick (172,800 itérations mesurées)

| Variante | MSPT serveur p50 / p95 / p99 (ms) | Charge mesurée p50 / p95 / p99 (ms) | Octets alloués/tick p50 |
| --- | ---: | ---: | ---: |
| Native | 2.305 / 3.324 / 4.029 | 2.038 / 2.896 / 3.415 | 466,772 |
| CAO 1.6 · profiler inactif | 0.706 / 1.364 / 1.830 | 0.420 / 0.801 / 1.207 | 304,480 |
| CAO 1.6 · profiler actif | 0.707 / 1.336 / 2.116 | 0.430 / 0.840 / 1.328 | 309,228 |
| CAO 1.7 · profiler inactif | 1.058 / 1.777 / 2.408 | 0.810 / 1.385 / 1.870 | 399,052 |
| CAO 1.7 · profiler actif | 1.442 / 2.390 / 3.039 | 1.124 / 1.878 / 2.194 | 392,620 |

### Mixte — 192 itérations de voies par tick (69,120 itérations mesurées)

| Variante | MSPT serveur p50 / p95 / p99 (ms) | Charge mesurée p50 / p95 / p99 (ms) | Octets alloués/tick p50 |
| --- | ---: | ---: | ---: |
| Native | 6.049 / 8.507 / 13.236 | 5.781 / 8.065 / 12.633 | 5,023,904 |
| CAO 1.6 · profiler inactif | 1.409 / 2.231 / 2.937 | 1.214 / 1.874 / 2.453 | 834,032 |
| CAO 1.6 · profiler actif | 1.330 / 2.160 / 2.688 | 1.136 / 1.825 / 2.371 | 836,476 |
| CAO 1.7 · profiler inactif | 3.254 / 5.108 / 5.996 | 3.045 / 4.761 / 5.664 | 5,006,224 |
| CAO 1.7 · profiler actif | 4.766 / 7.039 / 9.551 | 4.431 / 6.560 / 8.425 | 5,006,828 |

### Logistique — 320 itérations de voies par tick (115,200 itérations mesurées)

| Variante | MSPT serveur p50 / p95 / p99 (ms) | Charge mesurée p50 / p95 / p99 (ms) | Octets alloués/tick p50 |
| --- | ---: | ---: | ---: |
| Native | 1.063 / 1.442 / 1.905 | 0.935 / 1.243 / 1.653 | 718,948 |
| CAO 1.6 · profiler inactif | 1.235 / 1.560 / 1.948 | 1.095 / 1.327 / 1.709 | 741,928 |
| CAO 1.6 · profiler actif | 1.014 / 1.559 / 1.970 | 0.881 / 1.315 / 1.761 | 733,340 |
| CAO 1.7 · profiler inactif | 0.505 / 0.876 / 0.957 | 0.425 / 0.752 / 0.817 | 687,764 |
| CAO 1.7 · profiler actif | 0.751 / 1.048 / 1.322 | 0.639 / 0.886 / 0.997 | 688,216 |

Les checksums de résultat sont identiques sur les 15 exécutions : répétitive `7848530077976991855`, mixte `346147121219259695`, logistique `-4708548812096712359`. Aucun nombre de produits finis n’a été généré : ces charges appellent des opérations Create et vérifient leurs signatures; elles ne font pas tourner une vraie chaîne de production.

### Coût du profiler CAO dans ce banc

| Version | Charge | MSPT p50 actif vs inactif | Temps des appels p50 actif vs inactif |
| --- | --- | ---: | ---: |
| 1.6 | Répétitive | +0.001 ms (+0.1 %) | +0.010 ms (+2.4 %) |
| 1.6 | Mixte | -0.079 ms (-5.6 %) | -0.079 ms (-6.5 %) |
| 1.6 | Logistique | -0.221 ms (-17.9 %) | -0.214 ms (-19.5 %) |
| 1.7 | Répétitive | +0.383 ms (+36.2 %) | +0.314 ms (+38.7 %) |
| 1.7 | Mixte | +1.512 ms (+46.5 %) | +1.386 ms (+45.5 %) |
| 1.7 | Logistique | +0.246 ms (+48.6 %) | +0.213 ms (+50.1 %) |

Pour 1.7, les médianes regroupées suggèrent un surcoût actif de 36–49 % selon la charge; le surcoût absolu médian du scénario va de 0,213 à 1,386 ms/tick. Les neuf différences appariées de MSPT p50 en 1.7 sont positives : +0,037 à +0,582 ms pour la répétitive, +0,091 à +2,851 ms pour la mixte et +0,069 à +0,438 ms pour la logistique. L’ordre de passage fixe crée un possible effet d’ordre; ces valeurs sont un écart observé entre modes, pas une estimation causale exacte. Le profiler peut perturber le banc synthétique lorsqu’il suit de nombreux appels; il ne constitue pas un facteur de correction utilisable pour une usine. Pour 1.6, les différences actif/inactif sont de signe variable et noyées dans la dispersion. Ne pas interpréter les baisses mesurées comme un gain causé par le profiler.

Le scénario répété et le scénario mixte sont plus lents en 1.7 qu’en 1.6, tandis que le scénario logistique est plus rapide; cela correspond au bénéfice synthétique des anciens caches 1.6, dont les tests reproduisent trois résultats natifs incorrects. En 1.7 inactif, les MSPT p50 synthétiques sont sous Native dans ces trois charges, mais les allocations mixtes restent proches de Native (5 006 224 contre 5 023 904 octets/tick). Cela ne prouve aucun gain TPS réel.

### Limites de mesure et Spark

Le champ `workload_cpu_ns` n’est pas exploitable sur cet hôte : il ne contient que 0 ou 15 625 000 ns alors que les charges murales p50 vont d’environ 0,4 à 5,8 ms. Le relevé retient donc les percentiles muraux et allocations, sans prétendre attribuer le CPU par scénario. Spark a démarré son échantillonneur Java de fond dans les 15 runs; le moteur async-profiler n’est pas pris en charge par Windows 11/amd64. Aucun profil Spark ponctuel n’a été exporté : le harnais dédié accélère puis arrête la charge avant qu’une capture console séparée soit exploitable. Le fond Spark était identique dans les variantes mais représente une instrumentation commune.

La capture Spark locale séparée sur une usine en charge réelle, le MSPT p95/p99 de cette usine et les quantités de produits restent non mesurés. Aucun client n’a été lancé.

## Artefacts et contrôles

- CSV mesurés par répétition : `build/qa-final-1.7/benchmarks/campaign-2026-12-03/<profil>/replicate-<n>/measurements.csv` et [relevé détaillé CSV](qa-execution-2026-12-03.csv).
- Résumé complet en JSON : `build/qa-final-1.7/benchmarks/campaign-2026-12-03/campaign-aggregate.json`.
- Journaux GameTest : `build/qa-final-1.7/fixtures/`; matrice corrigée : `build/qa-final-1.7/fixtures/matrix-summary.json`.
- Rapports de profiler et commandes : `build/qa-final-1.7/profiler/`.
- Les mondes QA ont été remis à la copie de référence (SHA-256 `f7a46e4aa59a7b7a3b9f018afb65b67a74038742e968b687247f686a802aba69`); `server.properties` et les mots de passe RCON temporaires ont été restaurés.
- Aucun fichier Java fonctionnel, version, JAR validé, sauvegarde utilisateur ou configuration de publication n’a été modifié. Pas de client, commit, push ni publication.

## Validations manuelles restantes

- Client : rendu et interactions visibles des Mechanical Crafters, Basins/Spouts, Deployers/Belt Funnels et Diving Boots (animation, déplacement et équipement).
- Packages, réseaux logistiques, trains et contraptions mobiles, absents des fixtures GameTest, y compris arrêt/reprise et frontière de chunk.
- Accès `/cao` en joueur opérateur et refus effectif en joueur non-opérateur.
- Sur une usine réelle du modpack : débit et quantités de produits, MSPT avec profiler CAO désactivé puis activé; captures Spark locales séparées de la mesure de référence.

La compilation et les GameTests valident le comportement automatisé; ils ne remplacent pas ces contrôles client et charge réelle.
