package fr.fitly.modele;

/**
 * Vêtement du haut du corps : t-shirt, pull, chemise.
 */
public class Haut extends Vetement {

    /**
     * @param id      identifiant unique
     * @param nom     nom
     * @param couleur couleur
     * @param saison  saison
     */
    public Haut(String id, String nom, String couleur, Saison saison) {
        super(id, nom, couleur, saison);
    }

    @Override
    public Categorie getCategorie() {
        return Categorie.HAUT;
    }
}
