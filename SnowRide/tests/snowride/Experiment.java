package snowride;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import snowride.analysis.CapacityAnalysis;
import snowride.analysis.CapacityAnalysis.Scenario;
import snowride.analysis.CapacityAnalysis.Strategy;
import snowride.analysis.GraphAlgorithms;
import snowride.analysis.GraphAlgorithms.Criteria;
import snowride.analysis.GraphAlgorithms.Objective;
import snowride.io.DomainLoader;
import snowride.io.DomainStore;
import snowride.model.Domain;
import snowride.model.Domain.Level;
import snowride.model.Domain.LiftType;
import snowride.model.Graph;

public final class Experiment {
    private static int checks;

    public static void main(String[] args) throws IOException {
        DomainLoader loader = new DomainLoader();
        Domain village = loader.load(Path.of("data/village.snow"));
        Domain twoSectors = loader.load(Path.of("data/deux_secteurs.snow"));
        verifyRoutes(village, twoSectors);
        verifyCapacity(village, twoSectors);
        verifyStorage(loader, twoSectors);
        System.out.println(checks + " controles valides.");
    }

    // Trajets et accessibilite

    private static void verifyRoutes(Domain village, Domain twoSectors) {
        GraphAlgorithms routes = new GraphAlgorithms();
        Graph graph = new Graph(village);
        Criteria red = new Criteria(Level.ROUGE, Set.of(), null, 0);
        Criteria blue = new Criteria(Level.BLEUE, Set.of(), null, 0);
        var fast = routes.itinerary(graph, "S", "V", red, Objective.TEMPS).orElseThrow();
        var shortRoute = routes.itinerary(graph, "S", "V", red, Objective.DISTANCE).orElseThrow();
        expect(ids(fast).equals(List.of("P3")) && fast.minutes() == 5, "Village : duree minimale = 5 min");
        expect(ids(shortRoute).equals(List.of("P1", "P2")) && shortRoute.meters() == 1700,
                "Village : longueur minimale = 1700 m");
        expect(routes.itinerary(graph, "V", "V", blue, Objective.TEMPS).orElseThrow().arcs().isEmpty(),
                "Village : trajet vide");
        expect(routes.itinerary(graph, "V", "S", new Criteria(Level.BLEUE, Set.of(LiftType.TELESIEGE),
                null, 0), Objective.TEMPS).isEmpty(), "Village : telesiege exclu, aucune solution");
        var ski = routes.skiRoute(graph, "V", blue, 28, true).orElseThrow();
        expect(ski.minutes() == 28 && ski.skiMeters() == 3400 && ski.meters() == 5200
                && ski.descents() == 4, "Village : deux boucles, 3400 m skies");
        expect(routes.skiRoute(graph, "V", blue, 13, true).isEmpty(), "Village : aucune boucle en 13 min");
        var closure = routes.closure(graph, "V", "V", "P2");
        expect(closure.lostAccess().isEmpty() && closure.lostReturn().equals(List.of("C")),
                "Village : fermeture de P2, seul C perd son retour");
        Graph parallel = new Graph(twoSectors);
        Criteria avoidCabin = new Criteria(Level.NOIRE, Set.of(), LiftType.TELECABINE, 0);
        var tie = routes.itinerary(parallel, "V", "M", avoidCabin, Objective.TEMPS).orElseThrow();
        expect(ids(tie).equals(List.of("R2")), "Deux secteurs : R2 a egalite de temps");
        var reverse = routes.itinerary(parallel, "M", "V", blue, Objective.TEMPS).orElseThrow();
        expect(ids(reverse).equals(List.of("R1")), "Deux secteurs : R1 utilisable au retour");
        var closed = routes.closure(parallel, "M", "V", "R4");
        expect(closed.lostAccess().isEmpty() && closed.lostReturn().isEmpty()
                && closed.noAccessBefore().equals(List.of("E")), "Deux secteurs : fermeture deja active");
    }

    private static List<String> ids(GraphAlgorithms.Route route) {
        return route.arcs().stream().map(arc -> arc.link().id()).toList();
    }

    // Capacite et charge

