package snowride.controller;

import java.io.IOException;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import snowride.analysis.CapacityAnalysis;
import snowride.analysis.CapacityAnalysis.Scenario;
import snowride.analysis.CapacityAnalysis.Strategy;
import snowride.analysis.GraphAlgorithms;
import snowride.analysis.GraphAlgorithms.Criteria;
import snowride.analysis.GraphAlgorithms.Objective;
import snowride.analysis.GraphAlgorithms.Route;
import snowride.io.DomainLoader;
import snowride.io.DomainStore;
import snowride.model.Domain;
import snowride.model.Domain.Level;
import snowride.model.Domain.LiftType;
import snowride.model.Domain.Link;
import snowride.model.Graph;
import snowride.view.ConsoleView;

/** Coordonne la navigation, la sélection du domaine et les actions par rôle. */
public final class ConsoleController {
    private final ConsoleView view;
    private final DomainLoader loader;
    private final DomainStore store = new DomainStore();
    private final GraphAlgorithms routes = new GraphAlgorithms();
    private final CapacityAnalysis capacities = new CapacityAnalysis();
    private Domain current;
    private Path activeFile;

    private static final class EndOfInput extends RuntimeException {}

    public ConsoleController(ConsoleView view, DomainLoader loader) {
        this.view = view;
        this.loader = loader;
    }

    // Sessions console

    public void run() {
        try {
            while (true) {
                String role = read("Role : 1 Usager | 2 Gestionnaire | 0 Quitter");
                switch (role) {
                    case "0" -> { return; }
                    case "1" -> session(false);
                    case "2" -> session(true);
                    default -> view.message("Role invalide");
                }
            }
        } catch (EndOfInput ignored) {
            return;
        }
    }

    private void session(boolean manager) {
        String menu = "1 Charger | 2 Consulter | 3 Elements ouverts | 4 Itineraire | 5 Glisse";
        if (manager) {
            menu += " | 6 Modifier un etat | 7 Simuler une fermeture | 8 Capacite | 9 Charge";
        }
        menu += " | 0 Changer de role";
        view.message(manager ? "Session gestionnaire" : "Session usager");
        while (true) {
            String command = read(menu);
            if (command.equals("0")) {
                return;
            }
            try {
                if (command.equals("1")) {
                    Path path = Path.of(read("Chemin du fichier .snow")).toRealPath();
                    Domain loaded = loader.load(path);
                    current = loaded;
                    activeFile = path;
                    view.message("Chargement reussi : " + loaded.name());
                    continue;
                }
                Set<String> allowed = manager ? Set.of("2", "3", "4", "5", "6", "7", "8", "9")
                        : Set.of("2", "3", "4", "5");
                if (!allowed.contains(command)) {
                    throw new IllegalArgumentException("Commande invalide");
                }
                if (current == null) {
                    throw new IllegalArgumentException("Choisissez d'abord un domaine");
                }
                switch (command) {
                    case "2", "3" -> view.show(current, command.equals("3"));
                    case "4" -> itinerary();
                    case "5" -> skiRoute();
                    case "6" -> changeState();
                    case "7" -> simulateClosure();
                    case "8" -> compareCapacity();
                    case "9" -> showLoad();
                    default -> throw new IllegalStateException();
                }
            } catch (IOException | IllegalArgumentException e) {
                view.message("Operation refusee : " + e.getMessage());
            }
        }
    }

    // Recherches usager

    private void itinerary() {
        String start = read("Identifiant de depart");
        String end = read("Identifiant d'arrivee");
        Objective objective = Objective.valueOf(token("Objectif : TEMPS ou DISTANCE"));
        Criteria criteria = criteria(false);
        Graph graph = new Graph(current);
        showRoute(graph, routes.itinerary(graph, start, end, criteria, objective));
    }

    private void skiRoute() {
        String start = read("Identifiant de depart");
        int budget = integer("Budget en minutes (1 a 240)");
        boolean loop = yesNo("Retour obligatoire ? O/N");
        Criteria criteria = criteria(true);
        Graph graph = new Graph(current);
        showRoute(graph, routes.skiRoute(graph, start, criteria, budget, loop));
    }

