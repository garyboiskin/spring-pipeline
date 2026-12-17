# AWS account setup for `spring-pipeline`

This runbook documents how to bootstrap a **new AWS account** (for example, account owner email `garyboriskin1@gmail.com`) and deploy this application.

## 0) What this guide configures

- AWS CLI access for the new account
- Amazon ECR repo for container images
- Amazon EKS cluster for Kubernetes deployment
- PostgreSQL on Amazon RDS
- Kubernetes secrets expected by this app
- First deploy + smoke test

Plan: switch CLI to Management account SSO role, verify identity, then proceed with deployment using that account ID.

aws configure sso --profile mgmt-sso
When prompted:
Choose account: 756721308072 (Gary-Borr-Team Management Account)
Choose role: AccountFullAccessRole
Default region: us-east-2
Output: json

When prompted:
Choose account: 756721308072 (Gary-Borr-Team Management Account)
Choose role: AccountFullAccessRole
Default region: us-east-1
Output: json

aws configure list-profiles


Acttivate it for this shell:`
garyboriskin@Garys-MacBook-Air spring-pipeline % aws configure sso --profile mgmt-sso
SSO session name (Recommended): Gary-Borr-Team-session
SSO start URL [None]: https://ssoins-72232fe8e5004859.portal.us-east-1.app.aws/start
SSO region [None]: us-east-1
SSO registration scopes [sso:account:access]: press enter

garyboriskin@Garys-MacBook-Air spring-pipeline % aws configure sso --profile mgmt-sso
SSO session name (Recommended): Gary-Borr-Team-session
SSO start URL [None]: https://ssoins-72232fe8e5004859.us-east-1.portal.amazonaws.com
SSO region [None]: us-east-1
SSO registration scopes [sso:account:access]:
Attempting to open your default browser. If the browser does not open, open the following URL.
If you are unable to open the URL on this device, run this command again with the '--use-device-code' option.

https://oidc.us-east-1.amazonaws.com/authorize?response_type=code&client_id=gFfMSUsIPp-RtnxwodOPQnVzLWVhc3QtMQ&redirect_uri=http%3A%2F%2F127.0.0.1%3A63287%2Foauth%2Fcallback&state=2116bb96-c53a-4010-9a2c-887f11f8d55e&code_challenge_method=S256&scopes=sso%3Aaccount%3Aaccess&code_challenge=d60qzD2mds6RFwTQOtYIFb6CDq6_8Tf3iDWJp7Ywbyw


aws: [ERROR]: No AWS accounts are available to you.

I can authenticate to IAM Identity Center, but AWS CLI returns:
"No AWS accounts are available to you."

Please assign my identity (user/group) in IAM Identity Center to:
- Account: 756721308072 (Management) and 904306877765 (Blank Canvas)
- Permission set: BootstrapAdmin (or AccountFullAccessRole / equivalent admin role)

#GB inAWS IAM Identity center enabled multiple accounts and permission sets, Created permission set for
AdministratorAccess ,  then added garyboriskin2@gmail.com to the three accounts with that permission set.  Now I can run aws sso login and get a valid identity.


---

## 1) Create and secure the new AWS account

1. Create the account in AWS using `garyboriskin2@gmail.com`.
2. Immediately secure the root user:
   - Do not use root for daily work
3. Create an admin principal for bootstrap (IAM user or IAM Identity Center permission set).

> If this account is inside AWS Organizations, check whether Service Control Policies (SCPs) block IAM actions.

### 1.1 Option A (recommended): IAM Identity Center admin access

Use this when your org uses SSO/federation.

Important: in an AWS Organizations setup, Identity Center is usually managed in the
Management account or a Delegated Admin account. Do not try to create an
Identity Center instance in the workload account (for example `Blank Canvas`) if
SCPs block `sso:CreateInstance`.

1. Sign in to the account that administers Identity Center (for example, `Gary-Borr-Team Identity Delegated Admin`).
2. Open **IAM Identity Center** and create (or reuse) a permission set for bootstrap (for example, `BootstrapAdmin`) with `AdministratorAccess`.
3. Assign that permission set to your identity/group for the workload account (for example, `Blank Canvas`).
4. Sign in via the AWS access portal URL and select the workload account + permission set.
5. Verify identity in terminal after SSO login:

```sh
list all existing sso profiles
 aws configure list-profiles

