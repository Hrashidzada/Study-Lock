pipeline {
    agent any

    environment {
        IMAGE_NAME = 'studylock-backend'
        REGISTRY   = 'your-registry.io'
    }

    stages {
        stage('Checkout') {
            steps { checkout scm }
        }

        stage('Build & Test') {
            steps {
                dir('backend') {
                    sh 'mvn clean verify'
                }
            }
            post {
                always {
                    junit 'backend/target/surefire-reports/*.xml'
                }
            }
        }

        stage('Docker Build') {
            steps {
                dir('backend') {
                    sh "docker build -t ${REGISTRY}/${IMAGE_NAME}:${BUILD_NUMBER} ."
                    sh "docker tag ${REGISTRY}/${IMAGE_NAME}:${BUILD_NUMBER} ${REGISTRY}/${IMAGE_NAME}:latest"
                }
            }
        }

        stage('Docker Push') {
            steps {
                withCredentials([usernamePassword(
                    credentialsId: 'registry-creds',
                    usernameVariable: 'REGISTRY_USER',
                    passwordVariable: 'REGISTRY_PASS'
                )]) {
                    sh "docker login ${REGISTRY} -u ${REGISTRY_USER} -p ${REGISTRY_PASS}"
                    sh "docker push ${REGISTRY}/${IMAGE_NAME}:${BUILD_NUMBER}"
                    sh "docker push ${REGISTRY}/${IMAGE_NAME}:latest"
                }
            }
        }

        stage('Deploy to Kubernetes') {
            steps {
                dir('backend') {
                    sh "kubectl apply -f k8s/deployment.yaml"
                    sh "kubectl set image deployment/studylock-backend studylock-backend=${REGISTRY}/${IMAGE_NAME}:${BUILD_NUMBER}"
                    sh "kubectl rollout status deployment/studylock-backend"
                }
            }
        }
    }

    post {
        failure { echo 'Build failed.' }
        success { echo "Deployed ${IMAGE_NAME}:${BUILD_NUMBER}" }
    }
}
