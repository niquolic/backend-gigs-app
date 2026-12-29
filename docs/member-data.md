# Envoyer ses données à un membre

Tout membre, abonné ou non, peut demander gratuitement une copie de ses données par email. C'est écrit dans la politique de confidentialité, et la loi (RGPD) donne **un mois** pour répondre.

Une commande lancée sur le Mac prépare cette copie. Elle lit la base sans pouvoir la modifier, et rien n'est accessible en ligne. L'email, lui, s'envoie à la main.

## 1. Vérifier qui demande

**La copie ne part que vers l'adresse confirmée du compte, dans un nouveau message.** L'expéditeur d'un email peut être imité, mais seul le membre ouvre sa propre boîte. Une fausse demande ne donne donc rien à son auteur.

| Situation | Que faire |
|---|---|
| La demande vient de l'adresse du compte | Passer à la partie 2. |
| Elle vient d'une autre adresse, ou l'outil ne trouve pas de compte | Envoyer la réponse « Adresse inconnue » de la partie 4. |
| Le membre n'a plus accès à son adresse | Il se connecte, change son adresse dans **Mon compte**, la confirme, puis écrit depuis la nouvelle. |

Ne jamais chercher un compte par son identifiant (il est public), ne pas dire à un inconnu si un compte existe, et ne pas demander de pièce d'identité : elle ne prouverait rien, car Showmory ne connaît pas l'identité de ses membres.

## 2. Préparer la copie

Il faut Java 25 et `gcloud` connecté. Depuis `backend-gigs-app`, donner l'accès à la base en ligne. L'adresse et l'utilisateur sont ceux du service `springboot-backend` (`gcloud run services describe springboot-backend --region=europe-west1`) :

```bash
export DATABASE_URL="jdbc:postgresql://<hôte Neon>/<base>?sslmode=require"
export DATABASE_USER="<utilisateur>"
```

Puis lancer la commande avec l'adresse d'où vient la demande :

```bash
DATABASE_PASSWORD="$(gcloud secrets versions access latest --secret=gigs-database-password)" \
./gradlew exportMemberData --args="membre@exemple.com"
```

Elle affiche la base lue, le nombre de concerts, le fichier créé et l'adresse à laquelle l'envoyer. Sans `DATABASE_URL`, elle lit la base locale : pratique pour essayer, mais ce ne sont pas les vraies données.

La version du code doit être celle qui est en ligne : si une table manque dans la base, la commande s'arrête sans rien créer.

## 3. Envoyer, puis effacer

1. Écrire un **nouveau** message à l'adresse affichée, avec le fichier `.zip` en pièce jointe. Ne pas utiliser « Répondre » : la réponse peut partir vers une autre adresse.
2. Si la commande signale un client Stripe, ouvrir le [tableau de bord de Stripe](https://dashboard.stripe.com/customers), chercher l'adresse du membre et joindre ses factures en PDF.
3. Après l'envoi, effacer les copies du Mac, et le message dans « Envoyés » une fois sa réception confirmée. Garder seulement la date de la demande et celle de la réponse.

   ```bash
   rm -r build/member-data
   ```

## 4. Textes à copier

**Copie prête**

> Bonjour,
>
> Voici la copie de tes données Showmory. Le fichier `concerts.csv` s'ouvre avec Excel ou Numbers, et peut être importé dans Showmory. Le fichier `showmory.json` contient tout : ton compte, tes réglages, tes concerts, les villes de ta carte, les membres que tu suis et qui te suivent, et ton abonnement si tu en as eu un.
>
> Ton mot de passe n'y est pas : nous ne pouvons pas le lire. Les membres dont le profil est privé sont comptés, sans leur nom.
>
> La politique de confidentialité (<adresse du site>/legal/privacy) explique pourquoi ces données sont gardées, combien de temps, qui les reçoit et quels sont tes droits.
>
> Si tu n'as pas fait cette demande, préviens-moi : personne d'autre que toi n'a reçu ce fichier.

**Adresse inconnue**

> Bonjour,
>
> Pour protéger les données des membres, je ne les envoie qu'à l'adresse confirmée du compte. Écris-moi depuis cette adresse. Si ton compte n'en a pas, ou si tu n'y as plus accès, connecte-toi, ajoute ou change ton adresse dans « Mon compte », clique sur le lien reçu, puis écris-moi depuis cette nouvelle adresse.

## Ce que contient la copie

| Donnée | Dans la copie |
|---|---|
| Compte : identifiant, adresses email, date d'inscription, réglages du profil | Oui |
| Langue, devise, thème | Oui |
| Concerts : date, artistes, lieu, prix, note, avis, import d'origine | Oui |
| Carte : ville de départ et villes précisées | Oui |
| Membres suivis et abonnés | Identifiant si leur profil est visible, sinon seulement la date |
| Abonnement : état, formule, montant, dates, références Stripe | Oui |
| Factures | Non, elles sont dans Stripe (partie 3) |
| Mot de passe (forme chiffrée), liens envoyés par email, sessions fermées | Non : ce sont des données de sécurité, dont les adresses sont déjà dans le compte |
| Journaux du serveur, gardés 30 jours | Non : ils contiennent des adresses IP, sans le nom du membre. Le dire s'il les demande |

`concerts.csv` s'appelle `gigs.csv`, avec des titres en anglais, si le membre utilise le site en anglais. Une tabulation invisible précède les textes qui commencent par `=`, `+`, `-` ou `@`, pour qu'Excel ne les prenne pas pour des formules. `showmory.json` garde le texte exact.

## Quand la base change

Le code est dans `privacy/MemberDataExport.java`. Chaque colonne y est nommée une par une, donc une nouvelle donnée ne sort jamais par accident. À l'inverse, `MemberDataExportTest` échoue dès qu'une table ou une colonne liée aux membres est ajoutée, pour obliger à décider si elle fait partie de la copie.