aws configure sso --profile spring-pipeline-new
aws sso login --profile spring-pipeline-new
to log out run ssh:
aws sso logout
aws sts get-caller-identity --profile mgmt-sso

aws sts get-caller-identity --profile spring-pipeline-new
```

Use this profile for all remaining commands in this runbook.

### 1.2 Option B: IAM user admin access (standalone account)

Use this when Identity Center is not in use.

1. Create IAM user (for example, `bootstrap-admin`) with:
   - Console access enabled
   - Programmatic access enabled
2. Attach `AdministratorAccess` temporarily for bootstrap.
3. Complete first login password reset.
4. Create an access key for CLI use, then configure local profile:

```sh
aws configure --profile spring-pipeline-new
aws sts get-caller-identity --profile spring-pipeline-new
```

After initial infrastructure is ready, replace broad admin permissions with least-privilege roles/policies.

---

## 2) Local prerequisites

Install and verify:

- `aws` CLI v2
- `kubectl`
- `docker` with `buildx`
- `eksctl` (recommended for quick cluster creation)

```sh
aws --version
kubectl version --client
docker buildx version
eksctl version
```

---

## 3) Configure AWS CLI for the new account

Preferred (Identity Center / SSO profile):

```sh
aws configure sso --profile spring-pipeline-new
aws sso login --profile spring-pipeline-new
aws sts get-caller-identity --profile spring-pipeline-new
```

Alternative (access key profile):

```sh
aws configure --profile spring-pipeline-new

aws sts get-caller-identity --profile spring-pipeline-new
```

The `Account` value from `get-caller-identity` is your new `AWS_ACCOUNT_ID`.

Set reusable shell variables:

```sh
export AWS_PROFILE=spring-pipeline-new
export AWS_REGION=us-east-1
export AWS_ACCOUNT_ID="<your-new-account-id>" 756721308072
export CLUSTER_NAME="spring-boot-cluster"
export ECR_REPO="springboot-eks"
```

---

## 4) Create ECR repository

```sh
aws ecr create-repository \
  --repository-name "$ECR_REPO" \
  --region "$AWS_REGION" \
  --profile "$AWS_PROFILE"
```

If it already exists:

```sh
aws ecr describe-repositories \
  --repository-names "$ECR_REPO" \
  --region "$AWS_REGION" \
  --profile "$AWS_PROFILE"
```

show available repos
```shell
 aws ecr describe-repositories --region us-east-1
 aws ecr describe-repositories --region us-east-1 --query 'repositories[*].{Name:repositoryName,URI:repositoryUri}' --output table

 
```

---

## 5) Create EKS cluster (eksctl path)

```sh
eksctl create cluster \
  --name "$CLUSTER_NAME" \
  --region "$AWS_REGION" \
  --version 1.32 \
  --nodegroup-name standard-workers \
  --node-type t3.medium \
  --nodes 2 \
  --nodes-min 2 \
  --nodes-max 4 \
  --managed \
  --profile "$AWS_PROFILE"
```

list clusters 
```shell
aws eks list-clusters --region us-east-1
aws eks describe-cluster --name spring-boot-cluster --region us-east-1

```

Update kubeconfig:

```sh
aws eks update-kubeconfig \
  --name "$CLUSTER_NAME" \
  --region "$AWS_REGION" \
  --profile "$AWS_PROFILE"

kubectl get nodes
```

---

## 6) Create PostgreSQL (RDS)


1. Get EKS VPC, Subnets, and Cluster Security Group

Run this query to output the exact networking details attached to your EKS cluster:
bash

```shell
aws eks describe-cluster \
--name "$CLUSTER_NAME" \
--query "cluster.resourcesVpcConfig.{VPC:vpcId,Subnets:subnetIds,ClusterSecurityGroup:clusterSecurityGroupId,AdditionalSecurityGroups:securityGroupIds}" \
--region "$AWS_REGION" \
--profile "$AWS_PROFILE"

