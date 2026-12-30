#!/usr/bin/env bash
# Builds everything and runs it on a local Kubernetes cluster (kind).
# Needs Java 21, Maven, Node.js, Docker, kind and kubectl.
set -euo pipefail
cd "$(dirname "$0")"
(cd web && npm ci && npm run build)
(cd service && mvn -q -B package -DskipTests)
docker build -t rules-engine:local .
kind get clusters | grep -qx rules || kind create cluster --name rules --wait 120s
kubectl config use-context kind-rules
kind load docker-image --name rules rules-engine:local
kubectl get secret postgres >/dev/null 2>&1 || kubectl create secret generic postgres --from-literal=password="$(openssl rand -hex 16)"
kubectl apply -f k8s/postgres.yaml
kubectl rollout status statefulset/postgres --timeout=180s
kubectl apply -f k8s/app.yaml
kubectl rollout status deployment/rules-engine --timeout=180s
echo "Now run: kubectl port-forward service/rules-engine 8080:8080   then open http://localhost:8080"
