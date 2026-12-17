# spring-pipeline

A minimal Spring Boot REST API sample that handles GET and POST at `/api/requests`
and PUT, PATCH, and DELETE at `/api/requests/{customerId}`. POST, PUT, and PATCH
accept a JSON object; each response reports the HTTP method and the result.
For updates, the path ID identifies the customer even if the body contains an ID.

Run the application with Java 17 and Maven:

Test dev branch:

```sh
mvn spring-boot:run
```

Run with Docker:

```sh
docker build -t spring-pipeline .
docker run --rm -p 8081:8080 spring-pipeline
```

For example
```sh
curl http://localhost:8081/api/requests
curl -X POST http://localhost:8081/api/requests \
  -H 'Content-Type: application/json' \
  -d '{"firstName":"Mall","lastName":"Gibson","email":"mallgibson@example.com"}'
curl -X PUT http://localhost:8081/api/requests/1 \
  -H 'Content-Type: application/json' \
  -d '{"firstName":"Mall","lastName":"Gibson","email":"mall@example.com"}'
curl -X PATCH http://localhost:8081/api/requests/1 \
  -H 'Content-Type: application/json' \
  -d '{"firstName":"Mal"}'
curl -X DELETE http://localhost:8081/api/requests/1

mvn test
```

## API Docs

OpenAPI/Swagger endpoint docs are available at:

```text
http://localhost:8081/swagger-ui/index.html
http://localhost:8081/v3/api-docs
```

For AWS/EKS deployments, use the same paths on your ELB host:

```text
http://<your-elb-host>/swagger-ui/index.html
http://<your-elb-host>/v3/api-docs
```

## Kubernetes

Manifests are in `k8s/` (Deployment with 2 replicas and a LoadBalancer Service).
The app listens on port 8080 inside the container.

```sh
docker build -t spring-pipeline:latest .
kubectl apply -f k8s/
kubectl get pods -l app=spring-pipeline
kubectl port-forward svc/spring-pipeline 30080:8080
curl http://localhost:30080/api/requests
```

With minikube, run `minikube image load spring-pipeline:latest` first and use
`minikube service spring-pipeline --url` to get the URL.

## Current EKS deployment path (recommended)

Use this flow as the canonical deployment runbook.
For a full new-account bootstrap guide, see `AWS-setup.md`.

```sh
# 1) Build and push amd64 image
docker buildx build \
  --platform linux/amd64 \
  -t 839670623406.dkr.ecr.us-east-2.amazonaws.com/springboot-eks:amd64-fix \
  --push .

# 2) Resolve immutable digest for that tag
DIGEST=$(aws ecr describe-images \
  --repository-name springboot-eks \
  --region us-east-2 \
  --image-ids imageTag=amd64-fix \
  --query 'imageDetails[0].imageDigest' \
  --output text)

# 3) Deploy pinned digest
kubectl set image deployment/spring-pipeline \
  spring-pipeline=839670623406.dkr.ecr.us-east-2.amazonaws.com/springboot-eks@${DIGEST}

# 4) Verify rollout
kubectl rollout status deployment/spring-pipeline --timeout=300s
kubectl get pods -l app=spring-pipeline -o wide
```

## AWS/EKS reference notes (historical)
See detailed command history and notes in `docs/eks-notes.md`.

## Test JWT with curl

Use these commands to verify JWT authentication flow end-to-end.

Set your base URL:

```sh
# Local Maven run (default Spring Boot port)
export BASE_URL="http://localhost:8080"

# If you run the Docker command from this README, use this instead:
# export BASE_URL="http://localhost:8081"
```

1. Verify protected endpoint is blocked without a token:

```sh
curl -i "$BASE_URL/api/requests"
```

Expected: `401 Unauthorized`.

2. Request a JWT token:

```sh
curl -s -X POST "$BASE_URL/api/auth/token" \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"changeit"}'
```

Expected response shape:

```json
{"token":"<jwt_here>"}
```

3. Save token and call protected API:

Short `jq` one-liner (if `jq` is installed):

```sh
TOKEN=$(curl -s -X POST "$BASE_URL/api/auth/token" -H "Content-Type: application/json" -d '{"username":"admin","password":"changeit"}' | jq -r '.token')
```