{
    "VPC": "vpc-00b22c8a2f0a9b052",
    "Subnets": [
        "subnet-00fe2427f2fa79249",
        "subnet-07bd8fd31dbea2723",
        "subnet-09437cbad8ffd980e",
        "subnet-0c39c9a85d188407b"
    ],
    "ClusterSecurityGroup": "sg-0e1d2eb3506bd3b76",
    "AdditionalSecurityGroups": [
        "sg-06a9675da8c134b72"
    ]
}

find two private subnets
  aws ec2 describe-subnets \
  --subnet-ids <SUBNET_ID_1> <SUBNET_ID_2> <SUBNET_ID_3> <SUBNET_ID_4> \
  --query "Subnets[*].{ID:SubnetId,AZ:AvailabilityZone,CIDR:CidrBlock,PublicIP:MapPublicIpOnLaunch,Name:Tags[?Key=='Name']|[0].Value,ELBTag:Tags[?Key=='kubernetes.io/role/elb']|[0].Key,InternalELBTag:Tags[?Key=='kubernetes.io/role/internal-elb']|[0].Key}" \
  --output table \
  --region "$AWS_REGION" \
  --profile "$AWS_PROFILE"
  
    aws ec2 describe-subnets \
  --subnet-ids subnet-00fe2427f2fa79249 subnet-07bd8fd31dbea2723 subnet-09437cbad8ffd980e subnet-0c39c9a85d188407b \
  --query "Subnets[*].{ID:SubnetId,AZ:AvailabilityZone,CIDR:CidrBlock,PublicIP:MapPublicIpOnLaunch,Name:Tags[?Key=='Name']|[0].Value,ELBTag:Tags[?Key=='kubernetes.io/role/elb']|[0].Key,InternalELBTag:Tags[?Key=='kubernetes.io/role/internal-elb']|[0].Key}" \
  --output table \
  --region "$AWS_REGION" \
  --profile "$AWS_PROFILE"
  
  |                                                                                          DescribeSubnets                                                                                         |
+------------+------------------+-------------------------+---------------------------+----------------------------------+------------------------------------------------------------+------------+
|     AZ     |      CIDR        |         ELBTag          |            ID             |         InternalELBTag           |                           Name                             | PublicIP   |
+------------+------------------+-------------------------+---------------------------+----------------------------------+------------------------------------------------------------+------------+
|  us-east-1a|  192.168.0.0/19  |  kubernetes.io/role/elb |  subnet-07bd8fd31dbea2723 |  None                            |  eksctl-spring-boot-cluster-cluster/SubnetPublicUSEAST1A   |  True      |
|  us-east-1c|  192.168.32.0/19 |  kubernetes.io/role/elb |  subnet-00fe2427f2fa79249 |  None                            |  eksctl-spring-boot-cluster-cluster/SubnetPublicUSEAST1C   |  True      |
|  us-east-1c|  192.168.96.0/19 |  None                   |  subnet-0c39c9a85d188407b |  kubernetes.io/role/internal-elb |  eksctl-spring-boot-cluster-cluster/SubnetPrivateUSEAST1C  |  False     |
|  us-east-1a|  192.168.64.0/19 |  None                   |  subnet-09437cbad8ffd980e |  kubernetes.io/role/internal-elb |  eksctl-spring-boot-cluster-cluster/SubnetPrivateUSEAST1A  |  False  


Step A: Create a DB Subnet Group

Replace <SUBNET_ID_1> subnet-0c39c9a85d188407b and <SUBNET_ID_2> subnet-09437cbad8ffd980e with two private
 ( use publis subnets to be able to connect to db instance from terminal psql )subnets (in different Availability Zones) from Step 1:
