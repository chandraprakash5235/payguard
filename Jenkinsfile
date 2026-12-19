
pipeline {
    agent {
        label 'windows && java25 && docker && payguard'
    }

    options {
        timestamps()
        disableConcurrentBuilds()
        timeout(time: 30, unit: 'MINUTES')
        skipDefaultCheckout(true)
        buildDiscarder(logRotator(
            numToKeepStr: '20'
        ))
    }

    environment {
        GITLEAKS_IMAGE = 'ghcr.io/gitleaks/gitleaks:v8.24.3'
        SONAR_SCANNER_VERSION = '5.5.0.6356'
    }

    stages {
        stage('Checkout') {
            steps {
                deleteDir()

                script {
                    def scmInfo = checkout scm

                    env.PAYGUARD_GIT_BRANCH =
                        scmInfo.GIT_BRANCH ?: ''

                    if (!env.PAYGUARD_GIT_BRANCH?.trim()) {
                        error('Unable to determine the Git branch.')
                    }

                    echo "Checked out branch: ${env.PAYGUARD_GIT_BRANCH}"
                }
            }
        }

        stage('Configure SonarQube') {
            steps {
                script {
                    def branch = env.PAYGUARD_GIT_BRANCH
                        .trim()
                        .replaceFirst(/^refs\/heads\//, '')
                        .replaceFirst(/^refs\/remotes\/origin\//, '')
                        .replaceFirst(/^origin\//, '')

                    switch (branch) {
                        case 'feature/devsecops-ci':
                            env.SONAR_PROJECT_KEY =
                                'payguard-ci-validation'

                            env.SONAR_ANALYSIS_CREDENTIAL_ID =
                                'payguard-ci-validation-token'

                            env.SONAR_WEBHOOK_SECRET_ID =
                                'payguard-ci-validation-webhook-secret'
                            break

                        case 'develop':
                            env.SONAR_PROJECT_KEY =
                                'payguard'

                            env.SONAR_ANALYSIS_CREDENTIAL_ID =
                                'payguard-sonarqube-token'

                            env.SONAR_WEBHOOK_SECRET_ID =
                                'payguard-sonarqube-webhook-secret'
                            break

                        default:
                            error(
                                "Unsupported CI branch: ${branch}"
                            )
                    }

                    echo "Git branch: ${branch}"
                    echo "SonarQube project: ${env.SONAR_PROJECT_KEY}"
                    echo 'Branch-specific SonarQube configuration completed.'
                }
            }
        }

        stage('Gitleaks Secret Scan') {
            steps {
                bat 'if not exist security-reports mkdir security-reports'

                bat '''
                    docker run --rm ^
                        --mount "type=bind,source=%WORKSPACE%,target=/repo,readonly" ^
                        --mount "type=bind,source=%WORKSPACE%/security-reports,target=/reports" ^
                        %GITLEAKS_IMAGE% ^
                        git /repo ^
                        --log-opts="--all" ^
                        --redact=100 ^
                        --verbose ^
                        --report-format=json ^
                        --report-path=/reports/gitleaks-report.json ^
                        --exit-code=1
                '''
            }

            post {
                always {
                    archiveArtifacts(
                        artifacts: 'security-reports/gitleaks-report.json',
                        allowEmptyArchive: true
                    )
                }
            }
        }

        stage('Environment Verification') {
            steps {
                bat 'java -version'
                bat 'git --version'
                bat 'docker version'
                bat 'mvnw.cmd -version'
            }
        }

        stage('Build and Test') {
            steps {
                bat 'mvnw.cmd -B -ntp clean verify'
            }

            post {
                always {
                    script {
                        if (fileExists('target/surefire-reports')) {
                            junit(
                                testResults: 'target/surefire-reports/*.xml',
                                allowEmptyResults: false
                            )
                        } else if (currentBuild.currentResult == 'SUCCESS') {
                            error('JUnit test reports are missing.')
                        } else {
                            echo 'JUnit reports are not available because the build did not complete successfully.'
                        }
                    }
                }
            }
        }

        stage('Archive Coverage Reports') {
            steps {
                script {
                    if (!fileExists('target/site/jacoco/jacoco.xml')) {
                        error('JaCoCo XML coverage report is missing.')
                    }

                    if (!fileExists('target/site/jacoco/index.html')) {
                        error('JaCoCo HTML coverage report is missing.')
                    }
                }

                recordCoverage(
                    tools: [
                        [
                            parser: 'JACOCO',
                            pattern: 'target/site/jacoco/jacoco.xml'
                        ]
                    ],
                    id: 'jacoco',
                    name: 'PayGuard Code Coverage',
                    sourceCodeRetention: 'EVERY_BUILD',
                    failOnError: true
                )

                archiveArtifacts(
                    artifacts: 'target/site/jacoco/**',
                    allowEmptyArchive: false
                )
            }
        }

        stage('SonarQube Code Analysis') {
            steps {
                script {
                    withSonarQubeEnv(
                        installationName: 'PayGuard-SonarQube',
                        credentialsId: env.SONAR_ANALYSIS_CREDENTIAL_ID
                    ) {
                        bat '''
                            @echo off
                            mvnw.cmd -B -ntp ^
                                org.sonarsource.scanner.maven:sonar-maven-plugin:%SONAR_SCANNER_VERSION%:sonar ^
                                -Dsonar.projectKey=%SONAR_PROJECT_KEY% ^
                                -Dsonar.host.url=http://localhost:9000 ^
                                "-Dsonar.java.jdkHome=%JAVA_HOME%" ^
                                -Dsonar.coverage.jacoco.xmlReportPaths=target/site/jacoco/jacoco.xml
                        '''
                    }
                }
            }
        }

        stage('SonarQube Quality Gate') {
            steps {
                timeout(time: 5, unit: 'MINUTES') {
                    script {
                        def qualityGate = waitForQualityGate(
                            abortPipeline: false,
                            webhookSecretId: env.SONAR_WEBHOOK_SECRET_ID
                        )

                        if (qualityGate.status != 'OK') {
                            error(
                                "SonarQube Quality Gate failed: ${qualityGate.status}"
                            )
                        }

                        echo 'SonarQube Quality Gate passed successfully.'
                    }
                }
            }
        }

        stage('Archive Artifact') {
            steps {
                archiveArtifacts(
                    artifacts: 'target/*.jar',
                    fingerprint: true
                )
            }
        }
    }

    post {
        success {
            echo 'PayGuard CI pipeline completed successfully'
        }

        failure {
            echo 'PayGuard CI pipeline failed'
        }

        aborted {
            echo 'PayGuard CI pipeline was aborted'
        }
    }
}