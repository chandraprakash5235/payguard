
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
    }

    stages {

        stage('Checkout') {
            steps {
                deleteDir()
                checkout scm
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
        always {
            script {
                if (fileExists('target/surefire-reports')) {
                    junit(
                        testResults: 'target/surefire-reports/*.xml',
                        allowEmptyResults: false
                    )
                } else {
                    echo 'JUnit reports are not available.'
                }
            }
        }

        success {
            echo 'PayGuard CI pipeline completed successfully'
        }

        failure {
            echo 'PayGuard CI pipeline failed'
        }
    }
}