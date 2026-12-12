package snowride.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import snowride.model.Domain.Link;

/** Multigraphe orienté utilisant des listes d’adjacence sortantes et entrantes. */
public final class Graph {
    public record Arc(int from, int to, Link link) {}

    private final Map<String, Integer> indices = new LinkedHashMap<>();
    private final List<String> ids;
    private final List<List<Arc>> outgoing;
    private final List<List<Arc>> incoming;

    public Graph(Domain domain) {
        ids = List.copyOf(domain.points().keySet());
        outgoing = new ArrayList<>(ids.size());
        incoming = new ArrayList<>(ids.size());
        for (int i = 0; i < ids.size(); i++) {
            indices.put(ids.get(i), i);
            outgoing.add(new ArrayList<>());
            incoming.add(new ArrayList<>());
        }
        for (Link link : domain.links()) {
            int from = index(link.from());
            int to = index(link.to());
            add(new Arc(from, to, link));
            if (link.bidirectional()) {
                add(new Arc(to, from, link));
            }
        }
        outgoing.replaceAll(List::copyOf);
        incoming.replaceAll(List::copyOf);
    }

    private void add(Arc arc) {
        outgoing.get(arc.from()).add(arc);
        incoming.get(arc.to()).add(arc);
    }

    public int index(String id) {
        Integer index = indices.get(id);
        if (index == null) {
            throw new IllegalArgumentException("Point inconnu : " + id);
        }
        return index;
    }

    public String id(int index) {
        return ids.get(index);
    }

    public int size() {
        return ids.size();
    }

    public List<Arc> outgoing(int index) {
        return outgoing.get(index);
    }

    public List<Arc> incoming(int index) {
        return incoming.get(index);
    }
}
