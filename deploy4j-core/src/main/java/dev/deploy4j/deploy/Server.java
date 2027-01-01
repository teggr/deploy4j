package dev.deploy4j.deploy;

import dev.deploy4j.deploy.host.commands.AuditorHostCommands;
import dev.deploy4j.deploy.host.commands.DockerHostCommands;
import dev.deploy4j.deploy.host.commands.ServerHostCommands;
import dev.deploy4j.deploy.host.ssh.SshHost;
import dev.deploy4j.deploy.host.ssh.SshHosts;
import dev.deploy4j.deploy.local.LocalHost;
import dev.rebelcraft.cmd.Cmd;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class Server extends Base {

  private static final Logger log = LoggerFactory.getLogger(Server.class);
  private final LockManager lockManager;
  private final DockerHostCommands docker;
  private final ServerHostCommands server;
  private final AuditorHostCommands audit;

  public Server(SshHosts sshHosts, Hooks hooks, LocalHost localHost, LockManager lockManager, DockerHostCommands docker, ServerHostCommands server, AuditorHostCommands audit) {
    super(sshHosts, hooks, localHost);
    this.lockManager = lockManager;
    this.docker = docker;
    this.server = server;
    this.audit = audit;
  }

  /**
   * Run a custom command on the server (use --help to show options)
   *
   * @param interactive Run the command interactively (use for console/bash)
   */
  public void exec(DeployContext deployContext, boolean interactive, String cmd) {

    List<String> hosts = new ArrayList<>();
    hosts.addAll(deployContext.hosts());

    // TODO: interactive mode
    log.info( "Running '"+cmd+"' on " + String.join(",", hosts) +  "..." );

    on(deployContext, hosts, host -> {

      host.execute( audit.record( "Executed cmd '" + cmd + "' on " + host.hostName() ) );
      log.info( host.capture( cmd ) );

    });

  }

  /**
   * Set up Docker to run deploy4j apps
   */
  public void bootstrap(DeployContext deployContext) {

    lockManager.withLock(deployContext, () -> {

      List<SshHost> missing = new ArrayList<>();

      List<String> hosts = new ArrayList<>();
      hosts.addAll(deployContext.hosts());

      on(deployContext, hosts, host -> {

        if (!host.execute( docker.installed(), false ) ) {
          if (host.execute( docker.superUser(), false ) ) {
            log.info("Missing Docker on {}. Installing...", host.hostName());
            host.execute( docker.install() );
          } else {
            missing.add(host);
            return;
          }
        }

        ensureDockerAccess(deployContext, host);
        host.execute( server.ensureRunDirectory() );

      });

      if (!missing.isEmpty()) {
        throw new RuntimeException("Docker is not installed on %s and can't be automatically installed without having root access and either `wget` or `curl`. Install Docker manually: https://docs.docker.com/engine/install/".formatted(missing.stream()
          .map(SshHost::hostName)
          .collect(Collectors.joining(", "))));
      }

      runHook(deployContext, "docker-setup");

    });

  }

  private void ensureDockerAccess(DeployContext deployContext, SshHost host) {
    if (host.execute(docker.running(), false)) {
      return;
    }

    String instructions = "Docker daemon is not accessible to the SSH deployment user on " + host.hostName() +
      ". Ensure Docker is running and check `docker version` as that user. " +
      "If Docker socket permissions deny access, an administrator can run " +
      "`sudo usermod -aG docker \"$(id -un)\"` as the deployment user, then start a fresh SSH connection, " +
      "or enable `ssh.add_user_to_docker_group: true` and allow passwordless sudo for usermod. " +
      "WARNING: Docker group membership grants root-equivalent privileges. " +
      "Do not make the Docker socket world-writable.";

    if (!deployContext.config().ssh().addUserToDockerGroup()) {
      throw new RuntimeException(instructions);
    }

    log.warn("Adding the SSH deployment user on {} to the Docker group grants root-equivalent privileges.", host.hostName());
    if (!host.execute(docker.addUserToGroup(), false)) {
      throw new RuntimeException("Unable to configure Docker group membership (requires root or passwordless sudo). " + instructions);
    }

    // Supplementary groups are loaded at login, not when opening another SSH exec channel.
    host.close();
    if (!host.execute(docker.running(), false)) {
      throw new RuntimeException("Docker daemon access still fails after refreshing the SSH connection. " + instructions);
    }
  }

  public Cmd test() {
    return Cmd.cmd("pwd");
  }
}
