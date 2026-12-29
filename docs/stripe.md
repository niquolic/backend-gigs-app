# Abonnement Showmory Premium avec Stripe

L'abonnement soutient le projet, et ouvre le récap de l'année, les stats avancées, la carte des concerts, trois thèmes de couleurs, les stories personnalisées, l'affiche à imprimer, le badge « Soutien » et l'export Excel des concerts. Tout le reste est gratuit.

| Formule | Euro | Dollar américain | Livre sterling |
|---|---|---|---|
| Par mois | 1,99 € | 1,99 $ | 1,99 £ |
| Par an | 11,99 € | 11,99 $ | 11,99 £ |

La carte est saisie chez Stripe : ni le web ni le backend ne la voient. Sans clé Stripe, l'application fonctionne et la page de l'abonnement indique qu'il n'est pas encore ouvert.

## 1. Tester sur le Mac

Rien n'est encaissé dans cette partie.

1. Créer un compte sur https://dashboard.stripe.com/register, puis choisir ou créer un environnement de test (« sandbox »).
2. Ouvrir https://dashboard.stripe.com/apikeys, vérifier que l'environnement de test est bien sélectionné, et copier la **clé secrète** : elle commence par `sk_test_`. La clé publique (`pk_test_`) ne sert pas.
3. La coller dans `backend-gigs-app/.env`, un fichier ignoré par Git. Ne la mettre nulle part ailleurs.

   ```bash
   STRIPE_SECRET_KEY=sk_test_...
   ```

4. Préparer le compte. La commande crée le produit, les deux formules dans les trois devises et la page où l'on gère son abonnement. Elle peut être relancée sans risque : elle ne crée que ce qui manque.

   **Si elle a déjà été lancée avec l'ancien prix annuel de 10 €, il faut la relancer.** Tant que Stripe garde l'ancien prix, l'application refuse de vendre cette formule plutôt que de faire payer un autre montant que celui affiché.

   **À relancer aussi après le changement de nom en Showmory** : elle renomme le produit déjà créé, affiché sur la page de paiement et les factures. Le nom de l'entreprise, affiché en haut de la page de paiement, se change dans https://dashboard.stripe.com/settings/business-details.

   ```bash
   cd backend-gigs-app
   ./gradlew setupStripe
   ```

   La dernière ligne utile doit être `Stripe is ready.`

