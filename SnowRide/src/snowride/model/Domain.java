package snowride.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Données et états d’un domaine skiable chargé en mémoire. */
public record Domain(String name, Map<String, Point> points, List<Link> links,
                     List<Service> services) {
    public enum Kind { PISTE, REMONTEE }
    public enum Level { VERTE, BLEUE, ROUGE, NOIRE }
    public enum LiftType { TELESKI, TELESIEGE, TELECABINE }
    public enum ServiceType { SANITAIRES, SALLE_HORS_SAC }

    public record Point(String id, String name, String sector, int altitude) {}

    /** Liaison physique. Une remontée à double sens est représentée par deux arcs. */
    public record Link(String id, String name, String from, String to, Kind kind,
                       String detail, int meters, int minutes, int waitMinutes,
                       boolean open, boolean bidirectional, Integer capacity) {
        /** Renvoie le temps cumulé du déplacement et de l’attente, en minutes. */
        public long totalMinutes() {
            return (long) minutes + waitMinutes;
        }

        public LiftType liftType() {
            return kind == Kind.REMONTEE ? LiftType.valueOf(detail) : null;
        }

        public Level level() {
            return kind == Kind.PISTE ? Level.valueOf(detail) : null;
        }
    }

    public record Service(String id, String name, String point, ServiceType kind, boolean open) {}

    public Domain {
        points = Collections.unmodifiableMap(new LinkedHashMap<>(points));
        links = List.copyOf(links);
        services = List.copyOf(services);
    }
}
