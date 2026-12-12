package snowride.io;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import snowride.model.Domain;
import snowride.model.Domain.*;

/** Persiste les changements d’état dans le fichier du domaine actif. */
public final class DomainStore {
    /** Construit et sauvegarde le nouvel état avant de le retourner au contrôleur. */
    public Domain changeState(Path path, Domain active, boolean service, String id, boolean open)
            throws IOException {
        Domain updated;
        if (service) {
            if (active.services().stream().noneMatch(item -> item.id().equals(id))) {
                throw new IllegalArgumentException("Equipement inconnu : " + id);
            }
            updated = new Domain(active.name(), active.points(), active.links(),
                    active.services().stream().map(item -> item.id().equals(id)
                            ? new Service(item.id(), item.name(), item.point(), item.kind(), open)
                            : item).toList());
        } else {
            if (active.links().stream().noneMatch(item -> item.id().equals(id))) {
                throw new IllegalArgumentException("Liaison inconnue : " + id);
            }
            updated = new Domain(active.name(), active.points(),
                    active.links().stream().map(item -> item.id().equals(id)
                            ? new Link(item.id(), item.name(), item.from(), item.to(), item.kind(),
                                    item.detail(), item.meters(), item.minutes(), item.waitMinutes(),
                                    open, item.bidirectional(), item.capacity())
                            : item).toList(), active.services());
        }
        write(path.toAbsolutePath(), updated);
        return updated;
    }

    private void write(Path path, Domain domain) throws IOException {
        Path temporary = Files.createTempFile(path.getParent(), "snowride-", ".tmp");
        try {
            try (BufferedWriter out = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                line(out, "DOMAIN", domain.name());
                for (Point point : domain.points().values()) {
                    line(out, "POINT", point.id(), point.name(), point.sector(), point.altitude());
                }
                for (Link link : domain.links()) {
                    line(out, "LINK", link.id(), link.name(), link.from(), link.to(), link.kind(),
                            link.detail(), link.meters(), link.minutes(), link.waitMinutes(),
                            state(link.open()), "ALPIN", link.bidirectional() ? "DOUBLE" : "SIMPLE",
                            link.capacity() == null ? "-" : link.capacity());
                }
                for (Service service : domain.services()) {
                    line(out, "SERVICE", service.id(), service.name(), service.point(), service.kind(),
                            state(service.open()));
                }
            }
            Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static String state(boolean open) {
        return open ? "OUVERT" : "FERME";
    }

    private static void line(BufferedWriter out, Object... fields) throws IOException {
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) {
                out.write(';');
            }
            out.write(fields[i].toString());
        }
        out.newLine();
    }
}
