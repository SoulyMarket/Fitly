package fr.fitly.modele;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DayOfWeek;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Vérifie les règles des tenues et des vêtements. */
class TenueTest {

    private final Vetement haut = creer(Categorie.HAUT, "h");
    private final Vetement bas = creer(Categorie.BAS, "b");
    private final Vetement chaussures = creer(Categorie.CHAUSSURES, "c");
    private final Vetement veste = creer(Categorie.VESTE, "v");

    @Test
    void laVesteEstFacultative() {
        assertEquals(3, Tenue.composer(List.of(chaussures, haut, bas), null).getPieces().size());
        assertEquals(4, Tenue.composer(List.of(veste, chaussures, haut, bas), null).getPieces().size());
    }

    @Test
    void refuseUneTenueIncompleteOuEnDouble() {
        assertThrows(FitlyException.class, () -> Tenue.composer(List.of(haut, chaussures), null));
        assertThrows(FitlyException.class,
                () -> Tenue.composer(List.of(haut, bas, chaussures, creer(Categorie.BAS, "b2")), null));
    }

    @Test
    void supprimerUnVetementAnnuleSesTenues() {
        GardeRobe gardeRobe = new GardeRobe();
        gardeRobe.prevoir(DayOfWeek.MONDAY, Tenue.composer(List.of(haut, bas, chaussures), null));
        gardeRobe.prevoir(DayOfWeek.TUESDAY, Tenue.composer(List.of(haut, bas, chaussures, veste), null));

        gardeRobe.supprimer("v");

        assertTrue(gardeRobe.getTenue(DayOfWeek.MONDAY).isPresent());
        assertTrue(gardeRobe.getTenue(DayOfWeek.TUESDAY).isEmpty());
    }

    @Test
    void refuseUnNomVideOuTropLong() {
        assertThrows(FitlyException.class, () -> new Haut("x", "  ", "Noir", Saison.ETE));
        assertThrows(FitlyException.class, () -> new Haut("x", "a".repeat(41), "Noir", Saison.ETE));
    }

    private static Vetement creer(Categorie categorie, String id) {
        return Vetement.creer(categorie, id, "Nom", "Noir", Saison.ETE);
    }
}
