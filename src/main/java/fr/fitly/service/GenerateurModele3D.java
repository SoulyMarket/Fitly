package fr.fitly.service;

import java.nio.file.Path;
import java.util.function.BiConsumer;

/**
 * Service qui transforme une image en modèle 3D.
 */
public interface GenerateurModele3D {

    /** Nom du fichier OBJ créé dans le dossier de sortie. */
    String NOM_MODELE = "modele.obj";

    /**
     * Crée {@value #NOM_MODELE} et ses textures.
     *
     * @param image         image de départ
     * @param dossierSortie dossier où écrire le modèle
     * @param suivi         reçoit l'avancement, entre 0 et 1, et l'étape en cours
     */
    void genererModele(Path image, Path dossierSortie, BiConsumer<Double, String> suivi);
}
