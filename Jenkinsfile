pipeline {
    agent any

    environment {
        // The absolute path to your project directory on the server
        DEPLOY_DIR = "/home/xiaokun/workspace/NimbusCloud"
    }

    stages {
        // Stage 1: Build and Test
        // This runs in the Jenkins workspace first to ensure code quality
        stage('Build & Test') {
            steps {
                script {
                    echo '=== [Stage 1] Checking Code Quality ==='
                    // If this fails, the pipeline stops here, and the running server is not touched
                    sh './gradlew clean build'
                }
            }
        }

        // Stage 2: Deploy
        // Only runs if Stage 1 passes
        stage('Deploy to Local') {
            steps {
                script {
                    echo '=== [Stage 2] Deploying to Production Directory ==='
                    
                    // Switch to the actual running directory
                    dir("${DEPLOY_DIR}") {
                        echo "Working directory: ${DEPLOY_DIR}"
                        
                        // 1. Update code
                        // Using the current branch 'feat-use-kotlin'. 
                        // Change this to 'main' or 'master' if you merge later.
                        sh 'git pull origin feat-use-kotlin' 
                        
                        // 2. Stop existing service
                        echo 'Stopping service...'
                        sh './gradlew stop || true'
                        
                        // 3. Start new service
                        echo 'Starting service...'
                        // JENKINS_NODE_COOKIE is required to prevent Jenkins from killing the background process
                        withEnv(['JENKINS_NODE_COOKIE=dontKillMe']) {
                            sh 'nohup ./gradlew start > nohup.out 2>&1 &'
                        }
                    }
                }
            }
        }
    }
    
    post {
        success {
            echo '>>> Deployment Successful!'
        }
        failure {
            echo '>>> Deployment Failed. Please check logs.'
        }
    }
}