bash
aws rds create-db-subnet-group \
  --db-subnet-group-name my-eks-db-subnet-group \
  --db-subnet-group-description "Private subnets for EKS RDS" \
  --subnet-ids "<SUBNET_ID_1>" "<SUBNET_ID_2>" \
  --region "$AWS_REGION" \
  --profile "$AWS_PROFILE"
  
  # private subnets
  aws rds create-db-subnet-group \
  --db-subnet-group-name my-eks-db-subnet-group \
  --db-subnet-group-description "Private subnets for EKS RDS" \
  --subnet-ids "subnet-0c39c9a85d188407b" "subnet-09437cbad8ffd980e" \
  --region "$AWS_REGION" \
  --profile "$AWS_PROFILE"
  
  #public subnets
  
    aws rds create-db-subnet-group \
  --db-subnet-group-name my-eks-db-subnet-group \
  --db-subnet-group-description "Private subnets for EKS RDS" \
  --subnet-ids "subnet-07bd8fd31dbea2723" "subnet-00fe2427f2fa79249" \
  --region "$AWS_REGION" \
  --profile "$AWS_PROFILE"
  
  
  # delete subnet group
  aws rds delete-db-subnet-group \
  --db-subnet-group-name my-eks-db-subnet-group \
  --region us-east-1
  
  
Step B: Create a Security Group for PostgreSQL

Replace <VPC_ID> with your VPC ID from Step 1. This command creates the security group and saves its new ID into a shell variable ($RDS_SG_ID):
bash
RDS_SG_ID=$(aws ec2 create-security-group \
  --group-name eks-postgres-sg \
  --description "Allow PostgreSQL access from EKS nodes" \
  --vpc-id "<VPC_ID>" \
  --query "GroupId" \
  --output text \
  --region "$AWS_REGION" \
  --profile "$AWS_PROFILE")
  
  RDS_SG_ID=$(aws ec2 create-security-group \
  --group-name eks-postgres-sg \
  --description "Allow PostgreSQL access from EKS nodes" \
  --vpc-id "vpc-00b22c8a2f0a9b052" \
  --query "GroupId" \
  --output text \
  --region "$AWS_REGION" \
  --profile "$AWS_PROFILE")

echo "Created RDS Security Group: $RDS_SG_ID"

Created RDS Security Group: sg-060bc645e7b73e9cb



Step C: Allow EKS Nodes to Connect to PostgreSQL

Replace <EKS_CLUSTER_SG_ID> with the ClusterSecurityGroup ID  sg-0e1d2eb3506bd3b76 from Step 1. This opens port 5432 strictly for traffic coming from your EKS cluster:

```bash
aws ec2 authorize-security-group-ingress \
  --group-id "$RDS_SG_ID" \
  --protocol tcp \
  --port 5432 \
  --source-group "<EKS_CLUSTER_SG_ID>" \
  --region "$AWS_REGION" \
  --profile "$AWS_PROFILE"
  
  aws ec2 authorize-security-group-ingress \
  --group-id "$RDS_SG_ID" \
  --protocol tcp \
  --port 5432 \
  --source-group "sg-0e1d2eb3506bd3b76" \
  --region "$AWS_REGION" \
  --profile "$AWS_PROFILE"
  
  se code with caution.

3. Launch Your PostgreSQL Instance

Now that my-eks-db-subnet-group and $RDS_SG_ID are ready, you can run the RDS creation command using your newly created security group:
```bash
aws rds create-db-instance \
  --db-instance-identifier my-postgres-db \
  --db-instance-class db.t4g.micro \
  --engine postgres \
  --engine-version 16.4 \
  --master-username postgres \
  --master-user-password "password" \
  --allocated-storage 20 \
  --storage-type gp3 \
  --vpc-security-group-ids "$RDS_SG_ID" \
  --db-subnet-group-name my-eks-db-subnet-group \
  --no-publicly-accessible \
  --backup-retention-period 7 \
  --region "$AWS_REGION" \
  --profile "$AWS_PROFILE"
  
  #  delete delete-db-instance  Without a final snapshot
