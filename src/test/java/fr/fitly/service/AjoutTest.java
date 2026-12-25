package fr.fitly.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.fitly.modele.Haut;
import fr.fitly.modele.Saison;
import fr.fitly.persistance.DepotFitly;
import fr.fitly.persistance.StockageFichiers;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Vérifie l'ajout et la suppression d'un vêtement, du fichier choisi jusqu'à la sauvegarde. */
class AjoutTest {

    @TempDir
    private Path dossier;
    private Path source;
    private DepotFitly depot;
    private ServiceFitly service;

    @BeforeEach
    void preparer() throws IOException {
        source = dossier.resolve("mon nom secret.png");
        ImageIO.write(new BufferedImage(30, 30, BufferedImage.TYPE_INT_RGB), "png", source.toFile());
        StockageFichiers stockage = new StockageFichiers(dossier.resolve("fitly"));
        depot = new DepotFitly(stockage);
        service = new ServiceFitly(stockage, new ServicesDemo(), new ServicesDemo(), new Random());
    }

    @Test
    void ajoutePuisSupprimeUnVetement() throws IOException {
        String id = service.importerPhoto(source);
        service.ajouter(new Haut(id, " Pull ", "Noir", Saison.HIVER));

        assertEquals("Pull", depot.charger().trouver(id).orElseThrow().getNom());
        assertEquals(List.of(id + "-detouree.png", id + ".png"), listerPhotos());

        service.supprimer(id);

        assertTrue(depot.charger().getVetements().isEmpty());
        assertTrue(listerPhotos().isEmpty());
        assertTrue(Files.exists(source));
    }

    @Test
    void effaceUnePhotoAbandonnee() throws IOException {
        service.abandonnerPhoto(service.importerPhoto(source));

        assertTrue(listerPhotos().isEmpty());
    }

    private List<String> listerPhotos() throws IOException {
        try (Stream<Path> fichiers = Files.list(dossier.resolve("fitly/photos"))) {
            return fichiers.map(fichier -> fichier.getFileName().toString()).sorted().toList();
        }
    }
}
