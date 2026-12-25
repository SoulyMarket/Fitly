package fr.fitly.modele;

/**
 * Vêtement du bas du corps : pantalon, jean, jupe.
 */
public class Bas extends Vetement {

    /**
     * @param id      identifiant unique
     * @param nom     nom
     * @param couleur couleur
     * @param saison  saison
     */
    public Bas(String id, String nom, String couleur, Saison saison) {
        super(id, nom, couleur, saison);
    }

    @Override
    public Categorie getCategorie() {
        return Categorie.BAS;
    }
}
