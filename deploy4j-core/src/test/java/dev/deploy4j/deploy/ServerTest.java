package dev.deploy4j.deploy;

import dev.deploy4j.deploy.configuration.Configuration;
import dev.deploy4j.deploy.configuration.Ssh;
import dev.deploy4j.deploy.host.commands.AuditorHostCommands;
import dev.deploy4j.deploy.host.commands.DockerHostCommands;
import dev.deploy4j.deploy.host.commands.ServerHostCommands;
import dev.deploy4j.deploy.host.ssh.SshHost;
import dev.deploy4j.deploy.host.ssh.SshHosts;
import dev.deploy4j.deploy.local.LocalHost;
import dev.rebelcraft.cmd.Cmd;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ServerTest {

  @Mock private SshHosts sshHosts;
  @Mock private SshHost host;
  @Mock private Hooks hooks;
  @Mock private LocalHost localHost;
  @Mock private LockManager lockManager;
  @Mock private ServerHostCommands serverCommands;
  @Mock private AuditorHostCommands audit;
  @Mock private DeployContext context;
  @Mock private Configuration config;
  @Mock private Ssh ssh;

  private final DockerHostCommands docker = new DockerHostCommands(null);
  private final Cmd runDirectory = Cmd.cmd("mkdir", "-p", ".deploy4j");
  private Server server;

  @BeforeEach
  void setUp() {
    server = new Server(sshHosts, hooks, localHost, lockManager, docker, serverCommands, audit);
    when(context.hosts()).thenReturn(List.of("host1"));
    doAnswer(invocation -> {
      invocation.<Runnable>getArgument(1).run();
      return null;
    }).when(lockManager).withLock(eq(context), any(Runnable.class));
    doAnswer(invocation -> {
      invocation.<Consumer<SshHost>>getArgument(1).accept(host);
      return null;
    }).when(sshHosts).on(eq(List.of("host1")), any());
  }

  private void installed(boolean installed) {
    doReturn(installed).when(host).execute(argThat(cmd -> cmd.description().equals("installed")), eq(false));
  }

  private void accessible(boolean first, Boolean... rest) {
    doReturn(first, rest).when(host).execute(argThat(cmd -> cmd.description().equals("running")), eq(false));
  }

  private void allowGroupConfiguration(boolean allow) {
    when(host.hostName()).thenReturn("host1");
    when(context.config()).thenReturn(config);
    when(config.ssh()).thenReturn(ssh);
    when(ssh.addUserToDockerGroup()).thenReturn(allow);
  }

  private void expectRunDirectory() {
    when(serverCommands.ensureRunDirectory()).thenReturn(runDirectory);
  }

  @Test
  void checksExistingDockerWithoutChangingAccessibleUsers() {
    installed(true);
    accessible(true);
    expectRunDirectory();

    server.bootstrap(context);

    verify(host).execute(argThat(cmd -> cmd.description().equals("running")), eq(false));
    verify(host, never()).execute(argThat(cmd -> cmd.description().equals("add SSH user to docker group")), eq(false));
    verify(host, never()).close();
    verify(host).execute(runDirectory);
    verify(hooks).runHook(context, "docker-setup");
  }

  @Test
  void checksAccessAfterInstallingDocker() {
    installed(false);
    doReturn(true).when(host).execute(argThat(cmd -> cmd.description().equals("superuser")), eq(false));
    doReturn(true).when(host).execute(argThat(cmd -> cmd.description().equals("install")));
    accessible(true);
    expectRunDirectory();

    server.bootstrap(context);

    var order = inOrder(host);
    order.verify(host).execute(argThat(cmd -> cmd.description().equals("install")));
    order.verify(host).execute(argThat(cmd -> cmd.description().equals("running")), eq(false));
    order.verify(host).execute(runDirectory);
  }

  @Test
  void failsEarlyWhenAutomaticConfigurationIsDisabled() {
    installed(true);
    accessible(false);
    allowGroupConfiguration(false);

    assertThatThrownBy(() -> server.bootstrap(context))
      .hasMessageContaining("host1", "docker version", "sudo usermod -aG docker",
        "fresh SSH connection", "ssh.add_user_to_docker_group", "root-equivalent");

    verify(host, never()).execute(any(Cmd.class));
    verify(host, never()).close();
    verify(hooks, never()).runHook(context, "docker-setup");
  }

  @Test
  void refreshesConnectionAndChecksAccessBeforeContinuing() {
    installed(true);
    accessible(false, true);
    allowGroupConfiguration(true);
    doReturn(true).when(host).execute(argThat(cmd -> cmd.description().equals("add SSH user to docker group")), eq(false));
    expectRunDirectory();

    server.bootstrap(context);

    var order = inOrder(host);
    order.verify(host).execute(argThat(cmd -> cmd.description().equals("running")), eq(false));
    order.verify(host).execute(argThat(cmd -> cmd.description().equals("add SSH user to docker group")), eq(false));
    order.verify(host).close();
    order.verify(host).execute(argThat(cmd -> cmd.description().equals("running")), eq(false));
    order.verify(host).execute(runDirectory);
  }

  @Test
  void failsWithInstructionsWhenPrivilegesAreInsufficient() {
    installed(true);
    accessible(false);
    allowGroupConfiguration(true);

    assertThatThrownBy(() -> server.bootstrap(context))
      .hasMessageContaining("requires root or passwordless sudo", "sudo usermod", "host1");

    verify(host, never()).close();
    verify(host, never()).execute(any(Cmd.class));
    verify(hooks, never()).runHook(context, "docker-setup");
  }

  @Test
  void failsIfDaemonRemainsInaccessibleAfterRefreshingConnection() {
    installed(true);
    accessible(false, false);
    allowGroupConfiguration(true);
    doReturn(true).when(host).execute(argThat(cmd -> cmd.description().equals("add SSH user to docker group")), eq(false));

    assertThatThrownBy(() -> server.bootstrap(context))
      .hasMessageContaining("still fails after refreshing", "Ensure Docker is running");

    verify(host).close();
    verify(host, never()).execute(any(Cmd.class));
    verify(hooks, never()).runHook(context, "docker-setup");
  }

  @Test
  void preservesManualInstallInstructionsWhenDockerCannotBeInstalled() {
    installed(false);
    when(host.hostName()).thenReturn("host1");

    assertThatThrownBy(() -> server.bootstrap(context))
      .hasMessageContaining("Docker is not installed on host1", "Install Docker manually");

    verify(host, never()).execute(argThat(cmd -> cmd.description().equals("running")), eq(false));
    verify(host, never()).execute(any(Cmd.class));
  }
}
