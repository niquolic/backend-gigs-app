# À faire côté serveur

État au 29 décembre 2026. Ce qui concerne le site (domaine, textes légaux, référencement, bêta) est dans `gigs-app-react-native/apps/web/A-FAIRE.md`, noté **[front]** ici.

**Où on en est :** le code de Showmory est sur `master`, mais le site en ligne tourne encore avec une version du 23 décembre. Elle utilise déjà Neon, avec tes vrais concerts. Rien de ce qui a été fait depuis n'est en ligne : emails, abonnement, carte des concerts, nouveau nom.

## L'ordre à suivre

| Quand | Quoi |
|---|---|
| Aujourd'hui | 6. Première nuit de sauvegarde · 11. Vérifications au vert · Domaines et INPI **[front]** |
| Avant de déployer | 1. Sauvegarde à refaire · 2. Reste de MongoDB · 3. Emails · Email de contact **[front]** |
| Mise en ligne | 4. Déployer · 5. Limite par visiteur · Vérifications et Google **[front]** |
| Bêta gratuite | Testeurs **[front]** |
| Avant le premier vrai paiement | 7. Tester Stripe · Statut, textes relus **[front]** · 8. Stripe en réel |
| Plus tard | 9. OVH · 10. Rangement |

Les commandes utilisent les variables du [README](README.md), partie « Variables ». Ne colle jamais un mot de passe ou une clé dans ce fichier, dans Git ou dans un chat.

## 1. Sauvegarder la base

