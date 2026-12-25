package fr.fitly.persistance;

import fr.fitly.modele.FitlyException;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.imageio.ImageIO;

/**
 * Range les photos et les modèles 3D dans le dossier de l'application, sous des noms générés.
 * Refuse tout chemin qui sortirait de ce dossier.
 */
public class StockageFichiers {

    private static final String HORS_DOSSIER = "Un fichier situé hors du dossier autorisé a été refusé.";
    private static final String LISTE_VETEMENTS = "vetements.txt";
    private static final int FICHIERS_ZIP_MAX = 50;
    private static final int TAILLE_ZIP_MAX = 300 * 1024 * 1024;

    private final Path racine;

    /**
     * Prépare le dossier de l'application.
     *
     * @param racine dossier de l'application, créé s'il n'existe pas
     */
    public StockageFichiers(Path racine) {
        this.racine = racine.toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.racine.resolve("photos"));
            Files.createDirectories(this.racine.resolve("essayages"));
        } catch (IOException e) {
            throw new FitlyException("Impossible de créer le dossier de Fitly.", e);
        }
    }

    /**
     * Transforme un chemin relatif en chemin complet situé dans un dossier.
     *
     * @param dossier       dossier autorisé
     * @param cheminRelatif chemin lu dans un fichier, donc non fiable
     * @return le chemin complet
     * @throws FitlyException si le chemin sort du dossier (par exemple avec « .. »)
     */
    public static Path resoudreDans(Path dossier, String cheminRelatif) {
        Path base = dossier.toAbsolutePath().normalize();
        try {
            // normalize() supprime les « .. » : on compare donc la vraie destination.
            Path resultat = base.resolve(cheminRelatif).normalize();
            if (!resultat.startsWith(base)) {
                throw new FitlyException(HORS_DOSSIER);
            }
            return resultat;
        } catch (InvalidPathException e) {
            throw new FitlyException(HORS_DOSSIER);
        }
    }

    /**
     * @param cheminRelatif chemin relatif au dossier de l'application
     * @return le chemin complet
     * @throws FitlyException si le chemin sort du dossier
     */
    public Path resoudre(String cheminRelatif) {
        return resoudreDans(racine, cheminRelatif);
    }

    /**
     * Enregistre la photo d'un vêtement et sa version sans fond.
     *
     * @param id       identifiant du vêtement
     * @param photo    photo complète
     * @param detouree photo sans fond
     */
    public void enregistrerPhotos(String id, BufferedImage photo, BufferedImage detouree) {
        ecrire(photo, cheminPhoto(id));
        ecrire(detouree, cheminPhotoDetouree(id));
    }

    /**
     * @param id identifiant du vêtement
     * @return l'emplacement de sa photo complète
     */
    public Path cheminPhoto(String id) {
        return resoudre("photos/" + verifierId(id) + ".png");
    }

    /**
     * @param id identifiant du vêtement
     * @return l'emplacement de sa photo sans fond
     */
    public Path cheminPhotoDetouree(String id) {
        return resoudre("photos/" + verifierId(id) + "-detouree.png");
    }

    /**
     * Enregistre la photo de l'utilisateur, en remplaçant l'ancienne.
     *
     * @param photo photo en pied
     */
    public void enregistrerPhotoPersonne(BufferedImage photo) {
        ecrire(photo, cheminPhotoPersonne());
    }

    /**
     * @return l'emplacement de la photo de l'utilisateur
     */
    public Path cheminPhotoPersonne() {
        return resoudre("moi.png");
    }

    /**
     * @param cleTenue identifiant de la tenue
     * @return le dossier de son image et de son modèle 3D
     */
    public Path dossierEssayage(String cleTenue) {
        return resoudre("essayages/" + verifierId(cleTenue));
    }

    /**
     * Crée le dossier d'une tenue et y note les vêtements portés.
     *
     * @param cleTenue     identifiant de la tenue
     * @param idsVetements identifiants des vêtements portés
     */
    public void creerEssayage(String cleTenue, List<String> idsVetements) {
        try {
            Files.write(Files.createDirectories(dossierEssayage(cleTenue)).resolve(LISTE_VETEMENTS), idsVetements);
        } catch (IOException e) {
            throw new FitlyException("Le dossier de l'essayage n'a pas pu être créé.", e);
        }
    }

    /** Efface toutes les images et tous les modèles 3D de l'utilisateur. */
    public void supprimerEssayages() {
        supprimerEssayagesAvec("");
    }

    /**
     * Efface les essayages qui utilisent un vêtement.
     *
     * @param idVetement identifiant du vêtement ; un texte vide correspond à tous les essayages
     */
    public void supprimerEssayagesAvec(String idVetement) {
        try (Stream<Path> dossiers = Files.list(resoudre("essayages"))) {
            for (Path dossier : dossiers.toList()) {
                Path liste = dossier.resolve(LISTE_VETEMENTS);
                // Sans liste, on ne sait pas qui l'utilise : mieux vaut effacer que garder une image oubliée.
                if (Files.notExists(liste) || Files.readString(liste).contains(idVetement)) {
                    supprimerDossier(dossier);
                }
            }
        } catch (IOException e) {
            throw new FitlyException("Certains essayages n'ont pas pu être effacés.", e);
        }
    }

    private void supprimerDossier(Path dossier) throws IOException {
        try (Stream<Path> chemins = Files.walk(dossier)) {
            // Ordre inverse : un dossier ne peut être effacé qu'une fois vide.
            for (Path chemin : chemins.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(chemin);
            }
        }
    }

    /**
     * @return l'emplacement du fichier JSON de sauvegarde
     */
    public Path getFichierDonnees() {
        return resoudre("fitly.json");
    }

    /**
     * Efface les photos d'un vêtement.
     *
     * @param id identifiant du vêtement
     */
    public void supprimerFichiers(String id) {
        try {
            Files.deleteIfExists(cheminPhotoDetouree(id));
            Files.deleteIfExists(cheminPhoto(id));
        } catch (IOException e) {
            throw new FitlyException("Certains fichiers du vêtement n'ont pas pu être effacés.", e);
        }
    }

    /**
     * Vérifie qu'un identifiant est bien un UUID, donc sans danger dans un nom de fichier.
     *
     * @param id identifiant à vérifier
     * @return l'identifiant
     * @throws FitlyException si ce n'est pas un UUID
     */
    public static String verifierId(String id) {
        try {
            // UUID.fromString accepte des formes raccourcies : on exige l'écriture exacte.
            if (UUID.fromString(id).toString().equals(id)) {
                return id;
            }
        } catch (IllegalArgumentException e) {
            throw new FitlyException(HORS_DOSSIER);
        }
        throw new FitlyException(HORS_DOSSIER);
    }

    /**
     * Ouvre une archive ZIP reçue d'Internet, sans lui faire confiance ni recréer ses sous-dossiers.
     *
     * @param archive     contenu du fichier ZIP
     * @param destination dossier où écrire
     * @return les fichiers créés
     * @throws FitlyException si une entrée vise un autre dossier (attaque « Zip Slip ») ou si l'archive
     *                        est abîmée ou démesurée
     */
    public static List<Path> extraireZip(byte[] archive, Path destination) {
        List<Path> extraits = new ArrayList<>();
        int tailleRestante = TAILLE_ZIP_MAX;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archive))) {
            for (ZipEntry entree = zip.getNextEntry(); entree != null; entree = zip.getNextEntry()) {
                Path cible = resoudreDans(destination, entree.getName());
                if (entree.isDirectory()) {
                    continue;
                }
                // La taille annoncée peut mentir : on compte les octets réellement décompressés.
                byte[] contenu = zip.readNBytes(tailleRestante);
                tailleRestante -= contenu.length;
                if (tailleRestante == 0 || extraits.size() == FICHIERS_ZIP_MAX) {
                    throw new FitlyException("L'archive reçue est trop volumineuse.");
                }
                extraits.add(Files.write(destination.resolve(cible.getFileName()), contenu));
            }
        } catch (IOException e) {
            throw new FitlyException("L'archive reçue est illisible.", e);
        }
        return extraits;
    }

    private void ecrire(BufferedImage image, Path fichier) {
        try {
            ImageIO.write(image, "png", fichier.toFile());
        } catch (IOException e) {
            throw new FitlyException("La photo n'a pas pu être enregistrée.", e);
        }
    }
}
