package mailserver.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class Mailbox implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String address;
    private final List<Email> messages;
    private long nextId = 1;

    public Mailbox(String address) {
        this.address = address;
        this.messages = new ArrayList<>();
    }

    public String getAddress() {
        return address;
    }

    public synchronized void addEmail(Email email) {
        Email stored = new Email(nextId++, email.getSender(), email.getRecipients(), email.getSubject(), email.getBody(), email.getTimestamp());
        messages.add(stored);
    }

    public synchronized List<Email> getMessagesSince(long lastId) {
        return messages.stream().filter(email -> email.getId() > lastId).collect(Collectors.toList());
    }

    public synchronized boolean deleteMessage(long messageId) {
        return messages.removeIf(message -> message.getId() == messageId);
    }
}
