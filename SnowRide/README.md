# SnowRide

SnowRide simule la gestion d’un domaine skiable en console. Il charge des fichiers
`.snow` et propose des commandes pour les usagers et les gestionnaires.

## Lancement

Prérequis : JDK 21, sans dépendance Java externe. Ouvrir un terminal dans ce dossier.

- Windows : `build.bat` (ou `.\build.bat` sous PowerShell).
- Linux et macOS : `sh build.sh`.

Puis lancer :

```text
java -cp out snowride.Main
```

Dans IntelliJ IDEA, ouvrir le dossier `SnowRide`, choisir le JDK 21, marquer
`src` comme dossier de sources et lancer `snowride.Main`. Le répertoire de
travail de la configuration doit être le dossier `SnowRide`.

## Démonstration

1. Choisir le rôle **1 Usager**, puis **1 Charger** et entrer `data/village.snow`.
2. Choisir **4 Itineraire**. Saisir `S`, `V`, `DISTANCE`, `ROUGE`, puis
   valider deux lignes vides. Résultat attendu : **P1 puis P2, 1 700 m, 7 min**.
3. Revenir au choix du rôle avec **0**. Choisir **2 Gestionnaire**, charger
   `data/deux_secteurs.snow` via **1**, puis choisir **8 Capacite**.
4. Saisir `V`, `S`, `DOUBLER`, `R1`, `900`. Le débit passe de
   **1 200 à 1 500 skieurs/h** et le goulot se déplace vers R3.

La commande **6** sauvegarde dans le fichier chargé après confirmation. Employer
une copie pour les essais de modification. Les commandes **7** et **8** simulent
les changements en mémoire.

## Fichiers de données

Les fichiers sont en UTF-8. Les champs sont séparés par des points-virgules.
Les lignes vides et les commentaires commençant par `#` sont ignorés.

```text
DOMAIN;nom
POINT;id;nom;secteur;altitude_m
LINK;id;nom;origine;destination;type;detail;longueur_m;duree_min;attente_min;etat;ALPIN;sens;capacite
SERVICE;id;nom;point;type;etat
```

- **Liaison** : `PISTE` ou `REMONTEE`. Le détail est un niveau (`VERTE`,
  `BLEUE`, `ROUGE`, `NOIRE`) ou un type (`TELESKI`, `TELESIEGE`, `TELECABINE`).
- **État** : `OUVERT` ou `FERME`. **Sens** : `SIMPLE` ou `DOUBLE` pour une
  remontée. La capacité est exprimée en skieurs/h ou vaut `-` quand elle est inconnue
  ou sans objet. Une piste est à sens unique, sans attente ni capacité.
- **Service** : `SANITAIRES` ou `SALLE_HORS_SAC`.
- Une ancienne ligne `LINK` sans les deux derniers champs est interprétée
  comme une liaison à sens simple de capacité inconnue.

## Rejouer les tests

Après compilation, depuis le dossier `SnowRide` :

```text
java -cp out snowride.Experiment
java -cp out snowride.FinalChecks
python3 tests/console_checks.py
```

Les deux premières commandes couvrent 34 contrôles Java. La dernière rejoue
15 scénarios console. Pour le scénario I04, exécuter le script sous Linux
avec un compte ordinaire afin de vérifier le refus d’écriture dans un dossier
protégé. Python intervient uniquement dans cette suite de tests.

Sous Linux et macOS, la documentation des classes peut être générée avec :

```sh
javadoc -quiet -encoding UTF-8 -charset UTF-8 -d api -sourcepath src -subpackages snowride
```
