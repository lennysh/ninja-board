# community-ninja-board

Front end user interface for the Giveback Ninja Program 

## Overview

The Ninja Board is a points/leaderboard system for tracking contributions from team members. It integrates with various services (Trello, GitHub, GitLab, etc.) to gather statistics and award points to users based on their contributions.

**Note**: This application has been migrated from a legacy JSP application to a modern Quarkus-based application. The new version maintains API compatibility with the original, so it can be used as a drop-in replacement.

## Migration Status

This repository now contains the Quarkus-based version of the application. The main differences from the original JSP version:

1. **Frontend**: Uses modern HTML/JavaScript instead of JSP
2. **Framework**: Quarkus instead of servlet/JSP
3. **Dependencies**: Updated to modern versions
4. **Configuration**: Uses MicroProfile Config instead of system properties

## Prerequisites

- Java 17 or higher
- Maven 3.8+ (or use Podman script - see below)
- Access to Google Drive API (for user registration)
- API tokens for external services (Trello, GitHub, GitLab, etc.)

## Configuration

### Setting up the environment variables

```bash
export TRELLO_API_TOKEN=<your token>
export TRELLO_API_KEY=<your key>
export GITHUB_API_TOKEN=<your token>
export GITLAB_API_TOKEN=<your token>
export SMARTSHEETS_API_TOKEN=<your token>
export GD_CREDENTIALS=<contents of your google drive credentials.json file (escaped & in quotes)>
export GRAPHS_PROXY=<optional: url to an external proxy storage app> 
export USERS_LDAP_PROVIDER=<optional: ldap url for user lookup>
```

**Note**: See *Getting your google drive credentials.json file* below for the GD_CREDENTIALS value.

### Application Properties

See `src/main/resources/application.properties` for all configuration options. Key settings:
- `quarkus.http.port=8082` - HTTP port (default: 8082)
- `quarkus.http.host=0.0.0.0` - Bind address
- `quarkus.http.cors=true` - Enable CORS

## Deployment locally (laptop) / or for DEV purposes 

### Using Podman (No Maven/Java Installation Required)

The easiest way to run the application without installing Maven or Java is using the provided Podman script:

```bash
# Run in development mode (default)
./run-with-podman.sh dev

# Or simply (dev is the default)
./run-with-podman.sh

# Build the application
./run-with-podman.sh build

# Run in production mode (builds first if needed)
./run-with-podman.sh prod

# Clean build artifacts
./run-with-podman.sh clean
```

The script uses Podman containers with Maven and Java, so you don't need to install anything on your machine. The application will be available at `http://localhost:8082`

**Note**: Environment variables (like API tokens) set in your shell will be automatically passed to the container. Make sure to export them before running the script.

### Development Mode (If Maven is Installed)

```bash
mvn quarkus:dev
```

The application will be available at `http://localhost:8082`

### Production Build (If Maven is Installed)

```bash
mvn clean package
java -jar target/quarkus-app/quarkus-run.jar
```

### Legacy Jetty Deployment (Old JSP Version)

The old JSP version used Jetty. If you need to run the old version (now in `ignore_src/`), you would have used:

```bash
mvn clean package -DskipTests jetty:run -Djetty.port=8082
```

**Note**: The old JSP version is preserved in `ignore_src/` and `ignore_target/` for reference only.

## API Endpoints

### Health/Status
- `GET /api/status` - Get application status (returns JSON with status, version, timestamp)
- `GET /api/ping` - Simple ping endpoint (returns "pong")
- `GET /api/tokens/status` - Check which API tokens are configured (returns masked token info for security)

### Scorecards
- `GET /api/scorecards` - Get all scorecards
- `GET /api/scorecard/{user}` - Get scorecard for a specific user
- `POST /api/scorecard/{user}` - Update scorecard for a user

