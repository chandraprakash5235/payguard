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

    stages {
        stage('Checkout') {
            steps {
                deleteDir()
                checkout scm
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
            junit(
                testResults: 'target/surefire-reports/*.xml',
                allowEmptyResults: false
            )
        }

        success {
            echo 'PayGuard CI pipeline completed successfully'
        }

        failure {
            echo 'PayGuard CI pipeline failed'
        }
    }
}