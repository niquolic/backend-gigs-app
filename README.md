# Guide de Déploiement - Showmory

Ce guide couvre les deux images du projet :

| Service | Dossier | Contenu de l'image |
|---|---|---|
| Backend | `backend-gigs-app` | API Spring Boot (Java 25) |
| Frontend web | `gigs-app-react-native` (`apps/web`) | Serveur Node.js pour l'app Next.js, sans l'app mobile |

Les commandes partent du dossier `gigs-app-v2`, qui contient ces deux dossiers.

> **Architecture des images** : Cloud Run n'accepte que `linux/amd64`. Sur un Mac Apple Silicon, un build Docker sans option produit de l'ARM64 : toujours garder `--platform linux/amd64`. Cloud Build construit directement en AMD64.

## Variables

À définir avant chaque session de déploiement :

```bash
export PROJECT_ID="gigs-app-474018"
export REGION="europe-west1"
export REGISTRY="europe-west1-docker.pkg.dev/gigs-app-474018/gigs-app-frontend"
export BACKEND_IMAGE_PATH="$REGISTRY/gigs-app-backend"
export WEB_IMAGE_PATH="$REGISTRY/gigs-app-web"
export BACKEND_URL="https://springboot-backend-513726246973.europe-west1.run.app"
export WEB_URL="https://gigs-web-513726246973.europe-west1.run.app"

gcloud config set project $PROJECT_ID
```

`WEB_URL` est l'adresse que Cloud Run donnera au service `gigs-web` (`https://<service>-<numéro du projet>.<région>.run.app`). Elle est donc connue avant le premier déploiement.

### Utiliser son propre domaine

L'adresse du site n'est écrite nulle part dans le code. Pour passer à un domaine comme `https://showmory.com` :

1. Relier le domaine au service `gigs-web` et attendre que `https://` réponde.
2. Mettre cette adresse dans `WEB_URL`, sans `/` à la fin.
3. Reconstruire et redéployer le web : l'adresse est figée dans les pages, le plan du site et les images de partage.
4. Redéployer le backend, qui l'utilise dans les emails et au retour du paiement.

Un seul domaine doit servir le site. Les autres (`www`, `.fr`, `.app`) doivent rediriger vers lui, avec une redirection permanente (301).

## Configuration des services

| Service | Variable | Moment | Rôle |
|---|---|---|---|
| Web | `NEXT_PUBLIC_SITE_URL` | **Build** | Adresse publique du site, figée dans les pages. La changer oblige à reconstruire l'image. |
| Web | `GIGS_API_URL` | Exécution | Adresse du backend. Sans elle, le web utilise le backend de production. |
| Web | `PROXY_SECRET` | Exécution | **Secret.** Le même que celui du backend. Lui permet de limiter les demandes par visiteur. |
| Web | `PORT` | Exécution | Port d'écoute, 8080 par défaut. Fourni par Cloud Run. |
| Back | `DATABASE_URL` | Exécution | Adresse PostgreSQL sans identifiants : `jdbc:postgresql://<hôte>/<base>?sslmode=require`. Avec Neon, prendre l'adresse directe, sans `-pooler`. |
| Back | `DATABASE_USER` | Exécution | Utilisateur PostgreSQL. |
| Back | `DATABASE_PASSWORD` | Exécution | **Secret.** Mot de passe PostgreSQL. |
| Back | `JWT_SECRET` | Exécution | **Secret.** Au moins 32 octets aléatoires. Le changer déconnecte tout le monde. |
| Back | `JWT_EXPIRATION_MS` | Exécution | Durée de session. 30 jours par défaut, comme le cookie du web. |
| Back | `SMTP_HOST`, `SMTP_PORT` | Exécution | Serveur d'envoi des emails, donné par le fournisseur. Port 587 par défaut, connexion chiffrée obligatoire. |
| Back | `SMTP_USERNAME` | Exécution | Identifiant SMTP. |
| Back | `SMTP_PASSWORD` | Exécution | **Secret.** Clé SMTP. |
| Back | `MAIL_FROM` | Exécution | Adresse d'expédition, validée chez le fournisseur. |
| Back | `WEB_URL` | Exécution | Adresse du web, utilisée dans les liens des emails et au retour du paiement. |
| Back | `PROXY_SECRET` | Exécution | **Secret.** Au moins 32 octets aléatoires. Sans lui, les connexions et les inscriptions ne sont pas limitées par visiteur. |
| Back | `STRIPE_SECRET_KEY` | Exécution | **Secret.** Clé Stripe. Facultative : sans elle, l'abonnement n'est pas proposé. |
| Back | `STRIPE_WEBHOOK_SECRET` | Exécution | **Secret.** Vérifie que les messages reçus viennent de Stripe. |

