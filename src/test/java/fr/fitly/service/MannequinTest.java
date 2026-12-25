package fr.fitly.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.fitly.modele.Categorie;
import fr.fitly.modele.Saison;
import fr.fitly.modele.Vetement;
import fr.fitly.persistance.DepotFitly;
import fr.fitly.persistance.MaillageObj;
import fr.fitly.persistance.StockageFichiers;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Vérifie que le mannequin de la démo porte les vêtements choisis. */
class MannequinTest {

    @TempDir
    private Path dossier;
    private final ServicesDemo demo = new ServicesDemo();
    private List<Vetement> garderobe;

    @BeforeEach
    void installerLaDemo() {
        Path destination = dossier.resolve("demo");
        ServicesDemo.installer(destination);
        garderobe = new DepotFitly(new StockageFichiers(destination)).charger().getVetements();
    }

    @Test
    void chaqueVetementDeLaDemoAUnModele() {
        assertEquals(8, garderobe.size());
        assertTrue(garderobe.stream().allMatch(ServicesDemo::aUnModele3D));
    }

    @Test
    void unVetementRemplaceLaPeauDeSaCategorie() {
        List<MaillageObj> nu = demo.habillerMannequin(List.of());
        List<MaillageObj> avecHaut = demo.habillerMannequin(List.of(trouver(Categorie.HAUT)));

        assertEquals(4, nu.size());
        assertEquals(4, avecHaut.size());
        assertEquals(3, avecHaut.stream().filter(nu::contains).count());
    }

    @Test
    void sousUneVesteSeulLeColDuHautEstGarde() {
        Vetement haut = trouver(Categorie.HAUT);
        MaillageObj entier = demo.habillerMannequin(List.of(haut)).get(1);
        List<MaillageObj> avecVeste = demo.habillerMannequin(List.of(haut, trouver(Categorie.VESTE)));

        assertEquals(5, avecVeste.size());
        assertTrue(avecVeste.get(1).faces().length < entier.faces().length);
    }

    @Test
    void unVetementSansModeleEstIgnore() {
        Vetement inconnu = Vetement.creer(Categorie.HAUT, UUID.randomUUID().toString(), "Pull", "Bleu", Saison.HIVER);

        assertFalse(ServicesDemo.aUnModele3D(inconnu));
        assertEquals(demo.habillerMannequin(List.of()), demo.habillerMannequin(List.of(inconnu)));
    }

    private Vetement trouver(Categorie categorie) {
        return garderobe.stream().filter(vetement -> vetement.getCategorie() == categorie).findFirst().orElseThrow();
    }
}
