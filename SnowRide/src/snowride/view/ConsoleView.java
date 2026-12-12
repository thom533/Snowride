package snowride.view;

import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Scanner;
import snowride.analysis.CapacityAnalysis.CapacityResult;
import snowride.analysis.CapacityAnalysis.Load;
import snowride.analysis.GraphAlgorithms.Closure;
import snowride.analysis.GraphAlgorithms.Route;
import snowride.model.Domain;
import snowride.model.Domain.Kind;
import snowride.model.Graph;

/** Lit les entrées et présente les résultats de SnowRide en mode console. */
public final class ConsoleView {
    private final Scanner input;
    private final PrintStream output;

    public ConsoleView(InputStream in, PrintStream out) {
        input = new Scanner(in, StandardCharsets.UTF_8);
        output = out;
    }

    public String read(String prompt) {
        output.println(prompt);
        return input.hasNextLine() ? input.nextLine().strip() : null;
    }

    public void message(String text) {
        output.println(text);
    }

    public void show(Domain domain, boolean onlyOpen) {
        message("Domaine : " + domain.name());
        domain.points().values().forEach(point -> message("POINT " + point.id() + " | " + point.name()
                + " | secteur " + point.sector() + " | " + point.altitude() + " m"));
        domain.links().stream().filter(link -> !onlyOpen || link.open()).forEach(link -> {
            String capacity = link.kind() != Kind.REMONTEE ? ""
                    : " | capacite " + (link.capacity() == null ? "inconnue" : link.capacity() + " skieurs/h");
            message("LIAISON " + link.id() + " | " + link.name() + " | " + link.from()
                    + (link.bidirectional() ? " <-> " : " -> ") + link.to() + " | " + link.kind()
                    + " " + link.detail() + " | " + link.meters() + " m | " + link.totalMinutes()
                    + " min | " + (link.open() ? "OUVERT" : "FERME") + capacity);
        });
        domain.services().stream().filter(item -> !onlyOpen || item.open()).forEach(item ->
                message("SERVICE " + item.id() + " | " + item.name() + " | " + item.point()
                        + " | " + item.kind() + " | " + (item.open() ? "OUVERT" : "FERME")));
    }

    public void showRoute(Graph graph, Route route) {
        List<String> path = route.arcs().stream().map(arc ->
                arc.link().id() + " (" + graph.id(arc.from()) + " -> " + graph.id(arc.to()) + ")").toList();
        message(path.isEmpty() ? "Trajet vide" : String.join(" / ", path));
        message(route.minutes() + " min | " + route.meters() + " m au total | "
                + route.skiMeters() + " m skies | " + route.descents() + " descente(s)");
    }

    public void showClosure(Domain domain, Closure closure) {
        showLosses(domain, "Acces perdus", closure.lostAccess());
        showLosses(domain, "Retours perdus", closure.lostReturn());
        message("Deja inaccessibles : " + closure.noAccessBefore());
        message("Deja sans retour : " + closure.noReturnBefore());
    }

    private void showLosses(Domain domain, String title, List<String> losses) {
        Map<String, List<String>> affected = new LinkedHashMap<>();
        Map<String, Integer> totals = new LinkedHashMap<>();
        domain.points().values().forEach(point -> totals.merge(point.sector(), 1, Integer::sum));
        for (String id : losses) {
            String sector = domain.points().get(id).sector();
            affected.computeIfAbsent(sector, key -> new ArrayList<>()).add(id);
        }
        message(title + " : " + (affected.isEmpty() ? "aucun" : ""));
        affected.forEach((sector, points) -> message(sector + " | "
                + (points.size() == totals.get(sector) ? "total" : "partiel") + " | " + points));
    }

    public void showCapacity(String label, CapacityResult result) {
        message(label + " : " + result.maximum() + " skieurs/h");
        message("Remontees de la coupe : " + result.cut());
        message("Flot theorique par remontee (skieurs/h) : " + result.liftFlow());
    }

    public void showLoad(Load load) {
        output.printf(Locale.ROOT, "Demande : %d skieurs/h | Charge : %.1f %% | Exces : %d skieurs/h%n",
                load.hourlyDemand(), 100 * load.ratio(), load.excess());
    }
}
