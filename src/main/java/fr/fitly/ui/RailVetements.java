package fr.fitly.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Bounds;
import javafx.scene.Cursor;
import javafx.scene.Group;
import javafx.scene.effect.ColorAdjust;
import javafx.scene.effect.DropShadow;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Ellipse;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.transform.Rotate;
import javafx.scene.transform.Scale;
import javafx.util.Duration;

/**
 * Rail métallique en diagonale où les vêtements s'éloignent vers le fond.
 * Le vêtement choisi est devant, en grand. Celui que la souris survole se penche sur le côté.
 */
public class RailVetements extends Pane {

    private static final Duration DUREE_TRANSITION = Duration.millis(300);
    private static final double TAILLE_PIECE = 500;
    private static final double DECALAGE_SOUS_RAIL = 42;
    private static final double ESPACEMENT = 0.30;
    private static final int PIECES_VISIBLES = 9;
    private static final double INCLINAISON = 9;
    private static final double ECARTEMENT = 7;
    private static final int AUCUNE = -1;

    private final Barre barre = new Barre();
    private final List<Piece> pieces = new ArrayList<>();
    private int selection;
    private int survole = AUCUNE;

    /**
     * @param auClic action reçue quand on clique sur un vêtement, avec son numéro dans la liste
     */
    public RailVetements(IntConsumer auClic) {
        // La souris est suivie ici, et non par chaque vêtement, pour choisir celui qu'on voit vraiment.
        setPickOnBounds(true);
        setOnMouseMoved(evenement -> survoler(evenement.getX(), evenement.getY()));
        setOnMouseExited(evenement -> presenter(AUCUNE));
        setOnMouseClicked(evenement -> {
            if (survole != AUCUNE) {
                auClic.accept(survole);
            }
        });
        // Les vêtements du fond ne doivent pas déborder sur le reste de la fenêtre.
        Rectangle cadre = new Rectangle();
        cadre.widthProperty().bind(widthProperty());
        cadre.heightProperty().bind(heightProperty());
        setClip(cadre);
        widthProperty().addListener(observable -> redimensionner());
        heightProperty().addListener(observable -> redimensionner());
    }

    /**
     * Remplace les vêtements accrochés au rail.
     *
     * @param photos photos sans fond, dans l'ordre de la garde-robe
     */
    public void accrocher(List<Image> photos) {
        pieces.clear();
        photos.forEach(photo -> pieces.add(new Piece(photo)));
    }

    /**
     * Amène un vêtement au premier plan.
     *
     * @param numero numéro du vêtement dans la liste
     * @param anime  vrai pour faire glisser les vêtements le long du rail
     */
    public void selectionner(int numero, boolean anime) {
        selection = numero;
        presenter(AUCUNE);
        ordonnerParProfondeur();
        placer(anime);
    }

    private void survoler(double x, double y) {
        int vise = chercher(x, y);
        if (vise != survole) {
            presenter(vise);
        }
    }

    /**
     * Cherche quel vêtement est sous la souris, du premier plan vers le fond. On compare avec sa place
     * au repos : le résultat ne change donc pas quand un vêtement se penche.
     */
    private int chercher(double x, double y) {
        for (int rang = 0; rang < Math.min(pieces.size(), PIECES_VISIBLES); rang++) {
            int numero = (selection + rang) % pieces.size();
            double proximite = proximite(rang);
            double taille = proximite * echelleFenetre();
            if (pieces.get(numero).estOpaque((x - railX(proximite)) / taille, (y - railY(proximite)) / taille)) {
                return numero;
            }
        }
        return AUCUNE;
    }

    /** Penche un vêtement et écarte ses voisins des deux côtés, comme avec la main sur un vrai rail. */
    private void presenter(int numero) {
        survole = numero;
        setCursor(numero == AUCUNE ? Cursor.DEFAULT : Cursor.HAND);
        for (int i = 0; i < pieces.size(); i++) {
            if (numero == AUCUNE) {
                pieces.get(i).pencher(0, 1);
            } else if (i == numero) {
                pieces.get(i).pencher(-INCLINAISON, 1.04);
            } else {
                boolean devant = rang(i) < rang(numero);
                pieces.get(i).pencher(devant ? ECARTEMENT : -ECARTEMENT, 1);
            }
        }
    }

    private void redimensionner() {
        dessinerBarre();
        placer(false);
    }

    private void ordonnerParProfondeur() {
        getChildren().setAll(barre.noeud);
        // Du plus loin au plus proche : le dernier ajouté est dessiné devant.
        for (int rang = pieces.size() - 1; rang >= 0; rang--) {
            getChildren().add(pieces.get((selection + rang) % pieces.size()).noeud);
        }
    }

    private void placer(boolean anime) {
        for (int i = 0; i < pieces.size(); i++) {
            int rang = rang(i);
            double proximite = proximite(rang);
            double opacite = rang < PIECES_VISIBLES ? 1 : 0;
            // Les vêtements lointains s'éclaircissent, comme dans une légère brume.
            double voile = 0.28 * (1 - proximite);
            pieces.get(i).deplacer(railX(proximite), railY(proximite),
                    proximite * echelleFenetre(), opacite, voile, anime);
            pieces.get(i).enfilerSurRail(
                    (railY(1) - railY(0)) / (railX(1) - railX(0)), echelleFenetre() / (railX(0) - railX(1)));
        }
    }

