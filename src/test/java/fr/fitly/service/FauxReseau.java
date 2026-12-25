package fr.fitly.service;

import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;

/** Remplace Internet par une liste de réponses préparées. */
class FauxReseau extends ClientHttp {
    private final Queue<String> reponses = new ArrayDeque<>();
    final List<String> demandes = new ArrayList<>();

    FauxReseau() {
        super(nom -> "cle-secrete");
    }

    void repondre(String... textes) {
        reponses.addAll(List.of(textes));
    }

    @Override
    public String get(URI uri, Map<String, String> entetes) {
        demandes.add(uri.toString());
        return reponses.remove();
    }

    @Override
    public String postJson(URI uri, Map<String, String> entetes, String json) {
        demandes.add(json);
        return reponses.remove();
    }

    @Override
    public String postFichier(URI uri, Map<String, String> entetes, String champ, Path fichier) {
        demandes.add(champ);
        return reponses.remove();
    }

    @Override
    public byte[] telecharger(URI uri, int tailleMax) {
        return "v 0 0 0".getBytes();
    }
}
