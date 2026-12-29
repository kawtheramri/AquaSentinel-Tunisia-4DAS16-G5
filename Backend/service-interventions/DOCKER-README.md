# Dockerisation de service-interventions

Ce document décrit la procédure complète pour construire et exécuter le microservice `service-interventions` (port 8085) dans un conteneur Docker, de manière autonome, sans modifier les autres microservices.

---


Le microservice dépend des services externes suivants, déjà en place dans votre environnement :

| Service | Conteneur | Réseau Docker | Port interne | Port publié (Windows) |
| MySQL | `aquasentinel-mysql` | `backend_default` | 3306 | 3307 |
| RabbitMQ | `rabbitmq` | `bridge` (défaut) | 5672 | 5672 |
| Eureka Server | sur Windows (hors Docker) | — | 8761 | 8761 |

> **Important** : depuis un conteneur Docker, n'utilisez jamais `localhost` pour joindre un autre conteneur ou un service sur l'hôte Windows. Utilisez :
> - `aquasentinel-mysql:3306` pour MySQL (si le conteneur rejoint le réseau `backend_default`)
> - `host.docker.internal:5672` pour RabbitMQ
> - `host.docker.internal:8761` pour Eureka

---

## 2. Construction de l'image Docker

### Depuis le dossier `Backend/service-interventions/`

```powershell
cd "C:\Users\bhiri\Desktop\projet VF\AquaSentinel-Tunisia-4DAS16-G5\Backend\service-interventions"
docker build -t service-interventions:latest .
```

Le Dockerfile est multi-étapes :
1. **builder** : `eclipse-temurin:17-jdk`, compilation avec `./mvnw clean package -DskipTests`
2. **runtime** : `eclipse-temurin:17-jre`, copie du JAR, port 8085 exposé, `ENTRYPOINT ["java","-jar","app.jar"]`

---

## 3. Variables d'environnement

Toutes les variables sont externalisées dans `application.properties` avec des valeurs par défaut pour le travail local.

| Variable | Valeur par défaut (local) | Valeur recommandée pour Docker | Description |
| `DB_URL` | `jdbc:mysql://localhost:3307/maintenance_db?createDatabaseIfNotExist=true` | `jdbc:mysql://aquasentinel-mysql:3306/maintenance_db?createDatabaseIfNotExist=true` | URL JDBC MySQL |
| `DB_USERNAME` | `root` | `root` | Utilisateur MySQL |
| `DB_PASSWORD` | *(vide)* | *(à définir selon votre MySQL)* | Mot de passe MySQL |
| `RABBITMQ_HOST` | `localhost` | `host.docker.internal` | Hôte RabbitMQ |
| `RABBITMQ_PORT` | `5672` | `5672` | Port RabbitMQ |
| `RABBITMQ_USERNAME` | `guest` | `guest` | Utilisateur RabbitMQ |
| `RABBITMQ_PASSWORD` | `guest` | `guest` | Mot de passe RabbitMQ |
| `EUREKA_URL` | `http://localhost:8761/eureka` | `http://host.docker.internal:8761/eureka` | URL du serveur Eureka |
| `RABBITMQ_MAX_ATTEMPTS` | `4` | `4` | Nombre max de tentatives RabbitMQ |
| `RABBITMQ_RETRY_INITIAL_INTERVAL` | `1000` | `1000` | Délai initial entre tentatives (ms) |
| `INTERVENTIONS_RECURRENCE_WINDOW_DAYS` | `30` | `30` | Fenêtre de récurrence (jours) |

---

## 4. Lancement du conteneur

### Option A : `docker run` simple (MySQL via `host.docker.internal`, port publié 3307)

```powershell
docker run -d `
  --name service-interventions `
  -p 8085:8085 `
  -e DB_URL="jdbc:mysql://host.docker.internal:3307/maintenance_db?createDatabaseIfNotExist=true" `
  -e DB_USERNAME="root" `
  -e DB_PASSWORD="" `
  -e RABBITMQ_HOST="host.docker.internal" `
  -e RABBITMQ_PORT="5672" `
  -e RABBITMQ_USERNAME="guest" `
  -e RABBITMQ_PASSWORD="guest" `
  -e EUREKA_URL="http://host.docker.internal:8761/eureka" `
  service-interventions:latest
