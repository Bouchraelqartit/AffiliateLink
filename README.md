# AffiliateLink

API REST Java 17 / Spring Boot, organisee en modules Spring Modulith : `profile`, `auth`, `offer`, `affiliate`, avec un module `common` ouvert. PostgreSQL est gere par Flyway. Les autres modules sont consultes par leurs interfaces publiques et leurs evenements.

## Demarrer sous Windows PowerShell

Pre-requis : JDK 17, Git, Docker Desktop demarre. Depuis la racine `affiliatelink` :

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\Start-Local.ps1
```

Le script demarre le service PostgreSQL de `compose.yaml`, charge les deux secrets depuis l'environnement Windows utilisateur s'ils ne sont pas deja presents dans le terminal, puis lance Spring Boot. Une cle est generee uniquement si elle n'existe pas. Les valeurs ne sont pas affichees et ne sont pas ecrites dans Git. Les tokens existants expirent normalement ; un login renvoie un nouvel accessToken.

Variables utilisees : `JWT_SECRET_BASE64` et `AFFILIATE_IP_HASH_SECRET_BASE64` (au moins 32 octets aleatoires encodes en Base64). Configuration par defaut : API `http://localhost:8080`, PostgreSQL `localhost:5433`, base `affiliatelink_db`. Les identifiants de base dans compose.yaml sont destines au developpement local.

Pour la demonstration US7, fixer la limite a cinq declarations par minute :

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\Start-Local.ps1 -PostbackLimit 5
```

## Verifier tout le projet

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\Test-All.ps1
```

Equivalent Maven : `.\mvnw.cmd clean verify`. `test` execute les classes `*Test`, dont les tests unitaires et le test historique d'inscription ; `verify` ajoute les classes `*IT`, la verification JaCoCo et le rapport `target/site/jacoco/index.html`. Les tests d'integration utilisent des bases PostgreSQL jetables via Testcontainers : ils ne vident pas la base de developpement. Des fixtures de cles publiques, exclusivement reservees aux tests, sont definies sous `src/test/resources`.

Voir [les scenarios et la demonstration](docs/affiliate/03-livraison-et-demo.md) pour la correspondance US/tests, les URLs et la validation manuelle.

## Regles principales

- US1 : un publisher ACTIVE rejoint une campagne ACTIVE une seule fois et recoit un code UUID unique.
- US2 : `GET /r/{code}` est public, enregistre un UUID de clic, hache l'IP avec HMAC-SHA256, puis redirige en 302 avec `aff_click_id`. Un seul clic facturable par IP et par lien dans une fenetre de dix minutes.
- US3 : postback reserve a l'advertiser proprietaire. Idempotence sur `(advertiserId, orderId)` avant les controles. Attribution de trente jours, modele de paiement compatible.
- US4 : commission EN_ATTENTE, calcul CPC/CPL/CPA fixe/pourcentage, budget engage sous verrou. REFUSEE est exclu du montant engage.
- US5 : seul le proprietaire decide. EN_ATTENTE devient VALIDEE ou REFUSEE avec motif ; une decision est definitive.
- US6 : tableaux de bord et historique des commissions pagines, scopes par l'identite du token. Les commissions refusees et leur motif restent consultables ; leur montant n'est pas compte parmi les gains valides.
- US7 : limite configurable par advertiser et par minute ; 429 ProblemDetail avec Retry-After avant lecture/validation du body et avant traitement metier.
- US8 : BudgetEpuise vers offer, puis CampaignStopped vers affiliate ; les participations sont desactivees, les commissions restent conservees. Une suspension est prise en compte aussi lors du controle d'activite sous verrou.

Le limiteur US7 est en memoire pour cette application a une seule instance ; ses compteurs repartent a zero au redemarrage. Une installation multi-instance demanderait un stockage partage. Les reactions aux evenements sont asynchrones et persistantes via le registre Spring Modulith. La verification de la campagne et de son advertiser bloque les nouvelles depenses pendant la propagation. Le statut terminal existant `ENDED` invalide les liens comme `PAUSED`. Une reactivation de campagne ne reactive pas automatiquement les anciennes participations.
