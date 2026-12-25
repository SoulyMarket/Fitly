package fr.fitly.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.fitly.modele.FitlyException;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HexFormat;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Vérifie le contrôle, la mise à l'endroit et le détourage des photos. */
class PhotoTest {

    @TempDir
    private Path dossier;

    private final PreparateurPhoto preparateur = new PreparateurPhoto();

    @Test
    void accepteUnVraiJpgEtUnVraiPng() throws IOException {
        assertEquals(40, preparateur.preparer(ecrire("photo.jpg", "jpg")).getWidth());
        assertEquals(40, preparateur.preparer(ecrire("photo.png", "png")).getWidth());
    }

    @Test
    void refuseUnTexteRenommeEnPhoto() throws IOException {
        Path faux = Files.writeString(dossier.resolve("photo.png"), "je ne suis pas une image");

        assertThrows(FitlyException.class, () -> preparateur.preparer(faux));
    }

    @Test
    void refuseUnAutreFormatMemeAvecUneExtensionPng() throws IOException {
        Path bmp = ecrire("photo.png", "bmp");

        assertThrows(FitlyException.class, () -> preparateur.preparer(bmp));
    }

    @Test
    void refuseUnePhotoCoupeeEtUnePhotoTropLourde() throws IOException {
        byte[] octets = Files.readAllBytes(ecrire("entiere.png", "png"));
        Path coupee = Files.write(dossier.resolve("coupee.png"), Arrays.copyOf(octets, 45));
        Path lourde = ecrire("lourde.png", "png");
        try (RandomAccessFile fichier = new RandomAccessFile(lourde.toFile(), "rw")) {
            fichier.setLength(PreparateurPhoto.TAILLE_MAX_OCTETS + 1);
        }

        assertThrows(FitlyException.class, () -> preparateur.preparer(coupee));
        assertThrows(FitlyException.class, () -> preparateur.preparer(lourde));
    }

    @Test
    void redresseUnePhotoDeTelephone() throws IOException {
        byte[] jpg = Files.readAllBytes(ecrire("droite.jpg", "jpg"));
        Path couchee = Files.write(dossier.resolve("couchee.jpg"), ajouterOrientation(jpg, 6));

        BufferedImage resultat = preparateur.preparer(couchee);

        assertEquals(20, resultat.getWidth());
        assertEquals(40, resultat.getHeight());
        // La moitié gauche était rouge : après un quart de tour à droite, elle est en haut.
        assertTrue(new Color(resultat.getRGB(10, 5)).getRed() > 200);
        assertTrue(new Color(resultat.getRGB(10, 35)).getRed() < 60);
    }

    @Test
    void retireLeFondEtRecadre() {
        BufferedImage photo = new BufferedImage(100, 80, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < 100; x++) {
            for (int y = 0; y < 80; y++) {
                // Un mur qui s'assombrit doucement, avec un vêtement foncé au milieu.
                boolean vetement = x >= 30 && x < 70 && y >= 20 && y < 60;
                int gris = 230 - x / 2;
                photo.setRGB(x, y, (vetement ? new Color(40, 40, 90) : new Color(gris, gris, gris)).getRGB());
            }
        }

        BufferedImage resultat = new DetoureurPhoto(photo).detourer();

        assertEquals(40, resultat.getWidth(), 2);
        assertEquals(40, resultat.getHeight(), 2);
        assertEquals(255, new Color(resultat.getRGB(20, 20), true).getAlpha());
    }

    @Test
    void neLaissePasDeLisereClairAutourDUnVetementFonce() {
        BufferedImage photo = new BufferedImage(100, 100, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < 100; x++) {
            for (int y = 0; y < 100; y++) {
                // Bord flou sur 3 pixels, comme dans une vraie photo : blanc, gris clair, gris, noir.
                int profondeur = Math.min(Math.min(x - 30, 69 - x), Math.min(y - 30, 69 - y));
                int gris = 255 - Math.clamp(profondeur + 1, 0, 4) * 60;
                photo.setRGB(x, y, new Color(gris, gris, gris).getRGB());
            }
        }

        BufferedImage resultat = new DetoureurPhoto(photo).detourer();

        for (int x = 0; x < resultat.getWidth(); x++) {
            Color pixel = new Color(resultat.getRGB(x, resultat.getHeight() / 2), true);
            assertTrue(pixel.getAlpha() == 0 || pixel.getRed() < 60, "pixel clair visible en x=" + x);
        }
    }

    @Test
    void gardeLaPhotoSiToutRessembleAuFond() {
        BufferedImage photo = new BufferedImage(50, 50, BufferedImage.TYPE_INT_ARGB);

        assertSame(photo, new DetoureurPhoto(photo).detourer());
    }

    private Path ecrire(String nom, String format) throws IOException {
        BufferedImage image = new BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB);
        Graphics2D dessin = image.createGraphics();
        dessin.setColor(Color.RED);
        dessin.fillRect(0, 0, 20, 20);
        dessin.dispose();
        Path fichier = dossier.resolve(nom);
        ImageIO.write(image, format, fichier.toFile());
        return fichier;
    }

    /** Insère juste après le début du JPEG un bloc EXIF minimal, comme le ferait un téléphone. */
    private byte[] ajouterOrientation(byte[] jpg, int orientation) throws IOException {
        ByteArrayOutputStream sortie = new ByteArrayOutputStream();
        sortie.write(jpg, 0, 2);
        sortie.write(HexFormat.of().parseHex("FFE10022"));
        sortie.write("Exif\0\0".getBytes(StandardCharsets.US_ASCII));
        sortie.write(HexFormat.of().parseHex("4D4D002A00000008" + "0001" + "0112000300000001"
                + "%04X0000".formatted(orientation) + "00000000"));
        sortie.write(jpg, 2, jpg.length - 2);
        return sortie.toByteArray();
    }
}
