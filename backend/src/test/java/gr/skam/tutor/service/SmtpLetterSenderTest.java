package gr.skam.tutor.service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/** The settings of application.properties against a mail server on this machine. */
class SmtpLetterSenderTest {

    private static final String PREFIX = "spring.mail.properties.";

    /** The mail settings of the application, but for what needs a certificate and a password. */
    private static Properties settings() throws IOException {
        Properties all = new Properties();
        try (InputStream file = SmtpLetterSenderTest.class
                .getResourceAsStream("/application.properties")) {
            all.load(file);
        }
        Properties mail = new Properties();
        all.stringPropertyNames().stream()
                .filter(name -> name.startsWith(PREFIX))
                .forEach(name -> mail.setProperty(name.substring(PREFIX.length()),
                        all.getProperty(name)));
        mail.setProperty("mail.smtp.auth", "false");
        mail.setProperty("mail.smtp.starttls.enable", "false");
        mail.setProperty("mail.smtp.starttls.required", "false");
        // So that a failure of this test does not last as long as the real timeout.
        mail.setProperty("mail.smtp.timeout", "5000");
        return mail;
    }

    /** Takes one email, never answers QUIT, and returns the text once the client is gone. */
    private static String takeOneEmail(ServerSocket server) {
        StringBuilder text = new StringBuilder();
        try (Socket client = server.accept();
                OutputStream out = client.getOutputStream();
                BufferedReader in = new BufferedReader(new InputStreamReader(
                        client.getInputStream(), StandardCharsets.US_ASCII))) {
            answer(out, "220 ready");
            boolean inText = false;
            for (String line = in.readLine(); line != null; line = in.readLine()) {
                if (inText) {
                    text.append(line).append('\n');
                    inText = !".".equals(line);
                    if (!inText) {
                        answer(out, "250 taken");
                    }
                } else if ("DATA".equals(line)) {
                    inText = true;
                    answer(out, "354 go on");
                } else if (!"QUIT".equals(line)) {
                    answer(out, "250 ok");
                }
            }
        } catch (IOException e) {
            // The client may close the connection abruptly: what it sent before still counts.
            text.append("closed: ").append(e.getClass().getSimpleName());
        }
        return text.toString();
    }

    private static void answer(OutputStream out, String line) throws IOException {
        out.write((line + "\r\n").getBytes(StandardCharsets.US_ASCII));
        out.flush();
    }

    /** Else the outbox would send the same email again, up to six times. */
    @Test
    void anEmailThatWasTakenIsSentEvenIfTheServerNeverSaysGoodbye() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            CompletableFuture<String> taken =
                    CompletableFuture.supplyAsync(() -> takeOneEmail(server));
            JavaMailSenderImpl mail = new JavaMailSenderImpl();
            mail.setHost(server.getInetAddress().getHostAddress());
            mail.setPort(server.getLocalPort());
            mail.setJavaMailProperties(settings());

            assertThatCode(() -> new SmtpLetterSender(mail, "app@example.gr")
                    .send(new Letter("anna@example.gr", "Subject", "Hello")))
                    .doesNotThrowAnyException();

            assertThat(taken.join()).contains("To: anna@example.gr", "Hello");
        }
    }
}
