package fr.fitly.modele;

/**
 * Saison pendant laquelle un vêtement se porte.
 */
public enum Saison {
    PRINTEMPS("Printemps"),
    ETE("Été"),
    AUTOMNE("Automne"),
    HIVER("Hiver"),
    TOUTES_SAISONS("Toutes saisons");

    private final String libelle;

    Saison(String libelle) {
        this.libelle = libelle;
    }

    /**
     * @return le nom affiché à l'écran
     */
    public String getLibelle() {
        return libelle;
    }
}
