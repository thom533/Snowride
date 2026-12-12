package snowride.analysis;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;
import snowride.model.Domain.*;
import snowride.model.Graph;
import snowride.model.Graph.Arc;

/** Calcule les itinéraires, parcours de glisse et pertes d’accessibilité. */
public final class GraphAlgorithms {
    public enum Objective { TEMPS, DISTANCE }

    public record Criteria(Level level, Set<LiftType> excluded, LiftType avoided, int minDescent) {
        public Criteria {
            excluded = Set.copyOf(excluded);
            if (minDescent < 0 || (avoided != null && excluded.contains(avoided))) {
                throw new IllegalArgumentException("Criteres incoherents");
            }
        }

        boolean allows(Link link) {
            if (!link.open()) {
                return false;
            }
            if (link.kind() == Kind.PISTE) {
                return link.level().ordinal() <= level.ordinal() && link.meters() >= minDescent;
            }
            return !excluded.contains(link.liftType());
        }
    }

    public record Route(List<Arc> arcs, long minutes, long meters, long skiMeters, int descents) {
        static Route of(List<Arc> arcs) {
            long minutes = 0;
            long meters = 0;
            long skiMeters = 0;
            int descents = 0;
            for (Arc arc : arcs) {
                Link link = arc.link();
                minutes += link.totalMinutes();
                meters += link.meters();
                if (link.kind() == Kind.PISTE) {
                    skiMeters += link.meters();
                    descents++;
                }
            }
            return new Route(List.copyOf(arcs), minutes, meters, skiMeters, descents);
        }
    }

    public record Closure(List<String> lostAccess, List<String> lostReturn,
                          List<String> noAccessBefore, List<String> noReturnBefore) {}

    private record Label(int point, long cost, int avoided) {}
    private record Step(long skiMeters, Arc arc) {}

    // Itineraire

    /** Applique Dijkstra sur les arcs admissibles, avec la préférence comme départage. */
    public Optional<Route> itinerary(Graph graph, String start, String end,
                                     Criteria criteria, Objective objective) {
        int source = graph.index(start);
        int target = graph.index(end);
        Label[] best = new Label[graph.size()];
        Arc[] previous = new Arc[graph.size()];
        Comparator<Label> order = Comparator.comparingLong(Label::cost)
                .thenComparingInt(Label::avoided);
        PriorityQueue<Label> queue = new PriorityQueue<>(order);
        best[source] = new Label(source, 0, 0);
        queue.add(best[source]);

        while (!queue.isEmpty()) {
            Label current = queue.remove();
            if (best[current.point()] != current) {
                continue;
            }
            if (current.point() == target) {
                List<Arc> path = new ArrayList<>();
                for (int at = target; at != source; at = previous[at].from()) {
                    path.add(previous[at]);
                }
                Collections.reverse(path);
                return Optional.of(Route.of(path));
            }
            for (Arc arc : graph.outgoing(current.point())) {
                Link link = arc.link();
                if (!criteria.allows(link)) {
                    continue;
                }
                long cost = objective == Objective.TEMPS ? link.totalMinutes() : link.meters();
                int penalty = criteria.avoided() != null && criteria.avoided() == link.liftType() ? 1 : 0;
                Label candidate = new Label(arc.to(), current.cost() + cost, current.avoided() + penalty);
                if (best[arc.to()] == null || order.compare(candidate, best[arc.to()]) < 0) {
                    best[arc.to()] = candidate;
                    previous[arc.to()] = arc;
                    queue.add(candidate);
                }
            }
        }
        return Optional.empty();
    }

    // Parcours de glisse

    /** Maximise la distance descendue par programmation dynamique sur le temps. */
    public Optional<Route> skiRoute(Graph graph, String start, Criteria criteria,
                                    int budget, boolean loop) {
        if (budget < 1 || budget > 240) {
            throw new IllegalArgumentException("Budget attendu : 1 a 240 minutes");
        }
        int source = graph.index(start);
        Step[][] best = new Step[budget + 1][graph.size()];
        best[0][source] = new Step(0, null);
        int bestTime = 0;
        int bestPoint = source;
        long bestMeters = 0;

        for (int time = 0; time <= budget; time++) {
            for (int point = 0; point < graph.size(); point++) {
                Step step = best[time][point];
                if (step == null) {
                    continue;
                }
                if ((!loop || point == source) && step.skiMeters() > bestMeters) {
                    bestMeters = step.skiMeters();
                    bestTime = time;
                    bestPoint = point;
                }
                for (Arc arc : graph.outgoing(point)) {
                    Link link = arc.link();
                    if (link.totalMinutes() > budget - time || !criteria.allows(link)) {
                        continue;
                    }
                    int arrival = time + (int) link.totalMinutes();
                    long meters = step.skiMeters() + (link.kind() == Kind.PISTE ? link.meters() : 0);
                    Step old = best[arrival][arc.to()];
                    if (old == null || old.skiMeters() < meters) {
                        best[arrival][arc.to()] = new Step(meters, arc);
                    }
                }
            }
        }
        if (bestMeters == 0) {
            return Optional.empty();
        }
        List<Arc> path = new ArrayList<>();
        for (int time = bestTime, point = bestPoint; time > 0;) {
            Arc arc = best[time][point].arc();
            path.add(arc);
            time -= (int) arc.link().totalMinutes();
            point = arc.from();
        }
        Collections.reverse(path);
        return Optional.of(Route.of(path));
    }

    // Accessibilite

    /** Compare les sommets atteignables avant et après le retrait virtuel d’une liaison. */
    public Closure closure(Graph graph, String start, String returnPoint, String closedLink) {
        int source = graph.index(start);
        int target = graph.index(returnPoint);
        boolean[] accessBefore = reachable(graph, source, false, null);
        boolean[] returnBefore = reachable(graph, target, true, null);
        boolean[] accessAfter = reachable(graph, source, false, closedLink);
        boolean[] returnAfter = reachable(graph, target, true, closedLink);
        return new Closure(losses(graph, accessBefore, accessAfter), losses(graph, returnBefore, returnAfter),
                losses(graph, null, accessBefore), losses(graph, null, returnBefore));
    }

    private boolean[] reachable(Graph graph, int source, boolean reverse, String omitted) {
        boolean[] seen = new boolean[graph.size()];
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        seen[source] = true;
        queue.add(source);
        while (!queue.isEmpty()) {
            int point = queue.remove();
            for (Arc arc : reverse ? graph.incoming(point) : graph.outgoing(point)) {
                int next = reverse ? arc.from() : arc.to();
                if (!seen[next] && arc.link().open() && !arc.link().id().equals(omitted)) {
                    seen[next] = true;
                    queue.add(next);
                }
            }
        }
        return seen;
    }

    private List<String> losses(Graph graph, boolean[] before, boolean[] after) {
        List<String> result = new ArrayList<>();
        for (int i = 0; i < graph.size(); i++) {
            if (!after[i] && (before == null || before[i])) {
                result.add(graph.id(i));
            }
        }
        return List.copyOf(result);
    }
}
