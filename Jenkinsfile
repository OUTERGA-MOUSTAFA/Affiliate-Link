pipeline {
    agent any                       // l'agent doit avoir Java 17 et Docker (Testcontainers)

    options {
        timeout(time: 30, unit: 'MINUTES')
        disableConcurrentBuilds()
    }

    stages {
        stage('Build, tests et couverture') {
            steps {
                sh './mvnw -B clean verify'
            }
            post {
                always {
                    junit testResults: 'target/surefire-reports/*.xml, target/failsafe-reports/*.xml',
                          allowEmptyResults: true
                    archiveArtifacts artifacts: 'target/site/jacoco/**', allowEmptyArchive: true
                }
            }
        }

        stage('Archiver le WAR') {
            steps {
                archiveArtifacts artifacts: 'target/*.war', fingerprint: true
            }
        }

        stage('Déployer') {
            when { branch 'main' }          // seulement la branche de production
            steps {
                sshagent(credentials: ['vps-affiliatelink']) {   // clé SSH stockée dans Jenkins
                    sh '''
                        scp -o StrictHostKeyChecking=yes target/affiliateLink-0.0.1-SNAPSHOT.war \
                            moustafa@173.212.238.44:affiliatelink/app.war.new
                        ssh moustafa@173.212.238.44 '
                            cd ~/affiliatelink &&
                            cp app.war app.war.bak &&
                            mv app.war.new app.war &&
                            systemctl --user restart affiliatelink'
                    '''
                }
            }
        }
    }
}