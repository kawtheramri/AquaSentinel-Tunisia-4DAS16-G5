<div align="center">

# AquaSentinel Tunisia

**Suivi de la consommation d'eau et détection des fuites dans les bâtiments**

[![CI/CD](https://github.com/kawtheramri/AquaSentinel-Tunisia-4DAS16-G5/actions/workflows/ci-cd.yml/badge.svg?branch=main)](https://github.com/kawtheramri/AquaSentinel-Tunisia-4DAS16-G5/actions/workflows/ci-cd.yml)

![Classe](https://img.shields.io/badge/Classe-4DAS16-0B3C5D?style=flat-square)
![Groupe](https://img.shields.io/badge/Groupe-G5-1C9AA8?style=flat-square)
![Module](https://img.shields.io/badge/Module-AWD-7C3AED?style=flat-square)
![Année](https://img.shields.io/badge/ESPRIT-2026--2027-E11D48?style=flat-square)

![Java](https://img.shields.io/badge/Java-21-ED8B00?style=flat-square&logo=openjdk&logoColor=white)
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
7. [Lancement du projet](#7-lancement-du-projet)
8. [Tests des API](#8-tests-des-api)
9. [Structure du dépôt](#9-structure-du-dépôt)
10. [Organisation du travail](#10-organisation-du-travail)
11. [Observabilité (Actuator), Sécurité (Keycloak) & Déploiement Docker](#11-observabilité-actuator-sécurité-keycloak--déploiement-docker)
12. [Avancement](#12-avancement)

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
- **Haute disponibilité** : deux serveurs Eureka répliqués et deux instances pour les trois services les plus sollicités.
- **Point d'entrée unique** : tous les appels passent par l'API Gateway, qui route vers les services via Eureka.
- **Polyglot persistence** : MySQL, PostgreSQL et MongoDB selon le besoin de chaque service.

**Évolutions prévues** : Config Server, sécurité Keycloak (JWT), communication asynchrone avec RabbitMQ, conteneurisation Docker Compose.

---

## 4. Microservices

| Microservice | Responsabilité | Technologie | Base | Port(s) |
|---|---|---|---|:--:|
| **Building Service** (commun) | Bâtiments, compteurs, gestionnaires, consommation de référence | Spring Boot + **GraphQL** | MySQL | 8081, 8091 |
| **API Gateway** | Point d'entrée unique, routage, Swagger unifié, load balancing, Circuit Breaker | Spring Cloud Gateway | – | 8080 |
| User Service | Comptes, rôles, disponibilité des techniciens | Spring Boot REST | MySQL | 8082 |
| Water Consumption Service | Relevés, corrections, synthèses de consommation | Spring Boot REST | PostgreSQL | 8083, 8093 |
| Leak Detection Service | Détection des fuites, niveau de risque, perte estimée, vérification | Spring Boot REST | MongoDB | 8084, 8094 |
| Maintenance Service | Demandes d'intervention, affectation, historique des statuts | Spring Boot REST | MySQL | 8085 |
| Spare Parts Service | Stock, réservation et sortie des pièces | Spring Boot REST | MySQL | 8086, 8096 |
| Billing Service | Factures par tranches et économies réalisées | Spring Boot REST | MySQL | 8087 |

**Service commun et technologie différente** : Building Service expose son API en **GraphQL** (endpoint unique `POST /graphql`). Le client choisit exactement les champs dont il a besoin, contrairement aux autres services qui exposent des API REST.

---

## 5. Service Discovery – Eureka

### Configuration

| Élément | Détail |
|---|---|
| Serveurs Eureka | 2 serveurs répliqués : **8761** (profil `peer1`) et **8762** (profil `peer2`) |
| Réplication | Chaque serveur s'enregistre auprès de l'autre ; les deux affichent le même registre |
| Clients | Tous les microservices et la Gateway déclarent les deux serveurs dans `defaultZone` |
| Instances multiples | **Building** (8081, 8091), **Water Consumption** (8083, 8093), **Leak Detection** (8084, 8094) et **Spare Parts** (8086, 8096) |
| Identifiant d'instance | `${spring.application.name}:${server.port}` pour distinguer les instances |

Configuration côté client (identique dans chaque microservice) :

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

> Sur certains postes, le port 8080 est déjà occupé (Oracle, Tomcat…). La Gateway se lance alors avec `--server.port=8090`.

### Routage

Chaque route utilise `lb://<nom-du-service>` : la Gateway récupère les instances dans Eureka et répartit la charge.

| Route | Chemins | Service cible |
|---|---|---|
| BATIMENTS | `/graphql/**` | service-batiments |
| UTILISATEURS | `/api/users/**`, `/api/roles/**` | service-utilisateurs |
| CONSOMMATION | `/api/measurements/**`, `/api/summaries/**` | service-consommation |
| DETECTION-FUITES | `/api/leaks/**`, `/api/rules/**` | service-detection-fuites |
| INTERVENTIONS | `/api/maintenance-requests/**` | service-interventions |
| PIECES-RECHANGE | `/api/parts/**`, `/api/categories/**`, `/api/reservations/**`, `/api/suppliers/**` | service-pieces-rechange |
| FACTURATION | `/api/invoices/**`, `/api/tariff-plans/**` | service-facturation |

![Eureka 8761](Documentation/Captures/S6/eureka-ports-8761.png)

### Accès uniquement via la Gateway

Le Gateway ajoute un header `X-Gateway-Secret` à chaque requête routée (`GatewaySecretFilter`). Chaque microservice vérifie ce header (`GatewayOnlyFilter`) et refuse tout appel direct avec **403 Forbidden**.
✅ http://localhost:8080/api/parts      → OK (via la Gateway)
❌ http://localhost:8086/api/parts      → 403 Forbidden

### Documentation centralisée

- **Swagger unifié** : `http://localhost:8080/swagger-ui.html` (ou `:8090` si le port 8080 est occupé) regroupe les six services REST. Les définitions OpenAPI déclarent le serveur `http://localhost:8090` ; démarre donc le Gateway sur `8090` pour que « Try it out » fonctionne. Les définitions sont récupérées via les routes `/docs/<service>/v3/api-docs` (filtre `StripPrefix=2`).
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

## 7. Lancement du projet

### Prérequis

| Outil | Version / port |
|---|---|
| JDK | 21 |
| Maven | wrapper inclus (`mvnw`) |
| MySQL (XAMPP / MariaDB) | port **3307**, utilisateur `root` |
| PostgreSQL | port **5433**, base `water_db`, utilisateur `postgres` |
| MongoDB | port **27017**, base `leak_db` créée automatiquement |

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
./mvnw spring-boot:run
```

Pour la haute disponibilité, lancer une **seconde instance** puis nginx :

```bash
./mvnw spring-boot:run -Dspring-boot.run.arguments=--server.port=8092
Backend\nginx\start-nginx.bat
```

Sous Windows, `Backend/start-all.bat` lance l'ensemble des services.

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
- http://localhost:8080/swagger-ui.html
- http://localhost:8888/swagger-ui.html (si nginx est utilisé)

---

## 8. Tests des API

Tous les tests passent par la Gateway. La collection Postman se trouve dans `Documentation/Postman/` : elle utilise la variable `{{gateway}}` (par défaut `http://localhost:8080`).

| Service | Exemple via la Gateway |
|---|---|
| Building (GraphQL) | `POST /graphql` avec `{ buildings { id code name status } }` |
| User | `GET /api/users` |
| Water Consumption | `GET /api/measurements` |
| Leak Detection | `GET /api/leaks`, `PATCH /api/leaks/{id}/verify` |
| Maintenance | `GET /api/maintenance-requests` |
| Spare Parts | `GET /api/parts` |
| Billing | `GET /api/invoices` |

Chaque service renvoie des erreurs normalisées : **400** (requête invalide), **404** (ressource introuvable), **409** (conflit métier).

Les captures des tests Postman se trouvent dans `Documentation/Captures/S6/`.

---

## 9. Structure du dépôt

```
AquaSentinel-Tunisia-4DAS16-G5/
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
│   ├── nginx/                       Répartiteur HA devant les deux instances de la Gateway
│   ├── start-all.bat / stop-all.bat
│   └── docker-compose.yml
├── Frontend/
│   └── aquasentinel-front/          Application Angular (CoreUI, Keycloak OIDC PKCE, nginx Docker)
├── Documentation/
│   ├── Captures/                    Captures Eureka (S5), Gateway (S6) et Actuator
│   ├── Postman/                     Collection Postman via la Gateway
│   ├── Diagrams/                    Architecture globale, séquence JWT/Keycloak et déploiement Docker
│   ├── Presentation/
│   └── Dossier_Technique_AquaSentinel.docx
└── README.md
```

---

## 10. Organisation du travail

- Une branche par fonctionnalité : `feature/<service>` ; intégration sur `feature/microservices`, puis fusion dans `main`.
- Fusion par **pull request** relue par un autre membre.
- Chaque membre travaille uniquement dans le dossier de son microservice ; le serveur Eureka et le service commun sont modifiés après accord de l'équipe.
- Messages de commit au format `feat(service): …`, `fix(service): …`, `docs: …`.

---

## 11. Observabilité (Actuator), Sécurité (Keycloak) & Déploiement Docker

### Spring Boot Actuator
Tous les microservices exposent `health,info,metrics` (et `passerelle-api` expose `health,info,metrics,gateway,circuitbreakers`). Captures sauvegardées dans `Documentation/Captures/Actuator/`.

### Keycloak (OAuth2 / JWT)
- Conteneur `keycloak:26.0` + `keycloak-db` (PostgreSQL) dans `Backend/docker-compose.yml` (port **8180**).
- Realm `aquasentinel` importé via `Backend/keycloak/realm-aquasentinel.json` (`ADMIN`, `TECHNICIEN`, `GESTIONNAIRE`, `AGENT_FACTURATION`, `USER`).
- `SecurityConfig.java` dans les 6 microservices (hors `service-utilisateurs`) et la Gateway : validation JWKS interne + claim `iss`, conversion `realm_access.roles` / `roles` → `ROLE_*`, coexistence `X-Gateway-Secret`.
- Propagation du jeton JWT en synchrone (Feign / RestClient / WebClient / `TokenRelay`) et asynchrone (en-tête `Authorization` sur RabbitMQ + `TaskDecorator`).
- Front Angular : service OIDC PKCE (`aquasentinel-front`) et `authInterceptor` non bloquants (bouton **Connexion Keycloak** dans le menu utilisateur).

![Séquence Keycloak JWT](Documentation/Diagrams/sequence-keycloak-jwt.png)

### Déploiement Docker Compose
![Déploiement Docker](Documentation/Diagrams/deployment-docker.png)

---

## 12. Avancement

| Tâche | État |
|---|:--:|
| Serveur Eureka fonctionnel | ✅ |
| Deux serveurs Eureka répliqués (8761, 8762) | ✅ |
| Tous les microservices enregistrés comme clients Eureka | ✅ |
| Deux instances des microservices les plus convoités | ✅ |
| Service commun en GraphQL (entités, associations, CRUD) | ✅ |
| Six microservices individuels (entités, associations, CRUD) | ✅ |
| API Gateway enregistrée dans Eureka, point d'accès unique | ✅ |
| Documentation centralisée (Swagger unifié et GraphiQL) | ✅ |
| Load balancing Random (Leak Detection) et Weighted (Spare Parts) | ✅ |
| Circuit Breaker Resilience4j avec fallback | ✅ |
| Spring Boot Actuator (`health`, `info`, `metrics`) + captures | ✅ |
| Communication inter-services (Feign / RestClient / WebClient + RabbitMQ) | ✅ |
| Dockerfiles, réseau partagé, volumes, `docker-compose.yml` S8 | ✅ |
| Application Front-end Angular + Dockerfile + nginx | ✅ |
| Keycloak (realm, JWT, rôles, `iss`, propagation sync/async, hors `service-utilisateurs`) | ✅ |
