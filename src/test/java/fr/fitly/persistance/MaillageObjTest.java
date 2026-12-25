package fr.fitly.persistance;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import fr.fitly.modele.FitlyException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Vérifie la lecture des fichiers OBJ et le refus des chemins dangereux. */
class MaillageObjTest {

    private static final String CARRE = """
            v 0 0 0
            v 1 0 0
            v 1 1 0
            v 0 1 0
            vt 0 0
            vt 1 0
            vt 1 1
            vt 0 1
            """;

    @TempDir
    private Path dossier;

    @Test
    void decoupeUnCarreEnDeuxTriangles() throws IOException {
        Files.writeString(dossier.resolve("couleur bleue.png"), "image");
        Files.writeString(dossier.resolve("m.mtl"), "newmtl a\nmap_Kd couleur bleue.png\n");

        MaillageObj maillage = lire("mtllib m.mtl\n" + CARRE + "f 1/1/1 2/2/1 3/3/1 4/4/1\n");

        assertEquals(12, maillage.points().length);
        assertArrayEquals(new int[] {0, 0, 1, 1, 2, 2, 0, 0, 2, 2, 3, 3}, maillage.faces());
        assertEquals(Optional.of(dossier.toAbsolutePath().resolve("couleur bleue.png")), maillage.texture());
    }

    @Test
    void accepteLesNumerosNegatifsEtLAbsenceDeTexture() throws IOException {
        MaillageObj maillage = lire("v 0 0 0\nv 1 0 0\nv 1 1 0\nf -3 -2 -1\n");

        assertArrayEquals(new int[] {0, 0, 1, 0, 2, 0}, maillage.faces());
        assertEquals(Optional.empty(), maillage.texture());
    }

    @Test
    void refuseUneTextureHorsDuDossier() throws IOException {
        Files.writeString(dossier.resolve("m.mtl"), "map_Kd ../../secret.png\n");

        assertThrows(FitlyException.class,
                () -> lire("mtllib m.mtl\n" + CARRE + "f 1/1 2/2 3/3\n"));
    }

    @Test
    void refuseUnFichierMalForme() {
        assertThrows(FitlyException.class, () -> lire("ceci n'est pas un modèle"));
        assertThrows(FitlyException.class, () -> lire("v 0 zero 0\n"));
        assertThrows(FitlyException.class, () -> lire(CARRE + "f 1 2 99\n"));
    }

    private MaillageObj lire(String contenu) throws IOException {
        Path fichier = Files.writeString(dossier.resolve("modele.obj"), contenu);
        return MaillageObj.lire(fichier, dossier);
    }
}
