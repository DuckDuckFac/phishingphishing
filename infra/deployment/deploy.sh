#!/bin/bash
set -e

# This script automates the blue-green deployment process.

# Configuration
# These variables are expected to be set in the CI/CD environment
# BACKEND_IMAGE_NAME: e.g., my-project/phishing-backend
# CI_COMMIT_SHA: The commit SHA of the build
# DEPLOY_PATH: The absolute path on the server where the project is, e.g., /home/user/phishing-phishing
# DOCKER_REGISTRY_URL: The URL of the custom Docker registry
# DOCKER_REGISTRY_USER: The username for the custom registry
# DOCKER_REGISTRY_PASSWORD: The password for the custom registry

# --- 0. Update the repository ---
echo "Updating the repository to commit ${CI_COMMIT_SHA}..."
cd ${DEPLOY_PATH}
git fetch origin
git checkout ${CI_COMMIT_SHA}
echo "Repository updated successfully."

# --- 1. Determine Blue/Green environments ---
echo "Determining current active and new target environments..."

# The project path on the deployment server
cd ${DEPLOY_PATH}/infra

# Grep for the active backend in Caddyfile
if grep -q "phishing-backend-blue" caddy/Caddyfile; then
    CURRENT_COLOR="blue"
    NEW_COLOR="green"
else
    CURRENT_COLOR="green"
    NEW_COLOR="blue"
fi

echo "Current active environment: ${CURRENT_COLOR}"
echo "Deploying to new environment: ${NEW_COLOR}"

# --- 2. Start the new environment ---
echo "Starting new ${NEW_COLOR} environment..."

# Set the image for the new environment
export BACKEND_IMAGE="${DOCKER_REGISTRY_URL}/${BACKEND_IMAGE_NAME}:${CI_COMMIT_SHA}"
COMPOSE_FILE="deployment/docker-compose.${NEW_COLOR}.production.yml"

# Log in to custom Docker registry
docker login -u ${DOCKER_REGISTRY_USER} -p ${DOCKER_REGISTRY_PASSWORD} ${DOCKER_REGISTRY_URL}

# Pull the new image
docker pull ${BACKEND_IMAGE}

# Start the new container
# The service name inside the compose file is backend-blue or backend-green
docker-compose -f ${COMPOSE_FILE} up -d --no-deps backend-${NEW_COLOR}

# --- 3. Health Check ---
echo "Waiting for ${NEW_COLOR} container to be healthy..."

# Health check loop for up to 2 minutes.
end_time=$((SECONDS+120))
is_healthy=false
while [ $SECONDS -lt $end_time ]; do
    status=$(docker inspect --format '{{if .State.Health}}{{.State.Health.Status}}{{end}}' phishing-backend-${NEW_COLOR})
    if [ "${status}" == "healthy" ]; then
        is_healthy=true
        echo "${NEW_COLOR} container is healthy."
        break
    fi
    echo "Health status is: ${status}. Waiting..."
    sleep 10
done

if [ "$is_healthy" = false ]; then
    echo "${NEW_COLOR} container failed to become healthy. Aborting deployment."
    # Rollback: stop the new container
    docker-compose -f ${COMPOSE_FILE} down
    exit 1
fi

# --- 4. Switch traffic ---
echo "Switching Caddy to point to the ${NEW_COLOR} environment..."

# Use sed to replace the backend in Caddyfile
sed -i "s/phishing-backend-${CURRENT_COLOR}/phishing-backend-${NEW_COLOR}/g" caddy/Caddyfile

# Reload Caddy to apply changes
docker exec caddy caddy reload -c /etc/caddy/Caddyfile
echo "Traffic switched successfully."

# --- 5. Tear down the old environment ---
echo "Stopping the old ${CURRENT_COLOR} environment..."
OLD_COMPOSE_FILE="deployment/docker-compose.${CURRENT_COLOR}.production.yml"
# We only stop the specific service, not the whole compose file
docker-compose -f ${OLD_COMPOSE_FILE} stop backend-${CURRENT_COLOR}

echo "Deployment to ${NEW_COLOR} completed successfully."
