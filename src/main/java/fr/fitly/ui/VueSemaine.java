package fr.fitly.ui;

import fr.fitly.modele.Tenue;
import fr.fitly.modele.Vetement;
import fr.fitly.service.ServiceFitly;
import java.io.File;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

/**
 * Écran « Semaine » : une tenue par jour, du lundi au dimanche, et les actions sur le jour choisi.
 */
public class VueSemaine extends BorderPane {

    private static final DateTimeFormatter FORMAT_DATE = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH);

    private final ServiceFitly service;
    private final Consumer<Tenue> voirEn3D;
    private final HBox jours = new HBox();
    private final Label titre = new Label();
    private final Label detail = new Label();
    private final Button voir = Outils.bouton("ME VOIR", "bouton-secondaire", this::voir);
    private final Button porter = Outils.bouton("PORTER AUJOURD'HUI", "bouton-secondaire", this::porter);
    private final Button exporter = Outils.bouton("AFFICHE", "bouton-secondaire", this::exporterAffiche);
    private final TextField demande = Outils.champ(
            "Décrivez votre journée au styliste : présentation demain, il fait froid", ServiceFitly.LONGUEUR_MAX_DEMANDE);
    private final Button vider = Outils.bouton("Vider", "bouton-discret", this::vider);
    private DayOfWeek jourChoisi = LocalDate.now().getDayOfWeek();

    /**
     * @param service  actions de l'application
     * @param voirEn3D  action qui ouvre l'écran « Essayer » avec une tenue
     */
    public VueSemaine(ServiceFitly service, Consumer<Tenue> voirEn3D) {
        this.service = service;
        this.voirEn3D = voirEn3D;
        getStyleClass().add("vue-semaine");
        jours.getStyleClass().add("jours");
        setCenter(jours);
        setBottom(new VBox(construireActions(), construireStyliste()));
    }

    /**
     * Relit la semaine et met l'écran à jour.
     */
    public void rafraichir() {
        ToggleGroup groupe = new ToggleGroup();
        jours.getChildren().clear();
        for (DayOfWeek jour : DayOfWeek.values()) {
            jours.getChildren().add(creerColonne(jour, groupe));
        }
        montrerJourChoisi();
    }

    private HBox construireActions() {
        titre.getStyleClass().add("titre-jour");
        detail.getStyleClass().add("aide");
        VBox textes = new VBox(4, titre, detail);
        // Un long détail se raccourcit plutôt que de pousser les boutons hors de l'écran.
        textes.setMinWidth(0);
        HBox.setHgrow(textes, Priority.ALWAYS);
        Button surprendre = Outils.bouton("SURPRENDS-MOI", "bouton-principal", this::surprendre);
        HBox actions = new HBox(10, textes, vider, porter, exporter, voir, surprendre);
        actions.getStyleClass().add("actions-semaine");
        actions.setAlignment(Pos.CENTER_LEFT);
        return actions;
    }

    private HBox construireStyliste() {
        demande.setOnAction(evenement -> demanderAuStyliste());
        HBox.setHgrow(demande, Priority.ALWAYS);
        Button envoyer = Outils.bouton("DEMANDER AU STYLISTE", "bouton-secondaire", this::demanderAuStyliste);
        envoyer.disableProperty().bind(demande.textProperty().isEmpty().or(Outils.occupe()));
        HBox ligne = new HBox(16, demande, envoyer);
        ligne.getStyleClass().add("styliste");
        ligne.setAlignment(Pos.CENTER_LEFT);
        return ligne;
    }

    private ToggleButton creerColonne(DayOfWeek jour, ToggleGroup groupe) {
        Label nom = Outils.texte("titre-ligne",
                jour.getDisplayName(TextStyle.FULL, Locale.FRENCH).toUpperCase(Locale.FRENCH));
        Label numero = Outils.texte("numero-jour", String.valueOf(dateDe(jour).getDayOfMonth()));
        if (estAujourdhui(jour)) {
            numero.getStyleClass().add("aujourdhui");
        }
        Node contenu = service.getTenue(jour)
                .<Node>map(tenue -> new TenueAPlat(tenue,
                        piece -> Outils.vignette(service.cheminPhoto(piece.getId()))))
                .orElseGet(() -> new StackPane(Outils.texte("vide", "—")));
        VBox.setVgrow(contenu, Priority.ALWAYS);
        VBox colonne = new VBox(2, nom, numero, contenu);

        ToggleButton bouton = new ToggleButton(null, colonne);
        bouton.getStyleClass().setAll("toggle-button", "colonne-jour");
        bouton.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        bouton.setAccessibleText(dateDe(jour).format(FORMAT_DATE));
        bouton.setMinWidth(0);
        bouton.setPrefWidth(200);
        bouton.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        // Le contenu d'un bouton garde sa propre taille : on l'étire pour remplir la colonne.
        colonne.prefWidthProperty().bind(bouton.widthProperty().subtract(20));
        colonne.prefHeightProperty().bind(bouton.heightProperty().subtract(28));
        HBox.setHgrow(bouton, Priority.ALWAYS);
        bouton.setToggleGroup(groupe);
        bouton.setSelected(jour == jourChoisi);
        bouton.setOnAction(evenement -> {
            bouton.setSelected(true);
            jourChoisi = jour;
            montrerJourChoisi();
        });
        return bouton;
    }

    private void montrerJourChoisi() {
        titre.setText(dateDe(jourChoisi).format(FORMAT_DATE).toUpperCase(Locale.FRENCH));
        // La phrase du styliste est plus utile que la liste, déjà visible en images.
        detail.setText(service.getTenue(jourChoisi)
                .map(tenue -> tenue.getRaison().orElse(tenue.getPieces().stream()
                        .map(Vetement::getNom).collect(Collectors.joining("  ·  "))))
                .orElse("Rien de prévu. Tirez une tenue au hasard, composez-la dans ESSAYER ou demandez au styliste."));
        boolean vide = service.getTenue(jourChoisi).isEmpty();
        voir.setDisable(vide);
        vider.setDisable(vide);
        porter.setDisable(vide);
        exporter.setDisable(vide);
        porter.setVisible(estAujourdhui(jourChoisi));
        porter.setManaged(porter.isVisible());
    }

    private void surprendre() {
        modifier(() -> service.surprendre(jourChoisi, LocalDate.now()));
    }

    private void demanderAuStyliste() {
        // La touche Entrée passe aussi par ici, même quand le bouton est grisé.
        if (demande.getText().isBlank() || Outils.occupe().get() || !Outils.obtenirAccord(service)) {
            return;
        }
        DayOfWeek jour = jourChoisi;
        String texte = demande.getText();
        detail.setText("Le styliste réfléchit…");
        Outils.lancer(suivi -> {
            service.demanderAuStyliste(jour, texte);
            return jour;
        }, jourServi -> {
            demande.clear();
            jourChoisi = jourServi;
            rafraichir();
        }, erreur -> {
            montrerJourChoisi();
            Outils.erreur(erreur);
        });
    }

    private void exporterAffiche() {
        Tenue tenue = service.getTenue(jourChoisi).orElseThrow();
        LocalDate date = dateDe(jourChoisi);
        FileChooser fenetre = new FileChooser();
        fenetre.setTitle("Enregistrer l'affiche");
        fenetre.setInitialFileName("fitly-" + date + ".png");
        fenetre.getExtensionFilters().add(new FileChooser.ExtensionFilter("Image PNG", "*.png"));
        File fichier = fenetre.showSaveDialog(getScene().getWindow());
        if (fichier == null) {
            return;
        }
        // En démo, rien n'est essayé avec l'IA : l'affiche montre les photos des vêtements.
        if (service.estDejaEssayee(tenue) && !service.estEnModeDemo()) {
            Outils.lancer(suivi -> service.essayer(tenue, suivi), modele -> {
                Visionneuse3D figure = new Visionneuse3D();
                figure.afficher(List.of(modele));
                enregistrer(new AfficheLookbook(date, tenue, figure), fichier);
            });
        } else {
            // Photos en pleine taille : les vignettes seraient floues sur une grande affiche.
            enregistrer(new AfficheLookbook(date, tenue, new TenueAPlat(tenue, piece ->
                    Outils.photo(service.cheminPhoto(piece.getId())))), fichier);
        }
    }

    private void enregistrer(AfficheLookbook affiche, File fichier) {
        Outils.tenter(() -> {
            affiche.exporter(fichier.toPath(), getScene().getStylesheets().getFirst());
            detail.setText("Affiche enregistrée : " + fichier.getName());
        });
    }

    private void vider() {
        modifier(() -> service.vider(jourChoisi));
    }

    private void porter() {
        modifier(() -> service.getTenue(jourChoisi).ifPresent(tenue -> service.porter(tenue.getPieces(), LocalDate.now())));
        detail.setText("C'est noté : ces pièces sont portées aujourd'hui.");
    }

    private void voir() {
        service.getTenue(jourChoisi).ifPresent(voirEn3D);
    }

    private void modifier(Runnable action) {
        Outils.tenter(() -> {
            action.run();
            rafraichir();
        });
    }

    private LocalDate dateDe(DayOfWeek jour) {
        return LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).with(jour);
    }

    private boolean estAujourdhui(DayOfWeek jour) {
        return LocalDate.now().getDayOfWeek() == jour;
    }
}
