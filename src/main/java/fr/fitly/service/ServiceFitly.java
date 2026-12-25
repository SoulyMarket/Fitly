package fr.fitly.service;

import fr.fitly.modele.Categorie;
import fr.fitly.modele.FitlyException;
import fr.fitly.modele.GardeRobe;
import fr.fitly.modele.Tenue;
import fr.fitly.modele.Vetement;
import fr.fitly.persistance.DepotFitly;
import fr.fitly.persistance.MaillageObj;
import fr.fitly.persistance.StockageFichiers;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * Tout ce que l'utilisateur peut faire. Les écrans appellent seulement cette classe, et chaque
 * modification est sauvegardée aussitôt.
 */
public class ServiceFitly {

    /** Longueur maximale d'une demande au styliste. */
    public static final int LONGUEUR_MAX_DEMANDE = 300;
    /** « Surprends-moi » écarte ce qui a été porté aujourd'hui ou pendant ces derniers jours. */
    public static final int JOURS_SANS_REPETITION = 3;

    private static final String NOM_IMAGE = "tenue.png";

    private final StockageFichiers stockage;
    private final DepotFitly depot;
    private final GardeRobe gardeRobe;
    private final Styliste styliste;
    private final GenerateurModele3D generateur;
    private final Random hasard;
    private final PreparateurPhoto preparateur = new PreparateurPhoto();

    /**
     * @param stockage   dossier de l'application
     * @param styliste   intelligence artificielle, réelle ou de démonstration
     * @param generateur créateur de modèles 3D, réel ou de démonstration
     * @param hasard     source de hasard ; les tests en donnent une prévisible
     */
    public ServiceFitly(StockageFichiers stockage, Styliste styliste, GenerateurModele3D generateur, Random hasard) {
        this.stockage = stockage;
        this.styliste = styliste;
        this.generateur = generateur;
        this.hasard = hasard;
        this.depot = new DepotFitly(stockage);
        this.gardeRobe = depot.charger();
    }

    // ----------------------------------------------------------------- Garde-robe

    /** @return tous les vêtements */
    public List<Vetement> getVetements() {
        return gardeRobe.getVetements();
    }

    /**
     * @param idVetement identifiant du vêtement
     * @return l'emplacement de sa photo sans fond
     */
    public Path cheminPhoto(String idVetement) {
        return stockage.cheminPhotoDetouree(idVetement);
    }

    /**
     * Vérifie une photo, retire son fond et l'enregistre sous un nom généré.
     *
     * @param source fichier choisi par l'utilisateur
     * @return l'identifiant de la photo, qui sera aussi celui du vêtement
     */
    public String importerPhoto(Path source) {
        BufferedImage photo = preparateur.preparer(source);
        String id = UUID.randomUUID().toString();
        stockage.enregistrerPhotos(id, photo, new DetoureurPhoto(photo).detourer());
        return id;
    }

    /**
     * @param id identifiant d'une photo importée qui ne servira pas
     */
    public void abandonnerPhoto(String id) {
        stockage.supprimerFichiers(id);
    }

    /**
     * Demande à l'IA de décrire le vêtement d'une photo importée.
     *
     * @param id identifiant de la photo
     * @return un vêtement proposé, pas encore ajouté
     */
    public Vetement suggerer(String id) {
        // La photo sans fond suffit : le décor de la pièce n'a pas à être envoyé.
        return styliste.decrire(id, cheminPhoto(id));
    }

    /**
     * @param vetement vêtement à ajouter, dont la photo est déjà importée
     */
    public void ajouter(Vetement vetement) {
        gardeRobe.ajouter(vetement);
        depot.sauvegarder(gardeRobe);
    }

    /**
     * Enregistre que des vêtements sont portés.
     *
     * @param vetements vêtements portés
     * @param jour      jour où ils sont portés
     */
    public void porter(List<Vetement> vetements, LocalDate jour) {
        vetements.forEach(vetement -> vetement.porter(jour));
        depot.sauvegarder(gardeRobe);
    }

