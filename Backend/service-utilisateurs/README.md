# User Service – `service-utilisateurs`

**Responsable : Manar Fares** · Spring Boot 3.5 · Java 17 · MySQL · Eureka · OpenFeign · RabbitMQ · Keycloak · Actuator · Prometheus/Grafana

Gère les comptes, les rôles (ADMIN, MANAGER, TECHNICIAN, CONSUMER), le profil technicien (spécialité, zone, disponibilité, congés) et les tentatives de connexion.

| Élément | Valeur |
|---|---|
| Nom Eureka | `service-utilisateurs` |
| Port | **8082** |
| Base | MySQL `utilisateurs_db` (Flyway V1 + V2) |
| Accès | uniquement via la Gateway avec un jeton Keycloak (rôle **ADMIN** pour `/api/users/**`), sauf `/actuator/**` |
| Sécurité | Resource server JWT (JWKS Keycloak + claim `iss`), rôles `realm_access.roles` → `ROLE_*`, appels internes avec `X-Gateway-Secret`, jeton propagé dans Feign et RabbitMQ |
| Image Docker | [`manarfares/service-utilisateurs`](https://hub.docker.com/r/manarfares/service-utilisateurs) (publique) |
| Swagger | `http://localhost:8080/swagger-ui.html` → **User Service** (descriptions, exemples, codes 2xx/4xx/5xx, jeton bearer) |
| Codes HTTP | 200 lecture/modification · **201** création · **204** suppression · 400 validation · 401 jeton · 403 rôle · 404 introuvable · 409 conflit métier · 423 compte verrouillé · 503 service appelé indisponible |

---

## 1. Entités et associations

```
Role 1 ──── * User 1 ──── 0..1 TechnicianProfile
                 1 ──── * LoginAttempt
ProcessedEvent (idempotence des messages RabbitMQ reçus)
```

CRUD : `/api/users` et `/api/roles` (GET, POST, PUT, DELETE).

---

## 2. Fonctions synchrones (OpenFeign + Eureka)

Les appels passent par Eureka (`lb://`) et ajoutent le header `X-Gateway-Secret` (`FeignConfig`), sinon les autres services répondent 403.

| # | Endpoint | Services appelés | Logique métier |
|---|---|---|---|
| S1 | `GET /api/users/{id}/workload` | Maintenance | Charge du technicien : interventions actives pondérées par priorité (CRITICAL = 5, HIGH = 3, MEDIUM = 2, LOW = 1), retards, niveau FREE / NORMAL / HIGH / OVERLOADED, cohérence avec la disponibilité déclarée, recommandation |
| S2 | `PATCH /api/users/{id}/deactivate-safely` | Maintenance | Refuse (409) de désactiver un technicien qui a une intervention **IN_PROGRESS**. Sinon désactive et annonce le nombre d'interventions planifiées qui vont être réaffectées (événements A1 + A2). Si Maintenance est indisponible : 503, car on ne désactive pas sans vérifier |
| S3 | `GET /api/users/technicians/recommendation?buildingId=1&speciality=Plomberie` | Building (GraphQL) + Leak Detection + Maintenance | Classe les techniciens pour un bâtiment : zone = ville du bâtiment, disponibilité, charge actuelle, spécialité, plombier si fuite HIGH/CRITICAL, connaît déjà le bâtiment. Donne aussi l'urgence (IMMEDIATE, WITHIN_24H…). Fonctionne en mode dégradé si Leak ou Maintenance est arrêté |
| S4 | `GET /api/users/{id}/performance-report` | Maintenance + Leak Detection + Building (GraphQL) | Interventions terminées, temps moyen de résolution, coût de main-d'œuvre, **m³ d'eau économisés** (par jour et par an), fuites critiques réparées, bâtiments servis, badge |

---

## 3. Fonctions asynchrones (RabbitMQ, exchange topic `aquasentinel.events`)

| # | Sens | Clé | Déclencheur | Effet |
|---|---|---|---|---|
| A1 | Publie | `user.deactivated` | Désactivation d'un compte | **Building** remet les bâtiments du gestionnaire à `TO_ASSIGN` (`UserDeactivatedListener`) |
| A2 | Publie | `user.technician.unavailable` | Congé déclaré (`POST /api/users/{id}/technician-profile/leave`), disponibilité → UNAVAILABLE, technicien désactivé, compte verrouillé après 5 échecs | **Maintenance** réaffecte les interventions prévues sur la période (`TechnicianUnavailableListener`) ; raison LEAVE / DEACTIVATED / SUSPENDED |
| A3 | Consomme | `intervention.ready`, `intervention.reassigned`, `intervention.completed` | Événements de Maintenance | La disponibilité suit le terrain : BUSY quand l'intervention démarre ou est réaffectée ; à la fin, +1 intervention terminée et retour à AVAILABLE s'il n'a plus de travail (lecture des affectations par Feign) |

- Publication **après le commit** (`@TransactionalEventListener`) : pas de message si la transaction échoue.
- A3 : file `utilisateurs.intervention-events`, 3 tentatives puis DLQ `utilisateurs.intervention-events.dlq`, idempotence par `eventId` (table `processed_event`).
- File `utilisateurs.audit` : copie de tous les `user.*` pour la démo dans l'interface RabbitMQ.

---

## 4. Observabilité (Actuator)

Accessible directement sur le port du service (non bloqué par le filtre Gateway) :

| Endpoint | Contenu |
|---|---|
| `/actuator/health` | État global + base MySQL, RabbitMQ, disque, Eureka |
| `/actuator/info` | Application, build, Java, OS + statistiques utilisateurs par rôle (`UserInfoContributor`) |
| `/actuator/metrics` (ex. `/actuator/metrics/http.server.requests`) | Métriques JVM et HTTP |
| `/actuator/env`, `/actuator/configprops` | Configuration (valeurs sensibles masquées) |
| `/actuator/beans`, `/actuator/mappings`, `/actuator/conditions` | Beans, routes, auto-configuration |
| `/actuator/loggers`, `/actuator/threaddump`, `/actuator/scheduledtasks` | Logs, threads, tâches |

---

## 5. Lancement

### Sans Docker (MySQL XAMPP sur 3307, RabbitMQ sur 5672)

```bash
cd Backend/service-utilisateurs
./mvnw spring-boot:run
```

Profil sans MySQL (H2 en mémoire) : `./mvnw spring-boot:run -Dspring-boot.run.profiles=local`

### Avec Docker

```bash
cd Backend/service-utilisateurs
cp .env.example .env
docker compose up -d --build        # user-db + rabbitmq, puis le service quand ils sont healthy
docker push manarfares/service-utilisateurs:1.0
```

- Base : volume `user_db_data`, RabbitMQ : `user_rabbitmq_data` (interface http://localhost:15674), logs : `user_service_logs`.
- Réseau `aquasentinel-net`. Eureka et la Gateway restent sur la machine (`host.docker.internal`).

Bloc à reprendre dans le docker-compose global (Eureka et RabbitMQ dans le même réseau) :

```yaml
  service-utilisateurs:
    image: manarfares/service-utilisateurs:1.0
    environment:
      DB_URL: jdbc:mysql://user-db:3306/utilisateurs_db?createDatabaseIfNotExist=true&allowPublicKeyRetrieval=true&useSSL=false
      DB_PASSWORD: ${MYSQL_ROOT_PASSWORD}
      RABBITMQ_HOST: rabbitmq
      EUREKA_DEFAULT_ZONE: http://eureka1:8761/eureka/,http://eureka2:8762/eureka/
      GATEWAY_SECRET: ${GATEWAY_SECRET}
    depends_on:
      user-db: { condition: service_healthy }
      rabbitmq: { condition: service_healthy }
      eureka1: { condition: service_started }
    networks: [aquasentinel-net]
```

### Variables d'environnement

`SERVER_PORT`, `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `RABBITMQ_HOST/PORT/USERNAME/PASSWORD`, `EUREKA_DEFAULT_ZONE`, `GATEWAY_SECRET`, `RABBIT_LISTENERS_ENABLED`.

---

## 6. Scénarios de test (via la Gateway, avec un jeton ADMIN)

Fichier prêt à l'emploi : [`test-user.http`](test-user.http) (client HTTP d'IntelliJ).

```http
POST /api/users            {"firstName":"Sami","lastName":"Trabelsi","email":"sami@aqua.tn","password":"motdepasse1","role":"TECHNICIAN","speciality":"Plomberie","serviceZone":"Tunis"}
GET  /api/users/1/workload
GET  /api/users/technicians/recommendation?buildingId=1
GET  /api/users/1/performance-report
POST /api/users/1/technician-profile/leave   {"from":"2026-12-24","until":"2026-12-31"}
PATCH /api/users/1/deactivate-safely
```

1. **S2** : affecter le technicien à une intervention puis la passer IN_PROGRESS → `deactivate-safely` répond **409**.
2. **A2** : déclarer un congé → message visible dans `utilisateurs.audit` et dans les logs de Maintenance (réaffectation).
3. **A3** : terminer une intervention (`POST /api/maintenance-requests/{id}/complete`) → le technicien repasse AVAILABLE et `completedInterventions` augmente.
4. **Mode dégradé** : arrêter Leak Detection → S3 répond quand même avec `degradedServices: ["service-detection-fuites"]`.

## 7. Tests

```bash
./mvnw test
```

| Classe | Vérifie |
|---|---|
| `UserServiceUnitTest` | BCrypt, verrouillage au 5e échec |
| `UserControllerIntegrationTest` | CRUD complet (201, 200, 204) et erreurs 400 / 404 / 409 |
| `SecurityIntegrationTest` | 401 sans jeton ou jeton invalide, accès avec jeton valide ou secret interne |
| `InterServiceLogicTest` | Charge pondérée, désactivation sécurisée, idempotence A3 |
| `OpenApiDocumentationTest` | Swagger : codes de retour et schéma bearer présents |
| `UserMetricsTest` | Métriques Prometheus (jauges et compteurs) |

## 8. Monitoring (Prometheus + Grafana)

Valeur ajoutée : le service expose **`/actuator/prometheus`** (Micrometer). Prometheus le lit toutes les 10 s et Grafana affiche un tableau de bord provisionné automatiquement.

```bash
cd Backend
docker compose -f docker-compose.yml -f docker-compose.s9.yml -f docker-compose.monitoring.yml up -d
```

| Outil | Adresse | Vérification |
|---|---|---|
| Métriques brutes | http://localhost:8082/actuator/prometheus | lignes `aquasentinel_*` |
| Prometheus | http://localhost:9090 | **Status → Targets** : `service-utilisateurs` UP |
| Grafana | http://localhost:3000 (admin / admin) | tableau **AquaSentinel — User Service** |

**Métriques métier** (`monitoring/UserMetrics.java`)

| Métrique | Type | Sens |
|---|---|---|
| `aquasentinel_users{status}` | jauge | comptes ACTIVE / INACTIVE / LOCKED |
| `aquasentinel_technicians{availability}` | jauge | techniciens AVAILABLE / BUSY / UNAVAILABLE |
| `aquasentinel_users_registered_total{role}` | compteur | comptes créés par rôle |
| `aquasentinel_login_attempts_total{result}` | compteur | connexions réussies / échouées (attaque par mot de passe) |
| `aquasentinel_events_published_total{routing_key}` | compteur | événements RabbitMQ envoyés (A1, A2) |
| `aquasentinel_events_consumed_total{routing_key}` | compteur | événements RabbitMQ reçus (A3) |

Le tableau de bord montre aussi les requêtes par route, les codes HTTP, le temps de réponse p95, les taux d'erreurs 4xx/5xx, la mémoire et le CPU de la JVM.

Fichiers : `monitoring/prometheus.yml`, `monitoring/grafana/provisioning/` (source de données + chargement du tableau), `monitoring/grafana/dashboards/user-service.json`, `../docker-compose.monitoring.yml`.

Le service lancé depuis IntelliJ est aussi surveillé (cible `host.docker.internal:8082`).