    /** Rang sur le rail : 0 pour le vêtement choisi, puis 1, 2, 3… en s'éloignant. */
    private int rang(int numero) {
        return (numero - selection + pieces.size()) % pieces.size();
    }

    /** Loi de la perspective : la taille apparente diminue comme l'inverse de la distance. */
    private double proximite(double rang) {
        return 1 / (1 + ESPACEMENT * rang);
    }

    private double echelleFenetre() {
        return Math.min(getHeight() * 0.70, getWidth() * 0.55) / TAILLE_PIECE;
    }

    /** Position sur le rail : 1 = premier plan, 0 = point de fuite, plus de 1 = hors de l'écran. */
    private double railX(double proximite) {
        return getWidth() * (1.20 - 0.95 * proximite);
    }

    private double railY(double proximite) {
        return getHeight() * (0.68 - 0.525 * proximite);
    }

    private void dessinerBarre() {
        double pres = 1.5;
        double loin = 0.28;
        barre.tracer(railX(pres), railY(pres), pres * echelleFenetre(),
                railX(loin), railY(loin), loin * echelleFenetre());
    }

    /** La barre de métal : des bandes claires et foncées superposées imitent un cylindre brillant. */
    private static final class Barre {
        private static final double RAYON = 8;

        private final Polygon ombre = new Polygon();
        private final Polygon corps = new Polygon();
        private final Polygon lumiere = new Polygon();
        private final Polygon reflet = new Polygon();
        private final Ellipse fixation = new Ellipse();
        private final Group noeud = new Group(ombre, fixation, corps, lumiere, reflet);

        private Barre() {
            ombre.setFill(Color.gray(0, 0.16));
            ombre.setEffect(new GaussianBlur(14));
            corps.setFill(Color.web("#5F5D5A"));
            lumiere.setFill(Color.web("#B4B2AE"));
            reflet.setFill(Color.web("#FAF9F7"));
            fixation.setFill(new LinearGradient(0, 0, 0.4, 1, true, CycleMethod.NO_CYCLE,
                    new Stop(0, Color.web("#F4F2EF")), new Stop(0.5, Color.web("#A9A7A3")),
                    new Stop(1, Color.web("#625F5C"))));
            fixation.setEffect(new DropShadow(10, 3, 5, Color.gray(0, 0.35)));
        }

        private void garderSeulementLeMetal() {
            noeud.getChildren().removeAll(ombre, fixation);
        }

        private void tracer(double x1, double y1, double taille1, double x2, double y2, double taille2) {
            tracerBande(ombre, 3, 5.5, x1, y1, taille1, x2, y2, taille2);
            tracerBande(corps, -1, 1, x1, y1, taille1, x2, y2, taille2);
            tracerBande(lumiere, -0.8, 0.45, x1, y1, taille1, x2, y2, taille2);
            tracerBande(reflet, -0.5, -0.15, x1, y1, taille1, x2, y2, taille2);
            // Rondelle qui fixe le bout du rail au mur.
            fixation.setCenterX(x2);
            fixation.setCenterY(y2);
            fixation.setRadiusX(RAYON * 2 * taille2);
            fixation.setRadiusY(RAYON * 3.2 * taille2);
        }

        /** Dessine une bande entre deux hauteurs du cylindre : -1 = bord du haut, 1 = bord du bas. */
        private void tracerBande(Polygon bande, double haut, double bas,
                double x1, double y1, double taille1, double x2, double y2, double taille2) {
            double rayon1 = RAYON * taille1;
            double rayon2 = RAYON * taille2;
            bande.getPoints().setAll(x1, y1 + haut * rayon1, x2, y2 + haut * rayon2,
                    x2, y2 + bas * rayon2, x1, y1 + bas * rayon1);
        }
    }

    /** Un vêtement suspendu : le point (0, 0) du dessin est l'endroit où le crochet touche le rail. */
    private static final class Piece {
        private static final double HAUTEUR_SOL = 566;
        private static final double LONGUEUR_DEVANT = 26;

        private final ImageView photo;
        private final Group noeud;
        private final ColorAdjust brume = new ColorAdjust();
        private final Scale echelle = new Scale(1, 1);
        private final Timeline glissement = new Timeline();
        /** Tourne autour du point (0, 0), donc autour du crochet. */
        private final Rotate inclinaison = new Rotate();
        private final Scale agrandissement = new Scale(1, 1);
        private final Timeline balancement = new Timeline();
        /** Petit morceau de rail redessiné devant le crochet, pour que le rail semble passer dedans. */
        private final Barre railDevant = new Barre();

