# US3 — Observabilité AffiliateLink

La branche de cette user story est feature/US3-observabilite. Elle part de la branche locale feature/US2-actuator-metriques.

Le kit ajoute le starter OpenTelemetry de Spring Boot, l'export OTLP des trois signaux, une observation de postback, les traces des appels entre modules Spring Modulith et un dashboard provisionné en JSON.

## 1. Installation

Depuis la racine du projet, après avoir téléchargé le script dans Téléchargements, exécuter dans PowerShell 5.1.

~~~powershell
$installer = "$env:USERPROFILE\Downloads\Installer-US3.ps1"
Unblock-File -LiteralPath $installer
powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File $installer -ProjectRoot (Get-Location).Path -StartStack -CommitAndPush
~~~

Le script rejoint US2, crée US3 si nécessaire, installe les fichiers, construit le JAR et exécute les trois tests de l'observation. Il démarre la stack locale avec Docker Compose, puis crée un commit et pousse la branche US3. Une erreur arrête la suite des opérations.

Les modifications en cours dans une autre branche doivent être enregistrées avant le changement de branche. Le script signale leur présence avant toute écriture.

Pour reprendre après une erreur de téléchargement Maven ou Docker, relancer la même commande. Le script reconnaît ses fichiers déjà installés.

## 2. Démarrer l'application

Les variables de connexion à la base et les secrets préparés dans US1 doivent être présents dans le terminal. Vérifier que PostgreSQL et Docker Desktop tournent, puis lancer le nouveau JAR.

~~~powershell
$env:OTLP_HTTP_BASE_URL = 'http://localhost:4318'
$env:TRACING_SAMPLING_PROBABILITY = '1.0'
java -jar .\target\affiliatelink-0.0.1-SNAPSHOT.jar --spring.profiles.active=dev
~~~

Pour la démonstration des logs JSON, lancer le même JAR avec --spring.profiles.active=prod, en conservant les variables d'environnement du profil production.

L'URL OTLP désigne le collecteur. Pour une application démarrée directement sur Windows, le collecteur est accessible sur http://localhost:4318. Les chemins /v1/traces, /v1/logs et /v1/metrics sont ajoutés par la configuration.

Pour une application dans un conteneur, transmettre explicitement OTLP_HTTP_BASE_URL à ce conteneur. Sur Docker Desktop, utiliser http://host.docker.internal:4318 pour joindre la stack exposée sur l'hôte.

Les exports de métriques sont cumulatifs, toutes les 10 secondes. Prévoir une vingtaine de secondes après les requêtes pour que les données apparaissent dans Grafana. Une nouvelle JVM repart avec ses propres compteurs.

## 3. Démontrer un postback

Se connecter avec le compte advertiser dans Postman. Utiliser son access token en Bearer Token pour POST http://localhost:8080/api/v1/postbacks.

Un clic inconnu permet de vérifier le refus et son motif.

~~~json
{
  "clickId": "00000000-0000-4000-8000-000000000000",
  "orderId": "US3-inconnu-001",
  "type": "SALE"
}
~~~

La réponse attendue est HTTP 404. Le log métier contient event=postback, resultat=refuse et raison=CLIC_INCONNU. La réponse contient aussi un header X-Trace-Id.

Pour parcourir les modules affiliate et offer, utiliser ensuite le clickId d'un clic récent et facturable, lié à une campagne CPA active dont le budget permet la conversion. Adapter le numéro de commande à chaque nouvelle vente.

~~~json
{
  "clickId": "REMPLACER_PAR_UN_CLICKID_REEL",
  "orderId": "US3-vente-001",
  "type": "SALE",
  "saleAmount": 100
}
~~~

La première création renvoie HTTP 201. Renvoyer la même commande pour observer le doublon HTTP 200. L'observation affiliate.postback.processing englobe le service de traitement. Spring Modulith crée les spans lors du passage aux API des autres modules.

Le clickId est un attribut de forte cardinalité dans l'observation. Micrometer le transmet à la trace. Les métriques conservent les tags métier à valeurs connues définis dans US2.

## 4. Lire les traces et les logs

