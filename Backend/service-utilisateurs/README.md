# User Service – `service-utilisateurs`

**Responsable : Manar Fares** · Spring Boot 3.5 · Java 17 · MySQL · Eureka · OpenFeign · RabbitMQ · Actuator

Gère les comptes, les rôles (ADMIN, MANAGER, TECHNICIAN, CONSUMER), le profil technicien (spécialité, zone, disponibilité, congés) et les tentatives de connexion.

| Élément | Valeur |
|---|---|
| Nom Eureka | `service-utilisateurs` |
| Port | **8082** |
| Base | MySQL `utilisateurs_db` (Flyway V1 + V2) |
| Accès | uniquement via la Gateway (`X-Gateway-Secret`), sauf `/actuator/**` |
| Swagger | `http://localhost:8080/swagger-ui.html` (Swagger unifié de la Gateway) |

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

## 6. Scénarios de test (Postman, via la Gateway :8080)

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

`UserServiceUnitTest` (BCrypt, verrouillage au 5e échec), `UserControllerIntegrationTest` (CRUD MockMvc sur H2), `InterServiceLogicTest` (charge, désactivation sécurisée, idempotence A3).
