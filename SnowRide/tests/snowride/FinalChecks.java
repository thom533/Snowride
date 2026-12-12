package snowride;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import snowride.analysis.GraphAlgorithms;
import snowride.analysis.GraphAlgorithms.Criteria;
import snowride.io.DomainLoader;
import snowride.model.Domain.Level;
import snowride.model.Domain.LiftType;
import snowride.model.Graph;

/** Contrôles du plan de recette restés à exécuter au rendu 4. */
public final class FinalChecks {
    public static void main(String[] args) throws IOException {
        DomainLoader loader = new DomainLoader();
        Path villageFile = Path.of("data/village.snow");
        Graph village = new Graph(loader.load(villageFile));
        Graph twoSectors = new Graph(loader.load(Path.of("data/deux_secteurs.snow")));
        var lift = village.outgoing(village.index("V")).getFirst().link();
        check(lift.id().equals("R1") && lift.minutes() == 5 && lift.waitMinutes() == 2
                && lift.totalMinutes() == 7, "U01 | R1 : 5 + 2 = 7 min");

        var outbound = twoSectors.outgoing(twoSectors.index("V"));
        var reverse = twoSectors.outgoing(twoSectors.index("M"));
        var firstLift = outbound.stream().filter(arc -> arc.link().id().equals("R1")).findFirst().orElseThrow();
        var secondLift = outbound.stream().filter(arc -> arc.link().id().equals("R2")).findFirst().orElseThrow();
        check(reverse.stream().anyMatch(arc -> arc.link() == firstLift.link())
                && secondLift.link() != firstLift.link()
                && reverse.stream().noneMatch(arc -> arc.link().id().equals("R2")),
                "U02 | R1 partagee par deux arcs ; R2 distincte et a sens unique");
        try {
            new Criteria(Level.BLEUE, Set.of(LiftType.TELESIEGE), LiftType.TELESIEGE, 0);
            throw new AssertionError("U04 | Preferences contradictoires acceptees");
        } catch (IllegalArgumentException expected) {
            System.out.println("OK - U04 | " + expected.getMessage());
        }

        String villageData = Files.readString(villageFile);
        reject(loader, villageData.replace("OUVERT;ALPIN;SIMPLE;-", "OUVERT;SIMPLE;-"),
                "D05a", "nombre de champs");
        reject(loader, villageData.replace(";4;0;OUVERT;", ";4;0;INCONNU;"), "D05b", "etat inconnu");
        reject(loader, villageData.replace(";4;0;OUVERT;", ";4;1;OUVERT;"), "D06a", "invalide pour une piste");
        reject(loader, villageData.replace(";4;0;OUVERT;ALPIN;SIMPLE;-", ";4;0;OUVERT;ALPIN;SIMPLE;100"),
                "D06b", "invalide pour une piste");

        GraphAlgorithms routes = new GraphAlgorithms();
        var blue = new Criteria(Level.BLEUE, Set.of(), null, 0);
        var route = routes.skiRoute(village, "V", blue, 11, false).orElseThrow();
        check(route.arcs().stream().map(arc -> arc.link().id()).toList().equals(List.of("R1", "P1"))
                && village.id(route.arcs().getLast().to()).equals("C")
                && route.minutes() == 11 && route.skiMeters() == 1000,
                "A09 | R1 puis P1 ; arrivee C, 11 min et 1000 m skies");
        var minimum = new Criteria(Level.BLEUE, Set.of(), null, 800);
        check(routes.skiRoute(village, "V", minimum, 28, true).isEmpty(),
                "A10 | Aucune boucle bleue avec minimum 800 m par piste");
        System.out.println("9 controles complementaires valides.");
    }

    private static void reject(DomainLoader loader, String contents, String label, String expectedMessage)
            throws IOException {
        Path copy = Files.createTempFile("snowride-invalid-", ".snow");
        try {
            Files.writeString(copy, contents);
            try {
                loader.load(copy);
                throw new AssertionError(label + " | Fichier incoherent accepte");
            } catch (IOException expected) {
                check(expected.getMessage().contains(expectedMessage), label + " | " + expected.getMessage());
            }
        } finally {
            Files.deleteIfExists(copy);
        }
    }

    private static void check(boolean passed, String label) {
        if (!passed) {
            throw new AssertionError(label);
        }
        System.out.println("OK - " + label);
    }
}