Depuis la suppression de MongoDB, Neon a la seule copie en ligne de tes concerts. Avec l'offre gratuite, on n'y revient que [6 heures en arrière](https://neon.com/docs/introduction/backups), d'où la sauvegarde quotidienne (partie 6), installée le 29 décembre. La première sauvegarde est faite : `~/Documents/Sauvegardes-Showmory/neon.dump`, sur ton Mac. Elle a été restaurée le 29 décembre, avec ses 162 concerts. Les commandes restent ici pour la prochaine.

- [x] Prendre dans Neon l'adresse **directe** (sans `-pooler`), le nom de la base et l'utilisateur, puis, avec Docker ouvert :

  ```bash
  mkdir -p ~/Documents/Sauvegardes-Showmory
  export PGPASSWORD="$(gcloud secrets versions access latest --secret=gigs-database-password)"
  docker run --rm -e PGPASSWORD -e PGSSLMODE=require postgres:18-alpine \
    pg_dump --format=custom --no-owner --no-privileges \
    -h <hôte Neon> -U <utilisateur> -d <base> > ~/Documents/Sauvegardes-Showmory/$(date +%F).dump
  unset PGPASSWORD
  ```

- [x] Vérifier qu'elle se restaure, dans une base locale à part. Depuis `backend-gigs-app` :

  ```bash
  docker compose up -d
  docker compose exec -T postgres createdb -U gigs verification
  docker compose exec -T postgres pg_restore -U gigs -d verification --no-owner < ~/Documents/Sauvegardes-Showmory/$(date +%F).dump
  docker compose exec -T postgres psql -U gigs -d verification -c "select count(*) from gigs"
  docker compose exec -T postgres dropdb -U gigs verification
  ```

  Le nombre doit être celui de ton site : 162 le 23 décembre, plus ce que tu as ajouté depuis.

Ce fichier contient des données personnelles : ne le mets ni dans Git, ni dans un dossier partagé.

- [ ] Supprimer `neon.dump` de ton Mac avant le 7 février 2027, une fois la partie 6 vérifiée : la politique de confidentialité annonce des sauvegardes gardées 40 jours au plus.

- [ ] La refaire juste avant de déployer. Une seule commande suffit maintenant :

  ```bash
  gcloud run jobs execute showmory-backup --region=europe-west1 --wait
  ```

  La nouvelle version modifie les tables (fichiers `V2` à `V16` de `db/migration`). `V16` charge les villes de la carte : 5 à 10 secondes de plus au premier démarrage, et environ 48 Mo dans Neon ([docs/places.md](docs/places.md)).

## 2. Finir de retirer MongoDB

- [x] Cluster Atlas supprimé. Le mot de passe écrit dans l'historique Git ne donne donc plus accès à rien. Une ancienne clé de session y est aussi, mais elle est trop courte : le serveur refuse de démarrer avec une clé de cette taille.
- [ ] Si ce mot de passe sert ailleurs, le changer là-bas : il reste lisible dans l'historique.
- [x] Secret `gigs-mongodb-uri` supprimé de Google Cloud.
- [x] `.env.mongo` et `.env.mongo.ancien` supprimés de ton Mac.
- [ ] Supprimer de Docker Hub les anciennes images du backend, si elles y sont : celle de ton Mac contenait l'adresse MongoDB et une clé de session.
- [x] Code de copie depuis MongoDB, son test et sa documentation retirés du projet.

Les très anciennes versions du serveur sur Cloud Run, qui lisaient MongoDB, ne peuvent plus servir de secours.

## 3. Préparer les emails

Brevo est le service qui envoie les emails du site à ta place : confirmation d'adresse, mot de passe oublié, abonnement. Le serveur doit savoir comment s'y connecter. Ces réglages sont obligatoires en ligne : s'il en manque un, il s'arrête au démarrage plutôt que de tourner sans pouvoir envoyer d'email. Sur ton Mac, rien à régler.

Tu as déjà un compte Brevo et le secret `gigs-smtp-password`. Il faut d'abord le domaine **[front]**.

- [ ] Dans Brevo, ajouter le domaine dans **Senders, Domains & Dedicated IPs**, puis copier les [enregistrements demandés](https://help.brevo.com/hc/en-us/articles/12163873383186) chez le vendeur du domaine. Sans eux, les emails risquent d'arriver en spam.
- [ ] Créer l'expéditeur. Les réponses des membres arrivent aussi à cette adresse : elle doit être lue.
- [ ] Vérifier que le serveur a le droit de lire la clé. La commande doit afficher `roles/secretmanager.secretAccessor` :

  ```bash
  gcloud secrets get-iam-policy gigs-smtp-password
  ```

- [ ] Préparer les valeurs dans le terminal du déploiement. L'identifiant est sur la page **SMTP & API** de Brevo, et peut être différent de ton email.

  ```bash
  export SMTP_HOST="smtp-relay.brevo.com"
  export SMTP_USERNAME="<identifiant SMTP de Brevo>"
  export MAIL_FROM="Showmory <adresse@ton-domaine>"
  ```

- [ ] Après le déploiement, s'envoyer un email depuis le site et regarder le bas du message. Brevo a demandé ton adresse postale : elle ne devrait pas apparaître, mais ce n'est pas vérifié.

## 4. Mettre en ligne

- [ ] Choisir l'adresse du site **[front]** et la mettre dans `WEB_URL`, sans `/` à la fin.
- [ ] Publier les deux images : README, « Publier sur Docker Hub et Artifact Registry ».
- [ ] Déployer le backend avec la commande **complète** du README (« Backend (Spring Boot) », étape 2), pas la commande courte de l'aide-mémoire : il y a de nouvelles variables.
- [ ] Déployer le web juste après.
- [ ] Vérifier : `401` pour le backend et `200` pour le web (README, « Services »), puis aucune erreur dans les logs.
- [ ] Se reconnecter (les cookies ont changé de nom), ajouter ton email dans « Mon compte » et le confirmer. Sans email confirmé, « Mot de passe oublié » ne peut rien t'envoyer.

Si ça se passe mal : README, « Revenir à une version précédente ». La base, elle, aura déjà changé. Si l'ancienne version ne marche plus avec, il reste la sauvegarde de la partie 1 : [docs/backup.md](docs/backup.md), « Restaurer ».

Ne pas augmenter `--max-instances=1` : le README explique pourquoi.

## 5. Activer la limite de demandes par visiteur

Elle freine quelqu'un qui essaie des mots de passe sur beaucoup de comptes. Elle est codée, mais inactive sans le secret `PROXY_SECRET`.

- [ ] Une fois les deux versions en ligne, suivre « Limiter les demandes par visiteur » dans le README, **le web en premier**.

## 6. Sauvegarder tous les jours

À avoir avant d'inviter des testeurs : ce seront leurs concerts, plus seulement les tiens.

Chaque nuit à 3 h 30, une copie de la base est rangée dans un stockage privé de Google, en Belgique. Le détail est dans [docs/backup.md](docs/backup.md).

- [x] Choix fait et code écrit.
- [x] Créer un compte gratuit sur [Healthchecks.io](https://healthchecks.io), puis un « check » de type **Cron** : `30 3 * * *`, fuseau `Europe/Paris`, délai `1 hour`. Il t'écrit si une sauvegarde manque.
- [x] Mettre l'adresse du check dans `backup/.env`, à la ligne `HEALTHCHECK_URL`. Le reste y est déjà rempli.
- [x] Lancer l'installation depuis `backend-gigs-app`, avec Docker ouvert. Elle fait aussi une première sauvegarde.

  ```bash
  gcloud auth configure-docker europe-west1-docker.pkg.dev
  ./backup/deploy.sh
  ```

- [ ] Faire un essai de restauration avec `./backup/restore.sh gigs_app_2`, vérifier le nombre de concerts, puis supprimer cette base d'essai dans Neon.
- [ ] Le 30 décembre au matin, vérifier que la sauvegarde de 3 h 30 est arrivée toute seule. Le check doit être vert sur Healthchecks.io, et un nouveau fichier doit apparaître ici :

  ```bash
  gcloud storage ls gs://gigs-app-474018-backups
  ```

## 7. Finir les tests de Stripe

Le détail est dans [docs/stripe.md](docs/stripe.md). Rien n'est encaissé ici.

- [ ] Relancer `./gradlew setupStripe` si tu ne l'as pas fait depuis le changement de nom. La ligne doit dire `Product: renamed` ou `already there`.
- [ ] Mettre « Showmory » comme [nom public](https://dashboard.stripe.com/settings/business-details). Il s'affiche en haut de la page de paiement.
- [ ] Payer un abonnement mensuel, puis avancer le temps d'un mois (partie 1, « Voir le renouvellement automatique »). Le renouvellement n'a été vérifié qu'avec un faux Stripe.
- [ ] Refaire l'essai après une résiliation : aucune nouvelle facture, et l'accès se ferme à la date prévue.
- [ ] Essayer la rétractation : remboursement complet et accès coupé tout de suite.
- [ ] Avec ce compte abonné, essayer chaque avantage : récap, stats avancées, carte, trois thèmes, stories, affiche, badge et export Excel. Après la fin de l'abonnement, vérifier que tout se referme et que le site repasse en Bonbon.
- [ ] Lire les emails reçus à chaque étape, sur http://localhost:8025.
- [ ] En ligne, toujours en mode test : créer la destination des messages et les deux secrets (partie 2).
- [ ] Régler **Upcoming renewal events** sur [45 jours](https://dashboard.stripe.com/settings/billing/automatic). Ce réglage déclenche l'email obligatoire avant un renouvellement annuel, et doit être fait avant la première vente.

## 8. Encaisser vraiment

Seulement quand la partie « Avant le premier vrai paiement » du fichier **[front]** est finie.

- [ ] Activer le compte Stripe comme entrepreneur individuel, avec ton SIREN et le compte bancaire réservé à cette activité.
- [ ] Suivre la partie 3 de [docs/stripe.md](docs/stripe.md) : clé réelle, `setupStripe --args=--live`, secrets.
- [ ] Refaire en mode réel la destination des messages **et** le réglage des 45 jours : ceux du mode test ne sont pas repris.
- [ ] Vider les abonnements de test de la base en ligne (commande dans le guide, **définitive**).
- [ ] Prendre un vrai abonnement avec ta carte, puis te rétracter pour vérifier le remboursement.

## 9. Passer sur OVH

Tu as choisi Google Cloud d'abord, puis OVH à la fin.

- [ ] Remettre toutes les variables et tous les secrets : la liste est dans le README, « Configuration des services ».
- [ ] Installer un certificat HTTPS, indispensable aux cookies de connexion.
- [ ] Remesurer la vitesse des suggestions : environ 7 ms mesurés sur une base fictive, mais pas sur ce serveur.
- [ ] Remettre la sauvegarde quotidienne : `backup.sh` est réutilisable, mais il faudra copier les fichiers hors du serveur et effacer les anciens ([docs/backup.md](docs/backup.md), « Plus tard, sur OVH »).
- [ ] Mettre à jour l'hébergeur et le lieu des sauvegardes dans les textes légaux **[front]**.

## 10. Défauts connus et rangement

- [ ] **Lieux en double.** « Zénith » et « Zénith de Lille » comptent comme deux lieux, donc leurs pages et « Qui y était ? » sont séparés. Seuls les majuscules et les accents sont ignorés. Il faudra de quoi fusionner deux noms.
- [ ] **Noms saisis par les membres.** Ils sont proposés à tous, même une faute ou un lieu privé comme « Chez Paul ». Rien ne permet encore d'en masquer un.
- [x] **Copie des données d'un membre.** L'outil est prêt : une commande sur ton Mac prépare le fichier, et tu l'envoies par email. La marche à suivre est dans [docs/member-data.md](docs/member-data.md). Tu as un mois pour répondre à une demande.
- [ ] **Avant la première demande** : déployer le backend (partie 4), car l'outil ne marche pas avec l'ancienne base, et remplir l'email de contact dans `identity.ts` **[front]**, partie 2.
- [ ] **Failles connues.** Les dépendances ont été comparées à la base OSV le 28 décembre. Il reste une alerte haute en ligne, sur `jjwt` 0.13.0 (CVE-2026-142242), sans correctif publié. Elle vise les jetons chiffrés, que le serveur refuse. Mettre `jjwt` à jour dès qu'un correctif sort. L'autre alerte, sur `guava`, ne concerne que les tests.
- [x] **README.** Réécrits dans les deux projets, avec de quoi reprendre le code après une pause.
- [ ] Supprimer le service `angular-frontend` de Cloud Run s'il existe encore.

## 11. Finir les vérifications automatiques

Les fichiers sont dans `.github`, commités et poussés sur `master`.

- [ ] Ouvrir l'onglet **Actions** du dépôt sur GitHub : tout doit être vert.
- [x] Dependabot activé.
- [ ] Facultatif, après un premier passage vert : une règle qui interdit de modifier `master` si une vérification échoue.

Aucun secret n'est à ajouter, et rien n'est mis en ligne automatiquement.
