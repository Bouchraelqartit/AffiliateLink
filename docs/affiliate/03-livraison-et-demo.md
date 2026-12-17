# Livraison du module affiliate

## Correspondance avec les fiches du brief

- US1 — `ParticipationServiceTest`, `AffiliateRulesTest`, `AffiliateWorkflowIT.eligibilityAndParticipationUniquenessAreEnforced` : profil ACTIVE, campagne ACTIVE, doublon, role et lien unique.
- US2 — `IpHasherTest`, `TrackingServiceTest`, parcours HTTP `AffiliateWorkflowIT` : UUID dans Location, IP hachee, clic repete non facturable, 404, transaction annulee si clic impossible a financer.
- US3 — `ConversionRegistrationServiceTest`, `ConversionServiceTest`, parcours HTTP : idempotence avant les controles, autre marque 403, clic inconnu 404, attribution depassee 409, modele incompatible 409 ; doublon simultane 201 + 200 avec une seule commission.
- US4 — `BudgetServiceTest` et `AffiliateWorkflowIT.twoSimultaneousSalesCannotExceedLastFiftyMad` : remplissage jusqu'a 950, deux ventes concurrentes pour les derniers 50, exactement une 201 et une 409, total 1000. CPL et CPA_PERCENT sont aussi testes ; CPC 400 + 400 sur 1000 declenche l'arret.
- US5 — `CommissionDecisionServiceTest`, `AffiliateRulesTest`, `AffiliateDtoValidationTest`, parcours HTTP : 401, 403, motif absent/vide 400, validation et refus 200, etat definitif 409, budget engage de 100 a 50 apres refus de 50.
- US6 — `PerformanceServiceTest`, parcours HTTP : agregations separees, gains par statut, pages et historique avec motif, proprietaire et role controles.
- US7 — `PostbackRateLimiterTest`, `PostbackRateLimitHttpTest` : cinq requetes, sixieme 429 avec Retry-After et ProblemDetail, autre marque autorisee, minute suivante sans attente reelle (horloge controllable), concurrence de cent tentatives pour cinq places.
- US8 — `CampaignQueryServiceTest`, `CampaignServiceTest`, parcours HTTP : budget epuise, pause manuelle, fin ENDED, activation d'une autre campagne, suspension d'advertiser ; participations desactivees et historique conserve.
- Frontieres — `ModularityTest` appelle `ApplicationModules.verify()`. Les API publiques et evenements evitent les associations JPA entre les entites de modules differents.

## Les routes pour Postman

Les routes `me` utilisent l'identite du token, jamais un profileId transmis par le client. Dans Authorization choisir Bearer Token et coller uniquement l'accessToken du role indique. Pour le login et la redirection, choisir No Auth.

1. Publisher : POST `/api/v1/campaigns/{campaignId}/participations`, Body none, 201.
2. Visiteur : GET `/r/{code}`, Body none, 302. Desactiver les redirections automatiques pour voir Location ; utiliser le code UUID du lien, pas un ID numerique.
3. Advertiser : POST `/api/v1/postbacks` avec un JSON `clickId`, `orderId`, `type` (`SALE` ou `SIGNUP`). Ajouter `saleAmount` pour CPA_PERCENT. Nouvelle declaration 201, renvoi du meme numero 200.
4. Advertiser proprietaire : PATCH `/api/v1/commissions/{id}/validate`, **Body none**, 200 avec VALIDEE.
5. Advertiser proprietaire : PATCH `/api/v1/commissions/{id}/reject`, JSON `{"reason":"commande annulee"}`, 200 avec REFUSEE. Reutiliser une commission deja decidee donne 409.
6. Publisher : GET `/api/v1/publishers/me/performances?page=0&size=10`.
7. Publisher : GET `/api/v1/publishers/me/commissions?page=0&size=10&status=REFUSEE`. Le filtre status est facultatif.
8. Advertiser : GET `/api/v1/advertisers/me/performances?page=0&size=10`.
9. Advertiser proprietaire : GET `/api/v1/advertisers/me/campaigns/{campaignId}/performances`.
10. Advertiser proprietaire : GET `/api/v1/advertisers/me/campaigns/{campaignId}/commissions?page=0&size=10` ; filtre status facultatif.

Une page accepte size entre 1 et 100. Le tri est stable par id croissant. Une reponse 401 au lieu du code attendu demande un nouveau login avec le bon compte. Un autre advertiser sur une campagne ne lui appartenant pas obtient 403. Un Publisher sur une route Advertiser obtient 403.

## Parcours de demonstration

Le test `AffiliateWorkflowIT.completeSaleRefusalAndPaginatedDashboardsMatchTheBrief` execute le parcours sans operation manuelle en base : comptes uniques de demonstration, activation avec un admin de test, offre et campagne CPA a 1000/50, participation, trois clics dont un non facturable, deux ventes, renvoi idempotent, validation et refus. Le dashboard affiche 3 clics, 2 conversions, 50 valides et 50 refuses ; le budget engage vaut 50 et le restant 950. L'historique filtre affiche le motif.

Les autres tests de cette classe executent aussi le budget simultane et la chaine d'evenements. Toutes ces donnees appartiennent a la base jetable de test. Le lancement manuel de l'application utilise la base locale existante et ses comptes existants : il ne la repeuple pas et ne la remet pas a zero.

## Commande unique de verification

Depuis la racine du projet et avec Docker Desktop demarre :

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\Test-All.ps1
```

Une livraison n'est validee que si cette commande termine sans erreur. Les rapports sont dans `target/surefire-reports`, `target/failsafe-reports` et `target/site/jacoco`. La couverture minimale du projet reste fixee a 60 pour cent ; aucun test n'est desactive pour passer ce controle.

## Etapes de sequence importantes dans le code

- Participation : `CurrentUserApi` -> `ProfileApi` -> verrou de campagne dans `CampaignApi` -> unicite et sauvegarde dans `ParticipationRepository`.
- Clic : code vers campaignId (projection scalaire) -> verrou de campagne et controle d'activite -> verrou de participation -> deduplication par hash et fenetre de dix minutes -> Click -> commission CPC et evenement -> URI de redirection.
- Postback : intercepteur US7 -> validation du body -> identite Advertiser -> idempotence -> clic -> proprietaire -> trente jours -> modele -> reservation sous verrou -> Conversion et Commission dans la meme transaction -> eventuel BudgetEpuise.
- Decision : proprietaire via l'API publique -> verrou de campagne -> verrou de commission -> transition terminale -> flush. Les termes historiques restent lisibles meme sur une campagne arretee.
- Synchronisation : `BudgetExhaustedListener` met la campagne en pause et publie `CampaignStopped` ; `CampaignStoppedListener` desactive les participations. Les deux listeners sont `@ApplicationModuleListener` et n'importent aucune classe interne d'un autre module.
