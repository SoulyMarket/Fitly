package fr.fitly.ui;

import fr.fitly.modele.Categorie;
import fr.fitly.modele.Tenue;
import fr.fitly.modele.Vetement;
import fr.fitly.persistance.MaillageObj;
import fr.fitly.service.ServiceFitly;
import fr.fitly.service.ServicesDemo;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.format.TextStyle;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.concurrent.Task;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Écran « Essayer » : on fait glisser des vêtements sur le corps. En démo, un mannequin 3D s'habille
 * aussitôt ; sinon, on compose la tenue sur sa photo, puis on demande le modèle 3D.
 */
public class VueEssayage extends BorderPane {

    private final ServiceFitly service;
    /** Vêtement choisi dans chaque catégorie. */
    private final Map<Categorie, Vetement> choix = new EnumMap<>(Categorie.class);
    private final ZoneDepot maPhoto = new ZoneDepot("AJOUTEZ UNE PHOTO DE VOUS", List.of(
            "ou cliquez pour en choisir une", "De face, en entier, les bras légèrement écartés",
            "Seul sur la photo, devant un fond uni"), this::changerMaPhoto);
    private final Visionneuse3D visionneuse = new Visionneuse3D();
    private final Map<Vetement, ToggleButton> vignettes = new HashMap<>();
    private final Label legende = Outils.texte("aide", "Faites glisser pour tourner.");
    private final ZoneHabillage zone;
    private final VBox rayons = new VBox();
    private final Button essayer = Outils.bouton("ME VOIR AVEC", "bouton-principal", this::essayer);
    private final MenuButton prevoir = new MenuButton("Prévoir pour…");
    private final Label information = Outils.texte("aide", "");
    private final ProgressBar progression = new ProgressBar();
    private final BooleanProperty nouvelleTenue = new SimpleBooleanProperty();
    private Optional<Path> photoMontree = Optional.empty();

    /**
     * @param service  actions de l'application
     */
    public VueEssayage(ServiceFitly service) {
        this.service = service;
        getStyleClass().add("vue-ajout");
        StackPane.setAlignment(legende, Pos.BOTTOM_CENTER);
        zone = new ZoneHabillage(vetement -> service.cheminPhoto(vetement.getId()),
                this::mettre, this::enlever, maPhoto, visionneuse, legende);
        setCenter(zone);
        setRight(construirePanneau());
    }

    /**
     * Choisit toutes les pièces d'une tenue, puis met l'écran à jour.
     *
     * @param tenue tenue à montrer
     */
    public void montrer(Tenue tenue) {
        choix.clear();
        tenue.getPieces().forEach(piece -> choix.put(piece.getCategorie(), piece));
        rafraichir();
    }

    /**
     * Relit la garde-robe et met l'écran à jour.
     */
    public void rafraichir() {
        choix.values().retainAll(service.getVetements());
        rayons.getChildren().clear();
        vignettes.clear();
        for (Categorie categorie : Categorie.values()) {
            rayons.getChildren().add(creerRayon(categorie));
        }
        reagirAuChoix();
    }

    private VBox construirePanneau() {
        rayons.getStyleClass().add("rayons");
        // Une seule création à la fois, et seulement pour une tenue complète jamais essayée.
        essayer.disableProperty().bind(Outils.occupe().or(nouvelleTenue.not()));
        Button changer = Outils.bouton("Changer ma photo", "bouton-discret", maPhoto::choisirFichier);
        // Changer de photo pendant une création mélangerait l'ancienne et la nouvelle.
        changer.disableProperty().bind(Outils.occupe());
        HBox actions = new HBox(20, essayer, changer);
        actions.getStyleClass().add("actions-essayage");
        // En démo, le mannequin est déjà habillé : il n'y a rien à créer.
        actions.setVisible(!service.estEnModeDemo());
        actions.setManaged(!service.estEnModeDemo());
        progression.setMaxWidth(Double.MAX_VALUE);
        progression.setVisible(false);

        VBox panneau = Outils.panneau(Outils.texte("nom", "MA TENUE"), rayons, actions,
                construireMenuJours(), information, progression);
        panneau.getStyleClass().add("panneau-essayage");
        return panneau;
    }

    private MenuButton construireMenuJours() {
        prevoir.getStyleClass().add("menu-jours");
        for (DayOfWeek jour : DayOfWeek.values()) {
            String nom = jour.getDisplayName(TextStyle.FULL, Locale.FRENCH);
            MenuItem ligne = new MenuItem(nom);
            ligne.setOnAction(evenement -> prevoirPour(jour, nom));
            prevoir.getItems().add(ligne);
        }
        return prevoir;
    }

    private void prevoirPour(DayOfWeek jour, String nom) {
        Outils.tenter(() -> {
            tenueChoisie().ifPresent(tenue -> service.prevoir(jour, tenue));
            information.setText("Tenue prévue pour " + nom + ".");
        });
    }

    private VBox creerRayon(Categorie categorie) {
        Label titre = Outils.texte("titre-ligne", categorie.getLibelle().toUpperCase(Locale.FRENCH)
                + (Categorie.OBLIGATOIRES.contains(categorie) ? "" : " (FACULTATIF)"));
        HBox ligne = new HBox(8);
        service.getVetements().stream().filter(vetement -> vetement.getCategorie() == categorie)
                .forEach(vetement -> {
                    ToggleButton vignette = zone.creerVignette(vetement, this::basculer);
                    vignettes.put(vetement, vignette);
                    ligne.getChildren().add(vignette);
                });
        if (ligne.getChildren().isEmpty()) {
            ligne.getChildren().add(Outils.texte("aide", "Rien dans cette catégorie"));
        }
        ScrollPane defilement = new ScrollPane(ligne);
        defilement.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        defilement.setFitToHeight(true);
        return new VBox(6, titre, defilement);
    }

