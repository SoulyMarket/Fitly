package fr.fitly.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.fitly.modele.Categorie;
import fr.fitly.modele.FitlyException;
import fr.fitly.modele.Saison;
import fr.fitly.modele.Tenue;
import fr.fitly.modele.Vetement;
import fr.fitly.persistance.DepotFitly;
import fr.fitly.persistance.StockageFichiers;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import java.util.function.BiConsumer;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Vérifie que chaque étape payante n'est faite qu'une fois par tenue. */
class EssayageTest {

    private static final BiConsumer<Double, String> SANS_SUIVI = (fraction, message) -> { };

    @TempDir
    private Path dossier;
    private Path photo;
    private DepotFitly depot;
    private ServiceFitly service;
    private Tenue tenue;
    private int imagesPayees;
    private int modelesPayes;
    private boolean pannePourLeModele;

    @BeforeEach
    void preparer() throws IOException {
        photo = dossier.resolve("photo.png");
        ImageIO.write(new BufferedImage(30, 30, BufferedImage.TYPE_INT_RGB), "png", photo.toFile());
        StockageFichiers stockage = new StockageFichiers(dossier.resolve("fitly"));
        depot = new DepotFitly(stockage);
        FauxServices faux = new FauxServices();
        service = new ServiceFitly(stockage, faux, faux, new Random());
        for (Categorie categorie : List.of(Categorie.HAUT, Categorie.BAS, Categorie.CHAUSSURES)) {
            service.ajouter(Vetement.creer(
                    categorie, service.importerPhoto(photo), "Nom", "Noir", Saison.ETE));
        }
        tenue = Tenue.composer(service.getVetements(), null);
    }

    @Test
    void uneTenueDejaEssayeeNEstPasRepayee() {
        service.changerMaPhoto(photo);
        assertFalse(service.estDejaEssayee(tenue));

        service.essayer(tenue, SANS_SUIVI);
        service.essayer(tenue, SANS_SUIVI);

        assertTrue(service.estDejaEssayee(tenue));
        assertEquals(1, imagesPayees);
        assertEquals(1, modelesPayes);
    }

    @Test
    void apresUnePanneDeTripoLImageEstGardee() {
        service.changerMaPhoto(photo);
        pannePourLeModele = true;
        assertThrows(FitlyException.class, () -> service.essayer(tenue, SANS_SUIVI));
        assertFalse(service.estDejaEssayee(tenue));
        assertTrue(service.getImage(tenue).isPresent());

        pannePourLeModele = false;
        service.essayer(tenue, SANS_SUIVI);

        assertEquals(1, imagesPayees);
        assertEquals(1, modelesPayes);
    }

    @Test
    void refuseSansPhotoDeLaPersonne() {
        assertThrows(FitlyException.class, () -> service.essayer(tenue, SANS_SUIVI));
        assertEquals(0, imagesPayees);
    }

    @Test
    void supprimerUnVetementOuChangerDePhotoEffaceLesEssayages() throws IOException {
        service.changerMaPhoto(photo);
        service.essayer(tenue, SANS_SUIVI);
        service.changerMaPhoto(photo);
        assertFalse(service.estDejaEssayee(tenue));
        assertEquals(0, compterDossiers());

        service.essayer(tenue, SANS_SUIVI);
        service.supprimer(tenue.getPieces().getFirst().getId());

        assertEquals(0, compterDossiers());
    }

    @Test
    void lAccordEstEnregistre() {
        assertFalse(depot.charger().aDonneSonAccord());
        service.donnerAccord();
        assertTrue(depot.charger().aDonneSonAccord());
    }

    private long compterDossiers() throws IOException {
        try (var dossiers = Files.list(dossier.resolve("fitly/essayages"))) {
            return dossiers.count();
        }
    }

    /** Compte les appels payants au lieu de les faire. */
    private final class FauxServices extends ServicesDemo {

        @Override
        public void habiller(Path personne, List<Path> vetements, Path sortie) {
            assertEquals(3, vetements.size());
            imagesPayees++;
            ecrire(sortie, "image");
        }

        @Override
        public void genererModele(Path image, Path sortie, BiConsumer<Double, String> suivi) {
            assertTrue(Files.exists(image));
            if (pannePourLeModele) {
                throw new FitlyException("panne");
            }
            modelesPayes++;
            ecrire(sortie.resolve(NOM_MODELE), "v 0 0 0\nv 1 0 0\nv 0 1 0\nf 1 2 3\n");
        }

        private void ecrire(Path fichier, String contenu) {
            try {
                Files.writeString(fichier, contenu);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }
}