5. Lancer le backend (le redémarrer s'il tournait déjà), puis le web dans un autre terminal :

   ```bash
   docker compose up -d
   ./gradlew bootRun
   ```

   ```bash
   cd gigs-app-react-native
   npm run dev:web:local
   ```

6. Dans l'application : **Mon compte**, puis l'abonnement. Payer avec la carte `4242 4242 4242 4242`, une date future et trois chiffres au choix.

Autres cartes utiles : `4000 0025 0000 3155` demande une validation de la banque, `4000 0000 0000 9995` est refusée.

### Suivre les renouvellements en local (facultatif)

Au retour du paiement ou de la page de gestion, le backend relit l'abonnement chez Stripe : les étapes ci-dessus suffisent donc pour payer, changer de formule, résilier et se rétracter. Pour recevoir aussi ce qui arrive sans visite sur le site (renouvellement, paiement en échec, rappel avant le renouvellement annuel), il faut l'[outil en ligne de commande de Stripe](https://docs.stripe.com/cli/install) :

```bash
stripe login
stripe listen --all-snapshot --forward-to localhost:8080/stripe/webhook
```

La commande affiche un secret `whsec_...`, à mettre dans `.env` sous le nom `STRIPE_WEBHOOK_SECRET`. Redémarrer ensuite le backend.

### Voir le renouvellement automatique

Le renouvellement est fait par Stripe : à chaque fin de période, il prélève la carte, sans que l'application ait à le demander. Pour le voir sans attendre un mois :

1. Garder `stripe listen` ouvert (partie précédente), puis payer un abonnement mensuel avec la carte de test.
2. Sur https://dashboard.stripe.com/subscriptions, toujours dans l'environnement de test, ouvrir cet abonnement et cliquer sur **Run simulation**.
3. Choisir une date après la fin de la période, puis **Advance time**. Une deuxième facture payée apparaît.
4. Recharger la page de l'abonnement dans Showmory : la date du prochain paiement a avancé d'un mois.

Pour vérifier la résiliation, résilier d'abord dans Showmory puis avancer le temps de la même façon : aucune facture n'est créée et l'accès se ferme à la fin de la période. Finir la simulation supprime le client de test. [Documentation de Stripe](https://docs.stripe.com/billing/testing/test-clocks/simulate-subscriptions).

## 2. Mettre en ligne, toujours en mode test

Avec les variables du [README](../README.md).

1. Sur https://dashboard.stripe.com/webhooks, dans le même environnement de test, créer une destination :
   - événements de **ton compte** ;
   - format **Snapshot**, et non « Thin », que le backend ne lit pas ;
   - événements `customer.subscription.created`, `customer.subscription.updated`, `customer.subscription.deleted`, `customer.subscription.paused`, `customer.subscription.resumed` et `invoice.upcoming` ;
   - type **Webhook endpoint**, à l'adresse de `BACKEND_URL` suivie de `/stripe/webhook`.
2. Sur https://dashboard.stripe.com/settings/billing/automatic, régler **Upcoming renewal events** sur **45 jours**. C'est ce message qui déclenche l'email de rappel avant le renouvellement annuel. La loi demande de l'envoyer entre trois mois et un mois avant : un délai plus court ne convient pas. À régler avant la première vente, car un changement ne vaut que pour la période suivante des abonnements en cours.
3. Créer les deux secrets. Coller la valeur après `read`, puis Entrée : rien ne s'affiche. D'abord la clé secrète :

   ```bash
   read -rs VALUE
   ```

   ```bash
   printf '%s' "$VALUE" | gcloud secrets create gigs-stripe-secret-key --data-file=-
   unset VALUE
   ```

   Puis le secret `whsec_...` de la destination :

   ```bash
   read -rs VALUE
   ```

   ```bash
   printf '%s' "$VALUE" | gcloud secrets create gigs-stripe-webhook-secret --data-file=-
   unset VALUE
   ```

4. Autoriser Cloud Run à les lire, puis les relier au backend. `--update-secrets` garde les secrets déjà en place.

   ```bash
   for SECRET in gigs-stripe-secret-key gigs-stripe-webhook-secret; do
     gcloud secrets add-iam-policy-binding $SECRET \
       --member="serviceAccount:513726246973-compute@developer.gserviceaccount.com" \
       --role="roles/secretmanager.secretAccessor"
   done
   gcloud run services update springboot-backend --region=$REGION \
     --update-secrets=STRIPE_SECRET_KEY=gigs-stripe-secret-key:latest,STRIPE_WEBHOOK_SECRET=gigs-stripe-webhook-secret:latest
   ```

`WEB_URL` doit être l'adresse publique du web : Stripe y renvoie après le paiement.

## 3. Encaisser vraiment

À faire avant, avec un professionnel pour la partie juridique :

- avoir un statut qui permet de facturer, et activer le compte Stripe (identité, compte bancaire) ;
- compléter les informations légales dans `gigs-app-react-native/apps/web/src/lib/legal/identity.ts`, puis reconstruire le web. Ce qui manque est surligné « à compléter » dans les mentions légales, les conditions et la politique de confidentialité ;
- adhérer à un médiateur de la consommation et l'indiquer dans ce même fichier ;
- faire relire ces trois textes (`french.ts` et `english.ts`, même dossier), et changer leur date dans `documents.ts` ;
- vérifier que les emails partent : la confirmation de commande, de résiliation et de rétractation est obligatoire ;
- vérifier la TVA, en France et pour les clients d'autres pays : aucun calcul de taxe n'est branché.

Ensuite :

1. En mode réel, créer une clé secrète qui a le droit d'écriture sur les clients, les produits, les prix, les abonnements, les sessions Checkout, le portail client et les remboursements, et de lecture sur les factures.
2. Préparer le compte réel. Coller la clé après `read` : elle ne reste pas dans l'historique.

   ```bash
   read -rs STRIPE_SECRET_KEY && export STRIPE_SECRET_KEY
   ```

   ```bash
   ./gradlew setupStripe --args=--live
   unset STRIPE_SECRET_KEY
   ```

3. Refaire en mode réel la destination et le réglage des 45 jours de la partie 2.
4. Vider les abonnements de test de la base en ligne : le compte réel ne les connaît pas. **Définitif.**

   ```sql
   DELETE FROM subscriptions;
   ```

5. Remplacer les deux secrets (`gcloud secrets versions add`, voir le README) et redémarrer le backend.

## Règles

- Un abonnement résilié reste ouvert jusqu'à la fin de la période payée, puis plus rien n'est prélevé. Jusque-là, il peut être repris.
- La rétractation est possible pendant 14 jours, avec 4 jours de marge pour les week-ends et les jours fériés. Elle ferme l'accès tout de suite et rembourse tout. La déclaration est gardée dans Stripe, sur l'abonnement.
- La résiliation et la rétractation se font sur le site de Showmory, pas dans le portail de Stripe : la loi demande une confirmation avec des informations précises.
- Si un paiement échoue, l'accès reste ouvert pendant que Stripe réessaie.
- Supprimer son compte Showmory arrête l'abonnement tout de suite. Si Stripe ne répond pas, la suppression est refusée : elle ne doit pas laisser un paiement en cours.
- La devise est choisie au premier paiement. Pour en changer, il faut attendre la fin de l'abonnement.

## Changer un prix

Les montants et les devises sont dans `billing/Plan.java`. Après un changement, relancer `./gradlew setupStripe` et redémarrer le backend. Les nouveaux abonnés paient le nouveau prix, les anciens gardent le leur. Le même montant s'applique à toutes les devises. Les prix sont aussi écrits dans les conditions de vente (`apps/web/src/lib/legal`).
