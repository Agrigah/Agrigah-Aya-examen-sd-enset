# Q8 - Compilation et déploiement

## Docker Compose

```bash
cp .env.example .env
# Définir GEMINI_API_KEY dans .env, sans l'ajouter à Git.
docker compose up -d --build --wait --wait-timeout 300
python outils/seed_demo.py
python outils/smoke.py --chat
```

L'interface est disponible sur `http://localhost:3000`. La Gateway est sur `8888`, Eureka sur `8761`, Config Server sur `9999`, Axon Server sur `8024`. Les ports publiés sont liés à l'interface de boucle locale. Les connexions internes utilisent le réseau Docker `banking`.

Chaque service dispose d'un Dockerfile à plusieurs étapes. La compilation Maven est identique et mise en cache entre les images. Le cache BuildKit de Maven est verrouillé pendant son utilisation pour éviter les écritures concurrentes. L'image d'exécution utilise un JRE Java 17 et un utilisateur non root. Une sonde Java vérifie `/actuator/health/readiness`, sans installer curl dans toutes les images.

Les dépendances Compose attendent des services sains : configuration, découverte et Axon précèdent les services métier ; le chatbot attend les deux serveurs MCP ; la Gateway attend les services routés ; Nginx attend la Gateway. Le Nginx de la SPA transmet `/api` à la Gateway et renouvelle sa résolution DNS après un redémarrage.

Les événements Axon persistent dans deux volumes Docker. Les projections et jetons H2 en mémoire sont recréés et les événements relus à chaque redémarrage des services métier. Ne pas conserver un jeton de projection si sa base de lecture a été effacée. `docker compose down` conserve les volumes ; `docker compose down -v` détruit l'historique et ne fait pas partie du démarrage normal.

## Développement local Windows

```powershell
Copy-Item .env.example .env # uniquement si le fichier .env n'existe pas déjà
pwsh -File outils/Start-Local.ps1
python outils/seed_demo.py
python outils/smoke.py --chat
pwsh -File outils/Stop-Local.ps1
```

Le script compile et teste puis démarre les processus sans fenêtres supplémentaires. Les PID et journaux sont conservés dans `.run/`, ignoré par Git. `-SkipBuild` réutilise des artefacts déjà vérifiés. Le frontend Vite est sur `5173` et transmet `/api` à la Gateway.

Pour ce mode, le script configure le hostname annoncé par Axon à `localhost`. Pour le déploiement entièrement conteneurisé, la valeur par défaut est `axon-server`. Le nom du nœud Axon reste explicitement `axon-server` dans les deux modes afin de préserver son identité persistante. Arrêter les processus locaux avant `docker compose up` afin de libérer les ports et laisser Compose recréer Axon avec le hostname adapté. Les volumes ne sont pas supprimés.

## GitHub Actions

Le workflow `.github/workflows/ci.yml` compile/teste le backend sous Java 17, compile la SPA avec `npm ci`, conserve les rapports JUnit et construit les images Docker. Aucun secret Gemini n'est nécessaire pour les tests unitaires et d'intégration Maven.

Le job de déploiement est explicite : lancer `workflow_dispatch` avec `deploy=true`, sur `main`. Il nécessite un runner Linux auto-hébergé portant le label `banking`, Docker/Compose, et un environnement GitHub `demo`. Configurer le secret `GEMINI_API_KEY` dans GitHub ; le job transmet le secret à Compose et vérifie l'état de la Gateway. Le runner auto-hébergé n'est pas créé par le dépôt. Aucun déploiement distant n'est déclenché implicitement.
