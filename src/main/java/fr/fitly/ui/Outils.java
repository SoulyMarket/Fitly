package fr.fitly.ui;

import fr.fitly.modele.FitlyException;
import fr.fitly.service.ServiceFitly;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.concurrent.Task;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.image.Image;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * La boîte à outils des écrans : boutons, textes, photos, messages et travaux en arrière-plan.
 */
public final class Outils {

    private static final double COTE_VIGNETTE = 320;
    /** Petites photos déjà lues, pour ne pas relire le disque à chaque clic. */
    private static final Map<Path, Image> VIGNETTES = new HashMap<>();
    private static final String ACCORD = """
            Les fonctions d'intelligence artificielle envoient des données à deux services :

            • Google (Gemini) reçoit les photos de vos vêtements, votre photo quand vous essayez une tenue, \
            et vos demandes au styliste ;
            • Tripo reçoit l'image de vous habillé, pour créer le modèle 3D.

            Fitly demande à Google de ne pas conserver les demandes. Avec une clé gratuite, Google peut tout de même \
            les utiliser pour améliorer ses produits, et des personnes peuvent les relire. \
            Essayer une nouvelle tenue est payant sur vos comptes Google et Tripo.

            Acceptez-vous ces envois ?""";
    private static final IntegerProperty NOMBRE_EN_COURS = new SimpleIntegerProperty();
    private static final BooleanBinding OCCUPE = NOMBRE_EN_COURS.greaterThan(0);
    private static final ExecutorService EXECUTEUR = Executors.newCachedThreadPool(travail -> {
        Thread fil = new Thread(travail, "fitly-taches");
        // Un fil « démon » n'empêche pas l'application de se fermer.
        fil.setDaemon(true);
        return fil;
    });

    private Outils() {
    }

    // ----------------------------------------------------------------- Boutons, textes et photos

    /**
     * @param texte  texte du bouton
     * @param style  classe de la feuille de style
     * @param action action au clic
     * @return le bouton
     */
    public static Button bouton(String texte, String style, Runnable action) {
        Button bouton = new Button(texte);
        bouton.getStyleClass().setAll("button", style);
        bouton.setOnAction(evenement -> action.run());
        // Le texte d'un bouton ne doit jamais être coupé.
        bouton.setMinWidth(Region.USE_PREF_SIZE);
        return bouton;
    }

    /**
     * @param style classe de la feuille de style
     * @param texte texte à afficher
     * @return le texte, qui passe à la ligne s'il est trop long
     */
    public static Label texte(String style, String texte) {
        Label label = new Label(texte);
        label.getStyleClass().add(style);
        label.setWrapText(true);
        return label;
    }

    /**
     * @param exemple     texte grisé affiché quand le champ est vide
     * @param longueurMax nombre de caractères que l'on peut taper
     * @return le champ de saisie
     */
    public static TextField champ(String exemple, int longueurMax) {
        TextField champ = new TextField();
        champ.setPromptText(exemple);
        champ.setTextFormatter(new TextFormatter<>(
                changement -> changement.getControlNewText().length() <= longueurMax ? changement : null));
        return champ;
    }

    /**
     * @param contenu éléments à empiler
     * @return le panneau placé à droite d'un écran
     */
    public static VBox panneau(Node... contenu) {
        VBox panneau = new VBox(contenu);
        panneau.getStyleClass().add("panneau");
        panneau.setAlignment(Pos.CENTER_LEFT);
        // Sans largeur minimale, le panneau serait écrasé dans une petite fenêtre.
        panneau.setMinWidth(Region.USE_PREF_SIZE);
        return panneau;
    }

    /**
     * @param fichier photo à lire
     * @return la photo en pleine taille
     */
    public static Image photo(Path fichier) {
        return new Image(fichier.toUri().toString());
    }

    /**
     * @param fichier photo à lire
     * @param cote    taille maximale
     * @return la photo réduite ; elle se charge en arrière-plan et peut apparaître un instant plus tard
     */
    public static Image photoReduite(Path fichier, double cote) {
        return new Image(fichier.toUri().toString(), cote, cote, true, true, true);
    }

    /**
     * @param fichier photo à lire, qui ne change jamais une fois enregistrée
     * @return une petite version, gardée en mémoire
     */
    public static Image vignette(Path fichier) {
        return VIGNETTES.computeIfAbsent(fichier, photo -> photoReduite(photo, COTE_VIGNETTE));
    }