aws rds delete-db-instance \
  --db-instance-identifier my-postgres-db \
  --skip-final-snapshot \
  --region us-east-1
  
  # ist db instances 
  aws rds describe-db-instances --region us-east-1 \
  --query 'DBInstances[*].{ID:DBInstanceIdentifier,Status:DBInstanceStatus,Engine:Engine,Version:EngineVersion,Class:DBInstanceClass,Storage:AllocatedStorage}' \
  --output table
  
  |                               DescribeDBInstances                              |
+--------------+-----------+-----------------+-----------+-----------+-----------+
|     Class    |  Engine   |       ID        |  Status   |  Storage  |  Version  |
+--------------+-----------+-----------------+-----------+-----------+-----------+
|  db.t4g.micro|  postgres |  my-postgres-db |  deleting |  20       |  16.4     |
  
  You can identify which of your EKS subnets are private versus public by checking their tags and IP mapping settings using the aws ec2 describe-subnets command.
  ```bash
  aws ec2 describe-subnets \
  --subnet-ids <SUBNET_ID_1> <SUBNET_ID_2> <SUBNET_ID_3> <SUBNET_ID_4> \
  --query "Subnets[*].{ID:SubnetId,AZ:AvailabilityZone,CIDR:CidrBlock,PublicIP:MapPublicIpOnLaunch,Name:Tags[?Key=='Name']|[0].Value,ELBTag:Tags[?Key=='kubernetes.io/role/elb']|[0].Key,InternalELBTag:Tags[?Key=='kubernetes.io/role/internal-elb']|[0].Key}" \
  --output table \
  --region "$AWS_REGION" \
  --profile "$AWS_PROFILE"

How to read the output

Look at the columns in the generated table to pick your two private subnets:
• InternalELBTag is kubernetes.io/role/internal-elb: This is a private subnet.
• ELBTag is kubernetes.io/role/elb: This is a public subnet.


Create a PostgreSQL instance (console or CLI), then capture:

- RDS endpoint host (example: `mydb.xxxxx.us-east-2.rds.amazonaws.com`)
- DB name (this app currently uses `postgres`)
- DB username and password

Build JDBC URL:

```sh
export DB_JDBC_URL="jdbc:postgresql://<rds-endpoint>:5432/postgres"
export DB_USER="postgres"
export DB_PASSWORD="<strong-password>"

   to get rds-endpoint
aws rds describe-db-instances \
  --db-instance-identifier <your-db-instance-id> \
  --query "DBInstances[0].Endpoint.Address" \
  --output text
  
  # to get rds-endpoint
  aws rds describe-db-instances \
  --db-instance-identifier my-postgres-db \
  --query "DBInstances[0].Endpoint.Address" \
  --output text
  
  # old my-postgres-db.c4xo6eyg055z.us-east-1.rds.amazonaws.coms
  my-postgres-db.c4xo6eyg055z.us-east-1.rds.amazonaws.com

export DB_JDBC_URL="jdbc:postgresql://<rds-endpoint>:5432/postgres"
#export DB_USER="postgres"
export DB_USER="postgres"
export DB_PASSWORD="password"

export DB_JDBC_URL="jdbc:postgresql://my-postgres-db.c4xo6eyg055z.us-east-1.rds.amazonaws.com:5432/postgres"
export DB_JDBC_URL="jdbc:postgresql://my-postgres-db.c4xo6eyg055z.us-east-1.rds.amazonaws.com:5432/postgres"
export DB_USER="postgres"
export DB_PASSWORD="password"
```

---

## 7) Create Kubernetes secrets required by this app

This app expects two secrets referenced by `k8s/deployment.yaml`:

- `db-secret`: `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`
- `auth-secret`: `SECURITY_JWT_SECRET`, `SECURITY_AUTH_USERNAME`, `SECURITY_AUTH_PASSWORD`

```sh
kubectl create secret generic db-secret \
  --from-literal=SPRING_DATASOURCE_USERNAME= \
  --from-literal=SPRING_DATASOURCE_PASSWORD= \
  --dry-run=client -o yaml | kubectl apply -f -

JWT_SECRET="$(openssl rand -base64 64 | tr -d '\n')"