### Environnements du backend

| Profil | Fichier | Base | Secrets |
|---|---|---|---|
| `dev` (par défaut) | `application-dev.yml` | PostgreSQL local (`compose.yaml`) | Fichier `.env`, ignoré par Git |
| `prod` (activé par le Dockerfile) | `application-prod.yml` | Neon | Secret Manager |
| `test` | `application-test.yml` | PostgreSQL temporaire (Testcontainers) | Aucun vrai secret |

Les réglages communs sont dans `application.yml`. Aucun secret ne doit entrer dans ces fichiers, dans Git ou dans une image : `.env*` est exclu par `.gitignore` et `.dockerignore`. En production, le backend refuse de démarrer s'il manque une valeur.

Flyway crée et met à jour les tables au démarrage, à partir de `src/main/resources/db/migration`. Ne jamais modifier un fichier déjà exécuté : ajouter `V2__...sql`, `V3__...sql`, etc.

### Limiter les demandes par visiteur

Le backend limite déjà les mots de passe faux par identifiant et les emails par adresse. Pour arrêter aussi quelqu'un qui change d'identifiant à chaque essai, il doit connaître l'adresse de chaque visiteur, que seul le web voit. Un secret commun lui prouve que l'adresse vient bien du web. **À faire une fois les deux nouvelles versions en ligne, le web en premier** : dans l'autre ordre, tous les visiteurs du web seraient comptés ensemble.

```bash
openssl rand -base64 48 | tr -d '\n' | gcloud secrets create gigs-proxy-secret --data-file=-
gcloud secrets add-iam-policy-binding gigs-proxy-secret \
  --member="serviceAccount:513726246973-compute@developer.gserviceaccount.com" \
  --role="roles/secretmanager.secretAccessor"
gcloud run services update gigs-web --region=$REGION --update-secrets=PROXY_SECRET=gigs-proxy-secret:latest
gcloud run services update springboot-backend --region=$REGION --update-secrets=PROXY_SECRET=gigs-proxy-secret:latest
```

La limite est de 30 demandes par quart d'heure et par route, réglable dans `application.yml`. Elle n'est pas active en local.

### Lancer le backend en local

```bash
cd backend-gigs-app
cp -n .env.example .env   # puis remplir JWT_SECRET
docker compose up -d
./gradlew bootRun
```

Les emails ne partent jamais en local : ils arrivent dans une fausse boîte mail, sur http://localhost:8025.

La base locale est vide au départ et n'a aucun lien avec la production. Pour que le web l'utilise, le lancer avec `npm run dev:web:local` depuis `gigs-app-react-native`.

Pour essayer l'abonnement, suivre [docs/stripe.md](docs/stripe.md). La liste de villes de la carte des concerts est expliquée dans [docs/places.md](docs/places.md).

## Publier sur Docker Hub et Artifact Registry

Chaque image est construite une seule fois sur le Mac, puis envoyée aux deux endroits. `--builder desktop-linux` utilise le moteur de Docker Desktop : le builder par défaut du Mac (`mybuilder`) se bloque à la fin du build du backend. Se connecter d'abord :

```bash
docker login -u nicolasdebruycker
gcloud auth login
gcloud auth configure-docker europe-west1-docker.pkg.dev
```

**Backend :**

```bash
cd backend-gigs-app
docker buildx build --builder desktop-linux --platform linux/amd64 \
  -t nicolasdebruycker/gigs-app-backend_java:latest \
  -t $BACKEND_IMAGE_PATH:latest --push .
cd ..
```

**Web**, à construire depuis la racine du monorepo, car le `package-lock.json` et `packages/shared` sont communs :

```bash
cd gigs-app-react-native
docker buildx build --builder desktop-linux --platform linux/amd64 \
  -f apps/web/Dockerfile \
  --build-arg NEXT_PUBLIC_SITE_URL=$WEB_URL \
  -t nicolasdebruycker/gigs-app-frontend_react:latest \
  -t $WEB_IMAGE_PATH:latest --push .
cd ..
```

