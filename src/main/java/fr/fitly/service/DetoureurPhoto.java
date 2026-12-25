package fr.fitly.service;

import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Retire le fond uni d'une photo. On mesure la couleur du mur dans les quatre coins, puis, en partant
 * des bords, on avance de pixel en pixel tant que la couleur est celle du mur, comme l'outil
 * « pot de peinture ». Fonctionne mal sur un fond chargé ou de la même couleur que le vêtement.
 */
public class DetoureurPhoto {

    /** Une ombre assombrit le mur sans changer sa teinte : on accepte jusqu'à deux fois plus sombre. */
    private static final double OMBRE_MAX = 0.5;
    private static final double REFLET_MAX = 1.08;
    private static final int ECART_DE_TEINTE = 9;
    /** Évite des rapports énormes, ou une division par zéro, quand le mur est presque noir. */
    private static final double STABILITE = 30;
    /** Écart accepté entre deux pixels voisins : petit, car le bord du vêtement est net. */
    private static final int ECART_ENTRE_VOISINS = 4;
    /** En dessous de cette part de pixels restants, le vêtement a été pris pour le fond. */
    private static final double PART_MINIMALE = 0.005;
    /** Épaisseur, en pixels, de la bande où le tissu et le mur sont mélangés. */
    private static final int LARGEUR_CONTOUR = 4;
    private static final int CONTRASTE_MINIMAL = 25;
    private static final int OPAQUE = 0xFF000000;

    private final BufferedImage photo;
    private final int largeur;
    private final int hauteur;
    /** Tous les pixels de la photo, ligne après ligne. */
    private final int[] couleurs;
    /** Couleur moyenne des coins : haut gauche, haut droite, bas gauche, bas droite. */
    private final double[][] coins;
    /** Vrai pour chaque pixel reconnu comme du mur. */
    private final boolean[] fond;

    /**
     * @param photo photo sur fond uni
     */
    public DetoureurPhoto(BufferedImage photo) {
        this.photo = photo;
        largeur = photo.getWidth();
        hauteur = photo.getHeight();
        couleurs = photo.getRGB(0, 0, largeur, hauteur, null, 0, largeur);
        fond = new boolean[couleurs.length];
        int cote = Math.max(1, Math.min(largeur, hauteur) / 20);
        coins = new double[][] {moyenne(0, 0, cote), moyenne(largeur - cote, 0, cote),
            moyenne(0, hauteur - cote, cote), moyenne(largeur - cote, hauteur - cote, cote)};
    }

    /**
     * @return l'image sans fond, recadrée sur le vêtement ; la photo d'origine si le fond n'est pas reconnu
     */
    public BufferedImage detourer() {
        // Deux passages : le grain disparaît, et le moindre bord devient repérable.
        int[] lisses = adoucir(adoucir(couleurs));
        for (int i = 0; i < fond.length; i++) {
            int colonne = i % largeur;
            boolean auBord = colonne == 0 || colonne == largeur - 1 || i < largeur || i >= fond.length - largeur;
            fond[i] = auBord && ressembleAuMur(lisses[i], i);
        }
        etendreFond(lisses);
        // Sur les couleurs d'origine, on entre aussi dans les creux étroits que le lissage avait bouchés.
        etendreFond(couleurs);

        int restants = 0;
        for (boolean estFond : fond) {
            restants += estFond ? 0 : 1;
        }
        return restants < fond.length * PART_MINIMALE ? photo : rogner(nettoyerContour());
    }

    /** Agrandit la zone de fond de voisin en voisin, tant que la couleur reste celle du mur. */
    private void etendreFond(int[] pixels) {
        Deque<Integer> aVisiter = new ArrayDeque<>();
        for (int i = 0; i < fond.length; i++) {
            if (fond[i]) {
                aVisiter.add(i);
            }
        }
        while (!aVisiter.isEmpty()) {
            int pixel = aVisiter.poll();
            for (int voisin : voisins(pixel)) {
                if (voisin >= 0 && !fond[voisin] && seSuivent(pixels[voisin], pixels[pixel])
                        && ressembleAuMur(pixels[voisin], voisin)) {
                    fond[voisin] = true;
                    aVisiter.add(voisin);
                }
            }
        }
    }

    private boolean seSuivent(int couleurA, int couleurB) {
        for (int c = 0; c < 3; c++) {
            if (Math.abs(canal(couleurA, c) - canal(couleurB, c)) > ECART_ENTRE_VOISINS) {
                return false;
            }
        }
        return true;
    }

    private boolean ressembleAuMur(int couleur, int pixel) {
        // Plus on est près d'un coin, plus sa couleur compte dans le mélange.
        double droite = (double) (pixel % largeur) / largeur;
        double bas = (double) (pixel / largeur) / hauteur;
        double[] mur = new double[3];
        for (int c = 0; c < 3; c++) {
            mur[c] = (coins[0][c] * (1 - droite) + coins[1][c] * droite) * (1 - bas)
                    + (coins[2][c] * (1 - droite) + coins[3][c] * droite) * bas;
        }
        double luminosite = (canal(couleur, 0) + canal(couleur, 1) + canal(couleur, 2) + STABILITE)
                / (mur[0] + mur[1] + mur[2] + STABILITE);
        if (luminosite < OMBRE_MAX || luminosite > REFLET_MAX) {
            return false;
        }
        for (int c = 0; c < 3; c++) {
            if (Math.abs(canal(couleur, c) - mur[c] * luminosite) > ECART_DE_TEINTE) {
                return false;
            }
        }
        return true;
    }

