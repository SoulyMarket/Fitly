package fr.fitly.ui;

import fr.fitly.modele.Categorie;
import fr.fitly.modele.Tenue;
import fr.fitly.modele.Vetement;
import java.util.function.Function;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;

/**
 * Montre une tenue posée à plat : le haut (et la veste), le bas, puis les chaussures.
 */
public class TenueAPlat extends Pane {

    private final boolean avecVeste;

    /**
     * @param tenue  tenue à montrer
     * @param photos donne la photo sans fond d'un vêtement
     */
    public TenueAPlat(Tenue tenue, Function<Vetement, Image> photos) {
        avecVeste = tenue.getPieces().stream().anyMatch(piece -> piece.getCategorie() == Categorie.VESTE);
        for (Vetement piece : tenue.getPieces()) {
            ImageView image = new ImageView(photos.apply(piece));
            image.setPreserveRatio(true);
            image.setUserData(piece.getCategorie());
            image.setEffect(new DropShadow(12, 4, 6, Color.gray(0, 0.25)));
            getChildren().add(image);
        }
        setMouseTransparent(true);
    }

    @Override
    protected void layoutChildren() {
        for (var enfant : getChildren()) {
            ImageView image = (ImageView) enfant;
            switch ((Categorie) image.getUserData()) {
                // Avec une veste, le haut se décale pour que les deux restent visibles.
                case HAUT -> placer(image, avecVeste ? 0.30 : 0.5, 0.20, avecVeste ? 0.56 : 0.80, 0.36);
                case VESTE -> placer(image, 0.70, 0.22, 0.58, 0.38);
                case BAS -> placer(image, 0.5, 0.61, 0.70, 0.40);
                case CHAUSSURES -> placer(image, 0.5, 0.91, 0.52, 0.15);
            }
        }
    }

    /** Centre une image dans une zone ; toutes les valeurs sont des parts de la taille du panneau. */
    private void placer(ImageView image, double centreX, double centreY, double largeurMax, double hauteurMax) {
        image.setFitWidth(getWidth() * largeurMax);
        image.setFitHeight(getHeight() * hauteurMax);
        image.relocate(getWidth() * centreX - image.getLayoutBounds().getWidth() / 2,
                getHeight() * centreY - image.getLayoutBounds().getHeight() / 2);
    }
}
