package fr.fitly.persistance;

import fr.fitly.modele.FitlyException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Un modèle 3D lu dans un fichier texte au format OBJ, avec sa texture.
 *
 * <p>Lignes utilisées : {@code v} (point), {@code vt} (coordonnée de texture),
 * {@code f} (face) et {@code mtllib} (fichier des matériaux). Les autres sont ignorées.
 *
 * @param points        coordonnées x, y, z des sommets, à la suite
 * @param coordTextures coordonnées u, v dans l'image de texture, à la suite
 * @param faces         triangles : trois couples (numéro de point, numéro de coordonnée de texture)
 * @param texture       image de texture, vide si le modèle n'en a pas
 */
public record MaillageObj(float[] points, float[] coordTextures, int[] faces, Optional<Path> texture) {

    private static final String MESSAGE_ILLISIBLE = "Le modèle 3D est illisible.";

    /**
     * Lit un fichier OBJ.
     *
     * @param fichierObj      fichier à lire
     * @param dossierAutorise dossier dont les matériaux et la texture ne doivent pas sortir
     * @return le maillage lu
     * @throws FitlyException si le fichier est absent, vide ou mal formé
     */
    public static MaillageObj lire(Path fichierObj, Path dossierAutorise) {
        List<Float> points = new ArrayList<>();
        List<Float> coordTextures = new ArrayList<>();
        List<Integer> faces = new ArrayList<>();
        Optional<Path> texture = Optional.empty();
        try {
            for (String ligne : lireLignes(fichierObj)) {
                String[] mots = ligne.split("\\s+");
                switch (mots[0]) {
                    case "v" -> ajouterPoint(mots, points);
                    case "vt" -> ajouterCoordTexture(mots, coordTextures);
                    case "f" -> ajouterFace(mots, points.size() / 3, coordTextures.size() / 2, faces);
                    case "mtllib" -> texture = lireTexture(
                            trouverFichier(dossierAutorise, valeur(ligne)), dossierAutorise);
                    default -> { }
                }
            }
        } catch (IOException | NumberFormatException | ArrayIndexOutOfBoundsException e) {
            throw new FitlyException(MESSAGE_ILLISIBLE, e);
        }
        if (faces.isEmpty()) {
            throw new FitlyException(MESSAGE_ILLISIBLE);
        }
        if (coordTextures.isEmpty()) {
            // JavaFX exige au moins une coordonnée de texture, même sans texture.
            coordTextures.addAll(List.of(0f, 0f));
        }
        return new MaillageObj(versFloats(points), versFloats(coordTextures),
                faces.stream().mapToInt(Integer::intValue).toArray(), texture);
    }

    private static Optional<Path> lireTexture(Path fichierMtl, Path dossierAutorise) throws IOException {
        if (!Files.exists(fichierMtl)) {
            return Optional.empty();
        }
        // Une seule texture est gérée : la première couleur de base (map_Kd) trouvée.
        for (String ligne : lireLignes(fichierMtl)) {
            if (ligne.startsWith("map_Kd ")) {
                return Optional.of(trouverFichier(dossierAutorise, valeur(ligne)))
                        .filter(Files::exists);
            }
        }
        return Optional.empty();
    }

    /** Vérifie le chemin, puis cherche le fichier dans le dossier même : l'archive y est ouverte à plat. */
    private static Path trouverFichier(Path dossierAutorise, String cheminRelatif) {
        return dossierAutorise.toAbsolutePath()
                .resolve(StockageFichiers.resoudreDans(dossierAutorise, cheminRelatif).getFileName());
    }

    private static List<String> lireLignes(Path fichier) throws IOException {
        return Files.readAllLines(fichier, StandardCharsets.UTF_8).stream().map(String::strip).toList();
    }

    /** Renvoie tout ce qui suit le mot-clé, car un nom de fichier peut contenir des espaces. */
    private static String valeur(String ligne) {
        String[] parties = ligne.split("\\s+", 2);
        return parties[1];
    }

    private static void ajouterPoint(String[] mots, List<Float> points) {
        points.add(Float.parseFloat(mots[1]));
        // Dans un OBJ, y monte ; dans JavaFX, y descend. Inverser y et z revient à un
        // demi-tour : le modèle est à l'endroit et ses faces restent orientées vers l'extérieur.
        points.add(-Float.parseFloat(mots[2]));
        points.add(-Float.parseFloat(mots[3]));
    }

    private static void ajouterCoordTexture(String[] mots, List<Float> coordTextures) {
        coordTextures.add(Float.parseFloat(mots[1]));
        // L'origine d'une texture OBJ est en bas à gauche, celle de JavaFX en haut à gauche.
        coordTextures.add(1 - Float.parseFloat(mots[2]));
    }

    private static void ajouterFace(String[] mots, int nbPoints, int nbCoordTextures, List<Integer> faces) {
        // JavaFX n'accepte que des triangles : on découpe la face en éventail depuis son 1er sommet.
        for (int i = 2; i < mots.length - 1; i++) {
            ajouterSommet(mots[1], nbPoints, nbCoordTextures, faces);
            ajouterSommet(mots[i], nbPoints, nbCoordTextures, faces);
            ajouterSommet(mots[i + 1], nbPoints, nbCoordTextures, faces);
        }
    }

    private static void ajouterSommet(String sommet, int nbPoints, int nbCoordTextures, List<Integer> faces) {
        // Formes possibles : « 5 », « 5/2 », « 5//3 » ou « 5/2/3 » (point / texture / normale).
        String[] numeros = sommet.split("/");
        boolean aUneTexture = numeros.length > 1 && !numeros[1].isEmpty();
        faces.add(versIndice(numeros[0], nbPoints));
        faces.add(aUneTexture ? versIndice(numeros[1], nbCoordTextures) : 0);
    }

    private static int versIndice(String numero, int nombreLus) {
        int valeur = Integer.parseInt(numero);
        // L'OBJ compte à partir de 1 ; un numéro négatif compte à partir du dernier élément lu.
        int indice = valeur > 0 ? valeur - 1 : nombreLus + valeur;
        if (indice < 0 || indice >= nombreLus) {
            throw new FitlyException(MESSAGE_ILLISIBLE);
        }
        return indice;
    }

    private static float[] versFloats(List<Float> valeurs) {
        float[] tableau = new float[valeurs.size()];
        for (int i = 0; i < tableau.length; i++) {
            tableau[i] = valeurs.get(i);
        }
        return tableau;
    }
}
