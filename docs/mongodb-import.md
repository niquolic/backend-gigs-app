# Copie de MongoDB vers PostgreSQL

À faire une seule fois. L'outil (`src/mongoImport`) lit MongoDB sans jamais y écrire, recopie tout dans une seule transaction PostgreSQL, relit le résultat et le compare champ par champ avec la source. Au moindre écart, rien n'est enregistré. Il n'est pas inclus dans l'image du backend.

Les concerts, l'ordre des groupes, les préférences et les mots de passe (sous forme de hash) sont conservés. Les identifiants changent de format, donc il faudra se reconnecter une fois.

Commandes à lancer depuis `backend-gigs-app`, avec les variables du README. Il faut Java 25 et `gcloud` connecté.

## 1. Donner l'accès à la base

Dans Neon, prendre l'adresse de connexion **directe** (sans `-pooler`) : les migrations en ont besoin.

```bash
export DATABASE_URL="jdbc:postgresql://<hôte Neon>/<base>?sslmode=require"
export DATABASE_USER="<utilisateur>"
```

Enregistrer le mot de passe dans Secret Manager : le coller après la première commande, puis Entrée. Rien ne s'affiche.

```bash
read -rs VALUE
```

```bash
printf '%s' "$VALUE" | gcloud secrets create gigs-database-password --data-file=-
unset VALUE
gcloud secrets add-iam-policy-binding gigs-database-password \
  --member="serviceAccount:513726246973-compute@developer.gserviceaccount.com" \
  --role="roles/secretmanager.secretAccessor"
```

## 2. Répétition

Contrôle toute la copie, puis l'annule. Seules les tables vides sont créées.

```bash
MONGODB_URI="$(gcloud secrets versions access latest --secret=gigs-mongodb-uri)" \
DATABASE_PASSWORD="$(gcloud secrets versions access latest --secret=gigs-database-password)" \
./gradlew importFromMongo
```

Comparer les totaux affichés avec la page de statistiques. Si l'outil signale des concerts dont le compte n'existe plus, `--args=--skip-orphans` les laisse de côté.

## 3. Copie et mise en ligne

Ne plus ajouter de concert entre la copie et la mise en ligne : il resterait dans MongoDB.

```bash
MONGODB_URI="$(gcloud secrets versions access latest --secret=gigs-mongodb-uri)" \
DATABASE_PASSWORD="$(gcloud secrets versions access latest --secret=gigs-database-password)" \
./gradlew importFromMongo --args=--commit
```

Publier ensuite l'image et déployer le backend (voir le README).

## 4. Revenir en arrière

L'ancienne révision Cloud Run utilise toujours MongoDB : lui rendre le trafic suffit (README, « Revenir à une version précédente »). Les concerts ajoutés entre-temps restent dans PostgreSQL.

## 5. Après vérification

Supprimer la base MongoDB, le secret `gigs-mongodb-uri`, le fichier local `.env.mongo`, `src/mongoImport`, `src/test/java/com/example/backendgigsapp/mongoimport`, ce document et le bloc `mongoImport` de `build.gradle`.
