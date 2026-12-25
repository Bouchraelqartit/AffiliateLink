pipeline {
    agent any

    options {
        skipDefaultCheckout()
        disableConcurrentBuilds()
        skipStagesAfterUnstable()
    }

    triggers {
        pollSCM('H/2 * * * *')
    }

    environment {
        IMAGE_REPOSITORY = 'bouchraqrt/affiliatelink'
        TESTCONTAINERS_HOST_OVERRIDE = 'host.docker.internal'
    }

    stages {
        stage('Checkout') {
            steps {
                checkout scm
                script {
                    env.IMAGE_TAG = sh(returnStdout: true,
                        script: 'git rev-parse HEAD').trim()
                }
            }
        }

        stage('Verification Docker') {
            steps {
                sh 'docker version'
            }
        }

        stage('Build') {
            steps {
                sh 'sh ./mvnw -B -ntp clean compile'
            }
        }

        stage('Tests et couverture') {
            steps {
                sh 'sh ./mvnw -B -ntp verify'
            }
            post {
                always {
                    junit testResults: 'target/surefire-reports/TEST-*.xml,target/failsafe-reports/TEST-*.xml',
                          allowEmptyResults: true
                    script {
                        if (fileExists('target/site/jacoco/jacoco.xml')) {
                            recordCoverage(tools: [[parser: 'JACOCO', pattern: 'target/site/jacoco/jacoco.xml']])
                            archiveArtifacts artifacts: 'target/site/jacoco/**'
                        }
                    }
                }
            }
        }

        stage('Image Docker') {
            steps {
                sh 'docker build --tag "$IMAGE_REPOSITORY:$IMAGE_TAG" .'
            }
        }

        stage('Publication Docker Hub') {
            steps {
                withCredentials([usernamePassword(credentialsId: 'dockerhub-affiliatelink',
                                                  usernameVariable: 'DOCKERHUB_USER',
                                                  passwordVariable: 'DOCKERHUB_TOKEN')]) {
                    sh '''#!/bin/sh
set -eu
registry_config=$(mktemp -d)
trap 'rm -rf -- "$registry_config"' EXIT
export DOCKER_CONFIG="$registry_config"
printf '%s' "$DOCKERHUB_TOKEN" | docker login --username "$DOCKERHUB_USER" --password-stdin
docker push "$IMAGE_REPOSITORY:$IMAGE_TAG"
'''
                }
            }
        }
        stage('Deploiement AWS') {
            options {
                timeout(time: 10, unit: 'MINUTES')
            }
            steps {
                withCredentials([
                    sshUserPrivateKey(
                        credentialsId: 'aws-ssh-credentials',
                        keyFileVariable: 'SSH_KEY',
                        usernameVariable: 'SSH_USER'
                    ),
                    string(credentialsId: 'aws-host', variable: 'AWS_HOST'),
                    string(credentialsId: 'aws-known-hosts', variable: 'AWS_KNOWN_HOSTS')
                ]) {
                    sh '''#!/bin/sh
set +x
set -eu
known_hosts=$(mktemp)
trap 'rm -f "$known_hosts"' EXIT
chmod 600 "$known_hosts"
printf '%s\\n' "$AWS_KNOWN_HOSTS" > "$known_hosts"

ssh -i "$SSH_KEY" \\
    -o BatchMode=yes \\
    -o IdentitiesOnly=yes \\
    -o ConnectTimeout=15 \\
    -o ServerAliveInterval=15 \\
    -o ServerAliveCountMax=20 \\
    -o StrictHostKeyChecking=yes \\
    -o UserKnownHostsFile="$known_hosts" \\
    "$SSH_USER@$AWS_HOST" \\
    "/opt/affiliatelink/deploy.sh $IMAGE_TAG"
'''
                }
            }
        }
    }
}