```

### Option B : sur le réseau `backend_default` (MySQL par nom de conteneur `aquasentinel-mysql:3306`)

```powershell
docker run -d `
  --name service-interventions `
  --network backend_default `
  -p 8085:8085 `
  -e DB_URL="jdbc:mysql://aquasentinel-mysql:3306/maintenance_db?createDatabaseIfNotExist=true" `
  -e DB_USERNAME="root" `
  -e DB_PASSWORD="" `
  -e RABBITMQ_HOST="host.docker.internal" `
  -e RABBITMQ_PORT="5672" `
  -e RABBITMQ_USERNAME="guest" `
  -e RABBITMQ_PASSWORD="guest" `
  -e EUREKA_URL="http://host.docker.internal:8761/eureka" `
  service-interventions:latest
```

> Note : RabbitMQ n'est pas sur le réseau `backend_default`, donc `host.docker.internal` est nécessaire pour RabbitMQ même en mode `--network backend_default`.

### Vérification du démarrage

```powershell
docker logs -f service-interventions
docker ps --filter name=service-interventions
```

---

## 5. Connexions externes

### MySQL
- En local (hors Docker) : `localhost:3307` (port publié sur Windows)
- Dans Docker sur `backend_default` : `aquasentinel-mysql:3306`
- Dans Docker hors réseau `backend_default` : `host.docker.internal:3307`

### RabbitMQ
- En local : `localhost:5672`
- Dans Docker : `host.docker.internal:5672`
- Console de management : `http://localhost:15672` (guest / guest)

### Eureka
- En local : `http://localhost:8761/eureka`
- Dans Docker : `http://host.docker.internal:8761/eureka`
- Le microservice s'enregistre automatiquement (`register-with-eureka=true`) et récupère le registre (`fetch-registry=true`). Il continue de tenter l'enregistrement même si Eureka est temporairement indisponible.

### Autres microservices (via Eureka LoadBalancer)
Les 4 clients REST utilisent le `RestClient.Builder` `@LoadBalanced` avec des URLs `http://<nom-du-service>` :
- `http://service-batiments` (GraphQL)
- `http://service-detection-fuites`
- `http://service-pieces-rechange`
- `http://service-utilisateurs`

La résolution des noms se fait via Eureka (Spring Cloud LoadBalancer). Aucun `lb://` n'est utilisé.

---

## 6. Tests

### 6.1 Compilation Maven et génération du JAR

Depuis `Backend/service-interventions/` :

```powershell
# Avec le Maven Wrapper (recommandé)
./mvnw clean package -DskipTests

# Ou avec Maven local
mvn clean package -DskipTests
```

Résultat attendu : `target/service-interventions-0.0.1-SNAPSHOT.jar`

### 6.2 Construction de l'image Docker

```powershell
docker build -t service-interventions:latest .
```

### 6.3 Lancement du conteneur

Voir section 4 ci-dessus.

### 6.4 Connexion à MySQL

```powershell
# Depuis l'hôte Windows (port publié 3307)
mysql -u root -p -h 127.0.0.1 -P 3307 maintenance_db
```


### 6.5 Connexion à RabbitMQ

Console management : `http://localhost:15672` (guest / guest)

Files créées par le microservice (durables, avec DLQ) :
- `interventions.leak-alert-confirmed` (routing key : `leak.alert.confirmed`)
- `interventions.part-restocked` (routing key : `part.restocked`)
- `interventions.technician-unavailable` (routing key : `user.technician.unavailable`)

Chaque file possède une DLQ associée (`*.dlq`).

Événements publiés par le microservice (routing keys sortantes) :
- `intervention.completed`
- `intervention.ready`
- `intervention.reassigned`

### 6.6 Enregistrement Eureka

Si le serveur Eureka tourne sur Windows (port 8761) :

```powershell
start http://localhost:8761
```

Le microservice apparaît sous le nom `service-interventions` avec l'instance `service-interventions:8085`.

### 6.7 Vérification des endpoints REST

Via la passerelle API Gateway (port 8080) ou directement sur le microservice (port 8085) :

