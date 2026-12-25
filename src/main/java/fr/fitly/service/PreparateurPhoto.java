package fr.fitly.service;

import fr.fitly.modele.FitlyException;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/**
 * Transforme un fichier choisi par l'utilisateur en photo prête à l'emploi : vérifiée, réduite et à
 * l'endroit. Seuls les pixels sont gardés, donc les informations cachées (lieu, date) disparaissent.
 */
public class PreparateurPhoto {

    /** Taille maximale d'un fichier : 10 Mo. */
    public static final long TAILLE_MAX_OCTETS = 10L * 1024 * 1024;

    private static final long PIXELS_MAX = 60_000_000;
    private static final int COTE_MAX = 1600;
    private static final int CHAMP_ORIENTATION = 0x0112;

    /**
     * @param fichier fichier choisi par l'utilisateur
     * @return la photo préparée
     * @throws FitlyException si le fichier est trop lourd ou n'est pas une vraie photo JPG ou PNG
     */
    public BufferedImage preparer(Path fichier) {
        try {
            if (Files.size(fichier) > TAILLE_MAX_OCTETS) {
                throw new FitlyException("La photo dépasse 10 Mo.");
            }
            byte[] octets = Files.readAllBytes(fichier);
            BufferedImage photo = reduire(decoder(octets), COTE_MAX, BufferedImage.TYPE_INT_ARGB);
            return tourner(photo, lireQuartsDeTour(octets));
        } catch (IOException | IllegalArgumentException | IndexOutOfBoundsException e) {
            // Les deux dernières erreurs viennent du décodeur de Java face à un fichier abîmé.
            throw new FitlyException("Cette photo est illisible.", e);
        }
    }

    /**
     * Réduit une image trop grande, sans la déformer.
     *
     * @param image   image de départ
     * @param coteMax longueur maximale du plus grand côté
     * @param type    type d'image voulu ; sans transparence, le fond devient blanc
     * @return une nouvelle image
     */
    public static BufferedImage reduire(BufferedImage image, int coteMax, int type) {
        double echelle = Math.min(1, (double) coteMax / Math.max(image.getWidth(), image.getHeight()));
        int largeur = Math.max(1, (int) Math.round(image.getWidth() * echelle));
        int hauteur = Math.max(1, (int) Math.round(image.getHeight() * echelle));
        BufferedImage resultat = new BufferedImage(largeur, hauteur, type);
        Graphics2D dessin = resultat.createGraphics();
        dessin.drawImage(image.getScaledInstance(largeur, hauteur, Image.SCALE_SMOOTH), 0, 0,
                resultat.getColorModel().hasAlpha() ? null : Color.WHITE, null);
        dessin.dispose();
        return resultat;
    }

    private BufferedImage decoder(byte[] octets) throws IOException {
        try (ImageInputStream flux = ImageIO.createImageInputStream(new ByteArrayInputStream(octets))) {
            // Java choisit le lecteur d'après le contenu, jamais d'après l'extension, facile à changer.
            Iterator<ImageReader> lecteurs = ImageIO.getImageReaders(flux);
            ImageReader lecteur = lecteurs.hasNext() ? lecteurs.next() : null;
            if (lecteur == null
                    || !List.of("jpeg", "png").contains(lecteur.getFormatName().toLowerCase(Locale.ROOT))) {
                throw new FitlyException("Ce fichier n'est pas une photo JPG ou PNG.");
            }
            lecteur.setInput(flux);
            // Vérifié avant de décoder : un petit fichier peut cacher une image gigantesque.
            if ((long) lecteur.getWidth(0) * lecteur.getHeight(0) > PIXELS_MAX) {
                throw new FitlyException("Cette photo a trop de pixels.");
            }
            return lecteur.read(0);
        }
    }

    /**
     * Un téléphone enregistre souvent la photo couchée et note la rotation à faire dans un bloc « Exif »,
     * que Java ignore. On le lit donc à la main.
     */
    private int lireQuartsDeTour(byte[] octets) {
        String debut = new String(octets, 0, Math.min(octets.length, 65_536), StandardCharsets.ISO_8859_1);
        int position = debut.indexOf("Exif\0\0");
        if (position < 0) {
            return 0;
        }
        try {
            ByteBuffer exif = ByteBuffer.wrap(octets, position + 6, octets.length - position - 6).slice();
            // « II » ou « MM » indique dans quel ordre l'appareil a écrit les octets.
            exif.order(exif.get(0) == 'I' ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
            int liste = exif.getInt(4);
            for (int champ = liste + 2; champ < liste + 2 + exif.getShort(liste) * 12; champ += 12) {
                if (exif.getShort(champ) == CHAMP_ORIENTATION) {
                    return switch (exif.getShort(champ + 8)) {
                        case 6 -> 1;
                        case 3 -> 2;
                        case 8 -> 3;
                        default -> 0;
                    };
                }
            }
        } catch (IndexOutOfBoundsException e) {
            // Un bloc abîmé ne doit pas empêcher d'ajouter la photo.
            return 0;
        }
        return 0;
    }

    private BufferedImage tourner(BufferedImage photo, int quartsDeTour) {
        if (quartsDeTour == 0) {
            return photo;
        }
        boolean couchee = quartsDeTour % 2 == 1;
        int largeur = couchee ? photo.getHeight() : photo.getWidth();
        int hauteur = couchee ? photo.getWidth() : photo.getHeight();
        BufferedImage resultat = new BufferedImage(largeur, hauteur, photo.getType());
        Graphics2D dessin = resultat.createGraphics();
        // On tourne autour du centre, puis on recentre l'image d'origine sur ce point.
        dessin.translate(largeur / 2.0, hauteur / 2.0);
        dessin.rotate(quartsDeTour * Math.PI / 2);
        dessin.translate(-photo.getWidth() / 2.0, -photo.getHeight() / 2.0);
        dessin.drawImage(photo, 0, 0, null);
        dessin.dispose();
        return resultat;
    }
}
