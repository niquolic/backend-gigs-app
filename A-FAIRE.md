# À faire côté serveur

État au 29 décembre 2026. Ce qui concerne le site (domaine, textes légaux, référencement, bêta) est dans `gigs-app-react-native/apps/web/A-FAIRE.md`, noté **[front]** ici.

**Où on en est :** le code de Showmory est sur `master`, mais le site en ligne tourne encore avec une version du 23 décembre. Elle utilise déjà Neon, avec tes vrais concerts. Aucun email, aucun abonnement et aucun nouveau nom n'est en ligne.

## L'ordre à suivre

| Quand | Quoi |
|---|---|
| Aujourd'hui | 1. Mot de passe MongoDB · 12. Vérifications automatiques · Domaines et INPI **[front]** |
| Avant de déployer | 2. Sauvegarde · 3. Supprimer MongoDB · 4. Emails · Email de contact **[front]** |
| Mise en ligne | 5. Déployer · 6. Limite par visiteur · Vérifications et Google **[front]** |
| Bêta gratuite | 7. Sauvegarde automatique · Testeurs **[front]** |
| Avant le premier vrai paiement | 8. Tester Stripe · Statut, TVA, textes relus **[front]** · 9. Stripe en réel |
| Plus tard | 10. OVH · 11. Rangement |

Les commandes utilisent les variables du [README](README.md), partie « Variables ». Ne colle jamais un mot de passe ou une clé dans ce fichier, dans Git ou dans un chat.

## 1. Changer le mot de passe MongoDB (urgent)

Le mot de passe de ta base MongoDB est écrit en clair dans l'historique Git, de 2023 à octobre 2026, et cet historique est sur GitHub. C'est toujours celui de ton fichier local `.env.mongo`. Le retirer du code n'a rien effacé : seul un changement le rend inutile.

