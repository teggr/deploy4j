package dev.rebelcraft.ssh;

import com.jcraft.jsch.ChannelExec;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.Session;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SSHTemplateTest {

  @Test
  void createsFreshSessionAfterClose() throws Exception {
    Session session = mock(Session.class);
    ChannelExec channel = mock(ChannelExec.class);
    when(session.isConnected()).thenReturn(true);
    when(session.openChannel("exec")).thenReturn(channel);
    when(channel.getInputStream()).thenAnswer(invocation -> new ByteArrayInputStream(new byte[0]));
    when(channel.isClosed()).thenReturn(true);

    try (var construction = mockConstruction(JSch.class, (jsch, context) ->
      when(jsch.getSession(anyString(), anyString(), anyInt())).thenReturn(session))) {
      SSHTemplate template = new SSHTemplate("host", "deploy", 22, "key", null, true, null);
      template.exec("docker version");
      template.close();
      template.exec("docker version");

      verify(session).disconnect();
      assertThat(construction.constructed()).hasSize(2);
    }
  }
}
