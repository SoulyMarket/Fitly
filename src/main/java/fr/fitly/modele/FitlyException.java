package fr.fitly.modele;

/**
 * Erreur de l'application dont le message, en français, peut être montré tel quel à l'utilisateur.
 */
public class FitlyException extends RuntimeException {

    /**
     * @param messageUtilisateur message simple en français
     */
    public FitlyException(String messageUtilisateur) {
        super(messageUtilisateur);
    }

    /**
     * @param messageUtilisateur message simple en français
     * @param cause              erreur technique d'origine, jamais affichée à l'écran
     */
    public FitlyException(String messageUtilisateur, Throwable cause) {
        super(messageUtilisateur, cause);
    }
}