    /**
     * Au bord du vêtement, chaque pixel mélange du tissu et du mur. On compare ce mélange au mur le plus
     * proche et au tissu le plus proche pour retirer la part de mur, sinon il resterait un liseré.
     */
    private BufferedImage nettoyerContour() {
        int[] murProche = chercherPlusProche(fond, LARGEUR_CONTOUR);
        boolean[] interieur = new boolean[fond.length];
        for (int i = 0; i < fond.length; i++) {
            interieur[i] = murProche[i] < 0;
        }
        int[] tissuProche = chercherPlusProche(interieur, 2 * LARGEUR_CONTOUR);

        BufferedImage resultat = new BufferedImage(largeur, hauteur, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < fond.length; i++) {
            int pixel = 0;
            if (interieur[i]) {
                pixel = OPAQUE | couleurs[i];
            } else if (!fond[i] && tissuProche[i] >= 0) {
                pixel = retirerMur(couleurs[i], couleurs[murProche[i]], couleurs[tissuProche[i]]);
            } else if (!fond[i] && !ressembleAuMur(couleurs[i], i)) {
                // Un détail très fin, comme un lacet, est loin de tout intérieur : on le garde tel quel.
                pixel = OPAQUE | couleurs[i];
            }
            resultat.setRGB(i % largeur, i / largeur, pixel);
        }
        return resultat;
    }

    /** Calcule où se situe la couleur entre le mur (transparent) et le tissu (opaque). */
    private int retirerMur(int couleur, int mur, int tissu) {
        double part = 0;
        double total = 0;
        for (int c = 0; c < 3; c++) {
            int versTissu = canal(tissu, c) - canal(mur, c);
            part += versTissu * (canal(couleur, c) - canal(mur, c));
            total += versTissu * versTissu;
        }
        // Tissu et mur trop semblables pour mesurer un mélange, ou pixel entièrement en tissu.
        if (total < CONTRASTE_MINIMAL * CONTRASTE_MINIMAL || part >= total) {
            return OPAQUE | couleur;
        }
        return (int) (255 * Math.max(0, part / total)) << 24 | tissu & 0xFFFFFF;
    }

    /** Donne à chaque pixel le numéro du pixel source le plus proche, ou -1 s'il est trop loin. */
    private int[] chercherPlusProche(boolean[] sources, int distanceMax) {
        int[] proche = new int[sources.length];
        List<Integer> vague = new ArrayList<>();
        for (int i = 0; i < sources.length; i++) {
            proche[i] = sources[i] ? i : -1;
            if (sources[i]) {
                vague.add(i);
            }
        }
        for (int distance = 0; distance < distanceMax; distance++) {
            List<Integer> suivante = new ArrayList<>();
            for (int pixel : vague) {
                for (int voisin : voisins(pixel)) {
                    if (voisin >= 0 && proche[voisin] < 0) {
                        proche[voisin] = proche[pixel];
                        suivante.add(voisin);
                    }
                }
            }
            vague = suivante;
        }
        return proche;
    }

    /** Les pixels de gauche, droite, haut et bas ; -1 quand on sort de l'image. */
    private int[] voisins(int pixel) {
        int colonne = pixel % largeur;
        return new int[] {colonne > 0 ? pixel - 1 : -1, colonne < largeur - 1 ? pixel + 1 : -1,
            pixel >= largeur ? pixel - largeur : -1, pixel < fond.length - largeur ? pixel + largeur : -1};
    }

    /** Remplace chaque pixel par la moyenne de ses voisins, pour effacer le grain de l'appareil photo. */
    private int[] adoucir(int[] pixels) {
        int[] resultat = new int[pixels.length];
        for (int i = 0; i < pixels.length; i++) {
            int[] somme = new int[3];
            int nombre = 0;
            for (int y = Math.max(0, i / largeur - 1); y <= Math.min(hauteur - 1, i / largeur + 1); y++) {
                for (int x = Math.max(0, i % largeur - 1); x <= Math.min(largeur - 1, i % largeur + 1); x++) {
                    for (int c = 0; c < 3; c++) {
                        somme[c] += canal(pixels[y * largeur + x], c);
                    }
                    nombre++;
                }
            }
            resultat[i] = somme[0] / nombre << 16 | somme[1] / nombre << 8 | somme[2] / nombre;
        }
        return resultat;
    }

    private double[] moyenne(int gauche, int haut, int cote) {
        double[] moyenne = new double[3];
        for (int i = 0; i < cote * cote; i++) {
            for (int c = 0; c < 3; c++) {
                moyenne[c] += canal(couleurs[(haut + i / cote) * largeur + gauche + i % cote], c)
                        / (double) (cote * cote);
            }
        }
        return moyenne;
    }

    private BufferedImage rogner(BufferedImage image) {
        int gauche = largeur;
        int haut = hauteur;
        int droite = 0;
        int bas = 0;
        for (int i = 0; i < fond.length; i++) {
            if (image.getRGB(i % largeur, i / largeur) >>> 24 > 127) {
                gauche = Math.min(gauche, i % largeur);
                droite = Math.max(droite, i % largeur);
                haut = Math.min(haut, i / largeur);
                bas = Math.max(bas, i / largeur);
            }
        }
        return gauche > droite ? image : image.getSubimage(gauche, haut, droite - gauche + 1, bas - haut + 1);
    }

    /** Extrait le rouge (0), le vert (1) ou le bleu (2) d'une couleur. */
    private static int canal(int couleur, int numero) {
        return couleur >> (16 - 8 * numero) & 0xFF;
    }
}