    /**
     * Met un vêtement propre au linge sale, ou l'inverse.
     *
     * @param vetement vêtement concerné
     */
    public void changerProprete(Vetement vetement) {
        vetement.setPropre(!vetement.estPropre());
        depot.sauvegarder(gardeRobe);
    }

    /**
     * Supprime un vêtement, ses photos, et les tenues et essayages qui l'utilisent.
     *
     * @param idVetement identifiant du vêtement
     */
    public void supprimer(String idVetement) {
        gardeRobe.supprimer(idVetement);
        depot.sauvegarder(gardeRobe);
        // Les fichiers en dernier : si l'effacement échoue, la liste reste cohérente.
        stockage.supprimerFichiers(idVetement);
        stockage.supprimerEssayagesAvec(idVetement);
    }

    // ----------------------------------------------------------------- Semaine

    /**
     * @param jour jour de la semaine
     * @return la tenue prévue, s'il y en a une
     */
    public Optional<Tenue> getTenue(DayOfWeek jour) {
        return gardeRobe.getTenue(jour);
    }

    /**
     * @param jour  jour de la semaine
     * @param tenue tenue à porter, à la place de celle du jour
     */
    public void prevoir(DayOfWeek jour, Tenue tenue) {
        gardeRobe.prevoir(jour, tenue);
        depot.sauvegarder(gardeRobe);
    }

    /**
     * @param jour jour dont la tenue est annulée
     */
    public void vider(DayOfWeek jour) {
        gardeRobe.vider(jour);
        depot.sauvegarder(gardeRobe);
    }

    /**
     * « Surprends-moi » : prévoit une tenue tirée au hasard, avec une veste une fois sur deux.
     *
     * @param jour       jour de la semaine
     * @param aujourdhui date du jour, pour écarter ce qui vient d'être porté
     * @throws FitlyException s'il manque un haut, un bas ou des chaussures disponibles
     */
    public void surprendre(DayOfWeek jour, LocalDate aujourdhui) {
        List<Vetement> disponibles = gardeRobe.getVetementsPropres().stream()
                .filter(vetement -> !vetement.estPorteRecemment(aujourdhui, JOURS_SANS_REPETITION)).toList();
        verifierChoix(disponibles, "tout est sale ou porté depuis moins de quatre jours");
        List<Vetement> pieces = new ArrayList<>();
        for (Categorie categorie : Categorie.values()) {
            List<Vetement> candidats = filtrer(disponibles, categorie);
            boolean voulue = Categorie.OBLIGATOIRES.contains(categorie) || hasard.nextBoolean();
            if (voulue && !candidats.isEmpty()) {
                pieces.add(candidats.get(hasard.nextInt(candidats.size())));
            }
        }
        prevoir(jour, Tenue.composer(pieces, null));
    }

    /**
     * Prévoit la tenue conseillée par le styliste.
     *
     * @param jour    jour de la semaine
     * @param demande demande de l'utilisateur
     * @throws FitlyException si la demande est vide ou trop longue, ou s'il manque des vêtements propres
     */
    public void demanderAuStyliste(DayOfWeek jour, String demande) {
        if (demande.isBlank() || demande.length() > LONGUEUR_MAX_DEMANDE) {
            throw new FitlyException("Décrivez votre journée en " + LONGUEUR_MAX_DEMANDE + " caractères au maximum.");
        }
        List<Vetement> propres = gardeRobe.getVetementsPropres();
        verifierChoix(propres, "tout est sale");
        prevoir(jour, styliste.proposer(demande.strip(), propres));
    }

    private void verifierChoix(List<Vetement> vetements, String raison) {
        for (Categorie categorie : Categorie.OBLIGATOIRES) {
            if (filtrer(vetements, categorie).isEmpty()) {
                throw new FitlyException("Rien de disponible dans la catégorie « "
                        + categorie.getLibelle().toLowerCase(Locale.FRENCH) + " » : " + raison + ".");
            }
        }
    }

    private List<Vetement> filtrer(List<Vetement> vetements, Categorie categorie) {
        return vetements.stream().filter(vetement -> vetement.getCategorie() == categorie).toList();
    }

