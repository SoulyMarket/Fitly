package fr.fitly.modele;

import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/**
 * Ce que tous les vêtements ont en commun. Chaque sous-classe représente une catégorie.
 */
public abstract class Vetement {

    /** Longueur maximale du nom. */
    public static final int LONGUEUR_MAX_NOM = 40;
    /** Longueur maximale de la couleur. */
    public static final int LONGUEUR_MAX_COULEUR = 30;

    private final String id;
    private final String nom;
    private final String couleur;
    private final Saison saison;
    private boolean propre = true;
    private LocalDate dernierPort;

    /**
     * Crée un vêtement propre et jamais porté.
     *
     * @param id      identifiant unique (UUID)
     * @param nom     nom, 40 caractères maximum
     * @param couleur couleur, 30 caractères maximum
     * @param saison  saison
     * @throws FitlyException si un texte est vide ou trop long
     */
    protected Vetement(String id, String nom, String couleur, Saison saison) {
        this.id = Objects.requireNonNull(id);
        this.nom = verifierTexte("nom", nom, LONGUEUR_MAX_NOM);
        this.couleur = verifierTexte("couleur", couleur, LONGUEUR_MAX_COULEUR);
        this.saison = Objects.requireNonNull(saison);
    }

    /**
     * Crée le vêtement de la bonne sous-classe à partir de sa catégorie.
     *
     * @param categorie catégorie voulue
     * @param id        identifiant unique
     * @param nom       nom
     * @param couleur   couleur
     * @param saison    saison
     * @return un haut, un bas, des chaussures ou une veste
     */
    public static Vetement creer(Categorie categorie, String id, String nom, String couleur, Saison saison) {
        return switch (categorie) {
            case HAUT -> new Haut(id, nom, couleur, saison);
            case BAS -> new Bas(id, nom, couleur, saison);
            case CHAUSSURES -> new Chaussures(id, nom, couleur, saison);
            case VESTE -> new Veste(id, nom, couleur, saison);
        };
    }

    private static String verifierTexte(String champ, String texte, int longueurMax) {
        if (texte == null || texte.isBlank() || texte.strip().length() > longueurMax) {
            throw new FitlyException(
                    "Le champ « " + champ + " » doit contenir entre 1 et " + longueurMax + " caractères.");
        }
        return texte.strip();
    }

    /**
     * @return la catégorie, connue seulement par la sous-classe
     */
    public abstract Categorie getCategorie();

    /**
     * Enregistre que le vêtement a été porté.
     *
     * @param jour jour où il a été porté
     */
    public void porter(LocalDate jour) {
        dernierPort = Objects.requireNonNull(jour);
    }

    /**
     * @param propre faux pour mettre le vêtement au linge sale
     */
    public void setPropre(boolean propre) {
        this.propre = propre;
    }

    /**
     * @param aujourdhui date du jour
     * @param jours      nombre de jours à regarder en arrière
     * @return vrai s'il a été porté aujourd'hui ou pendant ces derniers jours
     */
    public boolean estPorteRecemment(LocalDate aujourdhui, int jours) {
        return dernierPort != null && !dernierPort.isBefore(aujourdhui.minusDays(jours));
    }

    /** @return l'identifiant unique */
    public String getId() {
        return id;
    }

    /** @return le nom */
    public String getNom() {
        return nom;
    }

    /** @return la couleur */
    public String getCouleur() {
        return couleur;
    }

    /** @return la saison */
    public Saison getSaison() {
        return saison;
    }

    /** @return vrai si le vêtement est propre */
    public boolean estPropre() {
        return propre;
    }

    /** @return le dernier jour où il a été porté, vide s'il ne l'a jamais été */
    public Optional<LocalDate> getDernierPort() {
        return Optional.ofNullable(dernierPort);
    }
}