**Vérifier l'architecture d'une image publiée** (la réponse doit contenir `linux/amd64` et pas `linux/arm64` ; une ligne `unknown/unknown` est normale) :

```bash
docker buildx imagetools inspect nicolasdebruycker/gigs-app-backend_java:latest
docker buildx imagetools inspect nicolasdebruycker/gigs-app-frontend_react:latest
```

## Google Cloud (Artifact Registry + Cloud Run)

Si le dépôt d'images `gigs-app-frontend` n'existe pas ou a été supprimé, le créer avant de publier :

```bash
gcloud artifacts repositories create gigs-app-frontend \
  --repository-format=docker --location=$REGION
```

Déployer le backend en premier : le web utilise ses routes les plus récentes.

### Première fois : créer les secrets du backend

Le backend a besoin de `gigs-database-password`, `gigs-smtp-password` et `gigs-jwt-secret`. Pour le mot de passe de la base, le coller après la première commande, puis Entrée : rien ne s'affiche.

```bash
gcloud services enable secretmanager.googleapis.com
read -rs VALUE
```

```bash
printf '%s' "$VALUE" | gcloud secrets create gigs-database-password --data-file=-
unset VALUE
```

Faire de même avec la clé SMTP, puis créer la clé des sessions :

```bash
read -rs VALUE
```

```bash
printf '%s' "$VALUE" | gcloud secrets create gigs-smtp-password --data-file=-
unset VALUE
openssl rand -base64 48 | tr -d '\n' | gcloud secrets create gigs-jwt-secret --data-file=-
```

Autoriser ensuite Cloud Run à les lire (compte de service par défaut du projet) :

```bash
for SECRET in gigs-database-password gigs-smtp-password gigs-jwt-secret; do
  gcloud secrets add-iam-policy-binding $SECRET \
    --member="serviceAccount:513726246973-compute@developer.gserviceaccount.com" \
    --role="roles/secretmanager.secretAccessor"
done
```

Pour reprendre les données de l'ancienne base MongoDB, suivre [docs/mongodb-import.md](docs/mongodb-import.md) avant le déploiement.

L'option `--set-secrets` du déploiement ci-dessous relie ces secrets au service. Pour changer une valeur plus tard, remplacer `create` par `versions add`, puis redéployer.

Pour l'abonnement, les secrets de Stripe s'ajoutent après le déploiement : voir [docs/stripe.md](docs/stripe.md). Un déploiement complet avec `--set-secrets` remplace toute la liste : y ajouter alors `STRIPE_SECRET_KEY=gigs-stripe-secret-key:latest,STRIPE_WEBHOOK_SECRET=gigs-stripe-webhook-secret:latest`.

### Backend (Spring Boot)

**1. Build et publication dans Artifact Registry** (inutile si l'image vient d'être publiée depuis le Mac)

```bash
cd backend-gigs-app
gcloud builds submit --tag $BACKEND_IMAGE_PATH
cd ..
```

**2. Déploiement sur Cloud Run**, avec `DATABASE_URL`, `DATABASE_USER`, `SMTP_HOST`, `SMTP_USERNAME` et `MAIL_FROM` définies dans le terminal

```bash
gcloud run deploy springboot-backend \
  --image=$BACKEND_IMAGE_PATH \
  --platform=managed \
  --region=$REGION \
  --allow-unauthenticated \
  --port=8080 \
  --memory=1Gi \
  --timeout=300 \
  --max-instances=1 \
  --set-secrets=DATABASE_PASSWORD=gigs-database-password:latest,SMTP_PASSWORD=gigs-smtp-password:latest,JWT_SECRET=gigs-jwt-secret:latest \
  --update-env-vars="^|^DATABASE_URL=$DATABASE_URL|DATABASE_USER=$DATABASE_USER|SMTP_HOST=$SMTP_HOST|SMTP_USERNAME=$SMTP_USERNAME|MAIL_FROM=$MAIL_FROM|WEB_URL=$WEB_URL"
```

**Pourquoi `--max-instances=1`** : les concerts et les statistiques sont gardés dans un cache en mémoire, propre à chaque instance. Avec plusieurs instances, une modification ne viderait que le cache de l'instance qui la reçoit, et les autres pourraient afficher d'anciennes données pendant 30 minutes au plus. Pour monter à plusieurs instances, il faudrait un cache partagé (Redis par exemple).

