#!/bin/sh
# Creates (or reuses) a local kind cluster, builds the image, loads it into the cluster
# and deploys the dev overlay. Needs docker (or podman, see below), kind and kubectl on PATH.
#
# With podman: export KIND_EXPERIMENTAL_PROVIDER=podman, put a `docker` that runs podman
# on PATH (an alias does not reach this script), and on a rootless setup run the script
# inside a delegated scope so kind sees every cgroup controller:
#   systemd-run --user --scope -p Delegate=yes k8s/kind-up.sh
#   k8s/kind-up.sh            build + deploy
#   k8s/kind-up.sh --delete   delete the cluster
set -eu

CLUSTER="${KIND_CLUSTER:-nexwallet}"
# Fully qualified: podman would store a short name as localhost/..., which the cluster
# cannot find when a pod asks for nexwallet-backend:dev (docker.io/library/... to it).
IMAGE=docker.io/library/nexwallet-backend:dev
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
COMPLIANCE_IMAGE=docker.io/library/compliance-engine:dev
# Same default as docker-compose.yaml: ~/…/nex-kernel/nex-compliance next to nex-wallet.
COMPLIANCE_ROOT="${COMPLIANCE_ENGINE_DIR:-$ROOT/../../nex-compliance}"

if [ "${1:-}" = "--delete" ]; then
  kind delete cluster --name "$CLUSTER"
  exit 0
fi

if ! kind get clusters | grep -qx "$CLUSTER"; then
  kind create cluster --name "$CLUSTER" --config "$ROOT/k8s/overlays/dev/kind-config.yaml"
fi
kubectl config use-context "kind-$CLUSTER" >/dev/null

docker build --target prod -t "$IMAGE" "$ROOT"
kind load docker-image "$IMAGE" --name "$CLUSTER"
# The compliance-engine lives next to this repository; the bank needs it to move money.
docker build -t "$COMPLIANCE_IMAGE" "$COMPLIANCE_ROOT"
kind load docker-image "$COMPLIANCE_IMAGE" --name "$CLUSTER"

kubectl apply -k "$ROOT/k8s/overlays/dev"
# The image tag does not change between builds, so restart to pick up the new image.
kubectl -n nexwallet rollout restart deployment/api deployment/transaction-worker deployment/transfer-worker \
  deployment/compliance-engine
kubectl -n nexwallet rollout status statefulset/postgres --timeout=180s
kubectl -n nexwallet rollout status statefulset/compliance-postgres --timeout=180s
kubectl -n nexwallet rollout status statefulset/rabbitmq --timeout=180s
for d in prometheus grafana; do
  kubectl -n nexwallet rollout status "deployment/$d" --timeout=180s
done
for d in api transaction-worker transfer-worker compliance-engine; do
  kubectl -n nexwallet rollout status "deployment/$d" --timeout=300s
done

echo
echo "API:     http://localhost:18080   (Swagger: http://localhost:18080/swagger-ui)"
echo "Mailpit: http://localhost:18025"
echo "Compliance engine: http://localhost:18090   (/kyc, /compliance)"
echo "Grafana: http://localhost:18300   (admin / admin, dashboard NexWallet)"
echo "Prometheus: http://localhost:18909"
