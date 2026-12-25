# Fitly

Fitly est une garde-robe numérique. On photographie ses vêtements, l'application les accroche à un rail, aide à composer des tenues pour la semaine et montre l'utilisateur en 3D avec la tenue choisie.

Projet scolaire en Java 21 et JavaFX.

## Fonctions

- **Garde-robe** : les vêtements sur un rail ; celui que l'on survole se penche. On note ce qui est porté et ce qui est au linge sale.
- **Ajouter** : on dépose une photo, le fond est retiré et l'IA propose une description à corriger.
- **Essayer** : on fait glisser des vêtements sur le corps. En démo, un mannequin 3D s'habille aussitôt. Avec ses propres vêtements, on compose la tenue sur sa photo, puis l'IA crée le modèle 3D.
- **Semaine** : une tenue par jour, choisie à la main, tirée au hasard ou conseillée par le styliste IA.
- **Affiche** : la tenue du jour exportée en PNG.
- **Démo** : tout fonctionne sans Internet et sans clé, avec des exemples.

## Installation

Il faut un JDK 21 et Maven 3.9 ou plus récent.

```
mvn javafx:run      lancer l'application
mvn test            lancer les tests
```

Au premier lancement, Fitly ouvre la démo. Le bouton en haut à droite passe de la démo à la vraie garde-robe.

### Clés des services

La démo n'en a pas besoin. Pour les vraies fonctions d'IA, ajoutez deux variables d'environnement à votre compte, puis relancez le terminal :

| Variable | Service | Utilisée pour |
|---|---|---|
| `GEMINI_API_KEY` | [Google AI Studio](https://aistudio.google.com) | description des photos, styliste, image de la tenue |
| `TRIPO_API_KEY` | [Tripo](https://developers.tripo3d.ai/en/keys) | modèle 3D |

Le fichier `.env.example` rappelle leurs noms. La description des photos et le styliste peuvent utiliser le niveau gratuit de Google. Essayer une nouvelle tenue est payant sur les deux services.

### Réussir ses photos

- **Vêtement** : seul, devant un mur uni d'une autre couleur que lui. Formats JPG ou PNG.
- **Photo de soi** : de face, en entier, seul, les bras légèrement écartés, devant un fond uni.

## Architecture

```
ui  ──►  service  ──►  persistance  ──►  modele
```

| Package | Contenu |
|---|---|
| `modele` | vêtements, tenues, semaine et leurs règles |
| `persistance` | sauvegarde JSON, photos, lecture des modèles 3D |
| `service` | actions de l'application, IA, réseau |
| `ui` | écrans JavaFX |

![Schéma simplifié des classes](docs/uml/schema-classes.png)

- `Vetement` est une classe abstraite ; `Haut`, `Bas`, `Chaussures` et `Veste` en héritent.
- `ServiceFitly` rassemble tout ce que l'utilisateur peut faire. Les écrans n'appellent que lui.
- Les services externes sont derrière deux interfaces, `Styliste` et `GenerateurModele3D`. Chacune a une vraie version (`StylisteGemini`, `GenerateurTripo`) et une version démo (`ServicesDemo`), où un mannequin déjà modélisé remplace les images et les modèles créés par l'IA. Les tests n'appellent jamais Internet.
- Les travaux longs utilisent les `Task` de JavaFX, lancées par `Outils.lancer` : la fenêtre ne se fige pas.

Le rôle de chaque classe et les règles métier sont dans [docs/conception.md](docs/conception.md). Les diagrammes UML sont dans [docs/uml](docs/uml), en PlantUML et en PNG.

| Diagramme | Fichier |
|---|---|
| Cas d'utilisation | `cas-utilisation` |
| Classes, vue simplifiée | `schema-classes` (PNG seulement) |
| Classes, détail complet | `classes` |
| Séquence : ajouter un vêtement | `sequence-ajout-vetement` |
| Séquence : se voir en 3D | `sequence-essayage-3d` |
| Séquence : demander au styliste | `sequence-styliste` |

### Bibliothèques

| Bibliothèque | Rôle |
|---|---|
| JavaFX 21 | interface et 3D |
| Jackson 3 | lecture et écriture du JSON |
| JUnit 6 | tests |

Les polices Unbounded et Outfit sont sous licence libre OFL, jointe dans `src/main/resources/polices`.

Le corps du mannequin de démonstration vient des « Human Base Meshes » de Blender Studio (licence libre CC0). Ses vêtements et les images de la démo ont été créés avec Blender.

## Sécurité

| Risque | Protection |
|---|---|
| Vol des clés | Lues seulement dans les variables d'environnement. Jamais dans le code, les messages ou le journal. `.env` est exclu de Git. |
| Faux fichier image | Le contenu est ouvert et vérifié, pas seulement l'extension. JPG et PNG uniquement, 10 Mo et 60 millions de pixels au maximum. |
| Fichier écrit au mauvais endroit | Les noms sont des UUID générés. Tout chemin qui sort du dossier prévu est refusé, y compris dans une archive ZIP (Zip Slip). |
| Réseau | HTTPS obligatoire, certificats vérifiés par Java, redirections refusées, durée et taille limitées, 3 tentatives au maximum. |
| Paiement en double | Une demande payante n'est répétée que si le service répond qu'il est saturé. Chaque étape payée est enregistrée. |
| Réponse trompeuse de l'IA | JSON imposé par un schéma, puis contrôlé : identifiants connus, catégories existantes, textes courts. Rien n'est exécuté. |
| Données envoyées au styliste | 300 caractères au maximum. Seuls le nom, la catégorie, la couleur, la saison et un identifiant sont envoyés. |
| Sauvegarde abîmée | Écriture dans un fichier temporaire puis remplacement. Un fichier illisible est copié avant de repartir à zéro. |
| Vie privée | Accord demandé avant le premier envoi. Lieu et date effacés des photos. Supprimer un vêtement efface ses fichiers. Google reçoit la consigne de ne pas conserver les demandes. |
| Erreurs | Message simple en français, sans détail technique à l'écran. |

## Limites connues

- Le détourage compare des couleurs : un vêtement blanc sur un mur blanc est mal découpé.
- Le modèle 3D est créé par une IA : le visage et la coupe exacte sont une approximation.
- En démo, le styliste donne toujours le même exemple, et le mannequin ne porte que les huit vêtements fournis.
