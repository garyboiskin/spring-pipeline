pipeline {
    agent any
        tools {
            // This must match the name configured in 'Global Tool Configuration'
            maven 'Maven 3.10'
        }

    options {
        disableConcurrentBuilds()
        timestamps()
    }

    // Polling is useful for local Jenkins when GitHub webhooks are not reachable.

    triggers {
        pollSCM('H/5 * * * *')
    }

    environment {
        SPRING_PROFILES_ACTIVE = 'test'
        MAVEN_OPTS     = '-Dmaven.repo.local=.m2/repository'
        AWS_REGION     = 'us-east-1'
        AWS_ACCOUNT_ID = '756721308072'
        CLUSTER_NAME   = 'spring-boot-cluster'
        ECR_REPO       = 'springboot-eks'
        IMAGE          = "${AWS_ACCOUNT_ID}.dkr.ecr.${AWS_REGION}.amazonaws.com/${ECR_REPO}:${BUILD_NUMBER}"
    }

    stages {
        stage('Checkout') {
            steps {
                 echo 'Checkout'
                checkout scm
            }
        }

        stage('Build and Test') {
            steps {
                 echo 'Build and Test...'
                sh 'mvn -B clean verify'
            }
        }

        stage('Coverage Gate (85%)') {
            when {
                anyOf {
                    branch 'dev'
                    changeRequest target: 'dev'
                }
            }
            steps {
                echo 'Enforcing 85% line coverage...'
                sh 'mvn -B verify -Dcoverage.check.skip=false -Dcoverage.minimum=0.85'
            }
        }

        stage('Package') {
            steps {
                 echo 'Package...'
                sh 'mvn -B -DskipTests package'
            }
        }

        stage('Deploy') {
            when {
                anyOf {
                    branch 'main'
                    branch 'master'
                }
            }
            steps {
                echo 'Deploy...'
                withEnv(['PATH+EXTRA=/usr/local/bin:/usr/bin:/opt/homebrew/bin']) {
                    withCredentials([[$class: 'AmazonWebServicesCredentialsBinding',
                                      credentialsId: 'aws-creds']]) {
                        sh '''
                            echo "Validating AWS credentials for deploy..."
                            aws sts get-caller-identity --region $AWS_REGION >/dev/null || {
                              echo "AWS credential validation failed. Check Jenkins credential 'aws-creds' (key, secret, and account scope)."
                              exit 1
                            }

                            aws ecr describe-repositories --repository-names $ECR_REPO --region $AWS_REGION \
                              || aws ecr create-repository --repository-name $ECR_REPO --region $AWS_REGION
                            aws ecr get-login-password --region $AWS_REGION | \
                              docker login --username AWS --password-stdin ${AWS_ACCOUNT_ID}.dkr.ecr.${AWS_REGION}.amazonaws.com
                            docker buildx build --platform linux/amd64 -t $IMAGE --push .

                            export KUBECONFIG="$WORKSPACE/.kube/config"
                            mkdir -p "$(dirname "$KUBECONFIG")"

                            aws eks update-kubeconfig \
                              --name $CLUSTER_NAME \
                              --region $AWS_REGION \
                              --kubeconfig "$KUBECONFIG" \
                              --alias $CLUSTER_NAME

                            echo "Validating EKS token and Kubernetes API access..."
                            aws sts get-caller-identity --region $AWS_REGION
                            aws eks get-token --cluster-name $CLUSTER_NAME --region $AWS_REGION >/dev/null
                            kubectl --kubeconfig "$KUBECONFIG" get ns >/dev/null

                            kubectl --kubeconfig "$KUBECONFIG" apply -f k8s/
                            kubectl --kubeconfig "$KUBECONFIG" set image deployment/spring-pipeline spring-pipeline=$IMAGE
                            kubectl --kubeconfig "$KUBECONFIG" rollout status deployment/spring-pipeline --timeout=380s
                        '''
                    }
                }
            }
        }
    }



    post {
        always {
            junit testResults: 'target/surefire-reports/*.xml', allowEmptyResults: true
            archiveArtifacts artifacts: 'target/*.jar', fingerprint: true, allowEmptyArchive: true
        }

        success {
            script {
                 echo 'Success...'
                if (env.CHANGE_ID) {
                    echo "PR #${env.CHANGE_ID} passed for ${env.CHANGE_BRANCH} -> ${env.CHANGE_TARGET}"
                }
            }
        }
    }
}

