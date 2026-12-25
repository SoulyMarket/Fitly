package fr.fitly.modele;

/**
 * Paire de chaussures.
 */
public class Chaussures extends Vetement {

    /**
     * @param id      identifiant unique
     * @param nom     nom
     * @param couleur couleur
     * @param saison  saison
     */
    public Chaussures(String id, String nom, String couleur, Saison saison) {
        super(id, nom, couleur, saison);
    }

    @Override
    public Categorie getCategorie() {
        return Categorie.CHAUSSURES;
    }
}