### Charts/Leaderboard
- `GET /api/ninjas` - Get all ninjas (participants with belts)
- `GET /api/leaderboard/{max}` - Get leaderboard (limited to max entries)
- `GET /api/scorecard/breakdown/{user}` - Get point breakdown for a user
- `GET /api/scorecard/summary/{user}` - Get scorecard summary for a user
- `GET /api/scorecard/nextlevel/{user}` - Get points to next level chart data

### Configuration
- `GET /api/config/get` - Get current configuration
- `POST /api/config/update` - Update configuration
- `POST /api/config/save` - Save configuration (alias for update)

### Database
- `GET /api/database/get` - Get database contents
- `POST /api/database/save` - Save database contents

### Management
- `POST /api/yearEnd/{priorYear}` - Archive year-end data
- `GET /api/scripts/runNow` - Run scripts immediately
- `GET /api/scripts/publishGraphs` - Publish graph data

## Data Storage

Data is stored in JSON files:
- Config: `target/ninja-persistence/config.json`
- Database: `target/ninja-persistence/database2.json`

These paths can be configured via `application.properties`.

## Frontend Pages

The application includes the following HTML pages (all converted from the original JSP pages):

- `/` or `/index.html` - Redirects to scorecards
- `/scorecards.html` - Main scorecards page with DataTables
- `/leaderboard.html` - Leaderboard with charts
- `/events.html` - Events page with filtering
- `/tasks.html` - Kanban board for tasks
- `/config.html` - Admin config page
- `/database.html` - Admin database page
- `/login.html` - Login page

## Deployment on Openshift

### Setting up the deployment config files

**Optional:** If you want to deploy a different github repository (ie, a forked copy of redhat-cop/ninja-board), then update the ansible variable `source_repo` in *.applier/inventory/group_vars/all.yml* or specify it as an extra variable.

Configure the mandatory deployment parameters in *applier/params/community-ninja-board-deployment*
```
github_api_token=<your token>
trello_api_token=<your token>
...
```

Alternatively, you can target each of the environments for deployment by prepending `dev_` or `prod_` before each variable.

### Getting your google drive credentials.json file
```bash
mkdir gdrive_temp
cd gdrive_temp
wget https://github.com/odeke-em/drive/releases/download/v0.3.9/drive_linux
chmod +x drive_linux
./drive_linux init
```

This will output a url you need to visit and sign in, which will return an auth code to enter in the console.
After you've entered the auto code, the credentials are stored in *gdrive_temp/.gd/credentials.json*.

### Deployment Using the OpenShift Applier

The project can be deployed using the [openshift-applier](https://github.com/redhat-cop/openshift-applier).

#### Prerequisites

The following prerequisites must be satisfied:

1. [Ansible](https://www.ansible.com/)
2. OpenShift Command Line Interface (CLI)
3. OpenShift environment

#### Login to OpenShift

Login to OpenShift

```bash
oc login <openshift url>
```

#### Deployment

Utilize the following steps to deploy the project

1. Clone the repository

    ```bash
    git clone https://github.com/matallen/community-ninja-board
    ```

2. Change into the project directory and utilize Ansible Galaxy to retrieve required dependencies

    ```bash
    ansible-galaxy install -r requirements.yml --roles-path=galaxy
    ``` 

3. Ensure the variables have been updated in the _ninja-board-deployment_ params file

4. Execute the _openshift-applier_

    ```bash
    ansible-playbook -i .applier/inventory galaxy/openshift-applier/playbooks/openshift-cluster-seed.yml -e="@.openshift/params/ninja-board-deployment"
    ```

Once complete, all of the resources should be available in OpenShift

## TODO / Future Enhancements

- [ ] Implement Heartbeat2 service for scheduled script execution
- [ ] Implement GoogleDrive3 service for Google Sheets integration
- [ ] Implement ScriptRunner for executing Python scripts
- [ ] Add authentication/authorization
- [ ] Implement export functionality (CSV, XLS, JSON)
- [ ] Add LDAP integration for user lookup

## License

Same as the original project.