- [ ] Sur [MongoDB Atlas](https://cloud.mongodb.com), ouvrir **Database Access**, puis **Edit** sur l'utilisateur, et générer un nouveau mot de passe. Le site n'est pas touché : il n'utilise plus MongoDB.
- [ ] Si ce mot de passe sert ailleurs, le changer là-bas aussi.
- [ ] Sur GitHub, vérifier dans **Settings > General** si `backend-gigs-app` est privé. S'il est public, considérer que le mot de passe a été lu.

Une ancienne clé de session est aussi dans l'historique. Il n'y a rien à faire pour elle : elle est trop courte, et le serveur refuse de démarrer avec une clé de cette taille.

Conséquence : les très anciennes versions du serveur sur Cloud Run, qui lisaient MongoDB, ne pourront plus servir de secours.

## 2. Sauvegarder la base avant tout déploiement

Le prochain déploiement modifie les tables (fichiers `V2` à `V12` de `db/migration`). Avec l'offre gratuite de Neon, on ne revient que [6 heures en arrière](https://neon.com/docs/introduction/backups), et aucune sauvegarde quotidienne n'est en place.

- [ ] Prendre dans Neon l'adresse **directe** (sans `-pooler`), le nom de la base et l'utilisateur, puis, avec Docker ouvert :

  ```bash
  mkdir -p ~/Sauvegardes-Showmory
  export PGPASSWORD="$(gcloud secrets versions access latest --secret=gigs-database-password)"
  docker run --rm -e PGPASSWORD -e PGSSLMODE=require postgres:18-alpine \
    pg_dump --format=custom --no-owner --no-privileges \
    -h <hôte Neon> -U <utilisateur> -d <base> > ~/Sauvegardes-Showmory/$(date +%F).dump
  unset PGPASSWORD
  ```

- [ ] Vérifier qu'elle se restaure, dans une base locale à part. Depuis `backend-gigs-app` :

  ```bash
  docker compose up -d
  docker compose exec -T postgres createdb -U gigs verification
  docker compose exec -T postgres pg_restore -U gigs -d verification --no-owner < ~/Sauvegardes-Showmory/$(date +%F).dump
  docker compose exec -T postgres psql -U gigs -d verification -c "select count(*) from gigs"
  docker compose exec -T postgres dropdb -U gigs verification
  ```

  Le nombre doit être celui de ton site : 162 le 23 décembre, plus ce que tu as ajouté depuis.

Ce fichier contient des données personnelles : ne le mets ni dans Git, ni dans un dossier partagé.

## 3. Supprimer MongoDB

À faire quand la sauvegarde de la partie 2 est vérifiée. **Définitif.**

- [ ] Vérifier sur le site que tous tes concerts y sont.
- [ ] Supprimer la base dans Atlas.
- [ ] Supprimer le secret : `gcloud secrets delete gigs-mongodb-uri`.
- [ ] Supprimer de ton Mac `.env.mongo` et `.env.mongo.ancien`.
- [ ] Supprimer de Docker Hub les anciennes images du backend, si elles y sont : celle de ton Mac contenait l'adresse MongoDB et une clé de session.

Le code de copie depuis MongoDB pourra ensuite partir : la liste est à la fin de [docs/mongodb-import.md](docs/mongodb-import.md).

## 4. Préparer les emails

Sans ces réglages, la nouvelle version **ne démarre pas** en ligne. Tu as déjà un compte Brevo et le secret `gigs-smtp-password`. Il faut d'abord le domaine **[front]**.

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

## 5. Mettre en ligne

- [ ] Choisir l'adresse du site **[front]** et la mettre dans `WEB_URL`, sans `/` à la fin.
- [ ] Publier les deux images : README, « Publier sur Docker Hub et Artifact Registry ».
- [ ] Déployer le backend avec la commande **complète** du README (« Backend (Spring Boot) », étape 2), pas la commande courte de l'aide-mémoire : il y a de nouvelles variables.
- [ ] Déployer le web juste après.
- [ ] Vérifier : `401` pour le backend et `200` pour le web (README, « Services »), puis aucune erreur dans les logs.
- [ ] Se reconnecter (les cookies ont changé de nom), ajouter ton email dans « Mon compte » et le confirmer. Sans email confirmé, « Mot de passe oublié » ne peut rien t'envoyer.

Si ça se passe mal : README, « Revenir à une version précédente ». La base, elle, aura déjà changé. Si l'ancienne version ne marche plus avec, il reste la sauvegarde de la partie 2.

Ne pas augmenter `--max-instances=1` : le README explique pourquoi.

## 6. Activer la limite de demandes par visiteur

Elle freine quelqu'un qui essaie des mots de passe sur beaucoup de comptes. Elle est codée, mais inactive sans le secret `PROXY_SECRET`.

- [ ] Une fois les deux versions en ligne, suivre « Limiter les demandes par visiteur » dans le README, **le web en premier**.

## 7. Sauvegarder tous les jours

À avoir avant d'inviter des testeurs : ce seront leurs concerts, plus seulement les tiens.

- [ ] Choisir : l'offre payante de Neon, qui planifie les sauvegardes, ou un export quotidien gratuit vers un stockage privé, à développer. Je conseille l'export : il servira aussi sur OVH.
- [ ] Refaire un essai de restauration avec la première sauvegarde automatique.

## 8. Finir les tests de Stripe

Le détail est dans [docs/stripe.md](docs/stripe.md). Rien n'est encaissé ici.

- [ ] Relancer `./gradlew setupStripe` si tu ne l'as pas fait depuis le changement de nom. La ligne doit dire `Product: renamed` ou `already there`.
- [ ] Mettre « Showmory » comme [nom public](https://dashboard.stripe.com/settings/business-details). Il s'affiche en haut de la page de paiement.
- [ ] Payer un abonnement mensuel, puis avancer le temps d'un mois (partie 1, « Voir le renouvellement automatique »). Le renouvellement n'a été vérifié qu'avec un faux Stripe.
- [ ] Refaire l'essai après une résiliation : aucune nouvelle facture, et l'accès se ferme à la date prévue.
- [ ] Essayer la rétractation : remboursement complet et accès coupé tout de suite.
- [ ] Lire les emails reçus à chaque étape, sur http://localhost:8025.
- [ ] En ligne, toujours en mode test : créer la destination des messages et les deux secrets (partie 2).
- [ ] Régler **Upcoming renewal events** sur [45 jours](https://dashboard.stripe.com/settings/billing/automatic). Ce réglage déclenche l'email obligatoire avant un renouvellement annuel, et doit être fait avant la première vente.

## 9. Encaisser vraiment

Seulement quand la partie « Avant le premier vrai paiement » du fichier **[front]** est finie.

- [ ] Activer le compte Stripe comme entrepreneur individuel, avec ton SIREN et le compte bancaire réservé à cette activité.
- [ ] Suivre la partie 3 de [docs/stripe.md](docs/stripe.md) : clé réelle, `setupStripe --args=--live`, secrets.
- [ ] Refaire en mode réel la destination des messages **et** le réglage des 45 jours : ceux du mode test ne sont pas repris.
- [ ] Vider les abonnements de test de la base en ligne (commande dans le guide, **définitive**).
- [ ] Prendre un vrai abonnement avec ta carte, puis te rétracter pour vérifier le remboursement.

## 10. Passer sur OVH

Tu as choisi Google Cloud d'abord, puis OVH à la fin.

- [ ] Remettre toutes les variables et tous les secrets : la liste est dans le README, « Configuration des services ».
- [ ] Installer un certificat HTTPS, indispensable aux cookies de connexion.
- [ ] Remesurer la vitesse des suggestions : environ 7 ms mesurés sur une base fictive, mais pas sur ce serveur.
- [ ] Mettre à jour l'hébergeur dans les textes légaux **[front]**.

## 11. Défauts connus et rangement

- [ ] **Lieux en double.** « Zénith » et « Zénith de Lille » comptent comme deux lieux, donc leurs pages et « Qui y était ? » sont séparés. Seuls les majuscules et les accents sont ignorés. Il faudra de quoi fusionner deux noms.
- [ ] **Noms saisis par les membres.** Ils sont proposés à tous, même une faute ou un lieu privé comme « Chez Paul ». Rien ne permet encore d'en masquer un.
- [ ] **Copie des données d'un membre.** Un non-abonné peut la demander gratuitement par email, mais aucun outil ne la prépare : il faudrait chercher dans la base à la main. À développer avant l'ouverture.
- [ ] **Failles connues.** Les dépendances ont été comparées à la base OSV le 28 décembre. Il reste une alerte haute en ligne, sur `jjwt` 0.13.0 (CVE-2026-142242), sans correctif publié. Elle vise les jetons chiffrés, que le serveur refuse. Mettre `jjwt` à jour dès qu'un correctif sort. L'autre alerte, sur `guava`, ne concerne que les tests.
- [ ] **README.** La partie « Configuration CORS » cite encore l'ancien site Angular, qui n'est plus autorisé dans le code.
- [ ] Supprimer le service `angular-frontend` de Cloud Run s'il existe encore.

## 12. Installer les vérifications automatiques

Les vérifications automatiques et Dependabot sont prêts, mais je ne peux pas écrire dans `.github` à distance. Les fichiers attendent dans `gigs-app-v2/ci-a-installer`.

- [ ] Les copier, depuis le dossier `gigs-app-v2` :

  ```bash
  cp -R ci-a-installer/back/. backend-gigs-app/.github/
  ```

- [ ] Quand les deux dépôts sont faits, supprimer `ci-a-installer`.
- [ ] Commiter et pousser sur `master`, puis ouvrir l'onglet **Actions** du dépôt sur GitHub : tout doit être vert.
- [ ] Sur GitHub, dans **Settings > Advanced Security**, activer **Dependabot alerts** et **Dependabot security updates**.
- [ ] Facultatif, après un premier passage vert : une règle qui interdit de modifier `master` si une vérification échoue.

Aucun secret n'est à ajouter, et rien n'est mis en ligne automatiquement.
