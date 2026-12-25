# Fitly : conception

Ce document accompagne les diagrammes de `docs/uml/`. Il décrit le code tel qu'il est.

## 1. Architecture en couches

```
ui  ──►  service  ──►  persistance  ──►  modele
```

- **modele** : les objets métier et leurs règles. Ni fichier, ni réseau, ni JavaFX.
- **persistance** : le fichier JSON, les photos, la lecture des modèles 3D et des archives.
- **service** : les actions de l'application et les services externes, derrière des interfaces.
- **ui** : les écrans JavaFX. Aucune règle métier, aucun appel réseau.

Une couche n'utilise que les couches situées après elle. Package racine : `fr.fitly`.

## 2. Les classes

### modele
| Classe | Rôle |
|---|---|
| `Bas` | Vêtement du bas du corps : pantalon, jean, jupe. |
| `Categorie` (enum) | Les quatre sortes de vêtements gérées par Fitly. |
| `Chaussures` | Paire de chaussures. |
| `FitlyException` | Erreur de l'application dont le message, en français, peut être montré tel quel à l'utilisateur. |
| `GardeRobe` | Tout ce que l'application retient : les vêtements, les tenues de la semaine et l'accord de l'utilisateur. |
| `Haut` | Vêtement du haut du corps : t-shirt, pull, chemise. |
| `Saison` (enum) | Saison pendant laquelle un vêtement se porte. |
| `Tenue` | Une tenue complète : un haut, un bas, des chaussures et, si besoin, une veste. |
| `Veste` | Vêtement porté par-dessus les autres : veste, manteau, blazer. |
| `Vetement` | Ce que tous les vêtements ont en commun. |

### service
| Classe | Rôle |
|---|---|
| `ClientHttp` | Seul point de sortie vers Internet : HTTPS obligatoire, durée et taille limitées. |
| `DetoureurPhoto` | Retire le fond uni d'une photo. |
| `GenerateurModele3D` (interface) | Service qui transforme une image en modèle 3D. |
| `GenerateurTripo` | Crée un modèle 3D avec Tripo : envoi de l'image, création, conversion en OBJ, téléchargement. |
| `PreparateurPhoto` | Transforme un fichier choisi par l'utilisateur en photo prête à l'emploi : vérifiée, réduite et à l'endroit. |
| `ServiceFitly` | Tout ce que l'utilisateur peut faire. |
| `ServicesDemo` | Version hors ligne de tous les services externes : le styliste répond toujours la même chose, et un mannequin déjà modélisé remplace l'IA. |
| `Styliste` (interface) | Service d'intelligence artificielle qui connaît la mode : il décrit, conseille et habille. |
| `StylisteGemini` | Le styliste réel : il pose ses questions à Gemini, l'IA de Google, et contrôle chaque réponse. |

### persistance
| Classe | Rôle |
|---|---|
| `DepotFitly` | Lit et écrit toutes les données de Fitly dans un fichier JSON. |
| `MaillageObj` (record) | Un modèle 3D lu dans un fichier texte au format OBJ, avec sa texture. |
| `StockageFichiers` | Range les photos et les modèles 3D dans le dossier de l'application, sous des noms générés. |

### ui
| Classe | Rôle |
|---|---|
| `AfficheLookbook` | Affiche de la tenue du jour : dégradé de studio, grand titre, date et textes dans les coins. |
| `FitlyApp` | Point d'entrée de l'application : choisit les services, ouvre la fenêtre et gère les onglets. |
| `Outils` | La boîte à outils des écrans : boutons, textes, photos, messages et travaux en arrière-plan. |
| `RailVetements` | Rail métallique en diagonale où les vêtements s'éloignent vers le fond. |
| `TenueAPlat` | Montre une tenue posée à plat : le haut (et la veste), le bas, puis les chaussures. |
| `Visionneuse3D` | Zone d'affichage 3D : une caméra, des lumières et des modèles que l'on fait tourner à la souris. |
| `VueAjout` | Écran « Ajouter » : on dépose une photo à gauche, on décrit le vêtement à droite. |
| `VueEssayage` | Écran « Essayer » : on fait glisser des vêtements sur le corps, en photo ou en 3D. |
| `VueGardeRobe` | Écran « Garde-robe » : le rail à gauche, la fiche du vêtement choisi à droite. |
| `VueSemaine` | Écran « Semaine » : une tenue par jour, du lundi au dimanche, et les actions sur le jour choisi. |
| `ZoneDepot` | Cadre où l'on dépose une photo avec la souris, ou que l'on clique pour en choisir une. |
| `ZoneHabillage` | Zone où l'on dépose les vêtements sur le corps, avec les pièces portées sur le côté. |

## 3. Règles métier

1. **Tenue** : un haut, un bas, une paire de chaussures et, au choix, une veste. `Tenue.composer` refuse le reste.
2. **Surprends-moi** : tirage parmi les vêtements propres. Un vêtement porté aujourd'hui ou pendant les 3 jours précédents est exclu : porté lundi, il revient vendredi. Une veste est ajoutée une fois sur deux.
3. **Porter** : enregistre la date. Le vêtement ne devient pas sale tout seul.
4. **Styliste** : il ne choisit que parmi les vêtements propres. Sa réponse est refusée en entier si un identifiant est inconnu ou si la tenue est incomplète.
5. **Essayage** : une étape payante réussie n'est jamais refaite pour la même tenue.
6. **Suppression** : efface le vêtement, ses photos, et les tenues et essayages qui l'utilisent.

## 4. Fichiers sur le disque

```
<dossier utilisateur>/.fitly/
  fitly.json                     toutes les données
  moi.png                        photo de l'utilisateur
  photos/<uuid>.png              photo complète, sans informations cachées
  photos/<uuid>-detouree.png     photo sans fond
  essayages/<uuid>/              image de la tenue, modèle OBJ, texture et liste des vêtements
```

La démo utilise un dossier séparé, `.fitly-demo/`, pour ne jamais toucher aux vraies données.

## 5. Services externes

**Google Gemini** ([documentation](https://aistudio.google.com/docs))
- `POST https://generativelanguage.googleapis.com/v1beta/interactions`, clé dans l'en-tête `x-goog-api-key`.
- `gemini-3.6-flash` décrit les photos et conseille des tenues, en JSON imposé par un schéma.
- `gemini-nano-banana-3` crée l'image de la personne habillée.
- `store: false` demande à Google de ne pas conserver la demande.

**Tripo** ([documentation](https://developers.tripo3d.ai/en/docs))
- Base `https://openapi.tripo3d.ai/v3`, clé dans l'en-tête `Authorization`.
- Envoi de l'image (`/files`), création (`/generation/image-to-model`), suivi (`/tasks/{id}`), conversion en OBJ (`/models/convert`), puis téléchargement.
- La documentation ne précise pas si le résultat est un fichier OBJ seul ou une archive ZIP : `GenerateurTripo` accepte les deux.
