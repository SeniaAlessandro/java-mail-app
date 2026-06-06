package mailclient.network;

import mailclient.model.Email;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class ServerClient {

    private final String host;
    private final int port;

    public ServerClient(String host, int port) {
        this.host = host;
        this.port = port;
    }

    public boolean checkAddress(String address) throws IOException {
        String response = sendRequest("AUTH|" + address);
        return response != null && response.equals("OK");
    }

    public List<Email> fetchInbox(String address, long lastId) throws IOException {
        String request = "FETCH|" + address + "|" + lastId;
        try (Socket socket = new Socket(host, port);
             PrintWriter writer = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8);
             BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {
            writer.println(request);
            String response = reader.readLine();
            if (response == null || !response.startsWith("OK|")) {
                throw new IOException(response == null ? "Risposta vuota dal server" : response);
            }
            int count = Integer.parseInt(response.split("\\|", 2)[1]);
            List<Email> result = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                String line = reader.readLine();
                if (line == null) {
                    break;
                }
                Email email = parseMessage(line);
                if (email != null) {
                    result.add(email);
                }
            }
            return result;
        }
    }

    public void sendEmail(String sender, List<String> recipients, String subject, String body) throws IOException {
        String encodedSubject = URLEncoder.encode(subject == null ? "" : subject, StandardCharsets.UTF_8);
        String encodedBody = URLEncoder.encode(body == null ? "" : body, StandardCharsets.UTF_8);
        String recipientString = recipients.stream()
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .collect(Collectors.joining(","));
        String request = String.join("|", "SEND", sender, recipientString, encodedSubject, encodedBody, String.valueOf(System.currentTimeMillis()));
        String response = sendRequest(request);
        if (response == null || !response.equals("OK")) {
            throw new IOException(response == null ? "Risposta vuota dal server" : response);
        }
    }

    public void deleteMessage(String address, long messageId) throws IOException {
        String response = sendRequest("DELETE|" + address + "|" + messageId);
        if (response == null || !response.equals("OK")) {
            throw new IOException(response == null ? "Risposta vuota dal server" : response);
        }
    }

    private String sendRequest(String request) throws IOException {
        try (Socket socket = new Socket(host, port);
             PrintWriter writer = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8);
             BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {
            writer.println(request);
            return reader.readLine();
        }
    }

    private Email parseMessage(String line) {
        String[] tokens = line.split("\\|", 7);
        if (tokens.length < 7 || !tokens[0].equals("EMAIL")) {
            return null;
        }
        try {
            long id = Long.parseLong(tokens[1]);
            String sender = decode(tokens[2]);
            List<String> recipients = Stream.of(decode(tokens[3]).split(","))
                    .map(String::trim)
                    .filter(s -> !s.isBlank())
                    .toList();
            String subject = decode(tokens[4]);
            String body = decode(tokens[5]);
            long timestamp = Long.parseLong(tokens[6]);
            return new Email(id, sender, recipients, subject, body, timestamp);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String decode(String value) {
        return URLDecoder.decode(value == null ? "" : value, StandardCharsets.UTF_8);
    }
}
