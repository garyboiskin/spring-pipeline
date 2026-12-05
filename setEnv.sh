
#!/usr/bin/env zsh

# Export AWS and EKS environment variables
export AWS_PROFILE="mgmt-sso"
export AWS_REGION="us-east-1"
export AWS_ACCOUNT_ID="756721308072"
export CLUSTER_NAME="spring-boot-cluster"
export ECR_REPO="springboot-eks"

# Optional: Print confirmation to verify values
echo "Environment variables loaded:"
echo "  AWS_PROFILE:    $AWS_PROFILE"
echo "  AWS_REGION:     $AWS_REGION"
echo "  AWS_ACCOUNT_ID: $AWS_ACCOUNT_ID"
echo "  CLUSTER_NAME:   $CLUSTER_NAME"
echo "  ECR_REPO:       $ECR_REPO"
#export AWS_PROFILE=mgmt-sso
#export AWS_REGION=us-east-1
#export AWS_ACCOUNT_ID=756721308072
#export CLUSTER_NAME=spring-boot-cluster
#export ECR_REPO=springboot-eks