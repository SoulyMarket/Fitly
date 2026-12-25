package fr.fitly.ui;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import javafx.beans.value.ObservableBooleanValue;
import javafx.geometry.Pos;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.DragEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.FileChooser;

/**
 * Cadre où l'on dépose une photo avec la souris, ou que l'on clique pour en choisir une.
 */
public class ZoneDepot extends StackPane {

    private final Consumer<Path> auDepot;
    private final VBox invitation;
    private final ImageView apercu = new ImageView();
    private final ProgressIndicator attente = new ProgressIndicator();

    /**
     * @param titre   invitation affichée en grand
     * @param aides   lignes d'explication
     * @param auDepot action à faire avec le fichier choisi
     */
    public ZoneDepot(String titre, List<String> aides, Consumer<Path> auDepot) {
        this.auDepot = auDepot;
        this.invitation = creerInvitation(titre, aides);
        getStyleClass().add("zone-depot");
        // Sans cela, une grande photo empêcherait la fenêtre de rétrécir.
        setMinSize(0, 0);
        apercu.setPreserveRatio(true);
        apercu.fitWidthProperty().bind(widthProperty().multiply(0.8));
        apercu.fitHeightProperty().bind(heightProperty().multiply(0.85));
        apercu.setEffect(new DropShadow(26, 12, 16, Color.gray(0, 0.26)));
        attente.setMaxSize(54, 54);
        attente.setVisible(false);
        getChildren().addAll(invitation, apercu, attente);

        setOnMouseClicked(evenement -> choisirFichier());
        setOnDragOver(this::accepterDepot);
        setOnDragDropped(evenement -> {
            auDepot.accept(evenement.getDragboard().getFiles().getFirst().toPath());
            evenement.setDropCompleted(true);
        });
    }

    /**
     * Montre une photo à la place de l'invitation.
     *
     * @param photo photo à montrer, ou {@code null} pour revenir à l'invitation
     */
    public void montrer(Image photo) {
        apercu.setImage(photo);
        invitation.setVisible(photo == null);
    }

    /**
     * Bloque la zone et montre un sablier tant qu'un travail est en cours.
     *
     * @param enCours vrai pendant le travail
     */
    public void attendrePendant(ObservableBooleanValue enCours) {
        attente.visibleProperty().bind(enCours);
        disableProperty().bind(enCours);
    }

    /**
     * Ouvre la fenêtre de choix d'un fichier.
     */
    public void choisirFichier() {
        FileChooser fenetre = new FileChooser();
        fenetre.setTitle("Choisir une photo");
        fenetre.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Photos JPG ou PNG", "*.jpg", "*.jpeg", "*.png"));
        File fichier = fenetre.showOpenDialog(getScene().getWindow());
        if (fichier != null) {
            auDepot.accept(fichier.toPath());
        }
    }

    private void accepterDepot(DragEvent evenement) {
        if (evenement.getDragboard().getFiles().size() == 1) {
            evenement.acceptTransferModes(TransferMode.COPY);
        }
    }

    private static VBox creerInvitation(String titre, List<String> aides) {
        VBox boite = new VBox(8, Outils.texte("titre-depot", titre));
        aides.forEach(aide -> boite.getChildren().add(Outils.texte("aide", aide)));
        boite.setAlignment(Pos.CENTER);
        return boite;
    }
}