Ouvrir [le dashboard AffiliateLink](http://localhost:3000/d/affiliatelink-us3).

Dans Explore, sélectionner AffiliateLink Tempo, choisir la recherche par Trace ID et coller la valeur du header X-Trace-Id.

Déplier le span affiliate postback pour retrouver l'attribut clickId. Les appels intermodules figurent sous la même trace. Pour les refus antérieurs à un appel au module offer, la trace reflète les opérations effectivement exécutées.

Depuis un span, utiliser le lien vers les logs. La datasource AffiliateLink Loki est provisionnée avec une recherche sur le même trace_id. Depuis les logs, le champ trace_id permet aussi de revenir à Tempo.

Une recherche LogQL directe peut utiliser la valeur réelle de la trace.

~~~logql
{service_name="affiliatelink"} | trace_id = "REMPLACER_PAR_LE_TRACE_ID"
~~~

L'appender OpenTelemetry exporte les paires SLF4J event, resultat et raison, ainsi que les champs MDC de corrélation. Les classes ajoutées transmettent le clickId à la trace et ne journalisent aucun contenu de requête.

## 5. Comparer le dashboard et Actuator

Les quatre panneaux regroupent les éléments du planning.

1. Clics, commissions et décisions.
2. Postbacks par résultat et motif.
3. Durée moyenne et p95 des postbacks.
4. Limites de postbacks et pauses automatiques des campagnes.

Avec le token admin, consulter les métriques correspondantes après les scénarios.

~~~text
GET /actuator/metrics/affiliate.clics
GET /actuator/metrics/affiliate.postbacks
GET /actuator/metrics/affiliate.postbacks.limites
GET /actuator/metrics/affiliate.commissions
GET /actuator/metrics/affiliate.commissions.decisions
GET /actuator/metrics/affiliate.campagnes.pauses
~~~

Comparer les valeurs avec une seule application active, après un export OTLP. Dans le Timer, COUNT correspond au nombre de postbacks et TOTAL_TIME / COUNT à la moyenne. Le dashboard affiche les durées en secondes. Le p95 est calculé sur la fenêtre glissante et nécessite plusieurs exports.

Les réponses 429 sont comptées par affiliate.postbacks.limites. Elles sont interceptées avant le service de conversion. Les compteurs de commissions et de pauses proviennent de l'instrumentation US2.

Les endpoints Actuator conservent les autorisations établies dans US2. Les trois endpoints de santé sont accessibles pour les probes.

## 6. Fichiers versionnés

- src/main/java/com/affiliateLink/affiliate/config/PostbackObservationAspect.java
- src/main/java/com/affiliateLink/common/config/OpenTelemetryLoggingConfiguration.java
- src/main/java/com/affiliateLink/common/config/TraceIdHeaderFilter.java
- src/test/java/com/affiliateLink/affiliate/config/PostbackObservationAspectTest.java
- src/main/resources/logback-spring.xml
- observability/grafana/dashboards/affiliatelink.json
- observability/grafana/provisioning/dashboards.yaml
- observability/grafana/provisioning/datasources.yaml
- compose.observability.us3.yaml

Le script complète aussi les dépendances Maven, les propriétés communes et test, ainsi que .env.example. Les variables ajoutées à cet exemple sont laissées sans valeur.

Pour redémarrer la stack avec les fichiers versionnés, utiliser les deux fichiers Compose.

~~~powershell
docker compose -f compose.observability.yaml -f compose.observability.us3.yaml up -d --wait --wait-timeout 180
~~~

La [PR US3 vers develop](https://github.com/Bouchraelqartit/AffiliateLink/compare/develop...feature/US3-observabilite?expand=1) peut être ouverte après les vérifications de la démonstration.

## Références

- [OpenTelemetry avec Spring Boot 4](https://spring.io/blog/2025/11/18/opentelemetry-with-spring-boot/)
- [Configuration de l'appender OpenTelemetry](https://docs.spring.io/spring-boot/4.0/reference/actuator/loggers.html)
- [Observabilité des modules Spring Modulith](https://docs.spring.io/spring-modulith/reference/2.0/production-ready.html)
- [Provisionnement de la stack Grafana LGTM](https://github.com/grafana/docker-otel-lgtm/tree/v0.43.0)
