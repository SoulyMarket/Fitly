package fr.fitly.persistance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.fitly.modele.Bas;
import fr.fitly.modele.Chaussures;
import fr.fitly.modele.FitlyException;
import fr.fitly.modele.GardeRobe;
import fr.fitly.modele.Haut;
import fr.fitly.modele.Saison;
import fr.fitly.modele.Tenue;
import fr.fitly.modele.Vetement;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Vérifie la sauvegarde JSON et la protection des fichiers. */
class DepotFitlyTest {

    @TempDir
    private Path dossier;
    private StockageFichiers stockage;
    private DepotFitly depot;

    @BeforeEach
    void preparer() {
        stockage = new StockageFichiers(dossier);
        depot = new DepotFitly(stockage);
    }

    @Test
    void relitExactementCeQuiAEteSauvegarde() {
        Vetement haut = new Haut(id(), "Pull été", "Crème", Saison.HIVER);
        haut.porter(LocalDate.of(2026, 12, 20));
        haut.setPropre(false);
        List<Vetement> pieces = List.of(haut, new Bas(id(), "Jean", "Bleu", Saison.ETE),
                new Chaussures(id(), "Baskets", "Blanc", Saison.ETE));
        GardeRobe donnees = new GardeRobe();
        pieces.forEach(donnees::ajouter);
        donnees.prevoir(DayOfWeek.FRIDAY, Tenue.composer(pieces, "Il fait froid."));

        depot.sauvegarder(donnees);
        depot.sauvegarder(donnees);
        GardeRobe relues = depot.charger();

        Vetement relu = relues.getVetements().getFirst();
        assertInstanceOf(Haut.class, relu);
        assertEquals("Pull été", relu.getNom());
        assertEquals(Optional.of(LocalDate.of(2026, 12, 20)), relu.getDernierPort());
        assertFalse(relu.estPropre());
        assertFalse(relues.aDonneSonAccord());
        assertEquals(Optional.of("Il fait froid."),
                relues.getTenue(DayOfWeek.FRIDAY).orElseThrow().getRaison());
        assertFalse(Files.exists(dossier.resolve("fitly.json.tmp")));
    }

    @Test
    void relitUnFichierExistant() throws IOException {
        Files.copy(getClass().getResourceAsStream("/demo/fitly.json"), stockage.getFichierDonnees());

        assertEquals(8, depot.charger().getVetements().size());
        assertTrue(depot.getAvertissement().isEmpty());
    }

    @Test
    void premierLancementSansFichier() {
        assertTrue(depot.charger().getVetements().isEmpty());
    }

    @Test
    void gardeUneCopieDUnFichierCorrompu() throws IOException {
        for (String contenu : List.of("{ pas du json", "", "null", "{}",
                vetementJson("../../x", "Pull"), vetementJson(id(), ""), vetementJson(id(), "a".repeat(41)))) {
            Files.writeString(stockage.getFichierDonnees(), contenu);

            assertTrue(depot.charger().getVetements().isEmpty());

            assertTrue(depot.getAvertissement().orElseThrow().contains("copie"));
            assertTrue(copieExiste(contenu));
        }
    }

    @Test
    void refuseUnCheminHorsDuDossier() {
        assertThrows(FitlyException.class, () -> stockage.resoudre("../ailleurs.txt"));
        assertThrows(FitlyException.class, () -> stockage.resoudre("C:/Windows/win.ini"));
        assertThrows(FitlyException.class, () -> stockage.cheminPhotoDetouree("../photo"));
    }

    @Test
    void effaceSeulementLesPhotosDemandees() throws IOException {
        String supprime = id();
        String garde = id();
        for (String id : List.of(supprime, garde)) {
            Files.writeString(stockage.cheminPhoto(id), "photo");
            Files.writeString(stockage.cheminPhotoDetouree(id), "photo");
        }

        stockage.supprimerFichiers(supprime);

        assertFalse(Files.exists(stockage.cheminPhoto(supprime)));
        assertFalse(Files.exists(stockage.cheminPhotoDetouree(supprime)));
        assertTrue(Files.exists(stockage.cheminPhoto(garde)));
        assertTrue(Files.exists(stockage.cheminPhotoDetouree(garde)));
    }

    private boolean copieExiste(String contenu) throws IOException {
        try (var fichiers = Files.newDirectoryStream(dossier, "fitly-corrompu-*.json")) {
            for (Path copie : fichiers) {
                if (Files.readString(copie).equals(contenu)) {
                    return true;
                }
            }
        }
        return false;
    }

    private String vetementJson(String id, String nom) {
        return """
                {"consentementPhotos": false, "semaine": {}, "vetements": [{"id": "%s", "categorie": "HAUT",
                 "nom": "%s", "couleur": "Noir", "saison": "ETE", "propre": true,
                 "dernierPort": null}]}""".formatted(id, nom);
    }

    private String id() {
        return UUID.randomUUID().toString();
    }

    @Test
    void ouvreUneArchiveSansLaLaisserEcrireAilleurs() throws IOException {
        Path dedans = Files.createDirectory(dossier.resolve("dedans"));

        assertEquals(List.of(dedans.resolve("a.obj"), dedans.resolve("b.jpg")),
                StockageFichiers.extraireZip(creerZip("a.obj", "textures/b.jpg"), dedans));
        assertThrows(FitlyException.class, () -> StockageFichiers.extraireZip(creerZip("../pirate.txt"), dedans));
        assertFalse(Files.exists(dossier.resolve("pirate.txt")));
    }

    private byte[] creerZip(String... noms) throws IOException {
        ByteArrayOutputStream sortie = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(sortie)) {
            for (String nom : noms) {
                zip.putNextEntry(new ZipEntry(nom));
                zip.write("contenu".getBytes());
            }
        }
        return sortie.toByteArray();
    }
}
