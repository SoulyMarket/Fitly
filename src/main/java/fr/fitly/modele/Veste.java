package fr.fitly.modele;

/**
 * Vêtement porté par-dessus les autres : veste, manteau, blazer.
 */
public class Veste extends Vetement {

    /**
     * @param id      identifiant unique
     * @param nom     nom
     * @param couleur couleur
     * @param saison  saison
     */
    public Veste(String id, String nom, String couleur, Saison saison) {
        super(id, nom, couleur, saison);
    }

    @Override
    public Categorie getCategorie() {
        return Categorie.VESTE;
    }
}
