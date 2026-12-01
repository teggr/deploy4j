package dev.rebelcraft.ssh;

import com.jcraft.jsch.*;
import org.apache.commons.io.IOUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public class SSHTemplate {

  private static final Logger log = LoggerFactory.getLogger(SSHTemplate.class);

  private final String host;
  private final String username;
  private final Integer port;
  private final String privateKey;
  private final String privateKeyPassphrase;
  private final boolean strictHostChecking;
  private final String knownHostsFile;

  private Session session;

  public SSHTemplate(String host, String username, Integer port, String privateKey, String privateKeyPassphrase, boolean strictHostChecking, String knownHostsFile) {
    this.host = host;
    this.username = username;
    this.port = port;
    this.privateKey = privateKey;
    this.privateKeyPassphrase = privateKeyPassphrase;
    this.strictHostChecking = strictHostChecking;
    this.knownHostsFile = knownHostsFile;
  }

  private Session getSession() throws JSchException {
    if (session == null) {

      log.debug("Creating session for {}@{}:{}", username, host, port);

      // setup ssh environment for host
      JSch jsch = new JSch();
      jsch.addIdentity(privateKey, privateKeyPassphrase);

      if(knownHostsFile != null && !knownHostsFile.isEmpty()) {
        jsch.setKnownHosts(knownHostsFile);
      }

      // create a session
      session = jsch.getSession(username, host, port);
      if (!strictHostChecking) {
        session.setConfig("StrictHostKeyChecking", "no");
      }
    }
    return session;
  }

  public ExecResult exec(String command) {

    int exitStatus = -1;
    ByteArrayOutputStream capturedInputStream = new ByteArrayOutputStream();
    ByteArrayOutputStream capturedErrorStream = new ByteArrayOutputStream();

    ChannelExec channel = null;
    try {

      Session session = getSession();

      if (!session.isConnected()) {
        session.connect();
      }

      channel = (ChannelExec) session.openChannel("exec");
      log.debug("exec__: {}", command);
      channel.setCommand(command);
      channel.setInputStream(null);
      channel.setErrStream(capturedErrorStream);

      InputStream in = channel.getInputStream();
      channel.connect();
      IOUtils.copy(in, capturedInputStream);

      // Wait until the channel is closed
      while (!channel.isClosed()) {
        try {
          Thread.sleep(100);
        } catch (InterruptedException e) {
        }
      }

      exitStatus = channel.getExitStatus();

    } catch (Exception e) {
      e.printStackTrace();
      throw new RuntimeException(e);
    } finally {
      if (channel != null && channel.isConnected()) {
        try {
          channel.disconnect();
        } catch (Exception e) {
        }
      }
    }

    ExecResult exec = new ExecResult(
      exitStatus,
      capturedInputStream.toString(StandardCharsets.UTF_8),
      capturedErrorStream.toString(StandardCharsets.UTF_8)
    );

    log.debug("result: {}", exec.exitStatus());
    log.debug("stdout: {}", exec.execOutput());
    log.debug("stderr: {}", exec.execErrorOutput());

    return exec;

  }

  public void close() {
    try {
      if (session != null && session.isConnected()) {
        session.disconnect();
      }
    } catch (Exception e) {
    } finally {
      session = null;
    }
  }

  public void upload(String content, String remote) {
    ChannelExec channel = null;
    try {
      Session session = getSession();
      if (!session.isConnected()) {
        session.connect();
      }
      // Use SFTP channel for file upload
      com.jcraft.jsch.ChannelSftp sftp = (com.jcraft.jsch.ChannelSftp) session.openChannel("sftp");
      sftp.connect();

      sftp.put(IOUtils.toInputStream(content, StandardCharsets.UTF_8), remote, ChannelSftp.OVERWRITE);

      sftp.disconnect();
      log.debug("Uploaded content to {}", remote);
    } catch (Exception e) {
      log.error("Failed to upload content to {}", remote, e);
      throw new RuntimeException(e);
    }
  }

  public void copy(String local, String remote) {
    ChannelExec channel = null;
    try {
      Session session = getSession();
      if (!session.isConnected()) {
        session.connect();
      }
      // Use SFTP channel for file upload
      com.jcraft.jsch.ChannelSftp sftp = (com.jcraft.jsch.ChannelSftp) session.openChannel("sftp");
      sftp.connect();
      sftp.put(local, remote);
      sftp.disconnect();
      log.debug("Uploaded file from {} to {}", local, remote);
    } catch (Exception e) {
      log.error("Failed to upload file from {} to {}", local, remote, e);
      throw new RuntimeException(e);
    }
  }
}
