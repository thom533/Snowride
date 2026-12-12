# SnowRide — Contribution de Thomas Drogoul

SnowRide est un projet de théorie des graphes de l’ECE consacré à la gestion d’un domaine skiable.

## Responsabilités

- Coordination du groupe et suivi des exigences du cahier des charges.
- Organisation du planning et suivi des livrables.
- Architecture MVC et intégration des modules Java.

L’architecture sépare le modèle du domaine skiable, l’interface console et le
contrôleur qui coordonne les commandes. L’intégration relie ces composants au
point d’entrée de l’application.

La répartition des responsabilités est documentée dans le livrable 1,
section 10, et dans le rapport final, section « Équipe et références ».

Le fichier `SnowRide/src/snowride/Main.java` assemble la vue console, le contrôleur
et le chargeur du domaine. L’exécution nécessite les modules Java correspondants
de l’équipe.
