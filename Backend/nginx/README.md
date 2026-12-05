# AquaSentinel — Répartiteur haute disponibilité (nginx)

Ce dossier ajoute un **point d'entrée unique** devant les deux instances de la passerelle API.
Le navigateur, Swagger et Postman n'appellent plus directement la gateway : ils appellent
`http://localhost:8888`, et nginx choisit tout seul une gateway vivante.

> Rien n'est modifié dans le code métier, les ports des services, Eureka, les bases de données
> ou le secret `X-Gateway-Secret`. Tout est dans ce dossier + la configuration de la gateway.

## Architecture

```text
                        +----------------------+
Navigateur / Postman -> |  nginx  :8888        |
Swagger               |  (point d'entree)    |
                        +----------+-----------+
                                   |
                 +-----------------+-----------------+
                 |                                   |
        +--------v--------+                 +--------v--------+
        | Gateway  :8090  |                 | Gateway  :8092  |
        | passerelle-api  |                 | passerelle-api  |
        +--------+--------+                 +--------+--------+
                 |                                   |
                 +-----------------+-----------------+
                                   |
                            Eureka (8761/8762)
                                   |
                    7 microservices (8081 ... 8087)
                    + 2e instances (8091, 8093, 8094, 8096)
```

- Les deux gateways sont **sans état** : elles peuvent traiter n'importe quelle requête.
- nginx répartit les requêtes **en alternance** (round-robin) entre les deux gateways.
- Si la gateway choisie est **injoignable** (processus arrêté) ou **figée** (timeout),
  nginx rejoue immédiatement la requête sur l'autre.
- On ne bascule **pas** sur un code 503 : le 503 est le fallback du CircuitBreaker de la
  gateway quand un microservice est en panne. Basculer dessus écarterait les deux gateways
  à cause d'un seul service défaillant, ce qui casserait tous les autres services.
- Les routes de la gateway restent en `lb://SERVICE-NAME` : le load-balancing des
  microservices est inchangé.

## Installation (une seule fois)

```powershell
cd Backend\nginx
powershell -ExecutionPolicy Bypass -File .\install-nginx.ps1
```

Le binaire est installé dans `runtime/` (ignoré par git). La configuration versionnée reste
`nginx.conf`.

> nginx sous Windows refuse un fichier de configuration commençant par un **BOM UTF-8**.
> `start-nginx.bat` le retire automatiquement avant de démarrer ; gardez donc ce fichier
> en UTF-8 sans BOM si vous l'éditez à la main.

## Démarrage / arrêt

Prérequis : les deux gateways doivent tourner.

- Gateway 1 : `SERVER_PORT=8090` (ou `--server.port=8090`)
- Gateway 2 : `-Dserver.port=8092`

Puis :

```bat
Backend\nginx\start-nginx.bat
Backend\nginx\stop-nginx.bat
```

## URLs

| Usage | URL |
|---|---|
| Swagger unifié | http://localhost:8888/swagger-ui.html |
| API métier | http://localhost:8888/api/... |
| GraphQL / GraphiQL | http://localhost:8888/graphql · http://localhost:8888/graphiql |
| Santé de nginx | http://localhost:8888/nginx-health |
| Santé de la gateway | http://localhost:8888/actuator/health |

Les URLs historiques `http://localhost:8090/...` et `http://localhost:8092/...` restent
utilisables pour du diagnostic direct.

## Comment la bascule fonctionne

nginx open source fait du **health-check passif** (pas de sonde active) :

```nginx
upstream aquasentinel_gateways {
    server 127.0.0.1:8090 max_fails=1 fail_timeout=10s;
    server 127.0.0.1:8092 max_fails=1 fail_timeout=10s;
}
proxy_next_upstream error timeout;
```

1. Les requêtes alternent entre les deux gateways (round-robin).
2. Si la connexion est refusée ou expire, nginx **rejoue immédiatement** sur l'autre.
3. La gateway fautive est mise de côté **10 s**, puis retentée automatiquement.
4. Dès qu'elle répond de nouveau, elle reprend sa part de trafic.

> Conséquence : quand une gateway est morte, au pire **une requête toutes les 10 s**
> paie le délai de connexion avant de basculer ; toutes les autres sont instantanées.

> Pourquoi `max_fails=1` et pas 2 ? Sur Windows, un port fermé peut mettre ~2 s à
> échouer (le pare-feu filtre au lieu de refuser). Avec `max_fails=1`, on n'a qu'un seul
> ralentissement par fenêtre de 10 s au lieu de deux par fenêtre de 5 s.

Résultat : **aucune intervention manuelle**, l'utilisateur ne voit pas la panne.

## Test de bascule

1. Vérifier que http://localhost:8888/api/measurements répond `200`.
2. Arrêter **une** gateway (Stop dans IntelliJ, ou `Ctrl+C`).
3. Recharger http://localhost:8888/api/measurements → doit rester `200`.
4. Relancer la gateway arrêtée → nginx la réintègre tout seul.

Test en ligne de commande :

```powershell
1..20 | ForEach-Object {
    (Invoke-WebRequest "http://localhost:8888/api/measurements" -UseBasicParsing).StatusCode
} | Group-Object | Select-Object Count, Name
```

## Swagger et « Try it out »

Les six services déclarent en dur `http://localhost:8090` comme serveur OpenAPI.
Pour que « Try it out » fonctionne aussi quand on passe par `8888`, nginx **réécrit à la volée**
cette URL dans les réponses `/docs/<service>/v3/api-docs` :

```nginx
sub_filter 'http://localhost:8090' '$scheme://$http_host';
```

Aucun code Java n'est modifié. Si Swagger est ouvert directement sur `8090`, l'URL d'origine
est conservée.

## Limites (à connaître pour la soutenance)

- **Health-check passif** : nginx ne sonde pas activement les gateways ; il réagit à l'échec.
  Le health-check actif est une fonctionnalité de NGINX Plus (payant) ou d'un autre outil.
- **Une seule machine** : si le poste tombe, tout tombe. Une vraie HA demanderait deux machines.
- **POST non idempotents** : comme pour le retry de la gateway, un POST peut théoriquement être
  rejoué en cas de coupure réseau très particulière. Les GET sont sans risque.
- **Pas de TLS** : montage de démonstration en HTTP local. En production : HTTPS + `X-Forwarded-*`.
- **Deux gateways = deux processus Java** : prévoir la RAM correspondante.
