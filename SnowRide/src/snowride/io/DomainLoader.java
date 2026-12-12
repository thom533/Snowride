package snowride.io;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import snowride.model.Domain;
import snowride.model.Domain.*;

/** Charge et valide les fichiers texte .snow. */
public final class DomainLoader {
    /** Lit un fichier UTF-8 et vérifie ses enregistrements et leurs références. */
    public Domain load(Path path) throws IOException {
        String name = null;
        Map<String, Point> points = new LinkedHashMap<>();
        List<Link> links = new ArrayList<>();
        List<Service> services = new ArrayList<>();
        Set<String> linkIds = new HashSet<>();
        Set<String> serviceIds = new HashSet<>();
        List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);

        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            String[] fields = line.split(";", -1);
            try {
                for (int j = 0; j < fields.length; j++) {
                    fields[j] = fields[j].strip();
                    if (fields[j].isEmpty()) {
                        throw new IllegalArgumentException("champ vide");
                    }
                }
                switch (fields[0]) {
                    case "DOMAIN" -> {
                        requireSize(fields, 2);
                        if (name != null) {
                            throw new IllegalArgumentException("domaine duplique");
                        }
                        name = fields[1];
                    }
                    case "POINT" -> {
                        requireSize(fields, 5);
                        Point point = new Point(fields[1], fields[2], fields[3], nonnegative(fields[4]));
                        if (points.putIfAbsent(point.id(), point) != null) {
                            throw new IllegalArgumentException("point duplique");
                        }
                    }
                    case "LINK" -> {
                        Link link = parseLink(fields);
                        if (!linkIds.add(link.id())) {
                            throw new IllegalArgumentException("liaison dupliquee");
                        }
                        links.add(link);
                    }
                    case "SERVICE" -> {
                        requireSize(fields, 6);
                        Service service = new Service(fields[1], fields[2], fields[3],
                                ServiceType.valueOf(fields[4]), state(fields[5]));
                        if (!serviceIds.add(service.id())) {
                            throw new IllegalArgumentException("service duplique");
                        }
                        services.add(service);
                    }
                    default -> throw new IllegalArgumentException("enregistrement inconnu");
                }
            } catch (IllegalArgumentException e) {
                throw new IOException("Ligne " + (i + 1) + " : " + e.getMessage(), e);
            }
        }

        if (name == null || points.isEmpty()) {
            throw new IOException("Domaine ou points manquants");
        }
        for (Link link : links) {
            if (!points.containsKey(link.from()) || !points.containsKey(link.to())) {
                throw new IOException("Extremite inconnue : " + link.id());
            }
        }
        for (Service service : services) {
            if (!points.containsKey(service.point())) {
                throw new IOException("Point de service inconnu : " + service.id());
            }
        }
        return new Domain(name, points, links, services);
    }

    private Link parseLink(String[] f) {
        boolean legacy = f.length == 12;
        if (!legacy) {
            requireSize(f, 14);
        }
        if (!f[11].equals("ALPIN") || f[3].equals(f[4])) {
            throw new IllegalArgumentException("activite ou extremites invalides");
        }
        Kind kind = Kind.valueOf(f[5]);
        int wait = nonnegative(f[9]);
        boolean twoWay = !legacy && switch (f[12]) {
            case "SIMPLE" -> false;
            case "DOUBLE" -> true;
            default -> throw new IllegalArgumentException("sens inconnu");
        };
        Integer capacity = legacy || f[13].equals("-") ? null : positive(f[13]);
        if (kind == Kind.PISTE) {
            Level.valueOf(f[6]);
            if (wait != 0 || twoWay || capacity != null) {
                throw new IllegalArgumentException("attente, sens ou capacite invalide pour une piste");
            }
        } else {
            LiftType.valueOf(f[6]);
        }
        return new Link(f[1], f[2], f[3], f[4], kind, f[6], positive(f[7]),
                positive(f[8]), wait, state(f[10]), twoWay, capacity);
    }

    private static void requireSize(String[] fields, int expected) {
        if (fields.length != expected) {
            throw new IllegalArgumentException("nombre de champs attendu : " + expected);
        }
    }

    private static int nonnegative(String value) {
        int number = Integer.parseInt(value);
        if (number < 0) {
            throw new IllegalArgumentException("valeur negative");
        }
        return number;
    }

    private static int positive(String value) {
        int number = nonnegative(value);
        if (number == 0) {
            throw new IllegalArgumentException("valeur nulle");
        }
        return number;
    }

    private static boolean state(String value) {
        return switch (value) {
            case "OUVERT" -> true;
            case "FERME" -> false;
            default -> throw new IllegalArgumentException("etat inconnu");
        };
    }
}
