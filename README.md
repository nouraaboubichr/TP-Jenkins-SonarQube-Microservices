# TP — CI/CD de microservices avec Jenkins, SonarQube, Docker et Eureka

## Objectif

À chaque push GitHub, Jenkins récupère le code, compile et teste en parallèle
les quatre projets Maven, envoie les analyses de **car** et **client** à SonarQube,
puis reconstruit et démarre l'architecture Docker Compose.

Code de départ : [lachgar/jenkins2](https://github.com/lachgar/jenkins2.git), révision
`a26275d4dc771a5225408bcd6cc1fad0edbaaaa6`. Adaptations du TP : correction des Dockerfiles
multi-stage, propriétés Eureka, DNS Docker (mysql/gateway-service), ports, routes
Gateway, séparation des secrets, jeux de données de démonstration, tests H2 isolés,
rapports JaCoCo et pipeline Windows/Linux. Consul est retiré : ce TP utilise Eureka.

## Structure

```text
TP-Jenkins-SonarQube-Microservices/
├── car/                    # API voiture et appel du service client
├── client/                 # API et persistance client
├── gateway/                # Spring Cloud Gateway
├── server_eureka/          # annuaire Eureka
├── deploy/
│   ├── docker-compose.yml  # application + MySQL + phpMyAdmin
│   ├── .env.example
│   └── mysql/init.sql
├── sonarqube-compose.yml    # SonarQube + PostgreSQL
├── .env.example
├── Jenkinsfile
├── pom.xml                 # build des quatre modules
└── README.md
```

## 1 — Prérequis

- Git, JDK 17, Maven 3.9.x, Docker Engine/Desktop, Docker Compose v2 récent
  (supportant `--wait`).
- Jenkins installé (JDK du contrôleur selon sa version, distinct du JDK 17 de build), accessible sur `http://localhost:8080`.
- Un compte GitHub et un compte ngrok pour le webhook (facultatif pour un build manuel).
- Ports libres : 8080 Jenkins, 9999 SonarQube, 8761 Eureka, 8888 Gateway,
  8088 Client, 8089 Car, 8081 phpMyAdmin.

Le ZIP contient déjà les sources ; il n'est pas nécessaire de recloner le dépôt de base.
Pour publier les sources dans son propre dépôt GitHub vide, depuis la racine décompressée :

```bash
git init -b main
git add .
git commit -m "TP Jenkins SonarQube microservices"
git remote add origin https://github.com/VOTRE_COMPTE/VOTRE_DEPOT.git
git push -u origin main
```

## 2 — Validation Maven locale

À la racine :

```bash
mvn -B clean verify
```

Les tests de données utilisent H2 en mémoire, ce qui évite de démarrer MySQL pour la CI.
En déploiement, car et client utilisent bien MySQL. Le build génère un JAR
`target/app.jar` pour chaque microservice, des rapports de tests Surefire et des
rapports de couverture JaCoCo pour car et client (`target/site/jacoco/jacoco.xml`).

Pour tester sans Docker ni MySQL après compilation, lancer dans quatre terminaux distincts :
```bash
java -jar server_eureka/target/app.jar
java -jar client/target/app.jar --spring.profiles.active=local
java -jar car/target/app.jar --spring.profiles.active=local
java -jar gateway/target/app.jar
```
Le profil local utilise H2 en mémoire (les données disparaissent à l'arrêt).
Les ports locaux directs sont 8081 (client), 8082 (car), 8888 (gateway), 8761 (Eureka).
Ne pas confondre cette vérification avec le déploiement MySQL de Compose.

## 3 — Démarrer SonarQube

Copier `.env.example` vers `.env` à la racine, choisir un mot de passe PostgreSQL local.
PowerShell : `Copy-Item .env.example .env`. Bash : `cp .env.example .env`.

```bash
docker compose -f sonarqube-compose.yml config --quiet
docker compose -f sonarqube-compose.yml up -d
docker compose -f sonarqube-compose.yml ps
```

Le TP fixe l'image SonarQube Community 9.9 pour reproduire un environnement
pédagogique ; utiliser une version maintenue pour un déploiement réel. Si Docker
exige des ressources/paramètres Elasticsearch spécifiques, consulter les
prérequis de la version choisie avant de modifier la configuration système.

Ouvrir [http://localhost:9999](http://localhost:9999) lorsque le serveur est prêt.
Si l'accès ne fonctionne pas, consulter
`docker compose -f sonarqube-compose.yml logs -f sonarqube`.
Connexion initiale admin/admin, puis changer le mot de passe.

Dans Projects, créer manuellement les projets avec les **project keys** `car` et `client`.
Générer deux jetons distincts de type Project Analysis Token avec l'autorisation
d'analyse sur chaque projet. Ne jamais coller un vrai token dans le dépôt.

## 4 — Configurer Jenkins

Dans **Manage Jenkins → Plugins** installer/vérifier Pipeline, Git, GitHub,
SonarQube Scanner for Jenkins, Credentials Binding, JUnit et Timestamper.

Dans **Manage Jenkins → Tools** :

| Outil | Nom exact | Configuration |
|---|---|---|
| JDK | jdk17 | JDK 17 installé, chemin JAVA_HOME |
| Maven | maven | Maven 3.9.x, installation automatique ou locale |
| SonarQube Scanner | sonar-scanner | optionnel ici : l'analyse utilise Maven |

Dans **Manage Jenkins → Credentials** créer quatre secrets de type **Secret text** :

| ID Jenkins | Valeur à renseigner |
|---|---|
| sonar-car-token | token d'analyse de car |
| sonar-client-token | token d'analyse de client |
| mysql-root-password | mot de passe root MySQL choisi |
| mysql-app-password | mot de passe utilisateur MySQL microservice choisi |

Dans **Manage Jenkins → System → SonarQube servers** (plugin SonarQube) :

| Name | Server URL | Server authentication token |
|---|---|---|
| SonarQube-Car | http://localhost:9999 | sonar-car-token |
| SonarQube-Client | http://localhost:9999 | sonar-client-token |

Activer l'injection des variables SonarQube si le plugin le propose. Le Jenkinsfile
appelle `withSonarQubeEnv` : il faut conserver les noms exacts.
Jenkins et son agent doivent pouvoir atteindre SonarQube ; si Jenkins est dans un
conteneur, localhost désigne ce conteneur, et l'URL doit être adaptée au réseau.

L'agent Jenkins doit disposer de Git, de Docker et de Docker Compose. Vérifier
les permissions Docker du compte du service Jenkins et la disponibilité du plugin
Compose. Le pipeline exécute Maven via `bat` sous Windows ou `sh` sous Linux.

## 5 — Créer le pipeline

1. Dashboard → New Item → nom `cicd-microservices` → Pipeline.
2. Cocher GitHub project et donner l'URL de son dépôt personnel.
3. Triggers : GitHub hook trigger for GITScm polling (aussi déclaré dans Jenkinsfile).
4. Pipeline Definition : **Pipeline script from SCM**, SCM Git.
5. Repository URL : URL du dépôt personnel, Credentials Git si dépôt privé.
6. Branch Specifier : `*/main`, Script Path : `Jenkinsfile`.
7. Save, puis Build Now pour une première exécution.

Le checkout SCM évite de coder en dur un dépôt tiers et redéploie la révision que
Jenkins vient de récupérer. Les phases sont :
- Cloner le dépôt.
- Build and SonarQube Analysis : car, client, gateway et Eureka en parallèle ;
  car et client exécutent une analyse Sonar Maven après les tests.
- Docker Compose : build des images, démarrage, attente de l'état des services,
  liste des conteneurs.

Les tests échoués bloquent le pipeline. Un rapport SonarQube est généré ; ce pipeline
ne bloque pas sur le Quality Gate (comme le sujet). Pour appliquer une politique
de Quality Gate bloquante, configurer le webhook de retour SonarQube vers Jenkins et
ajouter une étape de contrôle adaptée entre analyse et déploiement.

## 6 — Déploiement manuel (si besoin)

Depuis `deploy/`, copier `.env.example` vers `.env`. Choisir les mêmes mots de
passe que ceux enregistrés dans Jenkins si le volume MySQL est partagé.
Ne pas versionner les fichiers `.env`.

```bash
cd deploy
docker compose config --quiet
docker compose up -d --build --wait --wait-timeout 300
docker compose ps
```

Les ports des conteneurs sont ceux des applications d'origine
(client : 8081 ; car : 8082), mais les ports hôte sont 8088 et 8089.
Les conteneurs utilisent les noms DNS Docker internes, pas les ports hôte.

| Service | Adresse locale |
|---|---|
| Eureka | http://localhost:8761 |
| Gateway Health | http://localhost:8888/actuator/health |
| Client | http://localhost:8088/api/client |
| Car | http://localhost:8089/api/car |
| Clients via Gateway | http://localhost:8888/SERVICE-CLIENT/api/client |
| Voitures via Gateway | http://localhost:8888/SERVICE-CAR/api/car |
| phpMyAdmin | http://localhost:8081 |
| SonarQube | http://localhost:9999 |
| Jenkins | http://localhost:8080 |

phpMyAdmin : compte `microservice`, mot de passe MYSQL_APP_PASSWORD ; bases
`clientservicedb` et `carservicedb`. Les données MySQL et Sonar sont conservées
dans des volumes. MySQL ne crée les utilisateurs et les bases d'initialisation
qu'au premier démarrage du volume. Un changement de variable ne modifie donc pas
le mot de passe de l'utilisateur existant.

Attendre la propagation de l'enregistrement Eureka (environ une minute)
avant de tester les routes Gateway :

```bash
curl http://localhost:8888/SERVICE-CLIENT/api/client
curl http://localhost:8888/SERVICE-CAR/api/car
curl http://localhost:8888/SERVICE-CAR/api/car/1
```

Résultats attendus : clients et voitures JSON, avec le client associé à chaque voiture,
et Eureka affiche SERVICE-CAR, SERVICE-CLIENT et GATEWAY. Les exemples sont
initialisés uniquement si les tables sont vides.

## 7 — Ngrok + webhook GitHub

Installer ngrok, configurer son authtoken personnel en suivant son tableau de bord.
Les tokens sont des secrets : ne pas les mettre dans le rapport ni dans GitHub.

```bash
ngrok http http://localhost:8080
```

Copier l'URL HTTPS affichée par ngrok. Utiliser une instance Jenkins de test avec
authentification forte, autorisations minimales et plugins à jour ; un tunnel rend
le serveur accessible depuis Internet. Ne pas désactiver l'authentification ou la
protection CSRF. Limiter l'exposition aux endpoints nécessaires si possible, arrêter
le tunnel après le TP et configurer la validation du secret webhook côté Jenkins
et GitHub selon la version du plugin.

Dans le dépôt personnel : **Settings → Webhooks → Add webhook** :
- Payload URL : `https://VOTRE-URL-NGROK/github-webhook/`
- Content type : `application/json`
- Secret : valeur aléatoire identique à celle configurée pour le webhook Jenkins.
- Events : Just the push event ; Active.
- Jenkins URL publique (si nécessaire) : URL ngrok sans /github-webhook/.

Faire une modification de README.md :
```bash
git add README.md
git commit -m "test: webhook Jenkins"
git push
```

Dans GitHub → Webhooks → Recent Deliveries, vérifier une livraison HTTP 2xx.
Dans Jenkins, confirmer la création d'un nouveau build déclenché par GitHub.
Si ngrok fournit une URL différente après redémarrage, actualiser le webhook.
Pour les pull requests, configurer en plus un job Multibranch Pipeline avec
GitHub Branch Source ; githubPush() seul ne garantit pas les builds de toutes les PR.
Ne pas déployer une PR non approuvée et ne pas lui donner accès aux secrets Jenkins.

## 8 — Résultats à relever

- Jenkins Stage View / Console Output : compilation, tests et analyses réussis.
- SonarQube Projects : analyses de car et client, Quality Gate, couverture,
  bugs, vulnérabilités et code smells (valeurs selon l'analyse réelle).
- Docker Compose : services healthy/running.
- Eureka : registre des trois applications clientes.
- Webhook : livraison réussie et nouveau build Jenkins.

## Dépannage

- Jenkins tool not found : vérifier les noms jdk17 et maven.
- SonarQube 401 : vérifier les droits et les ID des secrets.
- SonarQube indisponible : attendre son démarrage et vérifier l'URL depuis l'agent.
- Docker daemon denied : vérifier Docker Desktop/Engine, l'accès du compte Jenkins.
- Port déjà utilisé : changer le port hôte dans deploy/.env.
- Erreur SQL : vérifier les mots de passe et les logs MySQL ; ne pas supprimer un volume
  contenant des données utiles. Pour un TP jetable uniquement, supprimer volontairement
  le volume permettra une nouvelle initialisation.
- Gateway 503 : vérifier les services Eureka et attendre la découverte.
- Webhook failed : vérifier l'URL ngrok, le secret et la livraison GitHub.

Arrêter sans effacer les données :
```bash
docker compose -f sonarqube-compose.yml down
cd deploy
docker compose down
```
