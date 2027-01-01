# deploy4j

![Maven Central Version](https://img.shields.io/maven-central/v/dev.deploy4j/deploy4j-parent)

## What?

A Java port of the [Kamal](https://kamal-deploy.org/) [v1](https://kamal-deploy.org/v1/docs/installation/) project for deploying web applications to self hosted VMs.

Supports both [cli](#command-line) and [maven](#maven-plugin) modes.

## Why?

Deploy4j is designed to make it easy to deploy Java web applications to self hosted VMs using Docker. Deploying a simple web application can be a complex process involving multiple steps and configurations. Deploy4j simplifies this process by automating the deployment steps and providing a consistent deployment experience.

Some advantages:

* Quick setup process (start vm + deploy)
* Works locally and also well from a pipeline
* Cheaper to run multiple services on a single vm compared to entry level tiers on some PAAS. $6 per month on Digital Ocean.

## How?

See [deploy4j](https://deploy4j.dev/installation/) for further documentation.

* Connects to server
* Installs docker
* Pulls service image onto server
* Starts traefik proxy
* Starts accessory services
* Starts the service

## Pre-reqs

Requires Java 21.

## Agent Skill

This repository ships a `deploy4j` agent skill at [`.github/skills/deploy4j`](.github/skills/deploy4j/SKILL.md)
(canonical source: https://github.com/teggr/deploy4j/tree/main/.github/skills/deploy4j). It guides agents through
installing, configuring and deploying with deploy4j, using the installed CLI help first.

### Use in this repository (repository scope)

Agents that read `.github/skills` (GitHub Copilot, VS Code) pick it up automatically when working in this repo.
To use it in **another project**, copy the skill folder into that project:

| Agent | Project skills path |
|-------|---------------------|
| GitHub Copilot CLI / VS Code / cloud agent | `.github/skills/deploy4j` |
| Claude Code | `.claude/skills/deploy4j` |
| OpenCode | `.opencode/skills/deploy4j` |

```bash
# run from the root of your project; change DEST for your agent (see table)
DEST=.github/skills/deploy4j
git clone --depth 1 --filter=blob:none --sparse https://github.com/teggr/deploy4j.git /tmp/deploy4j-skill
git -C /tmp/deploy4j-skill sparse-checkout set .github/skills/deploy4j
rm -rf "$DEST" && mkdir -p "$(dirname "$DEST")" && cp -R /tmp/deploy4j-skill/.github/skills/deploy4j "$DEST"
rm -rf /tmp/deploy4j-skill
```

### Install for your user (user scope)

| Agent | User skills path |
|-------|------------------|
| GitHub Copilot CLI / VS Code | `~/.copilot/skills/deploy4j` |
| Claude Code | `~/.claude/skills/deploy4j` |
| OpenCode | `~/.config/opencode/skills/deploy4j` |

Use the same commands as above with an absolute `DEST`, e.g. `DEST=~/.copilot/skills/deploy4j`
(run from any directory). Restart the agent session to load the skill. Re-run to update.

## Command Line

[View all commands](https://deploy4j.dev/commands/view-all-commands.html).

Install via JBang:

`deploy4j` is currently available via JitPack.

```shell
jbang app install --name deploy4j --force --fresh dev.deploy4j:deploy4j-cli:0.0.6
```

```shell
Usage: deploy4j [--help] [COMMAND]
Deploy web apps anywhere. From bare metal to cloud VMs.
      --help   Display help about a command
Commands:
  accessory  Manage accessories (db/redis/search)
  app        Manage application
  audit      Show audit log from servers
  build      Build application image
  config     Show combined config (including secrets!)
  deploy     Deploy app to servers
  details    Show details about all containers
  init       Create config stub in config/deploy.yml and env stub in .deploy4j/secrets
  lock       Manage the deploy lock
  prune      Prune old application images and containers
  redeploy   Deploy app to servers without bootstrapping servers, starting
               Traefik, pruning, and registry login
  registry   Login and out of the image registry
  remove     Remove Traefik, app, accessories, and registry session from servers
  rollback   Rollback app to VERSION
  server     Boostrap servers with curl and Docker
  setup      Setup all accessories, push the env, and deploy app to servers
  test       Test connectivity to servers
  traefik    Manage Traefik load balancer
  version    Show Deploy4j version
```

### Typical Usage

```shell
# initialise your project with deploy4j files
deploy4j init

# edit config/deploy.yml and .deploy4j/secrets

# setup the servers and deploy the app for the first time
deploy4j setup 0.0.1

# deploy a new version of the app
deploy4j deploy --version 0.0.2
```

## Maven Plugin

### Configure

The project is distributed via Maven Central.

```xml
<build>
    <plugin>
        <groupId>com.github.teggr.deploy4j</groupId>
        <artifactId>deploy4j-maven-plugin</artifactId>
        <version>0.0.1</version>
    </plugin>
</build>
```

### Run

```shell
mvn verify deploy4j:deploy

[INFO] ---------------------< dev.deploy4j:deploy4j-demo >---------------------
[INFO] Building deploy4j-demo 0.0.2-SNAPSHOT
[INFO]   from pom.xml
[INFO] --------------------------------[ jar ]---------------------------------
[INFO] 
[INFO] --- deploy4j:0.0.2-SNAPSHOT:deploy (default-cli) @ deploy4j-demo ---
```

```shell
# add the plugin to your build

# initialise the project for the first time
mvn deploy4j:init

# edit config/deploy.yml and .deploy4j/secrets

# setup the servers and deploy the app for the first time
mvn deploy4j:setup

# deploy a new version of the app
mvn deploy4j:deploy
```

## Testing

Spin up a local ssh docker container for testing:

```bash
# Running instructions
docker run -d -p 2222:22 --privileged -e DOCKER_TLS_CERTDIR="" -e DOCKERD_ARGS="--mtu=1400" --dns 8.8.8.8 --dns 1.1.1.1 --name deploy4j-droplet -v "%USERPROFILE%\.ssh\id_rsa.pub":/tmp/authorized_keys:ro -v /var/run/docker.sock:/var/run/docker.sock teggr/deploy4j-docker-droplet:latest

# connect via ssh
ssh -o StrictHostKeyChecking=no -p 2222 root@localhost 

# connect to shell
docker exec -it deploy4j-droplet /bin/bash
```

## Releasing

The project uses [jreleaser](https://jreleaser.org/) for releases. Based on the [foojay article](https://foojay.io/today/how-to-publish-a-java-maven-project-to-maven-central-using-jreleaser-and-github-actions-2025-guide/).

```shell
# clean the local project
.\mvnw clean

# set the version for all modules
.\mvnw versions:set -DremoveSnapshot

# update other references to the version

# create staging directory
.\mvnw -Ppublication deploy -DaltDeploymentRepository=local::file:./target/staging-deploy

# release via jreleaser
export JRELEASER_PROJECT_VERSION=0.0.6
jreleaser full-release

# set the next snapshot version for all modules
.\mvnw versions:set -DnextSnapshot
.\mvnw versions:commit
```

## Notes on the Kamal Port

The current port is based on Kamal v1. Once the v2 changes have been assessed then a decision can be made on whether to port those changes over.

It's likely that v1 will remain the baseline for future enhancements as we start to look at introducing more Java focussed enhancements.

Some features didn't make the cut initially but may be added in future:

* Asset bridging - https://github.com/teggr/deploy4j/discussions/57