```sh
TOKEN=$(curl -s -X POST "$BASE_URL/api/auth/token" \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"changeit"}' | sed -E 's/.*"token":"([^"]+)".*/\1/')

curl -i "$BASE_URL/api/requests" \
  -H "Authorization: Bearer $TOKEN"

# Create a new customer
curl -i -X POST "$BASE_URL/api/requests" \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"firstName":"Alice","lastName":"Smith","email":"alice@example.com"}'
  
  curl -i -X POST "$BASE_URL/api/requests" \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"firstName":"Gary","lastName":"Boriskin","email":"garyboriskin@example.com"}'

# Verify it was stored
curl -i "$BASE_URL/api/requests" \
  -H "Authorization: Bearer $TOKEN"
```

Expected: `200 OK`.

4. Optional negative checks:

```sh
# Invalid credentials -> 401
curl -i -X POST "$BASE_URL/api/auth/token" \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"wrong"}'

# Invalid token -> 401
curl -i "$BASE_URL/api/requests" \
  -H "Authorization: Bearer not-a-real-token"
```

## Create/rotate auth secret for JWT

Do not use an access token from `/api/auth/token` as `SECURITY_JWT_SECRET`.
`SECURITY_JWT_SECRET` must be a stable random signing key, while access tokens are short-lived client credentials.

```sh
kubectl delete secret auth-secret --ignore-not-found

JWT_SECRET="$(openssl rand -base64 64 | tr -d '\n')"

kubectl create secret generic auth-secret \
  --from-literal=SECURITY_JWT_SECRET="$JWT_SECRET" \
  --from-literal=SECURITY_AUTH_USERNAME='admin' \
  --from-literal=SECURITY_AUTH_PASSWORD='changeit'

# Apply deployment and restart pods to pick up secret updates
kubectl apply -f k8s/deployment.yaml
kubectl rollout restart deployment/spring-pipeline
kubectl rollout status deployment/spring-pipeline
```

## Troubleshooting: `exec format error` on EKS

If a pod shows `CrashLoopBackOff` and logs contain:

```text
exec /opt/java/openjdk/bin/java: exec format error
```

the image architecture does not match the node architecture (for example, `arm64` image on `amd64` EKS nodes).

1. Confirm node architecture:

```sh
kubectl get nodes -o jsonpath='{range .items[*]}{.metadata.name}{"  arch="}{.status.nodeInfo.architecture}{"\n"}{end}'
```

2. Build and push an `amd64` image:

```sh
docker buildx build \
  --platform linux/amd64 \
  -t 839670623406.dkr.ecr.us-east-2.amazonaws.com/springboot-eks:amd64-fix \
  --push .
```

3. Resolve digest and deploy pinned image:

```sh
DIGEST=$(aws ecr describe-images \
  --repository-name springboot-eks \
  --region us-east-2 \
  --image-ids imageTag=amd64-fix \
  --query 'imageDetails[0].imageDigest' \
  --output text)

kubectl set image deployment/spring-pipeline \
  spring-pipeline=839670623406.dkr.ecr.us-east-2.amazonaws.com/springboot-eks@${DIGEST}
```

4. Verify rollout and running image IDs:

```sh
kubectl rollout status deployment/spring-pipeline --timeout=300s
kubectl get pods -l app=spring-pipeline -o wide
kubectl get pods -l app=spring-pipeline \
  -o jsonpath='{range .items[*]}{.metadata.name}{"  "}{.status.containerStatuses[0].imageID}{"\n"}{end}'
```

## Test JWT with curl against AWS ELB URL

Use this section to test the deployed app on AWS using your ELB endpoint.

```sh
export REQUESTS_URL="http://a6746f810013843c0b78964fe860f43b-1703028323.us-east-2.elb.amazonaws.com/api/requests"
export AUTH_URL="http://a6746f810013843c0b78964fe860f43b-1703028323.us-east-2.elb.amazonaws.com/api/auth/token"
```

1. Verify protected endpoint is blocked without token:

```sh
curl -i "$REQUESTS_URL"
```

Expected: `401 Unauthorized`.

