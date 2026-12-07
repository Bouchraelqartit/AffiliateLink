# Conception - Participation

## Role

Une participation represente un publisher qui rejoint une campagne.
Elle possede un code unique permettant de construire son lien d'affiliation.

## Champs

| Champ | Type Java | Description |
|---|---|---|
| id | Long | Identifiant technique genere |
| publisherId | Long | Identifiant du profil publisher authentifie |
| campaignId | Long | Identifiant de la campagne |
| code | String | Code unique du lien d'affiliation |
| active | boolean | Indique si la participation est active |
| createdAt | Instant | Date de creation en UTC |

## Relations

- Un publisher peut avoir plusieurs participations.
- Une campagne peut avoir plusieurs participations.
- Les references vers profile et offer sont conservees par ID.
- Les autres modules sont consultes par leurs interfaces publiques.

## Regles metier - US1

1. Seul un publisher actif peut rejoindre une campagne active.
2. Un publisher ne peut rejoindre une meme campagne qu'une seule fois.
3. Le couple publisherId/campaignId doit etre unique en base.
4. Le code du lien doit etre unique en base.
5. Le publisherId provient de l'authentification.
6. Une participation creee avec succes recoit un lien /r/{code}.

## Resultats attendus

- Participation creee : 201.
- Utilisateur avec un autre role : 403.
- Publisher inactif, campagne inactive ou participation existante : 409.