    // ----------------------------------------------------------------- Messages

    /**
     * Montre une erreur, sans détail technique.
     *
     * @param erreur erreur à présenter
     */
    public static void erreur(Throwable erreur) {
        // Seuls nos propres messages sont écrits pour l'utilisateur ; les autres restent cachés.
        String message = erreur instanceof FitlyException
                ? erreur.getMessage() : "Une erreur inattendue s'est produite.";
        creer(Alert.AlertType.ERROR, message).showAndWait();
    }

    /**
     * Exécute une action et montre son erreur si elle échoue.
     *
     * @param action action à tenter
     */
    public static void tenter(Runnable action) {
        try {
            action.run();
        } catch (FitlyException e) {
            erreur(e);
        }
    }

    /**
     * @param question question posée
     * @return vrai si l'utilisateur confirme
     */
    public static boolean confirmer(String question) {
        return creer(Alert.AlertType.CONFIRMATION, question).showAndWait().filter(ButtonType.OK::equals).isPresent();
    }

    /**
     * Demande l'accord de l'utilisateur avant le tout premier envoi sur Internet.
     *
     * @param service actions de l'application
     * @return vrai si l'envoi est accepté, ou inutile en démo
     */
    public static boolean obtenirAccord(ServiceFitly service) {
        if (service.aDonneSonAccord()) {
            return true;
        }
        ButtonType accepter = new ButtonType("J'accepte", ButtonData.OK_DONE);
        Alert question = creer(Alert.AlertType.CONFIRMATION, ACCORD);
        question.getButtonTypes().setAll(accepter, new ButtonType("Je refuse", ButtonData.CANCEL_CLOSE));
        question.getDialogPane().setPrefWidth(560);
        if (question.showAndWait().filter(accepter::equals).isEmpty()) {
            return false;
        }
        service.donnerAccord();
        return true;
    }

    private static Alert creer(Alert.AlertType type, String message) {
        Alert fenetre = new Alert(type, message);
        fenetre.setTitle("Fitly");
        fenetre.setHeaderText(null);
        fenetre.getDialogPane().setMinHeight(Region.USE_PREF_SIZE);
        return fenetre;
    }

    // ----------------------------------------------------------------- Travaux en arrière-plan

    /**
     * Lance un travail et transmet son résultat à l'interface. Une erreur est affichée à l'utilisateur.
     *
     * @param travail travail exécuté en arrière-plan ; il reçoit de quoi signaler son avancement
     * @param succes  action exécutée ensuite sur le fil d'affichage
     * @param <T>     type du résultat
     * @return la tâche lancée, pour suivre son avancement
     */
    public static <T> Task<T> lancer(Function<BiConsumer<Double, String>, T> travail, Consumer<T> succes) {
        return lancer(travail, succes, Outils::erreur);
    }

    /**
     * Lance un travail en choisissant quoi faire en cas d'erreur.
     *
     * @param travail travail exécuté en arrière-plan
     * @param succes  action exécutée ensuite sur le fil d'affichage
     * @param echec   action exécutée à la place si le travail échoue
     * @param <T>     type du résultat
     * @return la tâche lancée, pour suivre son avancement
     */
    public static <T> Task<T> lancer(Function<BiConsumer<Double, String>, T> travail, Consumer<T> succes, Consumer<Throwable> echec) {
        Task<T> tache = new Task<>() {
            @Override
            protected T call() {
                return travail.apply((fraction, message) -> {
                    updateProgress(fraction, 1);
                    updateMessage(message);
                });
            }
        };
        NOMBRE_EN_COURS.set(NOMBRE_EN_COURS.get() + 1);
        tache.setOnSucceeded(evenement -> {
            NOMBRE_EN_COURS.set(NOMBRE_EN_COURS.get() - 1);
            succes.accept(tache.getValue());
        });
        tache.setOnFailed(evenement -> {
            NOMBRE_EN_COURS.set(NOMBRE_EN_COURS.get() - 1);
            echec.accept(tache.getException());
        });
        EXECUTEUR.execute(tache);
        return tache;
    }

    /**
     * @return vrai tant qu'au moins un travail est en cours
     */
    public static BooleanBinding occupe() {
        return OCCUPE;
    }
}
