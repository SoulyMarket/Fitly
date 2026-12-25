package fr.fitly.service;

import fr.fitly.modele.FitlyException;
import fr.fitly.persistance.StockageFichiers;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.DoubleConsumer;
import java.time.Duration;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Crée un modèle 3D avec Tripo : envoi de l'image, création, conversion en OBJ, téléchargement.
 */
public class GenerateurTripo implements GenerateurModele3D {

    private static final String URL_API = "https://openapi.tripo3d.ai/v3";
    private static final String VERSION_MODELE = "v3.5-20261108";
    /** Assez pour reconnaître une personne, et JavaFX tourne encore le modèle sans ralentir. */
    private static final int FACES_MAX = 50_000;
    private static final int TAILLE_TEXTURE = 2048;
    private static final int TAILLE_FICHIER_MAX = 150 * 1024 * 1024;
    private static final Duration PAUSE = Duration.ofSeconds(2);
    private static final int VERIFICATIONS_MAX = 300;
    /** Garde le numéro de la commande payée, pour la reprendre après une coupure. */
    private static final String FICHIER_COMMANDE = "commande-tripo.txt";

    private final ClientHttp http;
    private final Duration pause;
    private final ObjectMapper mapper = JsonMapper.builder().build();

    /**
     * @param http accès au réseau
     */
    public GenerateurTripo(ClientHttp http) {
        this(http, PAUSE);
    }

    /** Pour les tests, qui n'ont pas besoin d'attendre entre deux vérifications. */
    GenerateurTripo(ClientHttp http, Duration pause) {
        this.http = http;
        this.pause = pause;
    }

    @Override
    public void genererModele(Path image, Path dossierSortie, BiConsumer<Double, String> suivi) {
        Path commande = dossierSortie.resolve(FICHIER_COMMANDE);
        try {
            if (!Files.exists(commande)) {
                suivi.accept(0.02, "Envoi de l'image à Tripo…");
                Files.writeString(commande, commanderModele(envoyerImage(image)));
            }
            String numero = Files.readString(commande);
            attendre(numero, commande,
                    avancement -> suivi.accept(0.05 + 0.75 * avancement, "Création du modèle 3D…"));
            String conversion = commanderConversion(numero);
            String url = attendre(conversion, commande,
                    avancement -> suivi.accept(0.80 + 0.15 * avancement, "Conversion du modèle…"))
                    .path("output").path("model_url").asString("");
            suivi.accept(0.96, "Téléchargement…");
            enregistrer(http.telecharger(URI.create(url), TAILLE_FICHIER_MAX), dossierSortie);
        } catch (IOException e) {
            throw new FitlyException("Le modèle 3D n'a pas pu être enregistré.", e);
        } catch (JacksonException | IllegalArgumentException e) {
            throw new FitlyException("La réponse de Tripo est illisible.", e);
        }
    }

    private String envoyerImage(Path image) {
        return lireDonnees(http.postFichier(adresse("/files"), entetes(), "file", image), "file_token");
    }

    private String commanderModele(String jeton) {
        ObjectNode demande = mapper.createObjectNode().put("input", jeton).put("model", VERSION_MODELE)
                .put("texture", true).put("pbr", false).put("face_limit", FACES_MAX);
        return lireDonnees(poster("/generation/image-to-model", demande), "task_id");
    }

    private String commanderConversion(String numero) {
        ObjectNode demande = mapper.createObjectNode().put("input", numero).put("format", "OBJ")
                .put("texture_size", TAILLE_TEXTURE).put("texture_format", "JPEG");
        return lireDonnees(poster("/models/convert", demande), "task_id");
    }

    /** Interroge Tripo jusqu'à la fin de la commande. */
    private JsonNode attendre(String numero, Path commande, DoubleConsumer avancement)
            throws IOException {
        for (int i = 0; i < VERIFICATIONS_MAX; i++) {
            JsonNode tache = verifier(http.get(adresse("/tasks/" + numero), entetes()));
            switch (tache.path("status").asString("")) {
                case "success" -> {
                    return tache;
                }
                case "failed", "cancelled", "banned", "expired" -> {
                    // Reprendre une commande ratée ne servirait à rien : la prochaine fois sera neuve.
                    Files.deleteIfExists(commande);
                    throw new FitlyException("Tripo n'a pas réussi à créer le modèle 3D. Réessayez.");
                }
                default -> avancement.accept(tache.path("progress").asDouble(0) / 100);
            }
            dormir();
        }
        throw new FitlyException("Tripo met trop de temps. Réessayez plus tard : votre commande est gardée.");
    }

    private void dormir() {
        try {
            Thread.sleep(pause);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new FitlyException("L'opération a été interrompue.", e);
        }
    }

    private void enregistrer(byte[] fichier, Path dossier) throws IOException {
        Path modele = dossier.resolve(NOM_MODELE);
        // La documentation ne précise pas le format : une archive ZIP commence toujours par « PK ».
        boolean estZip = fichier.length > 2 && fichier[0] == 'P' && fichier[1] == 'K';
        if (!estZip) {
            Files.write(modele, fichier);
            return;
        }
        List<Path> extraits = StockageFichiers.extraireZip(fichier, dossier);
        Path obj = extraits.stream().filter(chemin -> chemin.toString().toLowerCase().endsWith(".obj")).findFirst()
                .orElseThrow(() -> new FitlyException("Tripo n'a pas envoyé de modèle OBJ."));
        Files.move(obj, modele, StandardCopyOption.REPLACE_EXISTING);
    }

    private String poster(String chemin, ObjectNode demande) {
        return http.postJson(adresse(chemin), entetes(), mapper.writeValueAsString(demande));
    }

    private String lireDonnees(String reponse, String champ) {
        String valeur = verifier(reponse).path(champ).asString("");
        // Cette valeur servira dans une adresse : on n'accepte que des caractères simples.
        if (!valeur.matches("[A-Za-z0-9_-]{1,200}")) {
            throw new FitlyException("La réponse de Tripo est illisible.");
        }
        return valeur;
    }

    /** Tripo signale certaines erreurs par un code différent de 0 dans une réponse normale. */
    private JsonNode verifier(String reponse) {
        JsonNode json = mapper.readTree(reponse);
        if (json.path("code").asInt(-1) != 0) {
            throw new FitlyException("Tripo a refusé la demande (code " + json.path("code").asInt(-1) + ").");
        }
        return json.path("data");
    }

    private URI adresse(String chemin) {
        return URI.create(URL_API + chemin);
    }

    private Map<String, String> entetes() {
        return Map.of("Authorization", "Bearer " + http.exigerCle("TRIPO_API_KEY"));
    }
}