        private Piece(Image image) {
            photo = new ImageView(image);
            photo.setPreserveRatio(true);
            // Un peu moins large que haut, pour que des chaussures ne sortent pas de l'écran.
            photo.setFitWidth(TAILLE_PIECE * 0.86);
            photo.setFitHeight(TAILLE_PIECE);
            // La largeur n'est connue qu'une fois la photo chargée : on la recentre à ce moment-là.
            centrer();
            image.progressProperty().addListener(observable -> centrer());
            photo.setY(DECALAGE_SOUS_RAIL);

            DropShadow ombrePortee = new DropShadow(26, 12, 16, Color.gray(0, 0.26));
            ombrePortee.setInput(brume);
            photo.setEffect(ombrePortee);

            Group suspendu = new Group(creerCintre("cintre"), creerCintre("cintre-reflet"), photo);
            suspendu.getTransforms().addAll(inclinaison, agrandissement);
            railDevant.garderSeulementLeMetal();
            // Le morceau dépasse un peu puis on le coupe net, sinon une fine ligne se verrait au raccord.
            railDevant.noeud.setClip(new Rectangle(-LONGUEUR_DEVANT, -TAILLE_PIECE, LONGUEUR_DEVANT, 2 * TAILLE_PIECE));
            noeud = new Group(creerOmbreAuSol(), suspendu, railDevant.noeud);
            noeud.getTransforms().add(echelle);
        }

        private Ellipse creerOmbreAuSol() {
            Ellipse ombre = new Ellipse(0, HAUTEUR_SOL, 215, 20);
            ombre.setFill(new RadialGradient(0, 0, 0.5, 0.5, 0.5, true, CycleMethod.NO_CYCLE,
                    new Stop(0, Color.gray(0, 0.30)), new Stop(0.55, Color.gray(0, 0.12)),
                    new Stop(1, Color.TRANSPARENT)));
            return ombre;
        }

        /**
         * Le rail vient vers nous à gauche du crochet : il en cache donc le côté gauche.
         *
         * @param pente         inclinaison du rail à l'écran
         * @param grossissement de combien le rail s'épaissit à chaque pixel vers la gauche
         */
        private void enfilerSurRail(double pente, double grossissement) {
            double bout = 2 * LONGUEUR_DEVANT;
            railDevant.tracer(-bout, -bout * pente, 1 + bout * grossissement, bout, bout * pente, 1 - bout * grossissement);
        }

        private SVGPath creerCintre(String style) {
            SVGPath cintre = new SVGPath();
            cintre.setContent("M -13 8 L -13 3 A 13 13 0 1 1 9 12.5 Q 0 18 0 25 L 0 28 L 78 58 L -78 58 L 0 28");
            cintre.getStyleClass().add(style);
            return cintre;
        }

        private void centrer() {
            photo.setX(-photo.getLayoutBounds().getWidth() / 2);
        }

        /** Indique si un point du dessin tombe sur le tissu, et non sur le vide autour. */
        private boolean estOpaque(double x, double y) {
            Bounds cadre = photo.getLayoutBounds();
            if (!cadre.contains(x, y)) {
                return false;
            }
            Image image = photo.getImage();
            if (image.getProgress() < 1 || image.isError()) {
                return false;
            }
            double largeur = image.getWidth() - 1;
            double hauteur = image.getHeight() - 1;
            int colonne = (int) ((x - cadre.getMinX()) / cadre.getWidth() * largeur);
            int ligne = (int) ((y - cadre.getMinY()) / cadre.getHeight() * hauteur);
            return image.getPixelReader().getColor(colonne, ligne).getOpacity() > 0.5;
        }

        private void pencher(double angle, double taille) {
            balancement.stop();
            balancement.getKeyFrames().setAll(new KeyFrame(DUREE_TRANSITION,
                    new KeyValue(inclinaison.angleProperty(), angle, Interpolator.EASE_BOTH),
                    new KeyValue(agrandissement.xProperty(), taille, Interpolator.EASE_BOTH),
                    new KeyValue(agrandissement.yProperty(), taille, Interpolator.EASE_BOTH)));
            balancement.playFromStart();
        }

        private void deplacer(
                double x, double y, double taille, double opacite, double voile, boolean anime) {
            glissement.stop();
            if (!anime) {
                noeud.setTranslateX(x);
                noeud.setTranslateY(y);
                echelle.setX(taille);
                echelle.setY(taille);
                noeud.setOpacity(opacite);
                brume.setBrightness(voile);
                return;
            }
            glissement.getKeyFrames().setAll(new KeyFrame(DUREE_TRANSITION,
                    new KeyValue(noeud.translateXProperty(), x, Interpolator.EASE_BOTH),
                    new KeyValue(noeud.translateYProperty(), y, Interpolator.EASE_BOTH),
                    new KeyValue(echelle.xProperty(), taille, Interpolator.EASE_BOTH),
                    new KeyValue(echelle.yProperty(), taille, Interpolator.EASE_BOTH),
                    new KeyValue(noeud.opacityProperty(), opacite, Interpolator.EASE_BOTH),
                    new KeyValue(brume.brightnessProperty(), voile, Interpolator.EASE_BOTH)));
            glissement.playFromStart();
        }
    }
}
