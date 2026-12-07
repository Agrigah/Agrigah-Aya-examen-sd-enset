## Résultats de validation

Résultats collectés automatiquement le 2026-12-07T10:35:42.419437+00:00.

| Suite Maven | Cas | Échecs | Erreurs |
|---|---|---|---|
| BeneficiaryAggregateTest | 20 | 0 | 0 |
| BeneficiaryRestIntegrationTest | 3 | 0 | 0 |
| QuerySerializationTest | 2 | 0 | 0 |
| ChatServiceTest | 4 | 0 | 0 |
| GatewayRoutingTest | 3 | 0 | 0 |
| TransferAggregateTest | 38 | 0 | 0 |
| TransferRestIntegrationTest | 3 | 0 | 0 |

Total : **73 tests Maven réussis**, aucun test ignoré.

Les **37 vérifications HTTP/MCP/Gemini** et les **9 parcours du navigateur** ont réussi. Aucune erreur JavaScript non capturée.

| Conteneur | État | Santé |
|---|---|---|
| axon-server | running | healthy |
| service-beneficiaires | running | healthy |
| service-assistant | running | healthy |
| service-configuration | running | healthy |
| service-annuaire | running | healthy |
| frontend | running | healthy |
| service-passerelle | running | healthy |
| service-virements | running | healthy |

La compilation frontend de production et les sept images Docker ont été construites localement. Les rapports détaillés sont conservés dans `verification.json`, `browser-verification.json` et `validation-summary.json`.

GitHub Actions a également réussi les jobs backend, frontend et containers pour le commit 84cd5a7. [Exécution vérifiée du pipeline](https://github.com/aya005/Examen_Syst-mes_Distribu-s_Agentiques/actions/runs/47800713809).

Le job de déploiement distant nécessite un runner auto-hébergé et les secrets GitHub ; il est resté désactivé et ce déploiement distant n’est pas présenté comme vérifié.

![Synthèse factuelle des vérifications](screenshots/verification.png)