| Endpoint | Méthode | Description |
| `/api/maintenance-requests` | GET | Liste des demandes |
| `/api/maintenance-requests/{id}` | GET | Détail d'une demande |
| `/api/maintenance-requests` | POST | Créer une demande |
| `/api/maintenance-requests/{id}/assign` | POST | Affecter un technicien |
| `/api/maintenance-requests/{id}/reserve-parts` | POST | Réserver des pièces |
| `/api/maintenance-requests/{id}/complete` | POST | Clôturer une intervention |
| `/api/maintenance-requests/from-alert/{leakId}` | POST | Créer depuis une alerte |
| `/api/maintenance-requests/{id}/estimate` | POST | Devis d'intervention |

Exemple curl (direct sur le microservice, port 8085) :

```powershell
curl http://localhost:8085/api/maintenance-requests
```

### 6.8 Vérification de la consommation des 3 événements RabbitMQ

Publiez un message dans la console RabbitMQ (`http://localhost:15672`, Exchanges > `aquasentinel.events` > Publish message) :

**LeakAlertConfirmed** (routing key : `leak.alert.confirmed`) :
```json
{
  "eventId": "11111111-1111-1111-1111-111111111111",
  "leakDetectionId": "6b206f2ba6814c13a48099e4",
  "buildingId": 1,
  "severity": "HIGH",
  "estimatedLossM3Day": 10.5
}
```

**PartRestocked** (routing key : `part.restocked`) :
```json
{
  "eventId": "22222222-2222-2222-2222-222222222222",
  "partReference": "PIPE-20",
  "availableQuantity": 50
}
```

**TechnicianUnavailable** (routing key : `user.technician.unavailable`) :
```json
{
  "eventId": "33333333-3333-3333-3333-333333333333",
  "technicianId": 1,
  "reason": "LEAVE",
  "unavailableFrom": "2026-12-15",
  "unavailableUntil": "2026-12-20"
}
```

Propriétés de la console : `content_type=application/json`, `content_encoding=UTF-8`.

Vérification : consultez les logs du conteneur (`docker logs service-interventions`) et la file `test-events` liée à l'exchange avec clé `intervention.#`.

---

## 7. Commandes utiles

```powershell
# Arrêter et supprimer le conteneur
docker stop service-interventions
docker rm service-interventions

# Voir les logs en temps réel
docker logs -f service-interventions

# Voir les variables d'environnement du conteneur
docker inspect service-interventions --format='{{json .Config.Env}}'

# Accéder au shell du conteneur (pour débogage)
docker exec -it service-interventions sh

# Reconstruire l'image après modification
docker build -t service-interventions:latest --no-cache .

# Lister les images
docker images --filter reference=service-interventions
```

---

## 8. Remarques importantes

- **Aucune donnée MySQL n'est supprimée** par ce Dockerfile. Le microservice se connecte à votre MySQL existant (`aquasentinel-mysql`) et utilise `spring.jpa.hibernate.ddl-auto=update` (création/mise à jour des tables si nécessaire, pas de suppression).
- **Aucun Docker Compose global** n'est créé. Le conteneur `service-interventions` est lancé de manière autonome.
- **Le mot de passe MySQL par défaut est vide** (valeur locale conservée). En Docker, utilisez `DB_PASSWORD` pour définir un mot de passe si nécessaire.
- **RabbitMQ n'est pas sur le réseau `backend_default`** : utilisez `host.docker.internal:5672` depuis le conteneur.
- **Pas de publication sur Docker Hub** sans autorisation explicite.
- ## Monitoring (Prometheus + Grafana)

- Prometheus : http://localhost:9090 (page Status > Targets : les 3 réplicas doivent être UP)
- Grafana : http://localhost:3000 (identifiants dans .env, par défaut admin / admin), tableau de bord « interventions »
- Métriques : /actuator/prometheus sur chaque réplica ; métriques métier interventions_created_total, interventions_completed_total et interventions_by_status.
- Générer du trafic : utiliser le front ou la Gateway (les réplicas n'ont pas de port hôte).
- Démonstration de tolérance aux pannes : `docker stop <conteneur d'un réplica>`, observer le tableau de bord, puis `docker start <conteneur>`.
