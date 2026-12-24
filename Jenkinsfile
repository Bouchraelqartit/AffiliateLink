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
    }
}
