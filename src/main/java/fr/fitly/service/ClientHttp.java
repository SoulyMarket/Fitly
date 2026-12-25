package fr.fitly.service;

import fr.fitly.modele.FitlyException;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * Seul point de sortie vers Internet : HTTPS obligatoire, durée et taille limitées.
 */
public class ClientHttp {

    private static final Duration DELAI_CONNEXION = Duration.ofSeconds(15);
    /** Large, car créer une image peut prendre plus d'une minute. */
    private static final Duration DELAI_REPONSE = Duration.ofMinutes(3);
    private static final int TENTATIVES_MAX = 3;
    private static final int TAILLE_REPONSE_MAX = 60 * 1024 * 1024;

    // Les redirections restent refusées (réglage par défaut) : une clé ne peut pas partir vers un autre site.
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(DELAI_CONNEXION).build();

    private final UnaryOperator<String> environnement;

    /**
     * @param environnement donne la valeur d'une variable, {@code System::getenv} dans l'application
     */
    public ClientHttp(UnaryOperator<String> environnement) {
        this.environnement = environnement;
    }

    /**
     * Lit la clé d'un service. Elle n'est jamais écrite dans le code, un message ou un journal.
     *
     * @param nom nom de la variable d'environnement
     * @return la clé
     * @throws FitlyException si la clé est absente
     */
    public String exigerCle(String nom) {
        String cle = environnement.apply(nom);
        if (cle == null || cle.isBlank()) {
            throw new FitlyException("La clé " + nom + " est absente. Ajoutez-la aux variables d'environnement"
                    + " puis relancez Fitly, ou utilisez la démo.");
        }
        return cle.strip();
    }

    /**
     * Lit une ressource. En cas de panne passagère, essaie trois fois.
     *
     * @param uri     adresse HTTPS
     * @param entetes en-têtes, dont la clé
     * @return le texte reçu
     */
    public String get(URI uri, Map<String, String> entetes) {
        HttpRequest requete = preparer(uri, entetes).GET().build();
        return new String(envoyer(requete, TAILLE_REPONSE_MAX), StandardCharsets.UTF_8);
    }

    /**
     * Envoie du JSON. Répété seulement si le service dit qu'il est saturé : il n'a alors rien fait ni
     * facturé. Après une coupure, on ne sait pas s'il a travaillé, donc on ne risque pas de payer deux fois.
     *
     * @param uri     adresse HTTPS
     * @param entetes en-têtes, dont la clé
     * @param json    contenu à envoyer
     * @return le texte reçu
     */
    public String postJson(URI uri, Map<String, String> entetes, String json) {
        HttpRequest requete = preparer(uri, entetes).header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString(json)).build();
        return new String(envoyer(requete, TAILLE_REPONSE_MAX), StandardCharsets.UTF_8);
    }

    /**
     * Envoie un fichier PNG, comme le ferait un formulaire de page web.
     *
     * @param uri     adresse HTTPS
     * @param entetes en-têtes, dont la clé
     * @param champ   nom du champ attendu par le service
     * @param fichier image PNG
     * @return le texte reçu
     */
    public String postFichier(URI uri, Map<String, String> entetes, String champ, Path fichier) {
        // La frontière sépare les parties du formulaire : elle ne doit pas apparaître dans l'image.
        String frontiere = "fitly-" + UUID.randomUUID();
        String debut = "--" + frontiere + "\r\nContent-Disposition: form-data; name=\"" + champ
                + "\"; filename=\"image.png\"\r\nContent-Type: image/png\r\n\r\n";
        String fin = "\r\n--" + frontiere + "--\r\n";
        try {
            HttpRequest requete = preparer(uri, entetes)
                    .header("Content-Type", "multipart/form-data; boundary=" + frontiere)
                    .POST(BodyPublishers.ofByteArrays(List.of(debut.getBytes(StandardCharsets.UTF_8),
                            Files.readAllBytes(fichier), fin.getBytes(StandardCharsets.UTF_8))))
                    .build();
            return new String(envoyer(requete, TAILLE_REPONSE_MAX), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new FitlyException("L'image à envoyer est illisible.", e);
        }
    }

    /**
     * Télécharge un fichier.
     *
     * @param uri       adresse HTTPS
     * @param tailleMax taille maximale acceptée, en octets
     * @return le contenu du fichier
     */
    public byte[] telecharger(URI uri, int tailleMax) {
        return envoyer(preparer(uri, Map.of()).GET().build(), tailleMax);
    }

    private HttpRequest.Builder preparer(URI uri, Map<String, String> entetes) {
        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            throw new FitlyException("Une adresse non sécurisée a été refusée.");
        }
        HttpRequest.Builder requete = HttpRequest.newBuilder(uri).timeout(DELAI_REPONSE);
        entetes.forEach(requete::header);
        return requete;
    }

    private byte[] envoyer(HttpRequest requete, int tailleMax) {
        boolean lecture = requete.method().equals("GET");
        try {
            for (int tentative = 1; ; tentative++) {
                boolean derniere = tentative == TENTATIVES_MAX;
                try {
                    HttpResponse<InputStream> reponse = client.send(requete, BodyHandlers.ofInputStream());
                    byte[] contenu = lireAvecLimite(reponse.body(), tailleMax);
                    if (reponse.statusCode() == 200) {
                        return contenu;
                    }
                    if (derniere || !peutRepeter(reponse.statusCode(), lecture)) {
                        throw refuser(requete, reponse.statusCode(), contenu);
                    }
                } catch (IOException e) {
                    if (derniere || !lecture) {
                        throw new FitlyException("Connexion impossible. Vérifiez Internet et réessayez.", e);
                    }
                }
                // On laisse de plus en plus de temps au service : 2 puis 4 secondes.
                Thread.sleep(Duration.ofSeconds(2L * tentative));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new FitlyException("L'opération a été interrompue.", e);
        }
    }

    private byte[] lireAvecLimite(InputStream flux, int tailleMax) throws IOException {
        try (flux) {
            byte[] contenu = flux.readNBytes(tailleMax);
            if (flux.read() != -1) {
                throw new FitlyException("Le fichier reçu est trop volumineux.");
            }
            return contenu;
        }
    }

    private boolean peutRepeter(int statut, boolean lecture) {
        boolean sature = statut == 429 || statut == 503;
        return sature || lecture && statut >= 500;
    }

    private FitlyException refuser(HttpRequest requete, int statut, byte[] contenu) {
        // Le détail va dans le terminal pour comprendre la panne. Il ne contient jamais la clé.
        String detail = new String(contenu, 0, Math.min(contenu.length, 500), StandardCharsets.UTF_8);
        System.getLogger("fitly").log(System.Logger.Level.WARNING,
                "{0} a répondu {1} : {2}", requete.uri().getHost(), String.valueOf(statut), detail);
        // Google signale une mauvaise clé par un code 400, d'où la recherche dans le texte.
        if (statut == 401 || statut == 403 || detail.contains("API_KEY_INVALID")) {
            return new FitlyException("Le service a refusé la clé, ou votre compte n'a plus de crédits.");
        }
        if (statut == 429 && detail.contains("Free Tier")) {
            return new FitlyException("Votre compte Google gratuit ne permet pas cette demande."
                    + " Activez la facturation sur aistudio.google.com, ou utilisez la démo.");
        }
        if (statut == 429 || statut == 503) {
            return new FitlyException("Le service est saturé ou votre quota est épuisé. Réessayez plus tard.");
        }
        return new FitlyException("Le service a refusé la demande (code " + statut + ").");
    }
}
