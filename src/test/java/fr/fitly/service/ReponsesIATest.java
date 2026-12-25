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
import fr.fitly.persistance.StockageFichiers;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

/** Vérifie que les réponses de l'IA sont contrôlées avant d'être utilisées, sans appeler Internet. */
class ReponsesIATest {

    @TempDir
    private Path dossier;
    private final FauxReseau reseau = new FauxReseau();
    private final Styliste styliste = new StylisteGemini(reseau);
    private final Vetement haut = creer(Categorie.HAUT);
    private final Vetement bas = creer(Categorie.BAS);
    private final Vetement chaussures = creer(Categorie.CHAUSSURES);
    private final List<Vetement> proposes = List.of(haut, bas, chaussures);

    @Test
    void accepteUneTenueValide() {
        Tenue tenue = proposer("Une phrase.\\nEt un retour.", haut.getId(), bas.getId(), chaussures.getId());

        assertEquals(3, tenue.getPieces().size());
        assertEquals("Une phrase. Et un retour.", tenue.getRaison().orElseThrow());
        // Seules les informations utiles partent : jamais de chemin de fichier.
        assertFalse(reseau.demandes.getFirst().contains(".png"));
    }

    @Test
    void refuseUnIdentifiantInconnu() {
        assertRefusee("Oui.", haut.getId(), bas.getId(), UUID.randomUUID().toString());
    }

    @Test
    void refuseUneTenueIncompleteEnDoubleOuTropBavarde() {
        assertRefusee("Oui.", haut.getId(), bas.getId());
        assertRefusee("Oui.", haut.getId(), haut.getId(), bas.getId(), chaussures.getId());
        assertRefusee("a".repeat(201), haut.getId(), bas.getId(), chaussures.getId());
    }

    @Test
    void controleLaDescriptionDUnePhoto() throws IOException {
        Path photo = dossier.resolve("photo.png");
        ImageIO.write(new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB), "png", photo.toFile());
        String bonne = "{\"nom\":\"Pull\",\"categorie\":\"HAUT\",\"couleur\":\"Bleu\",\"saison\":\"HIVER\"}";

        reseau.repondre(emballer(bonne));
        Vetement propose = styliste.decrire("id", photo);
        assertEquals(Categorie.HAUT, propose.getCategorie());
        assertEquals("Pull", propose.getNom());

        for (String mauvaise : List.of(bonne.replace("HAUT", "CHAPEAU"), bonne.replace("Pull", ""),
                bonne.replace("\"Pull\"", "12"), bonne.replace("Pull", "a".repeat(41)), "{}")) {
            reseau.repondre(emballer(mauvaise));
            assertThrows(FitlyException.class, () -> styliste.decrire("id", photo), mauvaise);
        }
    }

    @Test
    void leStylisteNeRecoitQueLesVetementsPropresEtUneDemandeCourte() {
        List<Vetement> recus = new ArrayList<>();
        ServiceFitly service = new ServiceFitly(new StockageFichiers(dossier), new ServicesDemo() {
            @Override
            public Tenue proposer(String demande, List<Vetement> vetements) {
                recus.addAll(vetements);
                return Tenue.composer(vetements, "Parce que.");
            }
        }, new ServicesDemo(), new Random());
        Vetement sale = creer(Categorie.HAUT);
        sale.setPropre(false);
        proposes.forEach(service::ajouter);
        service.ajouter(sale);

        service.demanderAuStyliste(DayOfWeek.MONDAY, "Il fait froid");

        assertEquals(proposes, recus);
        assertTrue(service.getTenue(DayOfWeek.MONDAY).isPresent());
        assertThrows(FitlyException.class, () -> service.demanderAuStyliste(DayOfWeek.MONDAY, "  "));
        assertThrows(FitlyException.class, () -> service.demanderAuStyliste(DayOfWeek.MONDAY, "a".repeat(301)));
    }

    private void assertRefusee(String raison, String... ids) {
        assertThrows(FitlyException.class, () -> proposer(raison, ids));
    }

    private Tenue proposer(String raison, String... ids) {
        reseau.repondre(emballer(
                "{\"vetements\":[\"" + String.join("\",\"", ids) + "\"],\"raison\":\"" + raison + "\"}"));
        return styliste.proposer("Il fait froid", proposes);
    }

    /** Met un texte dans une réponse de la même forme que celles de Gemini. */
    private String emballer(String texte) {
        return JsonMapper.builder().build().writeValueAsString(Map.of("steps", List.of(Map.of(
                "type", "model_output", "content", List.of(Map.of("type", "text", "text", texte))))));
    }

    private static Vetement creer(Categorie categorie) {
        return Vetement.creer(categorie, UUID.randomUUID().toString(), "Nom", "Noir", Saison.ETE);
    }
}
