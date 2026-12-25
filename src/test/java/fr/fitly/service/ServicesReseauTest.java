package fr.fitly.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.fitly.modele.FitlyException;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Vérifie les échanges avec Gemini et Tripo, avec un faux réseau : rien n'est envoyé ni payé. */
class ServicesReseauTest {

    @TempDir
    private Path dossier;
    private Path image;
    private final FauxReseau reseau = new FauxReseau();
    private final GenerateurTripo tripo =
            new GenerateurTripo(reseau, Duration.ZERO);

    @BeforeEach
    void preparer() throws IOException {
        image = dossier.resolve("image.png");
        ImageIO.write(new BufferedImage(20, 30, BufferedImage.TYPE_INT_ARGB), "png", image.toFile());
    }

    @Test
    void tripoCreePuisConvertitLeModele() throws IOException {
        reseau.repondre("{\"code\":0,\"data\":{\"file_token\":\"file_1\"}}",
                "{\"code\":0,\"data\":{\"task_id\":\"tache1\"}}",
                "{\"code\":0,\"data\":{\"status\":\"running\",\"progress\":40}}",
                "{\"code\":0,\"data\":{\"status\":\"success\"}}",
                "{\"code\":0,\"data\":{\"task_id\":\"tache2\"}}",
                "{\"code\":0,\"data\":{\"status\":\"success\",\"output\":{\"model_url\":\"https://x.fr/m\"}}}");
        List<Double> avancement = new ArrayList<>();

        tripo.genererModele(image, dossier, (fraction, message) -> avancement.add(fraction));

        assertEquals("v 0 0 0", Files.readString(dossier.resolve("modele.obj")));
        assertEquals(avancement.stream().sorted().toList(), avancement);
        assertTrue(reseau.demandes.get(4).contains("\"format\":\"OBJ\""));
    }

    @Test
    void tripoReprendUneCommandeDejaPayee() throws IOException {
        Files.writeString(dossier.resolve("commande-tripo.txt"), "tache1");
        reseau.repondre("{\"code\":0,\"data\":{\"status\":\"success\"}}",
                "{\"code\":0,\"data\":{\"task_id\":\"tache2\"}}",
                "{\"code\":0,\"data\":{\"status\":\"success\",\"output\":{\"model_url\":\"https://x.fr/m\"}}}");

        tripo.genererModele(image, dossier, (fraction, message) -> { });

        assertTrue(reseau.demandes.getFirst().endsWith("/tasks/tache1"));
    }

    @Test
    void tripoSignaleUnEchecEtOublieLaCommande() throws IOException {
        Files.writeString(dossier.resolve("commande-tripo.txt"), "tache1");
        reseau.repondre("{\"code\":0,\"data\":{\"status\":\"failed\"}}");

        assertThrows(FitlyException.class, () -> tripo.genererModele(image, dossier, (fraction, message) -> { }));
        assertFalse(Files.exists(dossier.resolve("commande-tripo.txt")));
    }

    @Test
    void geminiRenvoieLImageSansConserverLaDemande() throws IOException {
        reseau.repondre("""
                {"steps": [{"type": "thought", "content": []}, {"type": "model_output", "content": [
                 {"type": "text", "text": "Voici"}, {"type": "image", "data": "%s"}]}]}"""
                .formatted(Base64.getEncoder().encodeToString(Files.readAllBytes(image))));

        Path sortie = dossier.resolve("tenue.png");
        new StylisteGemini(reseau).habiller(image, List.of(image, image), sortie);

        assertEquals(20, ImageIO.read(sortie.toFile()).getWidth());
        assertTrue(reseau.demandes.getFirst().contains("\"store\":false"));
    }

    @Test
    void geminiSansImageDonneUneErreurClaire() {
        reseau.repondre("{\"status\": \"incomplete\", \"steps\": []}");

        assertThrows(FitlyException.class,
                () -> new StylisteGemini(reseau).habiller(image, List.of(image), dossier.resolve("tenue.png")));
    }

    @Test
    void uneCleAbsenteEstExpliqueeEtUneCleNApparaitJamais() {
        FitlyException absente = assertThrows(FitlyException.class,
                () -> new ClientHttp(nom -> null).exigerCle("TRIPO_API_KEY"));
        assertTrue(absente.getMessage().contains("TRIPO_API_KEY"));

        reseau.repondre("{\"code\":2010,\"message\":\"Insufficient balance\"}");
        FitlyException refus = assertThrows(FitlyException.class,
                () -> tripo.genererModele(image, dossier, (fraction, message) -> { }));
        assertFalse(refus.getMessage().contains("cle-secrete"));
    }

    @Test
    void refuseUneAdresseNonSecurisee() {
        assertThrows(FitlyException.class,
                () -> new ClientHttp(nom -> null).get(URI.create("http://exemple.fr"), Map.of()));
    }
}