    /** Met un vêtement ; celui de la même catégorie est remplacé. */
    private void mettre(Vetement vetement) {
        choix.put(vetement.getCategorie(), vetement);
        reagirAuChoix();
    }

    private void enlever(Vetement vetement) {
        choix.remove(vetement.getCategorie(), vetement);
        reagirAuChoix();
    }

    private void basculer(Vetement vetement) {
        if (choix.containsValue(vetement)) {
            enlever(vetement);
        } else {
            mettre(vetement);
        }
    }

    private Optional<Tenue> tenueChoisie() {
        return Tenue.siComplete(choix.values());
    }

    private void reagirAuChoix() {
        vignettes.forEach((vetement, vignette) -> vignette.setSelected(choix.containsValue(vetement)));
        zone.montrerPortees(choix.values());
        Optional<Tenue> tenue = tenueChoisie();
        prevoir.setDisable(tenue.isEmpty());
        if (service.estEnModeDemo()) {
            habillerMannequin(tenue.isPresent());
        } else {
            chercherEssayage(tenue);
        }
    }

    private void habillerMannequin(boolean complete) {
        montrerModele(true);
        List<Vetement> pieces = List.copyOf(choix.values());
        Outils.lancer(suivi -> service.habillerMannequin(pieces), modeles -> {
            // L'utilisateur a pu déposer une autre pièce pendant la lecture des fichiers.
            if (pieces.equals(List.copyOf(choix.values()))) {
                visionneuse.afficher(modeles);
            }
        });
        if (!pieces.stream().allMatch(ServicesDemo::aUnModele3D)) {
            information.setText("La démo n'a de modèle 3D que pour ses huit vêtements : les vôtres ne s'affichent pas ici.");
        } else {
            information.setText(complete ? "Tenue complète : vous pouvez la prévoir."
                    : "Faites glisser un haut, un bas et des chaussures sur le mannequin.");
        }
    }

    /** Une tenue déjà essayée s'affiche tout de suite ; sinon, on revient à la photo. */
    private void chercherEssayage(Optional<Tenue> tenue) {
        boolean dejaEssayee = tenue.filter(service::estDejaEssayee).isPresent();
        montrerModele(false);
        montrerPhoto();
        nouvelleTenue.set(tenue.isPresent() && !dejaEssayee);
        if (tenue.isEmpty()) {
            information.setText("Faites glisser un haut, un bas et des chaussures sur votre photo.");
        } else if (dejaEssayee) {
            information.setText("Tenue déjà essayée : rien à payer.");
            lancerEssayage(tenue.get());
        } else if (service.getImage(tenue.get()).isPresent()) {
            information.setText("L'image est prête et déjà payée. Il reste à créer le modèle 3D.");
        } else {
            information.setText("Nouvelle tenue : une image Gemini et un modèle Tripo, payants. Comptez quelques minutes.");
        }
    }

    private void essayer() {
        if (service.getMaPhoto().isEmpty()) {
            maPhoto.choisirFichier();
        } else if (Outils.obtenirAccord(service)) {
            tenueChoisie().ifPresent(this::lancerEssayage);
        }
    }

    private void lancerEssayage(Tenue tenue) {
        Task<MaillageObj> tache = Outils.lancer(suivi -> service.essayer(tenue, suivi), modele -> {
            // L'utilisateur a pu choisir une autre tenue pendant la création.
            if (estAffichee(tenue)) {
                visionneuse.afficher(List.of(modele));
                montrerModele(true);
                nouvelleTenue.set(false);
                information.setText("");
            }
        });
        progression.progressProperty().bind(tache.progressProperty());
        progression.visibleProperty().bind(tache.runningProperty());
        tache.messageProperty().addListener((observable, avant, message) -> {
            information.setText(message);
            // L'image de Gemini est prête avant le modèle 3D : on la montre en attendant.
            montrerPhoto();
        });
        tache.exceptionProperty().addListener((observable, avant, erreur) -> {
            information.setText("Le modèle 3D a échoué. Ce qui est déjà payé est gardé : vous pouvez réessayer.");
            montrerPhoto();
        });
    }

    private boolean estAffichee(Tenue tenue) {
        return tenueChoisie().filter(actuelle -> actuelle.getCle().equals(tenue.getCle())).isPresent();
    }

    private void montrerModele(boolean visible) {
        visionneuse.setVisible(visible);
        maPhoto.setVisible(!visible);
        legende.setVisible(visible);
    }

    private void changerMaPhoto(Path source) {
        Task<Void> tache = Outils.lancer(suivi -> {
            service.changerMaPhoto(source);
            return null;
        }, rien -> {
            // Le fichier porte le même nom mais son contenu a changé.
            photoMontree = Optional.empty();
            reagirAuChoix();
        });
        maPhoto.attendrePendant(tache.runningProperty());
    }

    /** Montre l'image de la tenue choisie si elle existe, sinon la photo de l'utilisateur. */
    private void montrerPhoto() {
        Optional<Path> photo = tenueChoisie().flatMap(service::getImage).or(service::getMaPhoto);
        // Relire la même photo à chaque clic la ferait clignoter.
        if (!photo.equals(photoMontree)) {
            photoMontree = photo;
            maPhoto.montrer(photo.map(Outils::photo).orElse(null));
        }
    }
}
