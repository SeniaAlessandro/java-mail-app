package mailserver.network;

import mailserver.model.Email;
import mailserver.model.MailboxRepository;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class ServerConnectionHandler implements Runnable {

    private final Socket socket;
    private final MailboxRepository repository;
    private final java.util.function.Consumer<String> logger;

    public ServerConnectionHandler(Socket socket, MailboxRepository repository, java.util.function.Consumer<String> logger) {
        this.socket = socket;
        this.repository = repository;
        this.logger = logger;
    }

    @Override
    public void run() {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter writer = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8)) {

            String request = reader.readLine();
            if (request == null || request.isBlank()) {
                return;
            }
            String[] tokens = request.split("\\|", 6);
            switch (tokens[0]) {
                case "AUTH" -> handleAuth(tokens, writer);
                case "FETCH" -> handleFetch(tokens, writer);
                case "SEND" -> handleSend(tokens, writer);
                case "DELETE" -> handleDelete(tokens, writer);
                default -> writer.println("ERROR|Comando sconosciuto");
            }
        } catch (IOException e) {
            logger.accept("Errore di comunicazione: " + e.getMessage());
        } finally {
            try {
                socket.close();
                logger.accept("Connessione chiusa con " + socket.getRemoteSocketAddress());
            } catch (IOException ignored) {
            }
        }
    }

    private void handleAuth(String[] tokens, PrintWriter writer) {
        if (tokens.length < 2) {
            writer.println("ERROR|Formato AUTH non valido");
            return;
        }
        String email = tokens[1];
        if (repository.exists(email)) {
            writer.println("OK");
        } else {
            writer.println("ERROR|Account non trovato");
        }
    }

    private void handleFetch(String[] tokens, PrintWriter writer) {
        if (tokens.length < 3) {
            writer.println("ERROR|Formato FETCH non valido");
            return;
        }
        String email = tokens[1];
        long lastId;
        try {
            lastId = Long.parseLong(tokens[2]);
        } catch (NumberFormatException e) {
            writer.println("ERROR|Identificatore non valido");
            return;
        }
        if (!repository.exists(email)) {
            writer.println("ERROR|Account non trovato");
            return;
        }
        List<Email> newMessages = repository.getMessagesSince(email, lastId);
        writer.println("OK|" + newMessages.size());
        for (Email message : newMessages) {
            writer.println(formatMessage(message));
        }
        logger.accept("Inviati " + newMessages.size() + " messaggi nuovi a " + email);
    }

    private void handleSend(String[] tokens, PrintWriter writer) {
        if (tokens.length < 6) {
            writer.println("ERROR|Formato SEND non valido");
            return;
        }
        String sender = tokens[1];
        String recipientsField = tokens[2];
        String subject = decode(tokens[3]);
        String body = decode(tokens[4]);
        String timestampField = tokens[5];

        List<String> recipients = Stream.of(recipientsField.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .collect(Collectors.toList());
        if (recipients.isEmpty()) {
            writer.println("ERROR|Nessun destinatario fornito");
            return;
        }
        if (!repository.exists(sender)) {
            writer.println("ERROR|Mittente non registrato");
            return;
        }
        List<String> invalid = repository.validateRecipients(recipients);
        if (!invalid.isEmpty()) {
            writer.println("ERROR|Destinatari inesistenti: " + String.join(",", invalid));
            return;
        }
        Email email = new Email(0, sender, recipients, subject, body, Long.parseLong(timestampField));
        repository.deliverEmail(email);
        writer.println("OK");
        logger.accept("Email inviata da " + sender + " a " + String.join(", ", recipients));
    }

    private void handleDelete(String[] tokens, PrintWriter writer) {
        if (tokens.length < 3) {
            writer.println("ERROR|Formato DELETE non valido");
            return;
        }
        String email = tokens[1];
        long messageId;
        try {
            messageId = Long.parseLong(tokens[2]);
        } catch (NumberFormatException e) {
            writer.println("ERROR|Id messaggio non valido");
            return;
        }
        if (!repository.exists(email)) {
            writer.println("ERROR|Account non trovato");
            return;
        }
        boolean removed = repository.deleteMessage(email, messageId);
        if (removed) {
            writer.println("OK");
            logger.accept("Messaggio " + messageId + " cancellato da " + email);
        } else {
            writer.println("ERROR|Messaggio non trovato");
        }
    }

    private String formatMessage(Email message) {
        return String.join("|",
                "EMAIL",
                String.valueOf(message.getId()),
                encode(message.getSender()),
                encode(String.join(",", message.getRecipients())),
                encode(message.getSubject()),
                encode(message.getBody()),
                String.valueOf(message.getTimestamp())
        );
    }

    private static String encode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }

    private static String decode(String value) {
        return URLDecoder.decode(value == null ? "" : value, StandardCharsets.UTF_8);
    }
}