    // ----------------------------------------------------------------- Essayage en 3D

    /** @return la photo de l'utilisateur, si elle a déjà été ajoutée */
    public Optional<Path> getMaPhoto() {
        return Optional.of(stockage.cheminPhotoPersonne()).filter(Files::exists);
    }

    /**
     * Remplace la photo de l'utilisateur. Les essayages faits avec l'ancienne photo sont effacés.
     *
     * @param source fichier choisi par l'utilisateur
     */
    public void changerMaPhoto(Path source) {
        stockage.enregistrerPhotoPersonne(preparateur.preparer(source));
        stockage.supprimerEssayages();
    }

    /**
     * @param tenue tenue choisie
     * @return vrai si son modèle 3D existe déjà
     */
    public boolean estDejaEssayee(Tenue tenue) {
        return Files.exists(dossierEssayage(tenue).resolve(GenerateurModele3D.NOM_MODELE));
    }

    /**
     * @param tenue tenue choisie
     * @return l'image de l'utilisateur habillé, si elle existe déjà même sans modèle 3D
     */
    public Optional<Path> getImage(Tenue tenue) {
        return Optional.of(dossierEssayage(tenue).resolve(NOM_IMAGE)).filter(Files::exists);
    }

    /**
     * Donne le modèle 3D de l'utilisateur avec une tenue : une image par le styliste, puis un modèle par
     * le générateur. Ce qui est déjà dans le dossier de la tenue a été payé et n'est jamais refait.
     *
     * @param tenue tenue choisie
     * @param suivi reçoit l'avancement, entre 0 et 1, et l'étape en cours
     * @return le modèle à afficher
     */
    public MaillageObj essayer(Tenue tenue, BiConsumer<Double, String> suivi) {
        Path dossier = dossierEssayage(tenue);
        Path image = dossier.resolve(NOM_IMAGE);
        if (!Files.exists(image)) {
            suivi.accept(0.05, "Gemini vous habille…");
            Path moi = getMaPhoto().orElseThrow(() -> new FitlyException("Ajoutez d'abord une photo de vous."));
            List<String> ids = tenue.getPieces().stream().map(Vetement::getId).toList();
            stockage.creerEssayage(tenue.getCle(), ids);
            styliste.habiller(moi, ids.stream().map(this::cheminPhoto).toList(), image);
        }
        if (!estDejaEssayee(tenue)) {
            generateur.genererModele(image, dossier,
                    (fraction, message) -> suivi.accept(0.2 + 0.8 * fraction, message));
        }
        suivi.accept(1.0, "Ouverture du modèle…");
        return MaillageObj.lire(dossier.resolve(GenerateurModele3D.NOM_MODELE), dossier);
    }

    /**
     * Habille le mannequin de la démo, sans IA ni Internet.
     *
     * @param pieces vêtements choisis, un par catégorie au maximum
     * @return les modèles 3D à afficher ensemble
     */
    public List<MaillageObj> habillerMannequin(Collection<Vetement> pieces) {
        return ((ServicesDemo) styliste).habillerMannequin(pieces);
    }

    private Path dossierEssayage(Tenue tenue) {
        return stockage.dossierEssayage(tenue.getCle());
    }

    // ----------------------------------------------------------------- Réglages

    /** @return vrai si rien n'est envoyé sur Internet */
    public boolean estEnModeDemo() {
        return styliste instanceof ServicesDemo;
    }

    /** @return vrai si l'envoi sur Internet est accepté, ou inutile en démo */
    public boolean aDonneSonAccord() {
        return estEnModeDemo() || gardeRobe.aDonneSonAccord();
    }

    /** Enregistre l'accord de l'utilisateur. */
    public void donnerAccord() {
        gardeRobe.donnerAccord();
        depot.sauvegarder(gardeRobe);
    }

    /** @return le message à montrer si la sauvegarde était abîmée au démarrage */
    public Optional<String> getAvertissement() {
        return depot.getAvertissement();
    }
}
