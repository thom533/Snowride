# SnowRide — Contributions de l’équipe

SnowRide est un projet de théorie des graphes de l’ECE consacré à la gestion d’un domaine skiable.

## Thomas DROGOUL

### Responsabilités

- Coordination du groupe et suivi des exigences du cahier des charges.
- Organisation du planning et suivi des livrables.
- Architecture MVC et intégration des modules Java.

L’architecture sépare le modèle du domaine skiable, l’interface console et le
contrôleur qui coordonne les commandes. L’intégration relie ces composants au
point d’entrée de l’application.

Le fichier `SnowRide/src/snowride/Main.java` assemble la vue console, le contrôleur
et le chargeur du domaine.

## Louis LIM

### Responsabilités

- Modélisation du domaine skiable et de ses infrastructures.
- Gestion du format et de la lecture des fichiers de données.
- Chargement, sauvegarde et mise à jour des données.

Le modèle représente les différents points, pistes et remontées mécaniques
du domaine skiable. La gestion des fichiers permet de charger un domaine,
de vérifier la cohérence des données et de conserver les modifications.

Les fichiers `SnowRide/src/snowride/model/Domain.java`,
`SnowRide/src/snowride/io/DomainLoader.java` et
`SnowRide/src/snowride/io/DomainStore.java` assurent la représentation,
le chargement et la sauvegarde du domaine.

## Antoine SEYTRE BELLOCQ

### Responsabilités

- Étude et choix des algorithmes de théorie des graphes.
- Recherche des itinéraires optimaux selon différents critères.
- Gestion des parcours de glisse et des contraintes associées.

La recherche d’itinéraires repose sur une représentation du domaine
sous forme de graphe orienté et pondéré. Les algorithmes permettent
de déterminer des trajets adaptés aux préférences et aux contraintes
des usagers.

Les fichiers `SnowRide/src/snowride/model/Graph.java` et
`SnowRide/src/snowride/analysis/GraphAlgorithms.java` regroupent
la représentation du graphe et les algorithmes de recherche de parcours.

## Quentin HUET

### Responsabilités

- Développement de l’interface console et gestion des interactions utilisateur.
- Analyse de l’accessibilité après fermeture des infrastructures.
- Coordination des tests et validation des fonctionnalités.

L’interface console permet aux usagers et aux gestionnaires d’accéder
aux différentes fonctionnalités de l’application. L’analyse des fermetures
permet d’identifier les points devenus inaccessibles et les éventuelles
impossibilités de retour.

Les fichiers `SnowRide/src/snowride/view/ConsoleView.java` et
`SnowRide/src/snowride/controller/ConsoleController.java` assurent
l’affichage des informations et le traitement des commandes utilisateur.

## Documentation du projet

La répartition des responsabilités est documentée dans le livrable 1,
section 10, et dans le rapport final, section « Équipe et références ».
