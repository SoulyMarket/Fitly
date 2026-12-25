package fr.fitly.ui;

import fr.fitly.modele.Categorie;
import fr.fitly.modele.Saison;
import fr.fitly.modele.Vetement;
import fr.fitly.service.ServiceFitly;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import javafx.concurrent.Task;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Écran « Ajouter » : on dépose une photo à gauche, on décrit le vêtement à droite.
 */
public class VueAjout extends BorderPane {

    private final ServiceFitly service;
    private final Runnable apresAjout;
    private final ZoneDepot zoneDepot = new ZoneDepot("DÉPOSEZ UNE PHOTO", List.of(
            "ou cliquez pour en choisir une", "JPG ou PNG, 10 Mo maximum",
            "Pour un bon détourage : un mur uni, d'une autre couleur que le vêtement"), this::importer);
    private final TextField nom = Outils.champ("Pull en laine", Vetement.LONGUEUR_MAX_NOM);
    private final TextField couleur = Outils.champ("Bleu marine", Vetement.LONGUEUR_MAX_COULEUR);
    private final ToggleGroup categories = new ToggleGroup();
    /** Noms des saisons, dans le même ordre que l'énumération. */
    private final ComboBox<String> saison = new ComboBox<>();
    private final Button enregistrer = Outils.bouton("ENREGISTRER", "bouton-principal", this::enregistrer);
    private final Label information = Outils.texte("aide", "");
    /** Vrai si l'utilisateur a refusé l'envoi : on ne lui repose pas la question à chaque photo. */
    private boolean envoiRefuse;
    /** Photo importée mais pas encore enregistrée, {@code null} s'il n'y en a pas. */
    private String idPhoto;

    /**
     * @param service   actions de l'application
     * @param apresAjout action à faire quand un vêtement vient d'être ajouté
     */
    public VueAjout(ServiceFitly service, Runnable apresAjout) {
        this.service = service;
        this.apresAjout = apresAjout;
        getStyleClass().add("vue-ajout");
        setCenter(zoneDepot);
        HBox actions = new HBox(enregistrer);
        actions.getStyleClass().add("actions-ajout");
        setRight(Outils.panneau(
                Outils.texte("nom", "NOUVELLE PIÈCE"), construireFormulaire(), actions, information));
        montrerPhoto(null);
        remplir("", Categorie.HAUT, "", Saison.TOUTES_SAISONS);
    }

    private VBox construireFormulaire() {
        FlowPane boutons = new FlowPane(8, 8);
        for (Categorie categorie : Categorie.values()) {
            ToggleButton bouton = new ToggleButton(categorie.getLibelle().toUpperCase(Locale.FRENCH));
            bouton.getStyleClass().setAll("toggle-button", "pastille");
            bouton.setUserData(categorie);
            bouton.setToggleGroup(categories);
            // Recliquer sur la catégorie choisie ne doit pas la désélectionner.
            bouton.setOnAction(evenement -> bouton.setSelected(true));
            boutons.getChildren().add(bouton);
        }
        for (Saison valeur : Saison.values()) {
            saison.getItems().add(valeur.getLibelle());
        }
        saison.setMaxWidth(Double.MAX_VALUE);
        VBox formulaire = new VBox(creerRubrique("NOM", nom), creerRubrique("CATÉGORIE", boutons),
                creerRubrique("COULEUR", couleur), creerRubrique("SAISON", saison));
        formulaire.getStyleClass().add("formulaire");
        return formulaire;
    }

    private VBox creerRubrique(String titre, Node champ) {
        Label label = Outils.texte("titre-ligne", titre);
        label.setLabelFor(champ);
        return new VBox(7, label, champ);
    }

    private void importer(Path source) {
        Task<String> tache = Outils.lancer(suivi -> service.importerPhoto(source), nouvelId -> {
            if (idPhoto != null) {
                service.abandonnerPhoto(idPhoto);
            }
            montrerPhoto(nouvelId);
            suggerer(nouvelId);
        });
        zoneDepot.attendrePendant(tache.runningProperty());
    }

    /** Demande à l'IA de remplir le formulaire. Un échec n'est pas grave : on le remplit à la main. */
    private void suggerer(String id) {
        if (envoiRefuse || !estVide()) {
            return;
        }
        if (!Outils.obtenirAccord(service)) {
            envoiRefuse = true;
            information.setText("Remplissez la fiche à la main.");
            return;
        }
        information.setText("L'IA regarde votre photo…");
        Outils.lancer(suivi -> service.suggerer(id), propose -> {
            // L'utilisateur a pu changer de photo ou commencer à écrire entre-temps.
            if (id.equals(idPhoto) && estVide()) {
                remplir(propose.getNom(), propose.getCategorie(), propose.getCouleur(), propose.getSaison());
                information.setText("Proposé par l'IA : vérifiez avant d'enregistrer.");
            }
        }, erreur -> information.setText("Suggestion impossible : remplissez la fiche à la main."));
    }

    private void montrerPhoto(String id) {
        idPhoto = id;
        zoneDepot.montrer(id == null ? null
                : Outils.photo(service.cheminPhoto(id)));
        enregistrer.setDisable(id == null);
    }

    private boolean estVide() {
        return nom.getText().isBlank() && couleur.getText().isBlank();
    }

    private void remplir(String texteNom, Categorie categorie, String texteCouleur, Saison valeurSaison) {
        nom.setText(texteNom);
        couleur.setText(texteCouleur);
        saison.getSelectionModel().select(valeurSaison.ordinal());
        categories.getToggles().stream().filter(bouton -> bouton.getUserData() == categorie)
                .forEach(categories::selectToggle);
    }

    private void enregistrer() {
        Outils.tenter(() -> {
            Categorie categorie = (Categorie) categories.getSelectedToggle().getUserData();
            service.ajouter(Vetement.creer(
                    categorie, idPhoto, nom.getText(), couleur.getText(),
                    Saison.values()[saison.getSelectionModel().getSelectedIndex()]));
            montrerPhoto(null);
            remplir("", Categorie.HAUT, "", Saison.TOUTES_SAISONS);
            information.setText("");
            apresAjout.run();
        });
    }
}
