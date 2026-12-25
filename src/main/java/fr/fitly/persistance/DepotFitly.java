package fr.fitly.persistance;

import fr.fitly.modele.Categorie;
import fr.fitly.modele.FitlyException;
import fr.fitly.modele.GardeRobe;
import fr.fitly.modele.Saison;
import fr.fitly.modele.Tenue;
import fr.fitly.modele.Vetement;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Lit et écrit toutes les données de Fitly dans un fichier JSON.
 *
 * <p>Les records privés décrivent le format du fichier. Le modèle ne dépend donc pas de Jackson,
 * et chaque valeur lue repasse par les vérifications du modèle.
 */
public class DepotFitly {

    private final Path fichier;
    private String avertissement;
    private final ObjectMapper mapper =
            JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();

    /**
     * @param stockage dossier de l'application
     */
    public DepotFitly(StockageFichiers stockage) {
        this.fichier = stockage.getFichierDonnees();
    }

    /**
     * Charge les données.
     *
     * @return les données lues, vides au premier lancement ou si le fichier est abîmé
     * @throws FitlyException si le fichier ne peut pas être ouvert
     */
    public GardeRobe charger() {
        if (!Files.exists(fichier)) {
            return new GardeRobe();
        }
        byte[] contenu;
        try {
            contenu = Files.readAllBytes(fichier);
        } catch (IOException e) {
            throw new FitlyException("Le fichier de sauvegarde ne peut pas être ouvert.", e);
        }
        try {
            return depuisJson(mapper.readValue(contenu, FichierJson.class));
        } catch (JacksonException | FitlyException | NullPointerException e) {
            // NullPointerException : un champ obligatoire est absent du fichier.
            avertissement = "Le fichier de sauvegarde est abîmé. Une copie a été gardée sous le nom « "
                    + conserverCopie() + " ». Fitly démarre avec une garde-robe vide.";
            return new GardeRobe();
        }
    }

    /**
     * @return le message à montrer si la sauvegarde était abîmée
     */
    public Optional<String> getAvertissement() {
        return Optional.ofNullable(avertissement);
    }

    /**
     * Sauvegarde les données. L'ancien fichier reste intact si l'écriture échoue.
     *
     * @param gardeRobe données à sauvegarder
     */
    public synchronized void sauvegarder(GardeRobe gardeRobe) {
        Path temporaire = fichier.resolveSibling("fitly.json.tmp");
        try {
            Files.write(temporaire, mapper.writeValueAsBytes(versJson(gardeRobe)));
            Files.move(temporaire, fichier,
                    StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new FitlyException("La sauvegarde a échoué.", e);
        }
    }

    private String conserverCopie() {
        String nom = "fitly-corrompu-" + UUID.randomUUID() + ".json";
        try {
            Files.copy(fichier, fichier.resolveSibling(nom));
        } catch (IOException e) {
            throw new FitlyException("Le fichier de sauvegarde est abîmé et n'a pas pu être copié.", e);
        }
        return nom;
    }

    private FichierJson versJson(GardeRobe gardeRobe) {
        List<VetementJson> vetements = gardeRobe.getVetements().stream()
                .map(v -> new VetementJson(v.getId(), v.getCategorie(), v.getNom(), v.getCouleur(), v.getSaison(),
                        v.estPropre(), v.getDernierPort().orElse(null)))
                .toList();
        Map<DayOfWeek, TenueJson> semaine = new EnumMap<>(DayOfWeek.class);
        for (DayOfWeek jour : DayOfWeek.values()) {
            gardeRobe.getTenue(jour).ifPresent(tenue -> semaine.put(jour, new TenueJson(
                    tenue.getPieces().stream().map(Vetement::getId).toList(), tenue.getRaison().orElse(null))));
        }
        return new FichierJson(gardeRobe.aDonneSonAccord(), vetements, semaine);
    }

    private GardeRobe depuisJson(FichierJson json) {
        GardeRobe gardeRobe = new GardeRobe();
        json.vetements().forEach(vetement -> gardeRobe.ajouter(versVetement(vetement)));
        json.semaine().forEach((jour, tenue) -> gardeRobe.prevoir(jour, versTenue(tenue, gardeRobe)));
        if (json.consentementPhotos()) {
            gardeRobe.donnerAccord();
        }
        return gardeRobe;
    }

    private Vetement versVetement(VetementJson json) {
        Vetement vetement = Vetement.creer(json.categorie(), StockageFichiers.verifierId(json.id()),
                json.nom(), json.couleur(), json.saison());
        if (!json.propre()) {
            vetement.setPropre(false);
        }
        if (json.dernierPort() != null) {
            vetement.porter(json.dernierPort());
        }
        return vetement;
    }

    private Tenue versTenue(TenueJson json, GardeRobe gardeRobe) {
        List<Vetement> pieces = json.vetements().stream()
                .map(id -> gardeRobe.trouver(id)
                        .orElseThrow(() -> new FitlyException("Une tenue utilise un vêtement inconnu.")))
                .toList();
        return Tenue.composer(pieces, json.raison());
    }

    private record FichierJson(
            boolean consentementPhotos, List<VetementJson> vetements, Map<DayOfWeek, TenueJson> semaine) {
    }

    private record VetementJson(
            String id, Categorie categorie, String nom, String couleur, Saison saison,
            boolean propre, LocalDate dernierPort) {
    }

    private record TenueJson(List<String> vetements, String raison) {
    }
}
