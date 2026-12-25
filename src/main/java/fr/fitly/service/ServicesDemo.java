package fr.fitly.service;

import fr.fitly.modele.Categorie;
import fr.fitly.modele.FitlyException;
import fr.fitly.modele.Haut;
import fr.fitly.modele.Saison;
import fr.fitly.modele.Tenue;
import fr.fitly.modele.Vetement;
import fr.fitly.persistance.MaillageObj;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.stream.Stream;

/**
 * Version hors ligne de tous les services externes : le styliste répond toujours la même chose, et un
 * mannequin déjà modélisé remplace les images et les modèles 3D créés par l'IA.
 */
public class ServicesDemo implements Styliste, GenerateurModele3D {

    /** Pull en maille, jean droit, derbies en cuir et blazer croisé de la garde-robe d'exemple. */
    private static final Set<String> TENUE_CONSEILLEE = Set.of("3f0c1a2b-3d4e-4f5a-8b6c-7d8e9f0a1b2c",
            "5f0c1a2b-3d4e-4f5a-8b6c-7d8e9f0a1b2c", "8f0c1a2b-3d4e-4f5a-8b6c-7d8e9f0a1b2c",
            "2f0c1a2b-3d4e-4f5a-8b6c-7d8e9f0a1b2c");
    private static final String SANS_IA = "En démo, le mannequin s'habille directement, sans IA.";

    /** Modèles déjà lus, pour qu'un vêtement remis s'affiche aussitôt. */
    private final Map<String, MaillageObj> modeles = new ConcurrentHashMap<>();

    /**
     * Copie la garde-robe d'exemple, sauf si elle est déjà installée.
     *
     * @param destination dossier de démonstration
     */
    public static void installer(Path destination) {
        if (Files.exists(destination)) {
            return;
        }
        try {
            Path source = Path.of(ServicesDemo.class.getResource("/demo").toURI());
            try (Stream<Path> chemins = Files.walk(source)) {
                for (Path chemin : chemins.toList()) {
                    Files.copy(chemin, destination.resolve(source.relativize(chemin)));
                }
            }
        } catch (IOException | URISyntaxException e) {
            throw new FitlyException("Les vêtements d'exemple n'ont pas pu être installés.", e);
        }
    }

    @Override
    public Vetement decrire(String id, Path photo) {
        return new Haut(id, "Pièce d'exemple", "À préciser", Saison.TOUTES_SAISONS);
    }

    @Override
    public Tenue proposer(String demande, List<Vetement> vetements) {
        List<Vetement> pieces = vetements.stream().filter(piece -> TENUE_CONSEILLEE.contains(piece.getId())).toList();
        return Tenue.composer(pieces, "Le blazer donne une allure sérieuse et le pull en maille tient chaud.");
    }

    @Override
    public void habiller(Path personne, List<Path> vetements, Path imageSortie) {
        throw new FitlyException(SANS_IA);
    }

    @Override
    public void genererModele(Path image, Path dossierSortie, BiConsumer<Double, String> suivi) {
        throw new FitlyException(SANS_IA);
    }

    /**
     * Choisit les modèles 3D à montrer : la tête, puis un vêtement ou la peau pour chaque catégorie.
     *
     * @param pieces vêtements choisis, un par catégorie au maximum
     * @return les modèles, prévus pour s'emboîter sur le même corps
     */
    public List<MaillageObj> habillerMannequin(Collection<Vetement> pieces) {
        Map<Categorie, String> noms = new EnumMap<>(Map.of(Categorie.HAUT, "peau-haut",
                Categorie.BAS, "peau-bas", Categorie.CHAUSSURES, "peau-chaussures"));
        pieces.stream().filter(ServicesDemo::aUnModele3D)
                .forEach(piece -> noms.put(piece.getCategorie(), piece.getId()));
        if (noms.containsKey(Categorie.VESTE)) {
            // Un haut entier traverserait la veste : on ne garde que le col et le devant.
            noms.merge(Categorie.HAUT, "-sous-veste", String::concat);
        }
        return Stream.concat(Stream.of("peau-tete"), noms.values().stream())
                .map(nom -> modeles.computeIfAbsent(nom, this::lireModele)).toList();
    }

    /**
     * @param vetement vêtement de la démo
     * @return vrai s'il peut être montré sur le mannequin
     */
    public static boolean aUnModele3D(Vetement vetement) {
        return ServicesDemo.class.getResource(cheminModele(vetement.getId())) != null;
    }

    private static String cheminModele(String nom) {
        return "/mannequin/" + nom + ".obj";
    }

    private MaillageObj lireModele(String nom) {
        try {
            Path fichier = Path.of(getClass().getResource(cheminModele(nom)).toURI());
            return MaillageObj.lire(fichier, fichier.getParent());
        } catch (URISyntaxException e) {
            throw new FitlyException("Le mannequin de la démo est illisible.", e);
        }
    }
}