### Frontend web (Next.js)

**1. Build et publication dans Artifact Registry** (inutile si l'image vient d'être publiée depuis le Mac)

```bash
cd gigs-app-react-native
gcloud builds submit --config apps/web/cloudbuild.yaml \
  --substitutions _IMAGE=$WEB_IMAGE_PATH,_SITE_URL=$WEB_URL .
cd ..
```

**2. Déploiement sur Cloud Run**

```bash
gcloud run deploy gigs-web \
  --image=$WEB_IMAGE_PATH \
  --platform=managed \
  --region=$REGION \
  --allow-unauthenticated \
  --port=8080 \
  --set-env-vars=GIGS_API_URL=$BACKEND_URL
```

`gcloud builds submit --tag` ne convient pas au web : il cherche un `Dockerfile` à la racine, alors que celui du web est dans `apps/web`.

## Tester les images en local

`--load` garde l'image sur le Mac au lieu de la publier. L'image AMD64 y tourne en émulation, donc plus lentement.

```bash
cd gigs-app-react-native
docker buildx build --builder desktop-linux --platform linux/amd64 \
  -f apps/web/Dockerfile \
  --build-arg NEXT_PUBLIC_SITE_URL=http://localhost:3000 \
  -t gigs-app-web:local --load .
docker run --rm --platform linux/amd64 -p 3000:8080 \
  -e GIGS_API_URL=http://host.docker.internal:8080 \
  gigs-app-web:local
```

Le web répond sur http://localhost:3000 et appelle ici un backend lancé sur le Mac (port 8080). Utiliser Chrome ou Firefox : le cookie de session est `Secure` et Safari le refuse en HTTP.

Pour le backend, avec la base et la fausse boîte mail de `compose.yaml` :

```bash
cd backend-gigs-app
docker compose up -d
docker buildx build --builder desktop-linux --platform linux/amd64 -t gigs-app-backend:local --load .
docker run --rm --platform linux/amd64 -p 8080:8080 --env-file .env \
  -e DATABASE_URL=jdbc:postgresql://host.docker.internal:5435/gigs \
  -e DATABASE_USER=gigs -e DATABASE_PASSWORD=gigs \
  -e SPRING_PROFILES_ACTIVE=dev -e SPRING_MAIL_HOST=host.docker.internal \
  gigs-app-backend:local
```

## URLs des Services

- **Frontend web** : https://gigs-web-513726246973.europe-west1.run.app
- **Backend** : https://springboot-backend-513726246973.europe-west1.run.app
- **Ancien frontend Angular** : https://angular-frontend-513726246973.europe-west1.run.app (remplacé par le nouveau web, peut être supprimé)

## Aide-mémoire GCP

Ces commandes utilisent les variables définies au début de ce guide.

### Mettre en ligne une nouvelle version

Publier d'abord la nouvelle image, puis redéployer : pousser une image `latest` ne met pas le service à jour. Les réglages existants (secrets, variables, mémoire) sont conservés.

```bash
gcloud run deploy springboot-backend --image=$BACKEND_IMAGE_PATH --region=$REGION
gcloud run deploy gigs-web --image=$WEB_IMAGE_PATH --region=$REGION
```

### Services

Lister les services et leurs adresses :

```bash
gcloud run services list --region=$REGION
```

Voir la configuration d'un service (les secrets apparaissent par leur nom, sans leur valeur) :

```bash
gcloud run services describe springboot-backend --region=$REGION
```

Vérifier que tout répond (attendu : `401` pour le backend, qui demande une connexion, et `200` pour le web) :

```bash
curl -s -o /dev/null -w "%{http_code}\n" $BACKEND_URL/getGigStats
curl -s -o /dev/null -w "%{http_code}\n" $WEB_URL
```

Supprimer un service (définitif) :

```bash
gcloud run services delete <service> --region=$REGION
```

### Logs

```bash
gcloud run services logs read springboot-backend --region=$REGION --limit=50
gcloud run services logs read gigs-web --region=$REGION --limit=50
```

Seulement les erreurs du backend :

```bash
gcloud logging read "resource.type=cloud_run_revision AND resource.labels.service_name=springboot-backend AND severity>=ERROR" \
  --limit=20 \
  --format="table(timestamp,textPayload)"
```

### Secrets