    private Criteria criteria(boolean ski) {
        Level level = Level.valueOf(token("Niveau maximal : VERTE, BLEUE, ROUGE, NOIRE"));
        Set<LiftType> excluded = EnumSet.noneOf(LiftType.class);
        String exclusions = token("Types exclus, separes par des virgules, ou ligne vide : TELESKI, TELESIEGE, TELECABINE");
        if (!exclusions.isEmpty()) {
            for (String type : exclusions.split(",", -1)) {
                excluded.add(LiftType.valueOf(type.strip()));
            }
        }
        if (ski) {
            return new Criteria(level, excluded, null, integer("Longueur minimale par descente en metres (0 = libre)"));
        }
        String avoided = token("Type a eviter en cas d'egalite ou ligne vide");
        return new Criteria(level, excluded, avoided.isEmpty() ? null : LiftType.valueOf(avoided), 0);
    }

    private void showRoute(Graph graph, Optional<Route> result) {
        if (result.isPresent()) {
            view.showRoute(graph, result.get());
        } else {
            view.message("Aucune solution");
        }
    }

    // Commandes gestionnaire

    private void changeState() throws IOException {
        boolean service = switch (token("Type : LIAISON ou SERVICE")) {
            case "LIAISON" -> false;
            case "SERVICE" -> true;
            default -> throw new IllegalArgumentException("Type inconnu");
        };
        String id = read("Identifiant");
        boolean open = switch (token("Nouvel etat : OUVERT ou FERME")) {
            case "OUVERT" -> true;
            case "FERME" -> false;
            default -> throw new IllegalArgumentException("Etat inconnu");
        };
        if (yesNo("Confirmer la sauvegarde ? O/N")) {
            current = store.changeState(activeFile, current, service, id, open);
            view.message("Etat enregistre");
        }
    }

    private void simulateClosure() {
        Link link = link(read("Identifiant de liaison a fermer en simulation"));
        String start = read("Point de reference pour l'acces");
        String target = read("Point de retour");
        view.showClosure(current, routes.closure(new Graph(current), start, target, link.id()));
    }

    private void compareCapacity() {
        String source = read("Entree du secteur");
        String target = read("Point cible");
        var base = capacities.evaluate(current, source, target, null);
        view.showCapacity("Reference", base);
        String command = token("Scenario : AUGMENTER, REMPLACER, DOUBLER ou ligne vide");
        if (!command.isEmpty()) {
            Strategy strategy = Strategy.valueOf(command);
            String id = read("Identifiant de la remontee");
            String prompt = switch (strategy) {
                case AUGMENTER -> "Capacite supplementaire (skieurs/h)";
                case REMPLACER -> "Capacite du remplacement (skieurs/h)";
                case DOUBLER -> "Capacite de la remontee ajoutee (skieurs/h)";
            };
            var result = capacities.evaluate(current, source, target, new Scenario(strategy, id, integer(prompt)));
            view.showCapacity(strategy.name(), result);
            view.message("Variation de debit : " + (result.maximum() - base.maximum()) + " skieurs/h");
        }
    }

    private void showLoad() {
        Link lift = link(read("Identifiant de remontee"));
        view.showLoad(capacities.load(lift, integer("Demande estimee a l'embarquement (skieurs/h)")));
    }

    private Link link(String id) {
        return current.links().stream().filter(item -> item.id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Liaison inconnue : " + id));
    }

    private String read(String prompt) {
        String value = view.read(prompt);
        if (value == null) {
            throw new EndOfInput();
        }
        return value;
    }

    private String token(String prompt) {
        return read(prompt).toUpperCase(Locale.ROOT);
    }

    private int integer(String prompt) {
        return Integer.parseInt(read(prompt));
    }

    private boolean yesNo(String prompt) {
        return switch (token(prompt)) {
            case "O" -> true;
            case "N" -> false;
            default -> throw new IllegalArgumentException("Reponse attendue : O ou N");
        };
    }
}
