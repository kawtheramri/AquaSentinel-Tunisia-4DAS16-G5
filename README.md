<div align="center">

# AquaSentinel Tunisia

**Suivi de la consommation d'eau et détection des fuites dans les bâtiments**

[![CI/CD](https://github.com/kawtheramri/AquaSentinel-Tunisia-4DAS16-G5/actions/workflows/ci-cd.yml/badge.svg?branch=main)](https://github.com/kawtheramri/AquaSentinel-Tunisia-4DAS16-G5/actions/workflows/ci-cd.yml)

![Classe](https://img.shields.io/badge/Classe-4DAS16-0B3C5D?style=flat-square)
![Groupe](https://img.shields.io/badge/Groupe-G5-1C9AA8?style=flat-square)
![Module](https://img.shields.io/badge/Module-AWD-7C3AED?style=flat-square)
![Année](https://img.shields.io/badge/ESPRIT-2026--2027-E11D48?style=flat-square)

![Java](https://img.shields.io/badge/Java-17-ED8B00?style=flat-square&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.5-6DB33F?style=flat-square&logo=springboot&logoColor=white)
![Spring Cloud](https://img.shields.io/badge/Spring_Cloud-2025.0-6DB33F?style=flat-square&logo=spring&logoColor=white)
![GraphQL](https://img.shields.io/badge/GraphQL-E10098?style=flat-square&logo=graphql&logoColor=white)
![MySQL](https://img.shields.io/badge/MySQL-4479A1?style=flat-square&logo=mysql&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-4169E1?style=flat-square&logo=postgresql&logoColor=white)
![MongoDB](https://img.shields.io/badge/MongoDB-47A248?style=flat-square&logo=mongodb&logoColor=white)

Encadrant : **Mr Ghassen Hamouda**

</div>

---

## Sommaire

1. [Contexte](#1-contexte)
2. [Équipe](#2-équipe)
3. [Architecture](#3-architecture)
4. [Microservices](#4-microservices)
5. [Service Discovery – Eureka](#5-service-discovery--eureka)
6. [API Gateway](#6-api-gateway)
7. [Communication entre les services](#7-communication-entre-les-services)
8. [Sécurité – Keycloak](#8-sécurité--keycloak)
9. [Lancement du projet](#9-lancement-du-projet)
10. [Tests des API](#10-tests-des-api)
11. [CI/CD – GitHub Actions](#11-cicd--github-actions)
12. [Structure du dépôt](#12-structure-du-dépôt)
13. [Organisation du travail](#13-organisation-du-travail)
14. [Observabilité et déploiement Docker](#14-observabilité-et-déploiement-docker)
15. [Avancement](#15-avancement)
16. [Écarts par rapport à la Validation 1](#16-écarts-par-rapport-à-la-validation-1)

---

## 1. Contexte

La Tunisie fait face à un stress hydrique croissant. Dans les immeubles, les hôtels et les établissements publics, une fuite d'eau reste souvent invisible jusqu'à la réception de la facture.

**AquaSentinel Tunisia** couvre tout le cycle de traitement d'une fuite :

```
Relevé de consommation  →  Détection de la fuite  →  Intervention (technicien + pièces)  →  Facture et économies
```

Pour la démonstration, les relevés de consommation sont produits par un simulateur.

**Acteurs**

| Acteur | Rôle |
|---|---|
| Consommateur | Consulte la consommation et les factures de son bâtiment |
| Gestionnaire | Gère ses bâtiments, vérifie les fuites, suit les interventions et les factures |
| Technicien | Réalise les interventions et utilise les pièces réservées |
| Administrateur | Gère les comptes, les rôles, le stock de pièces et les tarifs |
| Simulateur | Envoie automatiquement des relevés de consommation |

---

## 2. Équipe

| Membre | Microservice |
|---|---|
| Manar Fares | User Service |
| Yasmine Maatougui | Water Consumption Service |
| Kawther Amri | Leak Detection Service |
| Loussaif Amine Bhiri | Maintenance Service |
| Balkiss Youssfi | Spare Parts Service |
| Khairi Charrad | Billing Service |
| **Toute l'équipe** | **Building Service** (service commun) |

---

## 3. Architecture

<div align="center">
  <img src="Documentation/Diagrams/architecture.png" alt="Architecture globale" width="850"/>
</div>

**Principes retenus**

- **Une base de données par microservice** : aucune clé étrangère entre services ; les liens passent par des identifiants logiques (`buildingId`, `userId`…).
- **Découverte de services** avec Eureka : chaque service s'enregistre sous son nom, pas sous une adresse fixe.
- **Haute disponibilité** : deux serveurs Eureka répliqués et deux instances pour cinq des sept microservices.
- **Point d'entrée unique** : tous les appels passent par l'API Gateway, qui route vers les services via Eureka.
- **Polyglot persistence** : MySQL, PostgreSQL et MongoDB selon le besoin de chaque service.

- **Communication** : appels HTTP synchrones (Feign, RestClient, WebClient) et événements asynchrones avec RabbitMQ.
- **Sécurité** : authentification Keycloak (JWT) et contrôle des rôles.

**Évolution prévue** : Config Server (le dossier `Backend/serveur-config` est réservé, mais vide pour le moment).

---

## 4. Microservices

| Microservice | Responsabilité | Technologie | Base | Instances | Port(s) |
|---|---|---|---|:--:|:--:|
| **Building Service** (commun) | Bâtiments, compteurs, gestionnaires, consommation de référence | Spring Boot + **GraphQL** | MySQL | 2 | 8081, 8091 |
| **API Gateway** | Point d'entrée unique, routage, Swagger unifié, load balancing, Circuit Breaker | Spring Cloud Gateway | – | 1 | **8090** (8080 dans le conteneur) |
| User Service | Comptes, rôles, disponibilité des techniciens | Spring Boot REST | MySQL | 1 | 8082 |
| Water Consumption Service | Relevés, corrections, synthèses de consommation | Spring Boot REST | PostgreSQL | 2 | 8083, 8093 |
| Leak Detection Service | Détection des fuites, niveau de risque, perte estimée, vérification | Spring Boot REST | MongoDB | 2 | 8084, 8094 |
| Maintenance Service | Demandes d'intervention, affectation, historique des statuts | Spring Boot REST | MySQL | 2 | 8085 (chaque conteneur) |
| Spare Parts Service | Stock, réservation et sortie des pièces | Spring Boot REST | MySQL | 2 | 8086, 8096 |
| Billing Service | Factures par tranches et économies réalisées | Spring Boot REST | MySQL | 1 | 8087 |

Instances et ports : `Backend/docker-compose.yml`. Avec Docker, les ports des microservices restent internes : on y accède par la Gateway.

**Service commun et technologie différente** : Building Service expose son API en **GraphQL** (endpoint unique `POST /graphql`). Le client choisit exactement les champs dont il a besoin, contrairement aux autres services qui exposent des API REST.

---

## 5. Service Discovery – Eureka

### Configuration

| Élément | Détail |
|---|---|
| Serveurs Eureka | 2 serveurs répliqués : **8761** (profil `peer1`) et **8762** (profil `peer2`) |
| Réplication | Chaque serveur s'enregistre auprès de l'autre ; les deux affichent le même registre |
| Clients | Tous les microservices et la Gateway déclarent les deux serveurs dans `defaultZone` |
| Instances multiples | **Building** (8081, 8091), **Water Consumption** (8083, 8093), **Leak Detection** (8084, 8094), **Maintenance** (2 conteneurs sur 8085) et **Spare Parts** (8086, 8096) |
| Identifiant d'instance | Nom du service + port ; Leak Detection ajoute le nom du conteneur et Maintenance une valeur aléatoire |

Exemple de configuration côté client, sans Docker :

```properties
eureka.client.service-url.defaultZone=http://localhost:8761/eureka,http://localhost:8762/eureka
eureka.instance.instance-id=${spring.application.name}:${server.port}
```

### Dashboard – serveur 8761

![Eureka 8761](Documentation/Captures/eureka-8761.png)

### Dashboard – serveur 8762

![Eureka 8762](Documentation/Captures/eureka-8762.png)

---

## 6. API Gateway

La passerelle (`Backend/passerelle-api`) est un service Spring Cloud Gateway enregistré dans Eureka sous le nom `passerelle-api`. C'est le **seul point d'accès** de l'application : le client n'appelle plus les ports des microservices, uniquement celui de la Gateway.

> Avec Docker Compose, la Gateway est sur **http://localhost:8090**. Sans Docker, son port par défaut est 8080 : lance-la avec `--server.port=8090`.

### Routage

Chaque route utilise `lb://<nom-du-service>` : la Gateway récupère les instances dans Eureka et répartit la charge.

| Route | Chemins | Service cible |
|---|---|---|
| BATIMENTS | `/graphql/**`, `/api/buildings/**` | service-batiments |
| UTILISATEURS | `/api/users/**`, `/api/roles/**` | service-utilisateurs |
| CONSOMMATION | `/api/measurements/**`, `/api/summaries/**` | service-consommation |
| DETECTION-FUITES | `/api/leaks/**`, `/api/rules/**` | service-detection-fuites |
| INTERVENTIONS | `/api/maintenance-requests/**` | service-interventions |
| PIECES-RECHANGE | `/api/parts/**`, `/api/categories/**`, `/api/reservations/**`, `/api/suppliers/**` | service-pieces-rechange |
| FACTURATION | `/api/invoices/**`, `/api/tariff-plans/**`, `/api/billing/**` | service-facturation |

![Eureka 8761](Documentation/Captures/S6/eureka-ports-8761.png)

### Accès uniquement via la Gateway

Le Gateway ajoute un header `X-Gateway-Secret` à chaque requête routée (`GatewaySecretFilter`). Chaque microservice vérifie ce header (`GatewayOnlyFilter`) et refuse tout appel direct avec **403 Forbidden**. Avec Docker, les ports des microservices ne sont même pas ouverts sur le PC.

| Appel (sans Docker) | Résultat |
|---|---|
| `http://localhost:8090/api/parts` avec un jeton autorisé | ✅ OK (via la Gateway) |
| `http://localhost:8086/api/parts` | ❌ 403 Forbidden |

### Documentation centralisée

- **Swagger unifié** : `http://localhost:8090/swagger-ui.html` regroupe les six services REST. Les définitions OpenAPI déclarent le serveur `http://localhost:8090`. Les définitions sont récupérées via les routes `/docs/<service>/v3/api-docs` (filtre `StripPrefix=2`).
- **Building (GraphQL)** : documenté avec GraphiQL, accessible via la Gateway sur `/graphiql?path=/graphql`.

![Swagger unifié](Documentation/Captures/S6/swagger-unifie.png)

### Load balancing

Les algorithmes sont déclarés dans `GatewayApplication` avec `@LoadBalancerClients`. Les autres services gardent le Round Robin par défaut.

| Service | Algorithme | Instances | Résultat sur 20 appels de `/ping` |
|---|---|---|---|
| Leak Detection | **Random** (`RandomLoadBalancer`) | 8084, 8094 | 12 / 8, ordre irrégulier |
| Spare Parts | **Weighted** (Smooth Weighted Round Robin, classe `WeightedLoadBalancer`) | 8086 (poids 3), 8096 (poids 1) | 15 / 5, soit le rapport 3:1 |

Le poids est lu dans la metadata Eureka de chaque instance :

```bash
--eureka.instance.metadata-map.weight=3
```

| Random | Weighted |
|---|---|
| ![Random](Documentation/Captures/S6/lb-random.png) | ![Weighted](Documentation/Captures/S6/lb-weighted.png) |

### Circuit Breaker

Dépendance `spring-cloud-starter-circuitbreaker-reactor-resilience4j`. Chaque route métier porte un filtre `CircuitBreaker` avec un `fallbackUri` vers `/fallback/<service>` (classe `FallbackController`).

```properties
spring.cloud.gateway.server.webflux.routes[1].filters[0].name=CircuitBreaker
spring.cloud.gateway.server.webflux.routes[1].filters[0].args.name=utilisateursCB
spring.cloud.gateway.server.webflux.routes[1].filters[0].args.fallbackUri=forward:/fallback/utilisateurs
```

Test : avec le service User démarré, `GET /api/users` répond **200**. Une fois le service arrêté, la Gateway répond **503** avec un message de repli, et le circuit passe à l'état **OPEN** (`/actuator/health`).

| Service démarré | Service arrêté |
|---|---|
| ![CB up](Documentation/Captures/S6/cb-1-service-up.png) | ![CB fallback](Documentation/Captures/S6/cb-2-fallback.png) |

### Haute disponibilité de la Gateway (nginx)

Cette partie concerne le lancement sans Docker : `docker-compose.yml` lance une seule Gateway.

Deux instances de la Gateway peuvent tourner en parallèle (même nom Eureka `passerelle-api`, ports **8090** et **8092**). Un répartiteur **nginx** expose un point d'entrée unique sur **http://localhost:8888** et bascule automatiquement si une Gateway tombe.

```text
Navigateur / Postman -> nginx :8888 -> Gateway :8090
                                   \-> Gateway :8092
```

- Installation (une fois) : `powershell -ExecutionPolicy Bypass -File Backend\nginx\install-nginx.ps1`
- Démarrage / arrêt : `Backend\nginx\start-nginx.bat` / `stop-nginx.bat`
- Swagger : http://localhost:8888/swagger-ui.html
- Bascule : si une Gateway est injoignable (processus arrêté, timeout), nginx rejoue la requête sur l'autre. Il ne bascule **pas** sur un 503, qui est le fallback métier du Circuit Breaker.
- Détails, limites et procédure de test : [`Backend/nginx/README.md`](Backend/nginx/README.md)

> Le port **8888** est utilisé car **8080** est occupé par Oracle `TNSLSNR` sur ce poste.

---

## 7. Communication entre les services

### Appels synchrones (HTTP)

Un service en appelle un autre par son nom Eureka, sans adresse fixe.

| Outil | Services qui l'utilisent | Exemple |
|---|---|---|
| **Feign** | Building, User, Water Consumption, Leak Detection, Billing | Billing demande le bâtiment à Building |
| **RestClient** | Maintenance | Maintenance relit la fuite avant de créer l'intervention |
| **WebClient** | Spare Parts | Spare Parts interroge Maintenance |

### Événements asynchrones (RabbitMQ)

Les services publient sur l'exchange `aquasentinel.events` (type topic). L'émetteur n'attend pas la réponse.

| Événement | Publié par | Reçu par |
|---|---|---|
| `measurement.recorded` | Water Consumption | Leak Detection, Billing |
| `leak.detected` | Leak Detection | Spare Parts |
| `leak.confirmed` | Leak Detection | Billing |
| `leak.alert.confirmed` | Leak Detection | Maintenance (crée l'intervention) |
| `leak.resolved` | Leak Detection | Water Consumption, Billing |
| `intervention.completed` | Maintenance | Leak Detection, User |
| `intervention.ready`, `intervention.reassigned` | Maintenance | User |
| `user.technician.unavailable` | User | Maintenance |
| `user.deactivated` | User | Building |
| `building.updated` | Building | Water Consumption |

---

## 8. Sécurité – Keycloak

Keycloak 26 gère les comptes et délivre un jeton **JWT** valable 10 minutes. Le realm `aquasentinel` est importé depuis `Backend/keycloak/realm-aquasentinel.json` (export aussi dans `Documentation/Keycloak/`). La Gateway et les sept microservices vérifient le jeton (`SecurityConfig.java`).

| Code | Signification |
|:--:|---|
| **401** | Jeton absent, expiré ou invalide |
| **403** | Jeton valide, mais rôle insuffisant |

| Chemins (via la Gateway) | Rôles autorisés |
|---|---|
| `/api/users/**`, `/api/roles/**` | `ADMIN` |
| `DELETE` sur `/api/leaks/**` et `/api/rules/**` | `ADMIN` |
| `/api/maintenance-requests/**`, `/api/parts/**`, `/api/categories/**`, `/api/reservations/**`, `/api/suppliers/**` | `ADMIN`, `TECHNICIEN` |
| `/api/invoices/**`, `/api/tariff-plans/**`, `/api/billing/**` | `ADMIN`, `AGENT_FACTURATION` |
| Écriture sur `/api/measurements/**` et `/api/summaries/**` (vérifiée par Water Consumption) | `ADMIN`, `GESTIONNAIRE` |
| Autres chemins métier | Tout utilisateur connecté |

### Comptes de test

Mot de passe de tous les comptes : `Aqua2026!`

| Compte | Rôle | Pages du front |
|---|---|---|
| `admin1` | `ADMIN` | Toutes |
| `gestion1` | `GESTIONNAIRE` | Bâtiments, Consommation, Fuites |
| `tech1` | `TECHNICIEN` | Bâtiments, Consommation (lecture), Fuites, Interventions, Pièces |
| `factu1` | `AGENT_FACTURATION` | Bâtiments, Consommation (lecture), Fuites, Facturation |
| `user1` | `USER` | Bâtiments, Consommation (lecture), Fuites |

Pour montrer un **403** : se connecter avec `tech1`, puis ouvrir `http://localhost:4300/#/facturation`.

Console Keycloak (http://localhost:8180) : `admin` / `admin`. RabbitMQ (http://localhost:15672) : `guest` / `guest`.

Swagger, GraphiQL et les pages Actuator de base sont publics à la Gateway.

- **Front Angular** : la page de login Keycloak s'ouvre directement (OIDC PKCE), le menu dépend du rôle ; `authInterceptor` ajoute le jeton aux appels.
- **Entre services** : le jeton est transmis dans les appels HTTP et dans l'en-tête `Authorization` des messages RabbitMQ.

![Séquence Keycloak JWT](Documentation/Diagrams/sequence-keycloak-jwt.png)

---

## 9. Lancement du projet

### Avec Docker Compose (recommandé)

Prérequis : Docker Desktop.

```bash
cd Backend
docker compose up -d
docker compose ps
```

Cette commande lance **26 conteneurs** : 2 Eureka, 1 Gateway, 12 instances de microservices, 7 bases métier, RabbitMQ, Keycloak et sa base, et le front.

| Accès | Adresse |
|---|---|
| Front Angular | http://localhost:4300 |
| API Gateway (Swagger) | http://localhost:8090/swagger-ui.html |
| Eureka 1 et 2 | http://localhost:8761 et http://localhost:8762 |
| Keycloak | http://localhost:8180 |
| RabbitMQ | http://localhost:15672 |

Arrêt : `docker compose down`. Ne pas ajouter `-v` : cette option efface les données.

### Sans Docker (développement)

| Outil | Version / port |
|---|---|
| JDK | 17 ou plus |
| Maven | wrapper inclus (`mvnw`) |
| MySQL (XAMPP / MariaDB) | port **3307**, utilisateur `root` |
| PostgreSQL | port **5433**, base `water_db`, utilisateur `postgres` |
| MongoDB | port **27017**, base `leak_db` créée automatiquement |
| RabbitMQ | port **5672** |
| Keycloak | port **8180**, realm `aquasentinel` |

### Ordre de démarrage

**1. Serveurs Eureka**

```bash
cd Backend/serveur-eureka
./mvnw spring-boot:run -Dspring-boot.run.profiles=peer1
./mvnw spring-boot:run -Dspring-boot.run.profiles=peer2     # dans un second terminal
```

**2. API Gateway**

```bash
cd Backend/passerelle-api
./mvnw spring-boot:run -Dspring-boot.run.arguments=--server.port=8090
```

Pour la haute disponibilité, lancer une **seconde instance** puis nginx :

```bash
./mvnw spring-boot:run -Dspring-boot.run.arguments=--server.port=8092
Backend\nginx\start-nginx.bat
```

Sous Windows, `Backend/start-all.bat` lance l'ensemble des services (une instance de chaque, Gateway sur le port **8080**).

**3. Microservices** (un terminal par service)

```bash
cd Backend/<nom-du-service>
./mvnw spring-boot:run
```

**4. Seconde instance d'un service**

```bash
./mvnw spring-boot:run -Dspring-boot.run.arguments=--server.port=8094
```

**5. Vérification**

- http://localhost:8761
- http://127.0.0.1:8762
- http://localhost:8090/swagger-ui.html
- http://localhost:8888/swagger-ui.html (si nginx est utilisé)

---

## 10. Tests des API

Tous les tests passent par la Gateway. La collection Postman se trouve dans `Documentation/Postman/` : elle utilise la variable `{{gateway}}` (par défaut `http://localhost:8090`).

| Service | Exemple via la Gateway |
|---|---|
| Building (GraphQL) | `POST /graphql` avec `{ buildings { id code name status } }` |
| User | `GET /api/users` |
| Water Consumption | `GET /api/measurements` |
| Leak Detection | `GET /api/leaks`, `PATCH /api/leaks/{id}/verify` |
| Maintenance | `GET /api/maintenance-requests` |
| Spare Parts | `GET /api/parts` |
| Billing | `GET /api/invoices` |

Codes d'erreur courants : **400** (requête invalide), **401** (non connecté), **403** (rôle insuffisant), **404** (ressource introuvable), **409** (conflit métier), **503** (service indisponible).

Les captures des tests Postman se trouvent dans `Documentation/Captures/S6/`.

---

## 11. CI/CD – GitHub Actions

Pipeline : [`.github/workflows/ci-cd.yml`](.github/workflows/ci-cd.yml). Il démarre sur un push (`main`, `feature/**`), une pull request vers `main` ou un lancement manuel.

| Job | Rôle |
|---|---|
| `compilation` | Compile les 7 microservices, Eureka et la Gateway, en parallèle |
| `tests-fuites` | Lance les tests de Leak Detection avec MongoDB et RabbitMQ |
| `tests-consommation` | Lance les tests de Water Consumption avec PostgreSQL et RabbitMQ, puis construit son image sans la publier |
| `docker-fuites` | Publie l'image de Leak Detection (push sur `main` ou lancement manuel) |
| `docker-front` | Construit l'image du front ; la publie seulement sur un push vers `main` |

Les images publiées sur Docker Hub portent les tags `latest` et le SHA court du commit. Les identifiants Docker Hub sont dans les secrets GitHub.

---

## 12. Structure du dépôt

```
AquaSentinel-Tunisia-4DAS16-G5/
├── .github/workflows/ci-cd.yml      Pipeline CI/CD
├── Backend/
│   ├── serveur-eureka/              Serveur de découverte (profils peer1 / peer2)
│   ├── passerelle-api/              API Gateway (routage, Swagger, load balancing, Circuit Breaker)
│   ├── service-batiments/           Building Service – commun (GraphQL)
│   ├── service-utilisateurs/        User Service
│   ├── service-consommation/        Water Consumption Service
│   ├── service-detection-fuites/    Leak Detection Service
│   ├── service-interventions/       Maintenance Service
│   ├── service-pieces-rechange/     Spare Parts Service
│   ├── service-facturation/         Billing Service
│   ├── serveur-config/              Réservé au futur Config Server (vide)
│   ├── keycloak/                    Realm aquasentinel (rôles, comptes de démonstration)
│   ├── nginx/                       Répartiteur HA devant deux Gateways (sans Docker)
│   ├── start-all.bat / stop-all.bat
│   └── docker-compose.yml           Les 26 conteneurs
├── Frontend/
│   └── aquasentinel-front/          Application Angular (CoreUI, Keycloak OIDC PKCE, nginx Docker)
├── Documentation/
│   ├── Captures/                    Captures Eureka (S5), Gateway (S6) et Actuator
│   ├── Postman/                     Collection Postman via la Gateway
│   ├── Keycloak/                    Export du realm aquasentinel
│   ├── Diagrams/                    Architecture globale, séquence JWT/Keycloak et déploiement Docker
│   ├── Presentation/
│   └── Dossier_Technique_AquaSentinel.docx
└── README.md
```

---

## 13. Organisation du travail

- Une branche par fonctionnalité : `feature/<service>` ; intégration sur `feature/microservices`, puis fusion dans `main`.
- Fusion par **pull request** relue par un autre membre.
- Chaque membre travaille uniquement dans le dossier de son microservice ; le serveur Eureka et le service commun sont modifiés après accord de l'équipe.
- Messages de commit au format `feat(service): …`, `fix(service): …`, `docs: …`.

---

## 14. Observabilité et déploiement Docker

### Spring Boot Actuator
Tous les microservices exposent au moins `health,info,metrics` (et `passerelle-api` expose `health,info,metrics,gateway,circuitbreakers`). Captures sauvegardées dans `Documentation/Captures/Actuator/`.

### Monitoring Prometheus + Grafana (User Service)
Le User Service expose `/actuator/prometheus` (Micrometer) : métriques HTTP, JVM et métriques métier
(`aquasentinel_users`, `aquasentinel_technicians`, `aquasentinel_login_attempts_total`, `aquasentinel_events_published_total`…).

```bash
cd Backend
docker compose -f docker-compose.yml -f docker-compose.s9.yml -f docker-compose.monitoring.yml up -d
```

- Prometheus : http://localhost:9090 (Status → Targets)
- Grafana : http://localhost:3000 (admin / admin) → tableau de bord **AquaSentinel — User Service**, provisionné automatiquement
- Détails : [`Backend/service-utilisateurs/README.md`](Backend/service-utilisateurs/README.md#8-monitoring-prometheus--grafana)

### Déploiement Docker Compose
![Déploiement Docker](Documentation/Diagrams/deployment-docker.png)

---

## 15. Avancement

| Tâche | État |
|---|:--:|
| Serveur Eureka fonctionnel | ✅ |
| Deux serveurs Eureka répliqués (8761, 8762) | ✅ |
| Tous les microservices enregistrés comme clients Eureka | ✅ |
| Deux instances pour Building, Water Consumption, Leak Detection, Maintenance et Spare Parts | ✅ |
| Service commun en GraphQL (entités, associations, CRUD) | ✅ |
| Six microservices individuels (entités, associations, CRUD) | ✅ |
| API Gateway enregistrée dans Eureka, point d'accès unique | ✅ |
| Documentation centralisée (Swagger unifié et GraphiQL) | ✅ |
| Load balancing Random (Leak Detection) et Weighted (Spare Parts) | ✅ |
| Circuit Breaker Resilience4j avec fallback | ✅ |
| Spring Boot Actuator (`health`, `info`, `metrics`) + captures | ✅ |
| Communication inter-services (Feign / RestClient / WebClient + RabbitMQ) | ✅ |
| Docker Compose : 26 conteneurs, réseau partagé, volumes | ✅ |
| Application Front-end Angular + Dockerfile + nginx | ✅ |
| Keycloak (realm, JWT, rôles) dans la Gateway et les sept microservices | ✅ |
| Création automatique d'une intervention après confirmation d'une fuite | ✅ |
| CI/CD GitHub Actions (compilation, tests, images Docker) | ✅ |
| Monitoring Prometheus + Grafana du User Service (`docker-compose.monitoring.yml`) | ✅ |
| Config Server | ⏳ À faire |

---

## 16. Écarts par rapport à la Validation 1

Comparaison avec le dossier technique (`Documentation/Dossier_Technique_AquaSentinel.docx`).

| Prévu en Validation 1 | Réalisé | Pourquoi |
|---|---|---|
| Config Server (port 8888) | Non réalisé, dossier `serveur-config` vide | Les variables d'environnement de `docker-compose.yml` suffisent pour configurer les services |
| Un serveur Eureka, une instance par service | Deux serveurs Eureka, deux instances pour cinq services | Load balancing et tolérance aux pannes |
| Gateway sur le port 8080 | Port **8090** avec Docker (8080 dans le conteneur) | Éviter les conflits avec le port 8080 du PC |
| Rôles `CONSUMER`, `MANAGER`, `TECHNICIAN`, `ADMIN` | `USER`, `GESTIONNAIRE`, `TECHNICIEN`, `ADMIN` et `AGENT_FACTURATION` | Noms en français, et un rôle séparé pour la facturation |
| Appels synchrones avec OpenFeign seulement | OpenFeign, plus RestClient (Maintenance) et WebClient (Spare Parts) | Choix de chaque responsable, toujours par nom Eureka |
| `LeakDetected` crée l'intervention | `leak.alert.confirmed` crée l'intervention | Une intervention est ouverte seulement pour une fuite confirmée |
| `PartOutOfStock` envoyé par RabbitMQ | Erreur 409 renvoyée tout de suite par Spare Parts | L'appelant doit connaître la rupture immédiatement |
| Building en REST et GraphQL | GraphQL pour les bâtiments et compteurs | Une seule API, le client demande les champs utiles |
| Script simulateur de compteurs | Non réalisé, relevés saisis dans le front ou avec Postman | Suffisant pour la démonstration |
| Import CSV des bâtiments | Non réalisé | Priorité donnée à la sécurité et à la communication entre services |
| Pas de CI/CD prévue | GitHub Actions : compilation, tests et images Docker | Vérifier chaque pull request |

Le découpage en sept microservices, les bases de données et le service commun Building en GraphQL n'ont pas changé.
