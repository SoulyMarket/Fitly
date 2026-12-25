package fr.fitly.ui;

import fr.fitly.modele.Vetement;
import java.nio.file.Path;
import java.util.Collection;
import java.util.function.Consumer;
import java.util.function.Function;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.DragEvent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Zone où l'on dépose les vêtements sur le corps. Les pièces portées restent affichées à gauche :
 * les glisser dehors, ou cliquer dessus, les enlève.
 */
public class ZoneHabillage extends StackPane {

    private static final double COTE_VIGNETTE = 50;
    private static final double COTE_SOUS_LA_SOURIS = 180;
    private static final String STYLE_ACCUEIL = "accueille";

    private final Function<Vetement, Path> photos;
    private final Consumer<Vetement> auDepot;
    private final Consumer<Vetement> auRetrait;
    private final VBox portees = new VBox(8);
    /** Vêtement que la souris est en train de déplacer, {@code null} sinon. */
    private Vetement deplace;

    /**
     * @param photos    donne la photo d'un vêtement
     * @param auDepot   action quand un vêtement est déposé sur le corps
     * @param auRetrait action quand une pièce portée est enlevée
     * @param corps     ce qui est affiché dans la zone
     */
    public ZoneHabillage(Function<Vetement, Path> photos, Consumer<Vetement> auDepot,
            Consumer<Vetement> auRetrait, Node... corps) {
        this.photos = photos;
        this.auDepot = auDepot;
        this.auRetrait = auRetrait;
        getStyleClass().add("zone-habillage");
        getChildren().addAll(corps);
        getChildren().add(portees);
        portees.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        StackPane.setAlignment(portees, Pos.CENTER_LEFT);
        // Un filtre passe avant la zone de la photo, qui n'attend que des fichiers.
        addEventFilter(DragEvent.DRAG_OVER, this::accepter);
        addEventFilter(DragEvent.DRAG_DROPPED, this::deposer);
    }

    /**
     * Crée la vignette d'un vêtement, que l'on peut cliquer ou faire glisser.
     *
     * @param vetement vêtement à montrer
     * @param auClic   action au clic
     * @return la vignette
     */
    public ToggleButton creerVignette(Vetement vetement, Consumer<Vetement> auClic) {
        ImageView image = new ImageView(Outils.vignette(photos.apply(vetement)));
        image.setPreserveRatio(true);
        image.setFitWidth(COTE_VIGNETTE);
        image.setFitHeight(COTE_VIGNETTE);
        ToggleButton vignette = new ToggleButton(null, image);
        vignette.getStyleClass().setAll("toggle-button", "vignette");
        vignette.setAccessibleText(vetement.getNom());
        vignette.setOnAction(evenement -> auClic.accept(vetement));
        vignette.setOnDragDetected(evenement -> commencer(vignette, vetement));
        vignette.setOnDragDone(evenement -> terminer());
        return vignette;
    }

    /**
     * @param pieces vêtements portés, à montrer à côté du corps
     */
    public void montrerPortees(Collection<Vetement> pieces) {
        portees.getChildren().clear();
        for (Vetement piece : pieces) {
            ToggleButton vignette = creerVignette(piece, auRetrait);
            vignette.setSelected(true);
            vignette.setOnDragDone(evenement -> {
                terminer();
                // Aucune zone n'a reçu la pièce : elle a été lâchée en dehors du corps.
                if (evenement.getTransferMode() == null) {
                    auRetrait.accept(piece);
                }
            });
            portees.getChildren().add(vignette);
        }
    }

    private void commencer(Node vignette, Vetement vetement) {
        deplace = vetement;
        Dragboard contenu = vignette.startDragAndDrop(TransferMode.MOVE);
        // JavaFX refuse de déplacer un contenu vide.
        ClipboardContent texte = new ClipboardContent();
        texte.putString(vetement.getNom());
        contenu.setContent(texte);
        Image image = new Image(photos.apply(vetement).toUri().toString(),
                COTE_SOUS_LA_SOURIS, COTE_SOUS_LA_SOURIS, true, true);
        contenu.setDragView(image, image.getWidth() / 2, image.getHeight() / 2);
        getStyleClass().add(STYLE_ACCUEIL);
    }

    private void accepter(DragEvent evenement) {
        if (deplace != null) {
            evenement.acceptTransferModes(TransferMode.MOVE);
            evenement.consume();
        }
    }

    private void deposer(DragEvent evenement) {
        if (deplace != null) {
            auDepot.accept(deplace);
            evenement.setDropCompleted(true);
            evenement.consume();
        }
    }

    private void terminer() {
        deplace = null;
        getStyleClass().remove(STYLE_ACCUEIL);
    }
}
