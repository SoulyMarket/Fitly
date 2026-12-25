package fr.fitly.modele;

import java.time.DayOfWeek;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Tout ce que l'application retient : les vêtements, les tenues de la semaine et l'accord de l'utilisateur.
 */
public class GardeRobe {

    // Ces deux collections supportent d'être lues pendant une sauvegarde faite en arrière-plan.
    private final List<Vetement> vetements = new CopyOnWriteArrayList<>();
    private final Map<DayOfWeek, Tenue> semaine = new ConcurrentHashMap<>();
    private boolean accord;

    /**
     * @param vetement vêtement à ajouter
     * @throws FitlyException si son identifiant est déjà utilisé
     */
    public void ajouter(Vetement vetement) {
        if (trouver(vetement.getId()).isPresent()) {
            throw new FitlyException("Ce vêtement est déjà dans la garde-robe.");
        }
        vetements.add(vetement);
    }

    /**
     * Retire un vêtement et annule les tenues qui l'utilisent, car elles deviennent incomplètes.
     *
     * @param idVetement identifiant du vêtement
     */
    public void supprimer(String idVetement) {
        vetements.removeIf(vetement -> vetement.getId().equals(idVetement));
        semaine.values().removeIf(tenue -> tenue.contient(idVetement));
    }

    /**
     * @param idVetement identifiant cherché
     * @return le vêtement correspondant, s'il existe
     */
    public Optional<Vetement> trouver(String idVetement) {
        return vetements.stream().filter(vetement -> vetement.getId().equals(idVetement)).findFirst();
    }

    /**
     * @return tous les vêtements, dans une liste non modifiable
     */
    public List<Vetement> getVetements() {
        return Collections.unmodifiableList(vetements);
    }

    /**
     * @return les vêtements qui peuvent être portés
     */
    public List<Vetement> getVetementsPropres() {
        return vetements.stream().filter(Vetement::estPropre).toList();
    }

    /**
     * @param jour jour de la semaine
     * @return la tenue prévue, s'il y en a une
     */
    public Optional<Tenue> getTenue(DayOfWeek jour) {
        return Optional.ofNullable(semaine.get(jour));
    }

    /**
     * @param jour  jour de la semaine
     * @param tenue tenue à porter, à la place de celle du jour
     */
    public void prevoir(DayOfWeek jour, Tenue tenue) {
        semaine.put(jour, tenue);
    }

    /**
     * @param jour jour dont la tenue est annulée
     */
    public void vider(DayOfWeek jour) {
        semaine.remove(jour);
    }

    /** @return vrai si l'utilisateur accepte l'envoi de ses photos sur Internet */
    public boolean aDonneSonAccord() {
        return accord;
    }

    /** Enregistre l'accord de l'utilisateur. */
    public void donnerAccord() {
        accord = true;
    }
}
