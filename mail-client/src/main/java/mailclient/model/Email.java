package mailclient.model;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

public class Email {

    private final long id;
    private final String sender;
    private final List<String> recipients;
    private final String subject;
    private final String body;
    private final long timestamp;

    public Email(long id, String sender, List<String> recipients, String subject, String body, long timestamp) {
        this.id = id;
        this.sender = sender;
        this.recipients = List.copyOf(recipients);
        this.subject = subject;
        this.body = body;
        this.timestamp = timestamp;
    }

    public long getId() {
        return id;
    }

    public String getSender() {
        return sender;
    }

    public List<String> getRecipients() {
        return recipients;
    }

    public String getSubject() {
        return subject;
    }

    public String getBody() {
        return body;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public String getFormattedDate() {
        return DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(timestamp));
    }

    @Override
    public String toString() {
        return getFormattedDate() + " - " + sender + " - " + subject;
    }
}
