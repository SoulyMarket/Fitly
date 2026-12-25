package fr.fitly.ui;

import fr.fitly.modele.FitlyException;
import fr.fitly.persistance.StockageFichiers;
import fr.fitly.service.ClientHttp;
import fr.fitly.service.GenerateurTripo;
import fr.fitly.service.ServiceFitly;
import fr.fitly.service.ServicesDemo;
import fr.fitly.service.StylisteGemini;
import java.nio.file.Files;
import java.nio.file.Path;
import javafx.util.Duration;
import java.util.List;
import java.util.Random;
import javafx.animation.FadeTransition;
import javafx.application.Application;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.text.Font;
import javafx.stage.Stage;

/**
 * Point d'entrée de l'application : choisit les services, ouvre la fenêtre et gère les onglets.
 */
public class FitlyApp extends Application {

    private static final List<String> POLICES =
            List.of("Unbounded-Bold.ttf", "Outfit-Regular.ttf", "Outfit-Medium.ttf");

    private static final Duration DUREE_TRANSITION = Duration.millis(300);

    private BorderPane cadre;
    private ToggleGroup onglets;
    private Scene scene;

    @Override
    public void start(Stage fenetre) {
        chargerPolices();
        scene = new Scene(new Pane(), 1280, 780);
        scene.getStylesheets().add(getClass().getResource("/fitly.css").toExternalForm());
        try {
            // Au premier lancement, la vraie garde-robe est vide : la démo montre à quoi sert Fitly.
            ouvrir(!Files.exists(dossierDonnees(false)));
        } catch (FitlyException e) {
            // Sans données lisibles, continuer risquerait d'écraser la sauvegarde.
            Outils.erreur(e);
            return;
        }
        fenetre.setTitle("Fitly");
        fenetre.setMinWidth(960);
        fenetre.setMinHeight(640);
        fenetre.setScene(scene);
        fenetre.show();
    }

    /** Ouvre la vraie garde-robe ou la démo. Le reste du programme ne voit pas la différence. */
    private void ouvrir(boolean modeDemo) {
        Path dossier = dossierDonnees(modeDemo);
        if (modeDemo) {
            ServicesDemo.installer(dossier);
        }
        ServicesDemo demo = new ServicesDemo();
        ClientHttp http = new ClientHttp(System::getenv);
        ServiceFitly service = new ServiceFitly(new StockageFichiers(dossier),
                modeDemo ? demo : new StylisteGemini(http), modeDemo ? demo : new GenerateurTripo(http), new Random());
        construireCadre(service);
        service.getAvertissement().ifPresent(message -> Outils.erreur(new FitlyException(message)));
    }

    /** Construit la barre du haut et les quatre écrans. */
    private void construireCadre(ServiceFitly service) {
        cadre = new BorderPane();
        cadre.getStyleClass().add("cadre");
        onglets = new ToggleGroup();
        VueGardeRobe gardeRobe = new VueGardeRobe(service);
        VueEssayage essai = new VueEssayage(service);
        ToggleButton ongletGardeRobe = creerOnglet("GARDE-ROBE", gardeRobe);
        ToggleButton ongletEssayer = creerOnglet("ESSAYER", essai);
        VueSemaine semaine = new VueSemaine(service, tenue -> {
            essai.montrer(tenue);
            ongletEssayer.setSelected(true);
        });
        ToggleButton ongletSemaine = creerOnglet("SEMAINE", semaine);
        ToggleButton ongletAjouter = creerOnglet("AJOUTER", new VueAjout(service, () -> {
            gardeRobe.montrerDernier();
            ongletGardeRobe.setSelected(true);
        }));
        // Des vêtements ont pu être ajoutés ou supprimés depuis la dernière visite.
        ongletEssayer.setOnAction(evenement -> essai.rafraichir());
        ongletSemaine.setOnAction(evenement -> semaine.rafraichir());

        Button mode = Outils.bouton(
                service.estEnModeDemo() ? "QUITTER LA DÉMO" : "VOIR LA DÉMO", "onglet", () -> Outils.tenter(() -> ouvrir(!service.estEnModeDemo())));
        mode.getStyleClass().add("mode");
        // Changer de garde-robe pendant une création ferait enregistrer le résultat au mauvais endroit.
        mode.disableProperty().bind(Outils.occupe());

        Region espace = new Region();
        HBox.setHgrow(espace, Priority.ALWAYS);
        HBox barre = new HBox(44, Outils.texte("logo", "FITLY"),
                ongletGardeRobe, ongletEssayer, ongletSemaine, ongletAjouter, espace, mode);
        barre.getStyleClass().add("barre");
        barre.setAlignment(Pos.BASELINE_LEFT);
        cadre.setTop(barre);
        ongletGardeRobe.setSelected(true);
        scene.setRoot(cadre);
    }

    private ToggleButton creerOnglet(String texte, Node vue) {
        ToggleButton onglet = new ToggleButton(texte);
        onglet.getStyleClass().setAll("toggle-button", "onglet");
        onglet.setToggleGroup(onglets);
        onglet.selectedProperty().addListener((observable, avant, choisi) -> {
            if (choisi) {
                afficher(vue);
            }
        });
        // L'onglet affiché ne doit pas pouvoir être décoché en recliquant dessus.
        onglet.disableProperty().bind(onglet.selectedProperty());
        return onglet;
    }

    private void afficher(Node vue) {
        vue.setOpacity(0);
        cadre.setCenter(vue);
        FadeTransition fondu = new FadeTransition(DUREE_TRANSITION, vue);
        fondu.setToValue(1);
        fondu.play();
    }

    private Path dossierDonnees(boolean modeDemo) {
        return Path.of(System.getProperty("user.home"), modeDemo ? ".fitly-demo" : ".fitly");
    }

    private void chargerPolices() {
        // La taille est sans importance : la feuille de style la choisit ensuite.
        POLICES.forEach(nom -> Font.loadFont(getClass().getResourceAsStream("/polices/" + nom), 12));
    }

    /**
     * Lance Fitly.
     *
     * @param args non utilisés
     */
    public static void main(String[] args) {
        launch(args);
    }
}