kubectl create secret generic auth-secret \
  --from-literal=SECURITY_JWT_SECRET="$JWT_SECRET" \
  --from-literal=SECURITY_AUTH_USERNAME= \
  --from-literal=SECURITY_AUTH_PASSWORD= \
  --dry-run=client -o yaml | kubectl apply -f -
```

---
Step 1 — Enable Public Accessibility on the RDS Instance
aws rds modify-db-instance \
--db-instance-identifier my-postgres-db \
--publicly-accessible \
--apply-immediately \
--region us-east-1

Step 2 — Add an Inbound Rule to the Security Group
Allow your machine's IP on port 5432 in the eks-postgres-sg security group:

# Replace with your actual public IP
MY_IP=$(curl -s https://checkip.amazonaws.com)

aws ec2 authorize-security-group-ingress \
--group-id sg-060bc645e7b73e9cb \
--protocol tcp \
--port 5432 \
--cidr ${MY_IP}/32 \
--region us-east-1

Step 3 — Connect via psql (macOS)
Once the instance finishes modifying (status returns to available):

psql -h my-postgres-db.c4xo6eyg055z.us-east-1.rds.amazonaws.com \
-p 5432 \
-U postgres \
-d my-postgres-db


CREATE TABLE customer (
customer_id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
first_name VARCHAR(255) NOT NULL,
last_name VARCHAR(255) NOT NULL,
email VARCHAR(255) NOT NULL,
created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

endpoint
my-postgres-db.c4xo6eyg055z.us-east-1.rds.amazonaws.com


run source ./setEnv.sh to set up the environment variables for the new account, including DB_JDBC_URL, DB_USER, and DB_PASSWORD.

## 8) Build and push amd64 image to new account ECR

```sh
aws ecr get-login-password --region "$AWS_REGION" --profile "$AWS_PROFILE" | \
  docker login --username AWS --password-stdin "$AWS_ACCOUNT_ID.dkr.ecr.$AWS_REGION.amazonaws.com"

docker buildx build \
  --platform linux/amd64 \
  -t "$AWS_ACCOUNT_ID.dkr.ecr.$AWS_REGION.amazonaws.com/$ECR_REPO:amd64-fix" \
  --push .
```

docker buildx build \
--platform linux/amd64 \
-t "756721308072.dkr.ecr.$AWS_REGION.amazonaws.com/springboot-eks:amd64-fix" \
--push .

#Verify the Push Succeeded
#After the build, confirm the image landed in ECR:

aws ecr describe-images \
--repository-name "$ECR_REPO" \
--region "$AWS_REGION" \
--query 'imageDetails[*].[imageTags[0], imageSizeInBytes, imagePushedAt]' \
--output table


# Save the JSON above to policy.json. to remove old images from ECR, then:

aws ecr put-lifecycle-policy \
--repository-name "springboot-eks" \
--lifecycle-policy-text "file://policy.json" \
--region us-east-1

#Resolve immutable digest:

```sh
DIGEST=$(aws ecr describe-images \
  --repository-name "$ECR_REPO" \
  --region "$AWS_REGION" \
  --profile "$AWS_PROFILE" \
  --image-ids imageTag=amd64-fix \
  --query 'imageDetails[0].imageDigest' \
  --output text)

echo "$DIGEST"


This command retrieves the image digest (SHA256) for the amd64-fix tag in your springboot-eks repository. Here's what each part does:

DIGEST=$(aws ecr describe-images \
  --repository-name "$ECR_REPO" \        # springboot-eks
  --region "$AWS_REGION" \               # us-east-1
  --profile "$AWS_PROFILE" \
  --image-ids imageTag=amd64-fix \       # filter to this specific tag
  --query 'imageDetails[0].imageDigest' \ # extract just the digest field
  --output text)                          # plain string, no JSON quotes

