#!/bin/bash
set -e

# This script automates the blue-green deployment process using Caddy API.

# Configuration
# These variables are expected to be set in the CI/CD environment
# BACKEND_IMAGE_NAME: e.g., my-project/phishing-backend
# SIMULATION_IMAGE_NAME: e.g., my-project/phishing-simulation
# CI_COMMIT_SHA: The commit SHA of the build
# DEPLOY_PATH: The absolute path on the server where the project is, e.g., /home/user/phishing-phishing
# DOCKER_REGISTRY_URL: The URL of the custom Docker registry
# DOCKER_REGISTRY_USER: The username for the custom registry
# DOCKER_REGISTRY_PASSWORD: The password for the custom registry

# --- 1. Determine Blue/Green environments ---
echo "Determining current active and new target environments..."

# The project path on the deployment server
cd ${DEPLOY_PATH}/infra

# State file to track active environment
STATE_FILE="deployment/active-env.txt"

# Read current active environment from state file
if [ -f "$STATE_FILE" ]; then
    CURRENT_COLOR=$(cat "$STATE_FILE")
    echo "State file found: current active environment is ${CURRENT_COLOR}"
else
    # Fallback: check Caddyfile if state file doesn't exist
    if grep -q "phishing-backend-blue" caddy/Caddyfile; then
        CURRENT_COLOR="blue"
    else
        CURRENT_COLOR="green"
    fi
    echo "State file not found. Detected from Caddyfile: ${CURRENT_COLOR}"
    echo "${CURRENT_COLOR}" > "$STATE_FILE"
fi

# Determine new environment
if [ "$CURRENT_COLOR" = "blue" ]; then
    NEW_COLOR="green"
else
    NEW_COLOR="blue"
fi

echo "Current active environment: ${CURRENT_COLOR}"
echo "Deploying to new environment: ${NEW_COLOR}"

# --- 2. Start the new environment ---
echo "Starting new ${NEW_COLOR} environment..."

# Set the images for the new environment
export BACKEND_IMAGE="${DOCKER_REGISTRY_URL}/${BACKEND_IMAGE_NAME}:${CI_COMMIT_SHA}"
export SIMULATION_IMAGE="${DOCKER_REGISTRY_URL}/${SIMULATION_IMAGE_NAME}:${CI_COMMIT_SHA}"
COMPOSE_FILE="deployment/docker-compose.${NEW_COLOR}.production.yml"

# Log in to custom Docker registry
docker login -u ${DOCKER_REGISTRY_USER} -p ${DOCKER_REGISTRY_PASSWORD} ${DOCKER_REGISTRY_URL}

# Pull the new images
echo "Pulling backend image..."
docker pull ${BACKEND_IMAGE}
echo "Pulling simulation image..."
docker pull ${SIMULATION_IMAGE}

# Start the new containers
echo "Starting backend-${NEW_COLOR} container..."
docker compose -f ${COMPOSE_FILE} up -d --no-deps backend-${NEW_COLOR}
echo "Starting simulation-${NEW_COLOR} container..."
docker compose -f ${COMPOSE_FILE} up -d --no-deps simulation-${NEW_COLOR}

# --- 3. Health Check ---
echo "Waiting for ${NEW_COLOR} containers to be healthy..."

# Health check for backend
echo "Checking backend-${NEW_COLOR} health..."
end_time=$((SECONDS+120))
backend_healthy=false
while [ $SECONDS -lt $end_time ]; do
    status=$(docker inspect --format '{{if .State.Health}}{{.State.Health.Status}}{{end}}' phishing-backend-${NEW_COLOR})
    if [ "${status}" == "healthy" ]; then
        backend_healthy=true
        echo "Backend ${NEW_COLOR} container is healthy."
        break
    fi
    echo "Backend health status is: ${status}. Waiting..."
    sleep 10
done

if [ "$backend_healthy" = false ]; then
    echo "ERROR: Backend ${NEW_COLOR} container failed to become healthy. Aborting deployment."
    # Rollback: stop the new containers
    docker compose -f ${COMPOSE_FILE} stop backend-${NEW_COLOR} simulation-${NEW_COLOR}
    echo "Deployment aborted. ${CURRENT_COLOR} environment remains active."
    exit 1
fi

# Health check for simulation
echo "Checking simulation-${NEW_COLOR} health..."
end_time=$((SECONDS+120))
simulation_healthy=false
while [ $SECONDS -lt $end_time ]; do
    status=$(docker inspect --format '{{if .State.Health}}{{.State.Health.Status}}{{end}}' phishing-simulation-${NEW_COLOR})
    if [ "${status}" == "healthy" ]; then
        simulation_healthy=true
        echo "Simulation ${NEW_COLOR} container is healthy."
        break
    fi
    echo "Simulation health status is: ${status}. Waiting..."
    sleep 10
done

if [ "$simulation_healthy" = false ]; then
    echo "ERROR: Simulation ${NEW_COLOR} container failed to become healthy. Aborting deployment."
    # Rollback: stop the new containers
    docker compose -f ${COMPOSE_FILE} stop backend-${NEW_COLOR} simulation-${NEW_COLOR}
    echo "Deployment aborted. ${CURRENT_COLOR} environment remains active."
    exit 1
fi

echo "All ${NEW_COLOR} containers are healthy!"

# --- 4. Switch traffic using Caddy API ---
echo "Switching Caddy to point to the ${NEW_COLOR} environment..."

# Backup current configuration for rollback
BACKUP_CADDYFILE="caddy/Caddyfile.backup"
cp caddy/Caddyfile "$BACKUP_CADDYFILE"

# Create updated Caddyfile content (update only backend, simulation is internal)
NEW_CONFIG=$(sed "s/phishing-backend-${CURRENT_COLOR}/phishing-backend-${NEW_COLOR}/g" caddy/Caddyfile)

# Load new configuration via Caddy Admin API (from host)
if ! echo "$NEW_CONFIG" | curl -X POST "http://localhost:2019/load" \
    -H "Content-Type: text/caddyfile" \
    --data-binary @- -sf; then

    echo "ERROR: Failed to load new Caddy configuration. Deployment aborted."
    rm "$BACKUP_CADDYFILE"
    docker compose -f ${COMPOSE_FILE} stop backend-${NEW_COLOR} simulation-${NEW_COLOR}
    echo "${CURRENT_COLOR} environment remains active."
    exit 1
fi

# Update the actual Caddyfile
echo "$NEW_CONFIG" > caddy/Caddyfile

# Clean up backup file
rm "$BACKUP_CADDYFILE"

# Update state file
echo "${NEW_COLOR}" > "$STATE_FILE"
echo "Caddy configuration updated and traffic switched successfully."

# --- 5. Tear down the old environment ---
echo "Stopping the old ${CURRENT_COLOR} environment..."
OLD_COMPOSE_FILE="deployment/docker-compose.${CURRENT_COLOR}.production.yml"
docker compose -f ${OLD_COMPOSE_FILE} stop backend-${CURRENT_COLOR} simulation-${CURRENT_COLOR}

echo "================================================"
echo "Deployment to ${NEW_COLOR} completed successfully!"
echo "Old ${CURRENT_COLOR} environment has been stopped."
echo "================================================"