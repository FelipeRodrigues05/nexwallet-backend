# Kubernetes

Kustomize manifests for the current deployable: one image, three runtime roles
(see [`docs/microservices-migration.md`](../docs/microservices-migration.md)), plus the
**compliance-engine**, included from the sibling repository
`nex-compliance` (`../../nex-compliance/deploy/k8s/base` from this repository, cloned next to
`nex-wallet`; `kind-up.sh` builds it from `COMPLIANCE_ENGINE_DIR` if it lives elsewhere). The bank
refuses every money movement the engine does not approve, so the two always deploy together.

```
k8s/
├── base/                 api, transaction-worker, transfer-worker, shared ConfigMap
├── overlays/dev/         kind: in-cluster PostgreSQL 17, RabbitMQ, Mailpit, dev secrets
├── overlays/prod/        managed PostgreSQL/RabbitMQ, external secrets, HPA, PDB, Ingress
└── kind-up.sh            build the image, load it into kind, deploy the dev overlay
```

## Local cluster (kind)

Needs `docker`, [`kind`](https://kind.sigs.k8s.io/) and `kubectl`.

```bash
k8s/kind-up.sh            # create/reuse the cluster, build, load, deploy, wait
k8s/kind-up.sh --delete   # remove the cluster
```

| What | Where |
|---|---|
| API | http://localhost:18080 (Swagger: `/swagger-ui`) |
| Mailpit | http://localhost:18025 |
| Compliance engine (`/kyc`, `/compliance`) | http://localhost:18090 (clusters created before this mapping: recreate with `--delete`) |
| Grafana (admin / admin, dashboard "NexWallet — visão operacional") | http://localhost:18300 |
| Prometheus | http://localhost:18909 |
| RabbitMQ UI | `kubectl -n nexwallet port-forward svc/rabbitmq 15672` then http://localhost:15672 |
| PostgreSQL | `kubectl -n nexwallet port-forward svc/postgres 5433:5432` |

The host ports sit next to docker compose's, so both stacks can run at once.

Useful commands:

```bash
kubectl -n nexwallet get pods
kubectl -n nexwallet logs deploy/transaction-worker -f
kubectl -n nexwallet rollout restart deploy/api        # after kind-up rebuilt the image
```

## Production

`overlays/prod` expects, before `kubectl apply -k k8s/overlays/prod`:

1. A `nexwallet-secrets` Secret in the `nexwallet` namespace with `DB_USERNAME`,
   `DB_PASSWORD`, `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD`, `JWT_SECRET`,
   `DEFAULT_CLIENT_SECRET`, `BACKOFFICE_CLIENT_SECRET` and `ENCRYPTION_KEY` (External
   Secrets, Sealed Secrets, ...), and a `compliance-engine-secrets` Secret with
   `DATABASE_URL` (the engine's own managed PostgreSQL), `AMQP_URL` and `JWT_SECRET`
   (same value as the bank's).
2. The `CHANGE-ME` placeholders replaced: database and broker hosts, CORS origin, SMTP,
   image registry/tag, Ingress host.
3. metrics-server (for the HPAs), an NGINX ingress controller and cert-manager, or the
   cluster's equivalents.

## How the pods behave

- **Probes.** All roles expose `/actuator/health/liveness` and `/readiness`. Workers run a
  web server on port 8081 for this and for `/actuator/prometheus` only; every other path is
  denied (`WorkerManagementSecurityConfig`).
- **Shutdown.** `preStop` waits 5 s so the pod leaves the Service endpoints, then Spring
  shuts down gracefully (`server.shutdown=graceful`): HTTP requests and in-flight messages
  finish, then the outbox relay stops.
- **Several replicas are safe.** Flyway takes a database lock when pods migrate at the same
  time; the outbox relay claims rows with `FOR UPDATE SKIP LOCKED`; consumers are idempotent;
  balance changes lock the account row; each scheduled banking job takes a ShedLock row, so
  it runs on one api replica only.
- **Security.** Non-root uid 10001, read-only root filesystem (writable `/tmp` only), no
  capabilities, RuntimeDefault seccomp.

## Messaging (first extraction slice)

Every message is an `EventEnvelope` (`eventId`, `eventType`, `version`, `occurredAt`,
`correlationId`, `causationId`, `payload`), stored in `outbox_events` with the business
change and sent by `OutboxRelay` after commit. An event counts as sent only when RabbitMQ
confirmed it and did not return it as unroutable; otherwise it stays in the outbox and is
retried with backoff (see `last_error`). Consumers record handled ids in
`processed_events` and skip duplicates. One flow shares a `correlationId`:

```sql
SELECT event_type, payload->>'correlationId', payload->>'causationId', published_at, attempts, last_error
FROM outbox_events ORDER BY created_at DESC LIMIT 20;
```

## Metrics

The dev overlay includes Prometheus and Grafana from [`observability/`](../observability),
the same dashboard, datasource and alert rules docker compose mounts. Prometheus finds the
pods through their `prometheus.io/*` annotations and gives them the job names the
dashboard expects (`nexwallet-api`, `nexwallet-workers`, `compliance-engine`, `rabbitmq`).
On a cluster created before the 18300/18909 mappings, use
`kubectl -n nexwallet port-forward svc/grafana 18300:3000` (and `svc/prometheus 18909:9090`),
or recreate it with `kind-up.sh --delete`.