| Secret | Variable du backend |
|---|---|
| `gigs-database-password` | `DATABASE_PASSWORD` |
| `gigs-smtp-password` | `SMTP_PASSWORD` |
| `gigs-jwt-secret` | `JWT_SECRET` |
| `gigs-proxy-secret` | `PROXY_SECRET`, aussi sur le web |
| `gigs-stripe-secret-key` | `STRIPE_SECRET_KEY` |
| `gigs-stripe-webhook-secret` | `STRIPE_WEBHOOK_SECRET` |

Lister les secrets, puis les versions de l'un d'eux (sans afficher les valeurs) :

```bash
gcloud secrets list
gcloud secrets versions list gigs-database-password
```

**Changer une valeur.** Coller la nouvelle valeur après la première commande, puis Entrée : rien ne s'affiche, et elle ne reste pas dans l'historique.

```bash
read -rs VALUE
```

```bash
printf '%s' "$VALUE" | gcloud secrets versions add gigs-database-password --data-file=-
unset VALUE
```

**Faire prendre en compte la nouvelle valeur.** Le backend lit les secrets à son démarrage. Cette commande crée une nouvelle révision, donc un redémarrage :

```bash
gcloud run services update springboot-backend --region=$REGION \
  --update-env-vars=SECRETS_UPDATED_AT=$(date +%s)
```

Une fois le backend vérifié, désactiver l'ancienne version (réversible avec `enable`) :

```bash
gcloud secrets versions disable <numéro> --secret=gigs-database-password
```

Changer `gigs-jwt-secret` déconnecte tous les utilisateurs. La commande `gcloud secrets versions access` affiche la valeur en clair : à éviter dans un terminal partagé ou enregistré.

### Variables non secrètes

`--update-env-vars` modifie une variable sans toucher aux autres, alors que `--set-env-vars` remplace toute la liste.

```bash
gcloud run services update gigs-web --region=$REGION --update-env-vars=GIGS_API_URL=$BACKEND_URL
```

### Revenir à une version précédente

```bash
gcloud run revisions list --service=springboot-backend --region=$REGION
gcloud run services update-traffic springboot-backend --region=$REGION --to-revisions=<révision>=100
```

Les déploiements suivants ne recevront plus de trafic tant que cette commande n'est pas lancée :

```bash
gcloud run services update-traffic springboot-backend --region=$REGION --to-latest
```

### Images

```bash
gcloud artifacts repositories list
gcloud artifacts docker images list $REGISTRY --include-tags
```

Supprimer une image précise (définitif). Ne pas supprimer le dépôt `gigs-app-frontend` : il contient les images du back et du web.

```bash
gcloud artifacts docker images delete $REGISTRY/<image>@sha256:<empreinte>
```

## Architecture

```
┌─────────────┐
│ Navigateur  │
└──────┬──────┘
       │ HTTPS (cookie HttpOnly)
       ▼
┌─────────────────┐      ┌─────────────┐
│    gigs-web     │      │ App mobile  │
│ (Next.js, 8080) │      │   (Expo)    │
└──────┬──────────┘      └──────┬──────┘
       │ HTTPS (Bearer)         │ HTTPS (Bearer)
       ▼                        ▼
┌────────────────────────────────────────┐
│    springboot-backend (Spring, 8080)   │
└──────────────────┬─────────────────────┘
                   ▼
          PostgreSQL (Neon)
```

## Configuration CORS

Le nouveau web n'a **rien à ajouter** dans le CORS du backend : le navigateur ne parle qu'à `gigs-web`, et c'est le serveur Next.js qui appelle le backend. Il n'y a pas non plus d'adresse de redirection à déclarer.

Le CORS ne concerne que les clients qui appellent le backend depuis un navigateur. Origines autorisées dans `SecurityConfig.java` :
- `https://angular-frontend-513726246973.europe-west1.run.app` (ancien frontend Angular)
- `http://localhost:4200` (Angular en local)
- `http://localhost:8081` et `http://localhost:19006` (Expo dans un navigateur)

## Notes Importantes

- Les deux services écoutent sur le port **8080** en interne ; Cloud Run les expose en HTTPS (443)
- Les images sont stockées dans **Artifact Registry** (région europe-west1), dans le dépôt `gigs-app-frontend` pour le back comme pour le web
- Les services sont déployés avec `--allow-unauthenticated` (accès public) ; la connexion est gérée par l'application
