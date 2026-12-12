package snowride.analysis;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import snowride.model.Domain;
import snowride.model.Domain.Kind;
import snowride.model.Domain.Link;
import snowride.model.Graph;

/** Étudie le débit théorique et la charge des remontées mécaniques. */
public final class CapacityAnalysis {
    public enum Strategy { AUGMENTER, REMPLACER, DOUBLER }

    public record Scenario(Strategy strategy, String liftId, int capacity) {
        public Scenario {
            if (capacity <= 0) {
                throw new IllegalArgumentException("Capacite strictement positive requise");
            }
        }
    }

    public record CapacityResult(long maximum, List<String> cut, Map<String, Long> liftFlow) {}
    public record Load(long hourlyDemand, double ratio, long excess) {}

    private static final class Edge {
        final String id;
        final int to;
        final int reverse;
        final long capacity;
        long residual;

        Edge(String id, int to, int reverse, long capacity) {
            this.id = id;
            this.to = to;
            this.reverse = reverse;
            this.capacity = capacity;
            this.residual = capacity;
        }
    }

    // Indicateur de charge

    /** Calcule le rapport demande sur capacité et le nombre de skieurs en excès par heure. */
    public Load load(Link lift, int demand) {
        if (lift.kind() != Kind.REMONTEE || !lift.open() || lift.capacity() == null || demand < 0) {
            throw new IllegalArgumentException("Remontee ouverte, capacite connue et demande positive ou nulle requises");
        }
        return new Load(demand, (double) demand / lift.capacity(),
                Math.max(0L, (long) demand - lift.capacity()));
    }

    // Flot maximal et coupe minimale

    /** Calcule le flot maximal et une coupe minimale dans le réseau des remontées montantes. */
    public CapacityResult evaluate(Domain domain, String start, String end, Scenario scenario) {
        Graph graph = new Graph(domain);
        int source = graph.index(start);
        int target = graph.index(end);
        if (source == target) {
            throw new IllegalArgumentException("Entree et cible distinctes requises");
        }
        List<List<Edge>> network = new ArrayList<>(graph.size());
        for (int i = 0; i < graph.size(); i++) {
            network.add(new ArrayList<>());
        }
        boolean applied = scenario == null;
        String newLiftId = scenario != null && scenario.strategy() == Strategy.DOUBLER
                ? distinctLiftId(domain, scenario.liftId()) : null;
        for (Link link : domain.links()) {
            if (link.kind() != Kind.REMONTEE || !link.open()) {
                continue;
            }
            int from = graph.index(link.from());
            int to = graph.index(link.to());
            int fromAltitude = domain.points().get(link.from()).altitude();
            int toAltitude = domain.points().get(link.to()).altitude();
            if (fromAltitude > toAltitude && link.bidirectional()) {
                from = graph.index(link.to());
                to = graph.index(link.from());
            } else if (fromAltitude >= toAltitude) {
                continue;
            }
            if (link.capacity() == null) {
                throw new IllegalArgumentException("Capacite inconnue : " + link.id());
            }
            long capacity = link.capacity();
            if (scenario != null && scenario.liftId().equals(link.id())) {
                applied = true;
                switch (scenario.strategy()) {
                    case AUGMENTER -> capacity += scenario.capacity();
                    case REMPLACER -> capacity = scenario.capacity();
                    case DOUBLER -> add(network, from, to, newLiftId, scenario.capacity());
                }
            }
            add(network, from, to, link.id(), capacity);
        }
        if (!applied) {
            throw new IllegalArgumentException("Remontee ouverte montante introuvable : " + scenario.liftId());
        }

        int[] parent = new int[graph.size()];
        Edge[] path = new Edge[graph.size()];
        long maximum = 0;
        while (search(network, source, target, parent, path)) {
            long volume = Long.MAX_VALUE;
            for (int at = target; at != source; at = parent[at]) {
                volume = Math.min(volume, path[at].residual);
            }
            for (int at = target; at != source; at = parent[at]) {
                Edge edge = path[at];
                edge.residual -= volume;
                network.get(edge.to).get(edge.reverse).residual += volume;
            }
            maximum += volume;
        }

        List<String> cut = new ArrayList<>();
        Map<String, Long> liftFlow = new LinkedHashMap<>();
        for (int from = 0; from < network.size(); from++) {
            for (Edge edge : network.get(from)) {
                if (edge.id != null) {
                    liftFlow.put(edge.id, edge.capacity - edge.residual);
                    if (parent[from] != -1 && parent[edge.to] == -1) {
                        cut.add(edge.id);
                    }
                }
            }
        }
        return new CapacityResult(maximum, List.copyOf(cut),
                java.util.Collections.unmodifiableMap(liftFlow));
    }

    private String distinctLiftId(Domain domain, String id) {
        Set<String> existing = new HashSet<>();
        domain.links().forEach(link -> existing.add(link.id()));
        String base = id + " (bis)";
        String candidate = base;
        for (int suffix = 2; existing.contains(candidate); suffix++) {
            candidate = base + " " + suffix;
        }
        return candidate;
    }

    private void add(List<List<Edge>> network, int from, int to, String id, long capacity) {
        Edge direct = new Edge(id, to, network.get(to).size(), capacity);
        Edge reverse = new Edge(null, from, network.get(from).size(), 0);
        network.get(from).add(direct);
        network.get(to).add(reverse);
    }

    private boolean search(List<List<Edge>> network, int source, int target,
                           int[] parent, Edge[] path) {
        Arrays.fill(parent, -1);
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        queue.add(source);
        parent[source] = source;
        while (!queue.isEmpty()) {
            int point = queue.remove();
            for (Edge edge : network.get(point)) {
                if (edge.residual > 0 && parent[edge.to] == -1) {
                    parent[edge.to] = point;
                    path[edge.to] = edge;
                    if (edge.to == target) {
                        return true;
                    }
                    queue.add(edge.to);
                }
            }
        }
        return false;
    }
}
