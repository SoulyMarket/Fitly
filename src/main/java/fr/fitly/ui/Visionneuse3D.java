package fr.fitly.ui;

import fr.fitly.persistance.MaillageObj;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javafx.geometry.Bounds;
import javafx.scene.AmbientLight;
import javafx.scene.Group;
import javafx.scene.PerspectiveCamera;
import javafx.scene.PointLight;
import javafx.scene.SceneAntialiasing;
import javafx.scene.SubScene;
import javafx.scene.image.Image;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.paint.PhongMaterial;
import javafx.scene.shape.MeshView;
import javafx.scene.shape.TriangleMesh;
import javafx.scene.transform.Rotate;
import javafx.scene.transform.Scale;
import javafx.scene.transform.Translate;

/**
 * Zone d'affichage 3D : une caméra, des lumières et des modèles que l'on fait tourner à la souris.
 */
public class Visionneuse3D extends Pane {

    private static final double DISTANCE_CAMERA = 4.5;
    private static final double DEGRES_PAR_PIXEL = 0.4;
    private static final double INCLINAISON_MAX = 60;

    private final Group racine3D = new Group();
    private final Map<MaillageObj, MeshView> vues = new HashMap<>();
    private final Rotate rotationX = new Rotate(0, Rotate.X_AXIS);
    private final Rotate rotationY = new Rotate(0, Rotate.Y_AXIS);
    private double sourisX;
    private double sourisY;

    /**
     * Crée une zone vide, prête à recevoir un modèle.
     */
    public Visionneuse3D() {
        racine3D.getTransforms().addAll(rotationX, rotationY);
        getChildren().add(creerScene3D());
        activerRotationSouris();
        // Permet de faire glisser la souris depuis n'importe quel point de la zone.
        setPickOnBounds(true);
    }

    /**
     * Affiche des modèles ensemble, à la place des précédents et sous le même angle. Ils sont centrés
     * et ramenés à une taille de 2 unités, quelle que soit leur taille d'origine.
     *
     * @param maillages modèles à afficher, par exemple un corps et ses vêtements
     */
    public void afficher(List<MaillageObj> maillages) {
        // Les pièces déjà à l'écran sont gardées, pour ne pas relire leur texture.
        vues.keySet().retainAll(maillages);
        maillages.forEach(maillage -> vues.computeIfAbsent(maillage, this::creerMeshView));
        Group ensemble = new Group(List.copyOf(vues.values()));
        Bounds limites = ensemble.getBoundsInLocal();
        double plusGrandCote = Math.max(limites.getWidth(), Math.max(limites.getHeight(), limites.getDepth()));
        double echelle = 2 / plusGrandCote;
        // JavaFX applique la dernière transformation en premier : centrer, puis réduire.
        ensemble.getTransforms().addAll(
                new Scale(echelle, echelle, echelle),
                new Translate(-limites.getCenterX(), -limites.getCenterY(), -limites.getCenterZ()));
        racine3D.getChildren().setAll(ensemble);
    }

    private SubScene creerScene3D() {
        PerspectiveCamera camera = new PerspectiveCamera(true);
        camera.setTranslateZ(-DISTANCE_CAMERA);

        // Éclairage de studio : une lampe forte devant, une douce derrière pour détacher les bords.
        PointLight principale = creerLampe(Color.web("#A8A49C"), -4, -4, -5);
        PointLight contour = creerLampe(Color.web("#4E5258"), 5, -2, 3);
        // Les lumières sont hors de racine3D pour rester fixes quand le modèle tourne.
        Group monde = new Group(new AmbientLight(Color.gray(0.52)), principale, contour, racine3D);

        SubScene scene3D = new SubScene(monde, 1, 1, true, SceneAntialiasing.BALANCED);
        scene3D.setCamera(camera);
        scene3D.widthProperty().bind(widthProperty());
        scene3D.heightProperty().bind(heightProperty());
        // Sans cela, le panneau s'agrandirait pour suivre la scène, qui suit elle-même le panneau.
        scene3D.setManaged(false);
        return scene3D;
    }

    private PointLight creerLampe(Color couleur, double x, double y, double z) {
        PointLight lampe = new PointLight(couleur);
        lampe.getTransforms().add(new Translate(x, y, z));
        return lampe;
    }

    private void activerRotationSouris() {
        setOnMousePressed(evenement -> memoriserSouris(evenement.getX(), evenement.getY()));
        setOnMouseDragged(evenement -> {
            double deplacementX = evenement.getX() - sourisX;
            double deplacementY = evenement.getY() - sourisY;
            rotationY.setAngle(rotationY.getAngle() - deplacementX * DEGRES_PAR_PIXEL);
            double inclinaison = rotationX.getAngle() + deplacementY * DEGRES_PAR_PIXEL;
            rotationX.setAngle(Math.clamp(inclinaison, -INCLINAISON_MAX, INCLINAISON_MAX));
            memoriserSouris(evenement.getX(), evenement.getY());
        });
    }

    private void memoriserSouris(double x, double y) {
        sourisX = x;
        sourisY = y;
    }

    private MeshView creerMeshView(MaillageObj maillage) {
        TriangleMesh mesh = new TriangleMesh();
        mesh.getPoints().setAll(maillage.points());
        mesh.getTexCoords().setAll(maillage.coordTextures());
        mesh.getFaces().setAll(maillage.faces());

        PhongMaterial materiau = new PhongMaterial(Color.WHITE);
        maillage.texture().ifPresent(
                texture -> materiau.setDiffuseMap(new Image(texture.toUri().toString())));

        MeshView vue = new MeshView(mesh);
        vue.setMaterial(materiau);
        return vue;
    }
}