echo "$DIGEST"
```
echo "$DIGEST"
sha256:a4dde0b3f66255e8492f8073fa5c1df984fcddb4fab41cc42e800fe18361d720
image:  756721308072.dkr.ecr.us-east-1.amazonaws.com/springboot-eks@sha256:a4dde0b3f66255e8492f8073fa5c1df984fcddb4fab41cc42e800fe18361d720

---

to get aws_account-id run
```shell
garyboriskin@Garys-MacBook-Air spring-pipeline % aws sts get-caller-identity
{
"UserId": "AROA3AMA22GUDOWMRRYO2:garyboriskin2@gmail.com",
"Account": "756721308072",
"Arn": "arn:aws:sts::756721308072:assumed-role/AWSReservedSSO_AccountFullAccessRolePermission_1fd4006ba0ed9094/garyboriskin2@gmail.com"
```

## 9) Update deployment settings for the new account

Before apply, update `k8s/deployment.yaml` values:

- `image:` -> use new account ECR image with digest
- `SPRING_DATASOURCE_URL` -> use your new RDS JDBC URL

Then deploy to EKS:

```sh
kubectl apply -f k8s/
kubectl get deploy,svc -l app=spring-pipeline -o wide

# Check the secrets
kubectl get secret db-secret
kubectl get secret auth-secret

These three commands deploy and verify your Spring Boot application on Kubernetes. Here's a breakdown:

kubectl apply -f k8s/deployment.yaml
#Applies your Kubernetes manifest — creates or updates the spring-pipeline deployment, service, configmaps, etc. defined in the file.

If the resource doesn't exist → creates it
If it already exists → patches only what changed (declarative)
Tip: make sure the image in deployment.yaml references your freshly pushed ECR image, e.g.:
image: 756721308072.dkr.ecr.us-east-1.amazonaws.com/springboot-eks:amd64-fix


kubectl rollout restart deployment/spring-pipeline

#Forces a rolling restart of all pods in the deployment, even if the manifest didn't change. This is useful when:

The image tag is the same (e.g. latest) but the underlying image was updated in ECR
You need to pick up new environment variables or secrets
You want to cycle pods without downtime
It works by adding a kubectl.kubernetes.io/restartedAt annotation to the pod template, triggering a new rollout.


kubectl rollout status deployment/spring-pipeline --timeout=300s

Watches the rollout and blocks until it completes or times out (5 minutes here). Output will look like:


#kubectl set image deployment/spring-pipeline \
#  spring-pipeline="$AWS_ACCOUNT_ID.dkr.ecr.$AWS_REGION.amazonaws.com/$ECR_REPO@$DIGEST"
#
#kubectl set env deployment/spring-pipeline \
#  SPRING_DATASOURCE_URL="$DB_JDBC_URL"

kubectl rollout status deployment/spring-pipeline --timeout=300s

#Quickly check the status of your pods and service:
kubectl get pods -l app=spring-pipeline -o wide
kubectl get svc spring-pipeline -o wide
kubectl describe deployment spring-pipeline
kubectl logs -l app=spring-pipeline --tail=100

Optional quick runtime checks:

kubectl get svc spring-pipeline -o wide

# Test connectivity directly from a pod
kubectl exec -it spring-pipeline-84ff79d44f-89ldk -- \
  sh -c "nc -zv <rds-endpoint> 5432"
  kubectl exec -it spring-pipeline-84ff79d44f-89ldk -- \
  sh -c "nc -zv my-postgres-db.c4xo6eyg055z.us-east-1.rds.amazonaws.com 5432"
  
  my-postgres-db.c4xo6eyg055z.us-east-1.rds.amazonaws.com
  my-postgres-db.c4xo6eyg055z.us-east-1.rds.amazonaws.com
  
  #get rds-endpoint
  garyboriskin@Garys-MacBook-Air spring-pipeline % aws rds describe-db-instances \
  --db-instance-identifier my-postgres-db \
  --region us-east-1 \
  --query 'DBInstances[0].Endpoint.Address' \
  --output text
my-postgres-db.c4xo6eyg055z.us-east-1.rds.amazonaws.com
```

---

## 10) Smoke test through ELB

```sh
ELB_HOST=$(kubectl get svc spring-pipeline -o jsonpath='{.status.loadBalancer.ingress[0].hostname}')
export REQUESTS_URL="http://$ELB_HOST/api/requests"
export AUTH_URL="http://$ELB_HOST/api/auth/token"

export ELB_HOST="a8b79da20985c4e738030be1005ccfcb-1192033460.us-east-1.elb.amazonaws.com"
export REQUESTS_URL="http://a8b79da20985c4e738030be1005ccfcb-1192033460.us-east-1.elb.amazonaws.com/api/requests"
export AUTH_URL="http://a8b79da20985c4e738030be1005ccfcb-1192033460.us-east-1.elb.amazonaws.com/api/auth/token"

curl -i "$REQUESTS_URL"
Expected:
- No token: `401`
TOKEN=$(curl -s -X POST "$AUTH_URL" -H "Content-Type: application/json" -d '{"username":"admin","password":"changeit"}' | jq -r '.token')
curl -i "$REQUESTS_URL" -H "Authorization: Bearer $TOKEN"
```

Expected:
- Valid token: `200`

---

## 11) Optional: Jenkins alignment

If you use Jenkins deploy stage, update these to match the new account:

- `AWS_REGION`
- `AWS_ACCOUNT_ID`
- `CLUSTER_NAME`
- `ECR_REPO`

These live in `Jenkinsfile` under `environment`.

## create IAM user GaryIAM in AWS
add permission to the user GaryIAM to access ECR and EKS cluster, and add the user to the group with AdministratorAccess policy attached. SEARCH ADD  two Permissions policies
AmazonEKSClusterPolicy
AmazonEC2ContainerRegistryPowerUser
Add two inline policies to the user GaryIAM to allow access to EKS cluster and ECR repository. The inline policies should look like this:
{
"Version": "2012-10-17",
"Statement": [
{
"Effect": "Allow",
"Action": [
"eks:DescribeCluster",
"eks:ListClusters",
"eks:AccessKubernetesApi"
],
"Resource": "arn:aws:eks:us-east-1:756721308072:cluster/spring-boot-cluster"
}
]
}
-------------------------------

{
"Version": "2012-10-17",
"Statement": [
{
"Effect": "Allow",
"Action": [
"iam:CreateAccessKey",
"iam:DeleteAccessKey",
"iam:ListAccessKeys",
"iam:UpdateAccessKey"
],
"Resource": "arn:aws:iam::756721308072:user/GaryIAM"
}
]
}
# Create access key for the user GaryIAM in. AWS and copy the the key id and secret access key to the local machine. Then update Jenkins > manage> Credentials > ams_creds with new key id and secret access key.

# Get ARN for GaryIAM in AWS console IAM>IAM users> GaryIAM> Summary> ARN: arn:aws:iam::756721308072:user/GaryIAM
# Create access-entry GaryIAM
aws eks create-access-entry \
--cluster-name spring-boot-cluster \
--principal-arn arn:aws:iam::756721308072:user/GaryIAM \
--region us-east-1

If it says already exists, continue.
# Set up access policy for GaryIAM to access the EKS cluster spring-boot-cluster
aws eks associate-access-policy \
--cluster-name spring-boot-cluster \
--principal-arn arn:aws:iam::756721308072:user/GaryIAM \
--policy-arn arn:aws:eks::aws:cluster-access-policy/AmazonEKSClusterAdminPolicy \
--access-scope type=cluster \
--region us-east-1




---

## 12) Common pitfalls

- SCP denied actions:
  - Symptom: `AccessDenied` with `explicit deny in a service control policy`.
  - Cause: IAM policies cannot override SCP denies.
  - Fix: request the Org admin to update the SCP or use the delegated-admin flow for that service.
- `exec format error` on pods:
  - Build and push `linux/amd64` images (already shown above).
- `AccessDenied` for IAM actions:
  - Check SCPs in AWS Organizations.
- Deployment uses old image:
  - Use immutable digest (`@sha256:...`) and verify pod image IDs.
- JWT failures after secret rotation:
  - Restart deployment so pods load updated `auth-secret`.


