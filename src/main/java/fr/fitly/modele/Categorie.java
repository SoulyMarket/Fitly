package fr.fitly.modele;

import java.util.List;

/**
 * Les quatre sortes de vêtements gérées par Fitly.
 */
public enum Categorie {
    HAUT("Haut"),
    BAS("Bas"),
    CHAUSSURES("Chaussures"),
    VESTE("Veste");

    /** Une tenue contient toujours une pièce de chacune de ces catégories ; la veste est facultative. */
    public static final List<Categorie> OBLIGATOIRES = List.of(HAUT, BAS, CHAUSSURES);

    private final String libelle;

    Categorie(String libelle) {
        this.libelle = libelle;
    }

    /**
     * @return le nom affiché à l'écran
     */
    public String getLibelle() {
        return libelle;
    }
}
