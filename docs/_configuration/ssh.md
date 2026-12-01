---
layout: page
title: SSH configuration
---
deploy4j uses SSH to connect and run commands on your hosts. By default it will attempt to connect to the `root` user on port 22.

If you are using a non-root user, you may need to bootstrap your servers manually. On Ubuntu, for example:

```shell
sudo apt update
sudo apt upgrade -y
sudo apt install -y docker.io curl git
sudo usermod -a -G docker app
```

Docker group membership grants **root-equivalent privileges**. Only grant it to a
trusted deployment user. Disconnect and log in again after changing membership:
existing SSH connections retain their old supplementary groups. Verify access as
the deployment user with `docker version` (without sudo).

During `setup` (including `server bootstrap`), deploy4j checks daemon access as the
actual SSH deployment user on both new and existing Docker installations. If access
fails, setup stops before pulling images with instructions to check the daemon and
permissions.

To explicitly allow setup to add the SSH user to the Docker group when access
fails, configure:

```yaml
ssh:
  user: app
  add_user_to_docker_group: true
```

This option defaults to `false`. It requires `usermod` and root or passwordless
sudo for that command (`sudo -n` is used so setup cannot prompt for a password).
After a successful group update, deploy4j opens a fresh SSH connection and checks
daemon access again before continuing. If privileges are insufficient or Docker
is still inaccessible, setup stops with recovery instructions. This does not
start a stopped daemon or repair other Docker configuration problems.

Alternatively, have an administrator add the deployment user manually, as above,
and rerun setup with a fresh connection. Keep the Docker socket owned by
`root:docker` with restrictive permissions (typically `0660`); never make it
world-writable.

## SSH options

The options are specified under the `ssh` key in the configuration file. Example:

```yaml
ssh:

  # The SSH user
  #
  # Defaults to `root`
  #
  user: app

  # Opt in to root-equivalent Docker group membership during setup.
  # Defaults to false; requires root or passwordless sudo for usermod.
  add_user_to_docker_group: false

  # The SSH port
  #
  # Defaults to 22
  port: "2222"

  # Proxy host
  #
  # Specified in the form <host> or <user>@<host>
  proxy: root@proxy-host

  # Proxy command
  #
  # A custom proxy command, required for older versions of SSH
  proxy_command: "ssh -W %h:%p user@proxy"

  # Log level
  #
  # Defaults to `fatal`. Set this to debug if you are having
  # SSH connection issues.
  log_level: debug

  # SSH Key
  #
  # The path to the private key file for authentication.
  key_path: /path/to/user/.ssh/id_rsa

  # SSH Key Passphrase
  # 
    # The passphrase for the private key, if applicable.
  keys_pathphrase: #####

  # Strict Host Key Checking
  #
  # Whether to enable strict host key checking.
  strict_host_key_checking: true

  # Known Hosts Path
  #
  # The path to the known hosts file.
  known_hosts_path: /path/to/user/.ssh/known_hosts

```
