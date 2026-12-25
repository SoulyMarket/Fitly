package fr.fitly.ui;

import fr.fitly.modele.FitlyException;
import fr.fitly.modele.Tenue;
import fr.fitly.modele.Vetement;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.stream.Collectors;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Label;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.AnchorPane;
import javafx.scene.layout.Region;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;
import javafx.scene.transform.Scale;
import javax.imageio.ImageIO;

/**
 * Affiche de la tenue du jour : dégradé de studio, grand titre, date et textes dans les coins.
 */
public class AfficheLookbook extends AnchorPane {

    private static final double LARGEUR = 1080;
    private static final double HAUTEUR = 1350;
    private static final double MARGE = 64;
    /** L'image exportée est deux fois plus grande que l'affiche, pour rester nette une fois imprimée. */
    private static final double FINESSE = 2;

    /**
     * @param date         jour de la tenue
     * @param tenue        tenue à présenter
     * @param illustration tenue à plat ou modèle 3D, placé au centre
     */
    public AfficheLookbook(LocalDate date, Tenue tenue, Region illustration) {
        getStyleClass().add("affiche");
        setPrefSize(LARGEUR, HAUTEUR);
        Label titre = creerTexte(ecrire(date, "EEEE"), "affiche-titre");
        titre.setStyle("-fx-font-size: " + tailleTitre(titre.getText()) + "px;");
        titre.setMaxWidth(Double.MAX_VALUE);
        titre.setAlignment(Pos.CENTER);
        Label sousTitre = creerTexte(tenue.getRaison().orElse("La tenue du jour"), "affiche-sous-titre");
        sousTitre.setMaxWidth(Double.MAX_VALUE);
        sousTitre.setAlignment(Pos.CENTER);
        String pieces = tenue.getPieces().stream().map(Vetement::getNom).collect(Collectors.joining("  ·  "));
        Label liste = creerTexte(pieces, "affiche-liste");
        liste.setMaxWidth(Double.MAX_VALUE);
        liste.setAlignment(Pos.CENTER);

        placer(aGauche(creerTexte("FITLY\nLOOKBOOK", "affiche-coin")), MARGE, null, null, MARGE);
        placer(aDroite(creerTexte(ecrire(date, "d MMMM") + "\n" + date.getYear(), "affiche-coin")),
                MARGE, MARGE, null, null);
        placer(titre, 160.0, MARGE, null, MARGE);
        placer(sousTitre, 325.0, 150.0, null, 150.0);
        placer(illustration, 420.0, 190.0, 185.0, 190.0);
        placer(liste, null, MARGE, 118.0, MARGE);
        placer(aGauche(creerTexte("TENUE\nDU JOUR", "affiche-coin")), null, null, MARGE - 12, MARGE);
        placer(aDroite(creerTexte(tenue.getPieces().size() + "\nPIÈCES", "affiche-coin")),
                null, MARGE, MARGE - 12, null);
    }

    /**
     * Enregistre l'affiche en PNG.
     *
     * @param fichier      fichier choisi par l'utilisateur
     * @param feuilleStyle adresse de la feuille de style de l'application
     */
    public void exporter(Path fichier, String feuilleStyle) {
        // Un élément doit être dans une scène pour recevoir ses couleurs et ses polices.
        Scene scene = new Scene(this, LARGEUR, HAUTEUR);
        scene.getStylesheets().add(feuilleStyle);
        applyCss();
        layout();
        SnapshotParameters reglages = new SnapshotParameters();
        reglages.setTransform(new Scale(FINESSE, FINESSE));
        WritableImage image = snapshot(reglages, null);
        try {
            if (!ImageIO.write(convertir(image), "png", fichier.toFile())) {
                throw new FitlyException("L'affiche n'a pas pu être enregistrée.");
            }
        } catch (IOException e) {
            throw new FitlyException("L'affiche n'a pas pu être enregistrée à cet endroit.", e);
        }
    }

    /** JavaFX et ImageIO n'utilisent pas le même type d'image : on recopie les pixels. */
    private BufferedImage convertir(WritableImage image) {
        int largeur = (int) image.getWidth();
        int hauteur = (int) image.getHeight();
        int[] pixels = new int[largeur * hauteur];
        image.getPixelReader().getPixels(0, 0, largeur, hauteur, PixelFormat.getIntArgbInstance(), pixels, 0, largeur);
        BufferedImage resultat = new BufferedImage(largeur, hauteur, BufferedImage.TYPE_INT_RGB);
        resultat.setRGB(0, 0, largeur, hauteur, pixels, 0, largeur);
        return resultat;
    }

    /** Choisit la plus grande taille qui fait tenir le titre sur la largeur de l'affiche. */
    private long tailleTitre(String texte) {
        Text mesure = new Text(texte);
        mesure.setFont(Font.font("Unbounded", 100));
        return Math.round(Math.min(125, 100 * (LARGEUR - 2 * MARGE) / mesure.getLayoutBounds().getWidth()));
    }

    private static String ecrire(LocalDate date, String format) {
        return date.format(DateTimeFormatter.ofPattern(format, Locale.FRENCH)).toUpperCase(Locale.FRENCH);
    }

    private static Label creerTexte(String texte, String style) {
        Label label = Outils.texte(style, texte);
        label.setTextAlignment(TextAlignment.CENTER);
        return label;
    }

    private static Label aGauche(Label label) {
        label.setTextAlignment(TextAlignment.LEFT);
        return label;
    }

    private static Label aDroite(Label label) {
        label.setTextAlignment(TextAlignment.RIGHT);
        return label;
    }

    private void placer(Region element, Double haut, Double droite, Double bas, Double gauche) {
        setTopAnchor(element, haut);
        setRightAnchor(element, droite);
        setBottomAnchor(element, bas);
        setLeftAnchor(element, gauche);
        getChildren().add(element);
    }
}
