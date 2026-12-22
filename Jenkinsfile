// Configurer Jenkins comme Pipeline script from SCM (Git, branche main).
// Outils : JDK nommé jdk17, Maven nommé maven.
// SonarQube servers : SonarQube-Car et SonarQube-Client.
def execute(String command) {
    if (isUnix()) {
        sh command
    } else {
        bat command
    }
}

pipeline {
    agent any

    tools {
        jdk 'jdk17'
        maven 'maven'
    }

    options {
        skipDefaultCheckout(true)
        disableConcurrentBuilds()
        timeout(time: 45, unit: 'MINUTES')
        timestamps()
    }

    triggers {
        githubPush()
    }

    stages {
        stage('Cloner le dépôt') {
            steps {
                checkout scm
            }
        }

        stage('Build and SonarQube Analysis') {
            parallel {
                stage('Car Service') {
                    stages {
                        stage('Build Car Service') {
                            steps {
                                dir('car') {
                                    script { execute('mvn -B -ntp clean verify') }
                                }
                            }
                        }
                        stage('SonarQube Analysis Car Service') {
                            steps {
                                dir('car') {
                                    withSonarQubeEnv('SonarQube-Car') {
                                        script {
                                            execute('mvn -B -ntp org.sonarsource.scanner.maven:sonar-maven-plugin:3.11.0.3922:sonar -Dsonar.projectKey=car -Dsonar.projectName=car')
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                stage('Client Service') {
                    stages {
                        stage('Build Client Service') {
                            steps {
                                dir('client') {
                                    script { execute('mvn -B -ntp clean verify') }
                                }
                            }
                        }
                        stage('SonarQube Analysis Client Service') {
                            steps {
                                dir('client') {
                                    withSonarQubeEnv('SonarQube-Client') {
                                        script {
                                            execute('mvn -B -ntp org.sonarsource.scanner.maven:sonar-maven-plugin:3.11.0.3922:sonar -Dsonar.projectKey=client -Dsonar.projectName=client')
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                stage('Gateway Service') {
                    steps {
                        dir('gateway') {
                            script { execute('mvn -B -ntp clean verify') }
                        }
                    }
                }

                stage('Eureka Server') {
                    steps {
                        dir('server_eureka') {
                            script { execute('mvn -B -ntp clean verify') }
                        }
                    }
                }
            }
        }

        stage('Docker Compose') {
            steps {
                dir('deploy') {
                    withCredentials([
                        string(credentialsId: 'mysql-root-password', variable: 'MYSQL_ROOT_PASSWORD'),
                        string(credentialsId: 'mysql-app-password', variable: 'MYSQL_APP_PASSWORD')
                    ]) {
                        script {
                            execute('docker compose up -d --build --wait --wait-timeout 300')
                            execute('docker compose ps')
                        }
                    }
                }
            }
        }
    }

    post {
        always {
            junit testResults: '**/target/surefire-reports/TEST-*.xml', allowEmptyResults: true
        }
        success {
            echo 'Build, analyse et déploiement terminés. Gateway : http://localhost:8888'
        }
        failure {
            echo 'Pipeline en échec : ouvrir Console Output et rechercher la première erreur.'
        }
    }
}
