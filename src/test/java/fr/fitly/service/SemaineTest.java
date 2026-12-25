package fr.fitly.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.fitly.modele.Categorie;
import fr.fitly.modele.FitlyException;
import fr.fitly.modele.GardeRobe;
import fr.fitly.modele.Saison;
import fr.fitly.modele.Tenue;
import fr.fitly.modele.Vetement;
import fr.fitly.persistance.DepotFitly;
import fr.fitly.persistance.StockageFichiers;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Vérifie « Surprends-moi », la règle des 3 jours et la sauvegarde de la semaine. */
class SemaineTest {

    private static final LocalDate LUNDI = LocalDate.of(2026, 12, 21);

    @TempDir
    private Path dossier;
    private DepotFitly depot;
    private ServiceFitly service;
    private Vetement hautA;
    private Vetement hautB;

    @BeforeEach
    void preparer() {
        StockageFichiers stockage = new StockageFichiers(dossier);
        depot = new DepotFitly(stockage);
        // Une graine fixe donne toujours les mêmes tirages : le test est prévisible.
        service = new ServiceFitly(stockage, new ServicesDemo(), new ServicesDemo(), new Random(1));
        hautA = ajouter(Categorie.HAUT);
        hautB = ajouter(Categorie.HAUT);
        ajouter(Categorie.BAS);
        ajouter(Categorie.CHAUSSURES);
        ajouter(Categorie.VESTE);
    }

    @Test
    void neProposeJamaisUnVetementSale() {
        hautA.setPropre(false);

        for (int tirage = 0; tirage < 30; tirage++) {
            assertFalse(tirer(LUNDI).contient(hautA.getId()));
        }
    }

    @Test
    void porteLeLundiEstExcluJusquAuJeudiPuisDeNouveauPossible() {
        hautB.setPropre(false);
        hautA.porter(LUNDI);

        for (int jour = 0; jour <= 3; jour++) {
            LocalDate date = LUNDI.plusDays(jour);
            assertThrows(FitlyException.class, () -> tirer(date), "exclu le " + date);
        }
        assertTrue(tirer(LUNDI.plusDays(4)).contient(hautA.getId()));
    }

    @Test
    void varieLesTenuesEtNAjoutePasToujoursUneVeste() {
        Set<Integer> nombresDePieces = new HashSet<>();
        Set<Boolean> hauts = new HashSet<>();
        for (int tirage = 0; tirage < 50; tirage++) {
            Tenue tenue = tirer(LUNDI);
            nombresDePieces.add(tenue.getPieces().size());
            hauts.add(tenue.contient(hautA.getId()));
        }

        assertEquals(Set.of(3, 4), nombresDePieces);
        assertEquals(Set.of(true, false), hauts);
    }

    @Test
    void expliqueCeQuiManque() {
        hautA.setPropre(false);
        hautB.setPropre(false);

        FitlyException erreur = assertThrows(FitlyException.class, () -> tirer(LUNDI));

        assertTrue(erreur.getMessage().contains("haut"));
    }

    @Test
    void laSemaineEtLesPortsSontSauvegardes() {
        service.surprendre(DayOfWeek.MONDAY, LUNDI);
        service.surprendre(DayOfWeek.TUESDAY, LUNDI);
        service.vider(DayOfWeek.TUESDAY);
        service.porter(service.getTenue(DayOfWeek.MONDAY).orElseThrow().getPieces(), LUNDI);

        GardeRobe relues = depot.charger();
        assertTrue(relues.getTenue(DayOfWeek.TUESDAY).isEmpty());
        Tenue relue = relues.getTenue(DayOfWeek.MONDAY).orElseThrow();
        assertTrue(relue.getPieces().stream().allMatch(piece -> piece.getDernierPort().orElseThrow().equals(LUNDI)));
    }

    private Tenue tirer(LocalDate date) {
        service.surprendre(DayOfWeek.MONDAY, date);
        return service.getTenue(DayOfWeek.MONDAY).orElseThrow();
    }

    private Vetement ajouter(Categorie categorie) {
        Vetement vetement = Vetement.creer(categorie, UUID.randomUUID().toString(), "Nom", "Noir", Saison.ETE);
        service.ajouter(vetement);
        return vetement;
    }
}