    private static void verifyCapacity(Domain village, Domain twoSectors) {
        CapacityAnalysis analysis = new CapacityAnalysis();
        verifyFlow(analysis, village, "S", null, 800, List.of("R1"));
        verifyFlow(analysis, twoSectors, "S", null, 1200, List.of("R1", "R2"));
        verifyFlow(analysis, twoSectors, "S", new Scenario(Strategy.AUGMENTER, "R1", 200),
                1400, List.of("R1", "R2"));
        verifyFlow(analysis, twoSectors, "S", new Scenario(Strategy.REMPLACER, "R1", 1500),
                1500, List.of("R3"));
        verifyFlow(analysis, twoSectors, "S", new Scenario(Strategy.DOUBLER, "R1", 900),
                1500, List.of("R3"));
        verifyFlow(analysis, twoSectors, "E", null, 0, List.of());
        var load = analysis.load(twoSectors.links().get(0), 1050);
        expect(Math.abs(load.ratio() - 7.0 / 6.0) < 1e-9 && load.excess() == 150,
                "Deux secteurs : R1, 116.7 % et excedent de 150 skieurs/h");
        expect(analysis.load(twoSectors.links().get(1), 350).excess() == 50,
                "Deux secteurs : R2, excedent de 50 skieurs/h");
        expect(analysis.load(twoSectors.links().get(2), 1200).ratio() == 0.8,
                "Deux secteurs : R3, charge de 80 %");
        expect(twoSectors.links().get(0).capacity() == 900 && !twoSectors.links().get(3).open(),
                "Le scenario conserve les donnees actives");
    }

    private static void verifyFlow(CapacityAnalysis analysis, Domain domain, String end,
                                   Scenario scenario, long maximum, List<String> cut) {
        var result = analysis.evaluate(domain, "V", end, scenario);
        String label = scenario == null ? "reference" : scenario.strategy().name();
        expect(result.maximum() == maximum && result.cut().equals(cut),
                domain.name() + " V -> " + end + " " + label + " : " + maximum + " skieurs/h " + cut);
    }

    // Chargement et sauvegarde

    private static void verifyStorage(DomainLoader loader, Domain twoSectors) throws IOException {
        Path copy = Files.createTempFile("snowride-r3-", ".snow");
        try {
            Files.copy(Path.of("data/deux_secteurs.snow"), copy, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            Domain opened = new DomainStore().changeState(copy, twoSectors, false, "R4", true);
            Domain reloaded = loader.load(copy);
            expect(opened.equals(reloaded), "L'etat sauvegarde est recharge a l'identique");
            verifyFlow(new CapacityAnalysis(), reloaded, "S", null, 1700, List.of("R1", "R2", "R4"));
            Files.writeString(copy, "DOMAIN;Ancien\nPOINT;V;Village;Bas;1200\nPOINT;S;Sommet;Haut;2000\n"
                    + "LINK;R1;Telesiege;V;S;REMONTEE;TELESIEGE;900;5;2;OUVERT;ALPIN\n");
            Domain old = loader.load(copy);
            expect(old.links().get(0).capacity() == null && !old.links().get(0).bidirectional(),
                    "Ancien format : remontee simple, capacite inconnue");
            try {
                new CapacityAnalysis().evaluate(old, "V", "S", null);
                throw new AssertionError("Capacite manquante acceptee");
            } catch (IllegalArgumentException expected) {
                expect(expected.getMessage().contains("R1"), "Analyse refusee avec capacite manquante");
            }
            Files.writeString(copy, Files.readString(copy).replace("OUVERT;ALPIN", "OUVERT;ALPIN;SIMPLE;0"));
            try {
                loader.load(copy);
                throw new AssertionError("Capacite nulle acceptee");
            } catch (IOException expected) {
                expect(expected.getMessage().startsWith("Ligne 4"), "Donnees invalides localisees");
            }
        } finally {
            Files.deleteIfExists(copy);
        }
    }

    private static void expect(boolean condition, String label) {
        if (!condition) {
            throw new AssertionError(label);
        }
        checks++;
        System.out.println("OK - " + label);
    }
}
