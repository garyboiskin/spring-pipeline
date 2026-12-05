# EKS Notes (Historical)

This file keeps older exploratory commands and operational notes that were previously in `README.md`.
Use `README.md` for the current canonical deployment path.

## Jenkins PR Pipeline Notes

- Jenkins job type: multibranch pipeline.
- Common plugins: `Pipeline`, `GitHub Branch Source`, `Git`.
- Typical pipeline behavior:
  - run `mvn -B clean verify`
  - archive `target/*.jar`
  - publish JUnit from `target/surefire-reports/*.xml`

## Image and ECR Notes

```sh
aws ecr list-images --repository-name springboot-eks --region us-east-2

aws ecr describe-images --repository-name springboot-eks --region us-east-2 \
  --query 'sort_by(imageDetails,&imagePushedAt)[].{Tags:imageTags,Pushed:imagePushedAt,SizeMB:imageSizeInBytes,Digest:imageDigest}' \
  --output table

# Check architecture in manifest list
docker buildx imagetools inspect 839670623406.dkr.ecr.us-east-2.amazonaws.com/springboot-eks:latest
```

## EKS Access / Troubleshooting Notes

```sh
aws eks update-kubeconfig --name spring-boot-cluster --region us-east-2

kubectl get svc spring-pipeline -o wide
kubectl get pods -l app=spring-pipeline -o wide
kubectl logs -f deployment/spring-pipeline -n default
```

`ImagePullBackOff` / `exec format error` usually indicates architecture mismatch (for example, arm64 image on amd64 nodes).

## RDS Notes

```sh
# Endpoint
aws rds describe-db-instances \
  --db-instance-identifier postgresdb \
  --region us-east-2 \
  --query "DBInstances[0].Endpoint.Address" \
  --output text

# DB name
aws rds describe-db-instances \
  --db-instance-identifier postgresdb \
  --region us-east-2 \
  --query "DBInstances[0].DBName" \
  --output text
```

```sh
# Example k8s DB secret
kubectl create secret generic db-secret \
  --from-literal=SPRING_DATASOURCE_USERNAME='postgres' \
  --from-literal=SPRING_DATASOURCE_PASSWORD='password'
```

## Safety Reminder

Prefer immutable image digests in deployments (`repo@sha256:...`) and avoid mutable `:latest` in production manifests.