2. Request JWT token:

```sh
curl -s -X POST "$AUTH_URL" \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"changeit"}'
```

Expected response shape:

```json
{"token":"<jwt_here>"}
```

3. Save token, create a customer, and call the protected endpoint:

```sh
TOKEN=$(curl -s -X POST "$AUTH_URL" \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"changeit"}' | jq -r '.token')

curl -i "$REQUESTS_URL" \
  -H "Authorization: Bearer $TOKEN"

# Create a new customer in EKS
curl -i -X POST "$REQUESTS_URL" \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"firstName":"Alice","lastName":"Smith","email":"alice@example.com"}'

# Verify list after POST
curl -i "$REQUESTS_URL" \
  -H "Authorization: Bearer $TOKEN"
```

Expected: `200 OK`.

4. Optional negative checks:

```sh
# Invalid credentials -> 401
curl -i -X POST "$AUTH_URL" \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"wrong"}'

# Invalid token -> 401
curl -i "$REQUESTS_URL" \
  -H "Authorization: Bearer not-a-real-token"
```

Useful checks:

```sh
kubectl get svc spring-pipeline -o wide

aws ecr describe-images \
  --repository-name springboot-eks \
  --region us-east-2 \
  --image-ids imageTag=amd64-fix \
  --query 'imageDetails[0].imageDigest' \
  --output text
```


aws sts get-caller-identitygaryboriskin@Garys-MacBook-Air spring-pipeline % aws sts get-caller-identity
{
"UserId": "AIDA4HACE5SXEFBYAEOCU",
"Account": "839670623406",
"Arn": "arn:aws:iam::839670623406:user/GaryIAM"
}
arn:aws:iam::839670623406:user/GaryIAM

# 1. Create the access entry
aws eks create-access-entry \
--cluster-name spring-boot-cluster \
--principal-arn arn:aws:iam::839670623406:user/GaryIAM

# 2. Attach the view policy
aws eks associate-access-policy \
--cluster-name spring-boot-cluster \
--principal-arn arn:aws:iam::839670623406:user/GaryIAM \
--policy-arn arn:aws:eks::aws:cluster-access-policy/AmazonEKSAdminViewPolicy \
--access-scope type=cluster

# 3. Verify the access entry
aws eks describe-access-entry \
--cluster-name spring-boot-cluster \
--principal-arn arn:aws:iam::839670623406:user/GaryIAM

# 4. List associated access policies
aws eks list-associated-access-policies \
--cluster-name spring-boot-cluster \
--principal-arn arn:aws:iam::839670623406:user/GaryIAM
# 5. Update kubeconfig
aws eks update-kubeconfig --name spring-boot-cluster

aws iam update-login-profile \
--user-name GaryIAM \
--password 'TampPass' \
--password-reset-required

# If GaryIAM does NOT yet have console login enabled:
aws iam create-login-profile \
--user-name GaryIAM \
--password 'temppass' \
--password-reset-required

# Add swagger  to see  the endpoints and test them.  Add the following to application.properties:
1) Add OpenAPI dependency pom.xal
<dependency>
  <groupId>org.springdoc</groupId>
  <artifactId>springdoc-openapi-starter-webmvc-ui</artifactId>
  <version>2.6.0</version>
</dependency>
2) Add endpoint descriptions in RequestController
   In src/main/java/com/example/springpipeline/controller/RequestController.java, annotate methods, for example:
   @Operation(summary = "Get all customers", description = "Returns all customer records.")
   @ApiResponses({
   @ApiResponse(responseCode = "200", description = "Successful response"),
   @ApiResponse(responseCode = "401", description = "Unauthorized")
   })
   @GetMapping
   public Map<String, Object> get(
#Do the same for POST, PUT, PATCH, DELETE so each endpoint is documented.
3) Make docs endpoints accessible with your JWT security
   In your security config, allow these paths:
.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
4) ) Access docs
   For local app on port 8081:
   http://localhost:8081/swagger-ui/index.html
   http://localhost:8081/v3/api-docs
   For online (EKS/ELB), same paths on your host:
   http://<your-elb-host>/swagger-ui/index.html
   http://<your-elb-host>/v3/api-docs


