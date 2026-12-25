package fr.fitly.ui;

import fr.fitly.modele.Vetement;
import fr.fitly.service.ServiceFitly;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Écran « Garde-robe » : le rail à gauche, la fiche du vêtement choisi à droite.
 */
public class VueGardeRobe extends BorderPane {

    private static final double COTE_PHOTO = 1000;
    private static final DateTimeFormatter FORMAT_DATE =
            DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH);

    /** Active un style particulier pour l'état « au linge sale ». */
    private static final PseudoClass SALE = PseudoClass.getPseudoClass("sale");

    private final ServiceFitly service;
    private final RailVetements rail = new RailVetements(numero -> selectionner(numero, true));
    private final Label numero = Outils.texte("numero", "");
    private final Label nom = Outils.texte("nom", "");
    private final Label categorie = Outils.texte("valeur", "");
    private final Label couleur = Outils.texte("valeur", "");
    private final Label saison = Outils.texte("valeur", "");
    private final Label dernierPort = Outils.texte("valeur", "");
    private final Label etat = Outils.texte("valeur", "");
    private final Label compteur = Outils.texte("compteur", "");
    private final Button linge = Outils.bouton("", "bouton-discret", this::changerProprete);
    private int index;

    /**
     * @param service actions sur la garde-robe
     */
    public VueGardeRobe(ServiceFitly service) {
        this.service = service;
        rafraichir();
    }

    /**
     * Relit la garde-robe et met l'écran à jour.
     */
    public void rafraichir() {
        List<Vetement> vetements = service.getVetements();
        if (vetements.isEmpty()) {
            setRight(null);
            setCenter(new StackPane(Outils.texte("vide", "Votre garde-robe est vide. Cliquez sur AJOUTER pour commencer.")));
            return;
        }
        rail.accrocher(vetements.stream().map(vetement -> Outils.photoReduite(
                service.cheminPhoto(vetement.getId()), COTE_PHOTO)).toList());
        setCenter(rail);
        setRight(construirePanneauDetails());
        // Après une suppression, l'ancien numéro peut dépasser la fin de la liste.
        selectionner(Math.min(index, vetements.size() - 1), false);
    }

    /**
     * Met l'écran à jour et amène au premier plan le dernier vêtement ajouté.
     */
    public void montrerDernier() {
        index = service.getVetements().size() - 1;
        rafraichir();
    }

    private void selectionner(int nouvelIndex, boolean anime) {
        index = nouvelIndex;
        rail.selectionner(index, anime);
        remplirPanneau();
    }

    private Vetement vetementChoisi() {
        return service.getVetements().get(index);
    }

    private void avancer(int pas) {
        int total = service.getVetements().size();
        selectionner(Math.floorMod(index + pas, total), true);
    }

    private void modifier(Runnable action) {
        Outils.tenter(action);
        remplirPanneau();
    }

    private void porter() {
        modifier(() -> service.porter(List.of(vetementChoisi()), LocalDate.now()));
    }

    private void changerProprete() {
        modifier(() -> service.changerProprete(vetementChoisi()));
    }

    private void supprimer() {
        if (Outils.confirmer("Supprimer « " + vetementChoisi().getNom() + " » et sa photo ?")) {
            Outils.tenter(() -> service.supprimer(vetementChoisi().getId()));
            rafraichir();
        }
    }

    private void remplirPanneau() {
        Vetement vetement = vetementChoisi();
        numero.setText("%02d".formatted(index + 1));
        nom.setText(vetement.getNom().toUpperCase(Locale.FRENCH));
        categorie.setText(vetement.getCategorie().getLibelle());
        couleur.setText(vetement.getCouleur());
        saison.setText(vetement.getSaison().getLibelle());
        dernierPort.setText(vetement.getDernierPort().map(this::ecrireDate).orElse("Jamais"));
        etat.setText(vetement.estPropre() ? "Propre" : "Au linge sale");
        etat.pseudoClassStateChanged(SALE, !vetement.estPropre());
        linge.setText(vetement.estPropre() ? "Au linge sale" : "C'est lavé");
        compteur.setText("%02d / %02d".formatted(index + 1, service.getVetements().size()));
    }

    private String ecrireDate(LocalDate date) {
        return date.equals(LocalDate.now()) ? "Aujourd'hui" : date.format(FORMAT_DATE);
    }

    private VBox construirePanneauDetails() {
        Button porter = Outils.bouton("PORTER", "bouton-principal", this::porter);
        Button supprimer = Outils.bouton("Supprimer", "bouton-discret", this::supprimer);
        HBox actions = new HBox(4, porter, linge, supprimer);
        actions.getStyleClass().add("actions");
        VBox fiche = new VBox(numero, nom, creerLigne("CATÉGORIE", categorie), creerLigne("COULEUR", couleur),
                creerLigne("SAISON", saison), creerLigne("DERNIER PORT", dernierPort), creerLigne("ÉTAT", etat), actions);
        fiche.setAlignment(Pos.CENTER_LEFT);
        VBox.setVgrow(fiche, Priority.ALWAYS);

        Button precedent = Outils.bouton("←", "fleche", () -> avancer(-1));
        precedent.setAccessibleText("Vêtement précédent");
        Button suivant = Outils.bouton("→", "fleche", () -> avancer(1));
        suivant.setAccessibleText("Vêtement suivant");
        HBox navigation = new HBox(12, precedent, compteur, suivant);
        navigation.setAlignment(Pos.CENTER_RIGHT);

        return Outils.panneau(fiche, navigation);
    }

    private HBox creerLigne(String titre, Label valeur) {
        Region espace = new Region();
        HBox.setHgrow(espace, Priority.ALWAYS);
        HBox ligne = new HBox(Outils.texte("titre-ligne", titre), espace, valeur);
        ligne.getStyleClass().add("ligne");
        return ligne;
    }
}
