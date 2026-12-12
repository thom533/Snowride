"""Rejoue les 15 scénarios console du rendu 4 avec les fichiers distribués."""
from pathlib import Path
import subprocess
import sys
import tempfile


ROOT = Path(__file__).resolve().parents[1]
VILLAGE = ROOT / "data/village.snow"
SECTORS = ROOT / "data/deux_secteurs.snow"
TRACES = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else None


def session(*commands):
    result = subprocess.run(
        ["java", "-cp", "out", "snowride.Main"],
        cwd=ROOT, input="\n".join(map(str, commands)) + "\n",
        capture_output=True, encoding="utf-8", check=True, timeout=15,
    )
    return result.stdout


def check(label, output, *expected, condition=True, rejected=()):
    missing = [line for line in expected if line not in output]
    unexpected = [line for line in rejected if line in output]
    if missing or unexpected or not condition:
        raise AssertionError(f"{label} | absents={missing} imprévus={unexpected}\n{output}")
    print("OK - " + label)


def trace(name, output):
    if TRACES:
        TRACES.mkdir(exist_ok=True, parents=True)
        (TRACES / (name + ".txt")).write_text(output, encoding="utf-8")


def main():
    village = VILLAGE.read_text(encoding="utf-8")
    sectors = SECTORS.read_bytes()

    out = session(1, 1, VILLAGE, 2, 1, SECTORS, 2, 0, 0)
    check("F01 | Deux domaines chargés et consultés", out,
          "Domaine : Village demo", "Domaine : Deux secteurs")
    out = session(1, 1, SECTORS, 2, 3, 0, 0)
    full, opened = out.split("Domaine : Deux secteurs")[1:]
    check("F02 | Catalogue complet et remontées ouvertes", opened, "LIAISON R3",
          condition=all(item in full for item in ("LIAISON R4", "SERVICE E2", "LIAISON R3")),
          rejected=("LIAISON R4", "SERVICE E2"))
    out = session(1, 1, VILLAGE, 4, "S", "V", "DISTANCE", "ROUGE", "", "", 0, 0)
    check("F03 | Itinéraire P1 puis P2, 1 700 m", out,
          "P1 (S -> C) / P2 (C -> V)", "7 min | 1700 m au total")
    trace("F03_itineraire", out)
    out = session(1, 1, VILLAGE, 5, "V", 28, "O", "BLEUE", "", 0, 0, 0)
    check("F04 | Glisse : 28 min, 5 200 m au total, 3 400 m skiés, 4 descentes", out,
          "28 min | 5200 m au total | 3400 m skies | 4 descente(s)")
    trace("F04_glisse", out)
    out = session(2, 1, VILLAGE, 7, "P2", "V", "V", 0, 0)
    check("F06 | Fermeture P2 : accès conservés, retour du Col perdu", out,
          "Acces perdus : aucun", "Altitude | partiel | [C]")
    trace("F06_fermeture", out)
    out = session(1, 1, VILLAGE, 6, 0, 0)
    check("F07 | Modification refusée en mode usager", out,
          "Operation refusee : Commande invalide", rejected=("Nouvel etat",))

    with tempfile.TemporaryDirectory(prefix="snowride-console-") as temp_dir:
        folder = Path(temp_dir)
        copy = folder / "copie.snow"
        copy.write_bytes(sectors)
        out = session(2, 1, copy, 6, "LIAISON", "R1", "FERME", "O", 0,
                      1, 4, "M", "V", "TEMPS", "BLEUE", "", "", 0, 0)
        check("I01 | Fermeture de R1 puis nouveau trajet P2, 9 min", out,
              "Etat enregistre", "Session usager", "P2 (M -> V)", "9 min | 2000 m")
        trace("I01_changement_etat", out)

        before = copy.read_bytes()
        out = session(2, 1, copy, 6, "LIAISON", "R1", "OUVERT", "N", 3, 0, 0)
        check("I02 | Annulation : fichier identique et R1 toujours fermée", out,
              "Domaine : Deux secteurs", rejected=("LIAISON R1", "Etat enregistre"),
              condition=copy.read_bytes() == before)

        saved = session(2, 1, copy, 6, "SERVICE", "E2", "OUVERT", "O", 0, 0)
        out = session(1, 1, copy, 3, 0, 0)
        check("I03 | E2 ouvert après relance, R1 toujours fermée", out,
              "SERVICE E2 | Salle du plateau | M | SALLE_HORS_SAC | OUVERT",
              rejected=("LIAISON R1",), condition="Etat enregistre" in saved)

        copy.write_bytes(sectors)
        folder.chmod(0o500)
        try:
            out = session(2, 1, copy, 6, "LIAISON", "R1", "FERME", "O", 3, 0, 0)
            check("I04 | Écriture refusée : état actif et fichier conservés", out,
                  "Operation refusee", "LIAISON R1 |", "OUVERT | capacite 900",
                  rejected=("Etat enregistre",), condition=copy.read_bytes() == sectors)
        finally:
            folder.chmod(0o700)

        duplicate = folder / "doublon.snow"
        duplicate.write_text(village + "POINT;V;Bis;Village;1200\n", encoding="utf-8")
        bad = folder / "extremite.snow"
        bad.write_text(village.replace(";V;S;REMONTEE", ";V;Z;REMONTEE"), encoding="utf-8")
        out = session(1, 1, VILLAGE, 1, duplicate, 2, 1, bad, 2, 0, 0)
        check("D02/D03 | Fichiers invalides refusés, domaine actif conservé", out,
              "point duplique", "Extremite inconnue : R1",
              condition=out.count("Domaine : Village demo") == 2)
        out = session(1, 1, VILLAGE, 1, folder / "absent.snow", 2, 0, 0)
        check("D04 | Fichier absent, domaine actif conservé", out,
              "Operation refusee", "Domaine : Village demo")

    out = session(1, 1, VILLAGE, 5, "V", 0, "O", "BLEUE", "", 0,
                  5, "V", 241, "O", "BLEUE", "", 0, 0, 0)
    check("A06 | Budgets 0 et 241 refusés", out,
          condition=out.count("Budget attendu : 1 a 240 minutes") == 2)

    out = session(2, 1, SECTORS, 8, "V", "S", "DOUBLER", "R1", 900, 8, "V", "S", "", 0, 0)
    check("C06 | Simulation isolée : référence 1 200 et fichier identique", out,
          "DOUBLER : 1500 skieurs/h", "Remontees de la coupe : [R3]",
          "Variation de debit : 300 skieurs/h",
          condition=out.count("Reference : 1200 skieurs/h") == 2 and SECTORS.read_bytes() == sectors)
    trace("C06_capacite", out)
    out = session(2, 1, SECTORS, 9, "R4", 450, 9, "R1", 900, 0, 0)
    check("C07/C08 | R4 fermée refusée, R1 à 100 % sans excès", out,
          "Operation refusee", "Charge : 100.0 % | Exces : 0")

    print("15 scénarios console validés.")


if __name__ == "__main__":
    main()
