# Villes de la carte des concerts

La carte place chaque concert passé grâce à une liste de villes gardée dans notre base. Aucune donnée d'un membre n'est envoyée à un autre service, et le fond de carte est dessiné par le site.

## Ce qui est en base

| Table | Contenu |
|---|---|
| `cities` | 234 908 villes : nom, région, pays, position, population |
| `city_names` | 184 926 autres noms des villes connues : « Londres », « Anvers » |
| `country_names` | Noms des pays en sept langues, et noms courants : « Angleterre », « USA » |
| `user_homes` | Ville de départ d'un membre, s'il en a choisi une |
| `user_places` | Villes précisées par un membre pour ses propres concerts |

`V15` crée les tables et `V16` charge les fichiers de `src/main/resources/places`, une seule fois. Compter 5 à 10 secondes de plus au premier démarrage et environ 48 Mo en base. `user_homes` et `user_places` sont effacées avec le compte.

## Règles

- Une ville est placée seule si elle est bien plus probable que les autres du même nom dans ce pays : au moins dix fois plus de poids. Le poids est la population, multipliée par dix quand c'est le nom principal de la ville.
- Sinon, la carte demande au membre de choisir. Rien n'est deviné en silence.
- Seuls les concerts passés comptent.
- Les kilomètres sont une estimation : un aller-retour en ligne droite depuis la ville de départ. Des jours de suite dans la même ville font un seul trajet.
- La carte et la ville de départ ne sont visibles que par le membre. Tout demande Showmory Premium, sauf retirer sa ville de départ.

## Sources et licences

- Villes : [GeoNames](https://www.geonames.org/), licence [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). La mention est obligatoire : elle est sous la carte et dans les mentions légales du site. Les données viennent des paquets `geonamescache` 3.0.2 (PyPI) et `cities.json` 1.1.67 (npm).
- Contours des pays : [Natural Earth](https://www.naturalearthdata.com/), domaine public, avec le paquet npm `world-atlas` 2.0.2. Le fichier est fabriqué par `apps/web/scripts/build-world-map.mjs` du dépôt web.

## Mettre la liste à jour

1. Télécharger les paquets ci-dessus et les extraire dans un dossier vide.
2. Lancer `scripts/build-places.mjs` : la commande est en tête du fichier.
3. Ne pas changer `V16`, déjà appliquée. Écrire une nouvelle migration qui met à jour les villes sans supprimer celles choisies par des membres.
