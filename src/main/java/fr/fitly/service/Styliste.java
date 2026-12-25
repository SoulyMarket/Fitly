package fr.fitly.service;

import fr.fitly.modele.Tenue;
import fr.fitly.modele.Vetement;
import java.nio.file.Path;
import java.util.List;

/**
 * Service d'intelligence artificielle qui connaît la mode : il décrit, conseille et habille.
 */
public interface Styliste {

    /**
     * @param id    identifiant du futur vêtement
     * @param photo sa photo
     * @return un vêtement proposé, que l'utilisateur pourra corriger
     */
    Vetement decrire(String id, Path photo);

    /**
     * @param demande   demande de l'utilisateur, par exemple « présentation demain, il fait froid »
     * @param vetements vêtements parmi lesquels choisir
     * @return une tenue avec sa raison en une phrase
     */
    Tenue proposer(String demande, List<Vetement> vetements);

    /**
     * Crée une image de l'utilisateur portant des vêtements.
     *
     * @param personne    photo en pied de l'utilisateur
     * @param vetements   photos des vêtements à porter
     * @param imageSortie fichier PNG à créer
     */
    void habiller(Path personne, List<Path> vetements, Path imageSortie);
}
