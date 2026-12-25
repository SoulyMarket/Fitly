package fr.fitly.modele;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Une tenue complète : un haut, un bas, des chaussures et, si besoin, une veste.
 *
 * <p>Grâce aux types des champs, une tenue avec deux bas ou sans haut ne peut pas exister.
 */
public class Tenue {

    private final Haut haut;
    private final Bas bas;
    private final Chaussures chaussures;
    private final Veste veste;
    private final String raison;

    private Tenue(Haut haut, Bas bas, Chaussures chaussures, Veste veste, String raison) {
        this.haut = haut;
        this.bas = bas;
        this.chaussures = chaussures;
        this.veste = veste;
        this.raison = raison;
    }

    /**
     * Compose une tenue à partir de vêtements donnés dans n'importe quel ordre.
     *
     * @param pieces vêtements choisis
     * @param raison explication du styliste, ou {@code null}
     * @return la tenue
     * @throws FitlyException s'il manque une pièce ou si une catégorie est en double
     */
    public static Tenue composer(List<Vetement> pieces, String raison) {
        return new Tenue(
                trouver(pieces, Haut.class).orElseThrow(() -> pieceManquante(Categorie.HAUT)),
                trouver(pieces, Bas.class).orElseThrow(() -> pieceManquante(Categorie.BAS)),
                trouver(pieces, Chaussures.class).orElseThrow(() -> pieceManquante(Categorie.CHAUSSURES)),
                trouver(pieces, Veste.class).orElse(null),
                raison);
    }

    /**
     * @param pieces vêtements choisis jusqu'ici, un par catégorie au maximum
     * @return la tenue, vide tant qu'il manque un haut, un bas ou des chaussures
     */
    public static Optional<Tenue> siComplete(Collection<Vetement> pieces) {
        boolean complete = pieces.stream().map(Vetement::getCategorie).toList().containsAll(Categorie.OBLIGATOIRES);
        return complete ? Optional.of(composer(List.copyOf(pieces), null)) : Optional.empty();
    }

    private static <T extends Vetement> Optional<T> trouver(List<Vetement> pieces, Class<T> type) {
        List<T> trouvees = pieces.stream().filter(type::isInstance).map(type::cast).toList();
        if (trouvees.size() > 1) {
            throw new FitlyException("Une tenue ne peut pas contenir deux pièces de la même catégorie.");
        }
        return trouvees.stream().findFirst();
    }

    private static FitlyException pieceManquante(Categorie categorie) {
        return new FitlyException("Tenue incomplète, il manque : " + categorie.getLibelle().toLowerCase() + ".");
    }

    /**
     * @return les trois ou quatre vêtements de la tenue
     */
    public List<Vetement> getPieces() {
        List<Vetement> pieces = new ArrayList<>(List.of(haut, bas, chaussures));
        if (veste != null) {
            pieces.add(veste);
        }
        return pieces;
    }

    /**
     * @return un identifiant toujours identique pour les mêmes vêtements, qui sert de nom de dossier
     */
    public String getCle() {
        String ids = getPieces().stream().map(Vetement::getId).sorted().collect(Collectors.joining(","));
        return UUID.nameUUIDFromBytes(ids.getBytes(StandardCharsets.UTF_8)).toString();
    }

    /**
     * @param idVetement identifiant cherché
     * @return vrai si ce vêtement fait partie de la tenue
     */
    public boolean contient(String idVetement) {
        return getPieces().stream().anyMatch(piece -> Objects.equals(piece.getId(), idVetement));
    }

    /**
     * @return l'explication du styliste, si la tenue vient de lui
     */
    public Optional<String> getRaison() {
        return Optional.ofNullable(raison);
    }
}
