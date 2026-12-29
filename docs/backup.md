# Sauvegarder et restaurer la base

Chaque nuit à 3 h 30, une copie complète de la base en ligne est rangée dans un stockage privé de Google Cloud, en Belgique. Avant de la garder, le programme la restaure dans une base temporaire et vérifie qu'elle contient des membres et des concerts. Si aucune sauvegarde n'est arrivée à 4 h 30, un email te prévient.

| Tu veux | Va à |
|---|---|
| **Récupérer tes données après un problème** | [Restaurer](#restaurer) |
| Installer la sauvegarde quotidienne, une seule fois | [Installer](#installer) |
| Faire une sauvegarde maintenant, avant une mise en ligne par exemple | [Sauvegarder à la demande](#sauvegarder-à-la-demande) |
| Comprendre un email d'alerte | [Si l'alerte arrive](#si-lalerte-arrive) |

Toutes les commandes partent du dossier `backend-gigs-app`, avec Docker Desktop ouvert et `gcloud` connecté (`gcloud auth login`).

## Restaurer

### 1. Choisir la méthode

| Situation | Méthode |
|---|---|
| L'erreur date de **moins de 6 heures** et Neon fonctionne | Le [retour en arrière de Neon](https://neon.com/docs/introduction/backups) : tu choisis l'heure exacte, donc tu perds moins. L'adresse de la base ne change pas, et Neon garde l'état d'avant dans une branche de secours. Rien d'autre à faire, sauf la partie 4. |
| L'erreur est plus ancienne | Une sauvegarde, parties 2 à 4. |
| Neon ne répond plus, ou le projet a été supprimé | [Repartir sur un autre serveur](#si-neon-nest-plus-disponible), puis parties 2 à 4. |

Une sauvegarde ramène la base à l'heure où elle a été faite. Tout ce qui a été ajouté depuis manquera.

### 2. Restaurer dans une nouvelle base

La sauvegarde va dans une **nouvelle** base, à côté de l'actuelle, sur le même serveur Neon. L'actuelle n'est pas modifiée : si tu te trompes, rien n'est perdu.

Le script lit l'adresse de la base dans `backup/.env`. Si ce fichier manque, faire l'étape 2 de [Installer](#installer), sans remplir `HEALTHCHECK_URL`.

**Avec la dernière sauvegarde quotidienne :**

```bash
./backup/restore.sh gigs_app_2
```

**Avec un fichier gardé sur ton Mac :**

```bash
./backup/restore.sh gigs_app_2 ~/Documents/Sauvegardes-Showmory/neon.dump
```

**Avec une sauvegarde plus ancienne**, la télécharger d'abord, puis donner le fichier au script comme ci-dessus :

```bash
gcloud storage ls gs://gigs-app-474018-backups
mkdir -p ~/Documents/Sauvegardes-Showmory
gcloud storage cp gs://gigs-app-474018-backups/<fichier> ~/Documents/Sauvegardes-Showmory/
```

`gigs_app_2` est le nom de la nouvelle base. S'il existe déjà, le script s'arrête : en choisir un autre. À la fin, il affiche le nombre de membres, le nombre de concerts et la date du dernier concert. **Vérifier ces nombres avant de continuer.**

### 3. Faire lire cette base au site

Remplacer `<hôte Neon>` par la valeur `DATABASE_HOST` de `backup/.env`. L'utilisateur et le mot de passe ne changent pas.

```bash
gcloud run services update springboot-backend --region=europe-west1 \
  --update-env-vars="DATABASE_URL=jdbc:postgresql://<hôte Neon>/gigs_app_2?sslmode=require"
```

Se connecter au site et regarder ses concerts. Pour revenir à l'ancienne base, relancer la même commande avec l'ancien nom.

Puis mettre `DATABASE_NAME=gigs_app_2` dans `backup/.env` et relancer `./backup/deploy.sh`. **Sans cela, la sauvegarde de la nuit continuerait à copier l'ancienne base.**

### 4. Après une restauration

- **Supprimer à nouveau les comptes supprimés depuis la sauvegarde.** Ils sont revenus, alors que la politique de confidentialité promet leur effacement. Si l'ancienne base se lit encore, comparer `select login, email from users order by login` dans les deux, avec l'éditeur SQL de Neon. Sinon, chercher dans Brevo les emails « compte supprimé » envoyés depuis. Puis, pour chacun : `delete from users where login = '<identifiant>'`.
- **Comparer les abonnements avec Stripe.** Un paiement ou une résiliation arrivés depuis la sauvegarde manquent dans la base.
- **Prévenir les membres** si des concerts ont été perdus.
- Garder l'ancienne base quelques jours, puis la supprimer dans Neon.

### Si Neon n'est plus disponible

1. Créer un projet Neon, ou un serveur PostgreSQL 18 ailleurs.
2. Mettre son adresse directe (sans `-pooler`), une base existante et son utilisateur dans `backup/.env`.
3. Enregistrer son mot de passe : README, « Changer une valeur », avec `gigs-database-password`.
4. Suivre les parties 2 à 4. Dans la partie 3, ajouter `,DATABASE_USER=<utilisateur>` à la fin de `--update-env-vars`, avant le guillemet.

## Installer

À faire une fois, puis à relancer si l'adresse de la base ou un fichier du dossier `backup` change.

**1. Créer l'alerte.** Ouvrir un compte gratuit sur [Healthchecks.io](https://healthchecks.io), puis créer un « check » avec un horaire de type **Cron** : `30 3 * * *`, fuseau `Europe/Paris`, et `1 hour` de délai (« Grace Time »). La sauvegarde lui envoie un simple signal, sans aucune donnée. S'il ne vient pas, Healthchecks.io écrit à l'adresse de ton compte. L'alerte marche donc aussi si Google Cloud est en panne ou si l'horaire a été supprimé.

**2. Remplir les réglages.**

```bash
cp -n backup/.env.example backup/.env
open -e backup/.env
```

Mettre l'adresse **directe** de Neon (sans `-pooler`), la base, l'utilisateur, et l'adresse `https://hc-ping.com/…` du check. Le mot de passe n'y va pas : il reste dans Secret Manager.

**3. Lancer l'installation.**

```bash
gcloud auth configure-docker europe-west1-docker.pkg.dev
./backup/deploy.sh
```

Le script crée ce qui manque, puis fait une première sauvegarde et affiche le fichier. Le relancer est sans danger.

**4. Vérifier.** Le check doit être vert sur Healthchecks.io. Faire ensuite un essai complet avec la partie 2 de [Restaurer](#2-restaurer-dans-une-nouvelle-base), sans la partie 3, puis supprimer la base d'essai dans Neon.

| Créé par le script | Nom |
|---|---|
| Stockage privé | `gs://gigs-app-474018-backups` |
| Programme (Cloud Run Job) et horaire (Cloud Scheduler) | `showmory-backup` |
| Compte de service, limité au mot de passe de la base, à ce stockage et à ce programme | `showmory-backup@gigs-app-474018.iam.gserviceaccount.com` |

**Prix.** Quelques centimes par mois au plus : le [stockage](https://cloud.google.com/storage/pricing) coûte environ 0,02 $ par Go et par mois. Le programme et son horaire tiennent dans les offres gratuites de [Cloud Run](https://cloud.google.com/run/pricing) et de [Cloud Scheduler](https://cloud.google.com/scheduler/pricing) (3 horaires par compte de facturation). Chaque sauvegarde lit toute la base, ce qui compte dans les [5 Go de transfert par mois](https://neon.com/docs/introduction/plans) de Neon gratuit : à surveiller si la base dépasse 100 Mo.

## Sauvegarder à la demande

```bash
gcloud run jobs execute showmory-backup --region=europe-west1 --wait
```

À faire juste avant une mise en ligne qui change les tables.

## Si l'alerte arrive

```bash
gcloud run jobs executions list --job=showmory-backup --region=europe-west1 --limit=5
gcloud logging read "resource.type=cloud_run_job AND resource.labels.job_name=showmory-backup" --limit=30 --format="value(timestamp,textPayload)"
```

| Message ou symptôme | Cause probable |
|---|---|
| `password authentication failed` | Le mot de passe de Neon a changé, mais pas le secret `gigs-database-password` |
| `server version mismatch` | La base est passée à un PostgreSQL plus récent : changer la version dans `backup/Dockerfile` et `backup/restore.sh`, puis relancer `deploy.sh` |
| `The copy is empty` | La base lue est vide : vérifier `DATABASE_NAME` |
| Aucune exécution cette nuit | L'horaire est en pause ou supprimé : relancer `deploy.sh` |
| Tout a réussi | Healthchecks.io n'a pas reçu le signal : vérifier `HEALTHCHECK_URL` |

Une fois corrigé, faire une sauvegarde à la demande.

## Données personnelles

- Les sauvegardes sont effacées après 30 jours. Google les garde ensuite 7 jours dans une corbeille, au cas où elles auraient été effacées par erreur. La politique de confidentialité annonce **40 jours au plus** : si tu changes une durée ici (`backup/lifecycle.json`, `backup/deploy.sh`), change aussi `french.ts` et `english.ts` dans `apps/web/src/lib/legal`.
- Le stockage ne peut pas être rendu public, et les fichiers y sont chiffrés par Google.
- La même limite vaut pour les fichiers de ton Mac : les supprimer avant 40 jours, et ne les mettre ni dans Git ni dans un dossier partagé. Si « Documents » est synchronisé avec iCloud, ils y sont copiés aussi.

## Plus tard, sur OVH

`backup.sh` ne dépend pas de Google : il lit une base PostgreSQL et écrit dans un dossier. Sur un serveur, la même image se lance chaque nuit avec `cron`, un dossier relié à `/backups` et les variables `PGHOST`, `PGDATABASE`, `PGUSER`, `PGPASSWORD` et `HEALTHCHECK_URL`. Il faudra alors copier ce dossier hors du serveur et y effacer les fichiers trop vieux, car Google ne le fera plus.

## Modifier la sauvegarde

```bash
./backup/test.sh
```

Ce test sauvegarde une petite base avec les vraies tables, et vérifie qu'une base vide ou une connexion non chiffrée est refusée. GitHub le lance aussi à chaque push.
