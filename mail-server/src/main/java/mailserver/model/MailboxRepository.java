package mailserver.model;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class MailboxRepository {

    private static final String STORAGE_DIR = "server-data";
    private static final String STORAGE_FILE = STORAGE_DIR + File.separator + "mailboxes.dat";

    private final Map<String, Mailbox> mailboxes;

    public MailboxRepository() {
        this.mailboxes = loadRepository();
    }

    public synchronized boolean exists(String address) {
        return mailboxes.containsKey(address);
    }

    public synchronized List<String> validateRecipients(List<String> recipients) {
        return recipients.stream().filter(recipient -> !mailboxes.containsKey(recipient)).collect(Collectors.toList());
    }

    public synchronized void deliverEmail(Email email) {
        for (String recipient : email.getRecipients()) {
            Mailbox mailbox = mailboxes.get(recipient);
            if (mailbox != null) {
                mailbox.addEmail(email);
            }
        }
        saveRepository();
    }

    public synchronized List<Email> getMessagesSince(String address, long lastId) {
        Mailbox mailbox = mailboxes.get(address);
        if (mailbox == null) {
            return List.of();
        }
        return mailbox.getMessagesSince(lastId);
    }

    public synchronized boolean deleteMessage(String address, long messageId) {
        Mailbox mailbox = mailboxes.get(address);
        boolean removed = mailbox != null && mailbox.deleteMessage(messageId);
        if (removed) {
            saveRepository();
        }
        return removed;
    }

    private Map<String, Mailbox> loadRepository() {
        File storage = new File(STORAGE_FILE);
        if (!storage.exists()) {
            return initializeMailboxes();
        }
        try (ObjectInputStream reader = new ObjectInputStream(new FileInputStream(storage))) {
            Object object = reader.readObject();
            if (object instanceof HashMap) {
                return (HashMap<String, Mailbox>) object;
            }
        } catch (IOException | ClassNotFoundException ignored) {
        }
        return initializeMailboxes();
    }

    private Map<String, Mailbox> initializeMailboxes() {
        Map<String, Mailbox> map = new HashMap<>();
        map.put("ale@mail.com", new Mailbox("ale@mail.com"));
        map.put("mauro@mail.com", new Mailbox("mauro@mail.com"));
        map.put("salvatore@mail.com", new Mailbox("salvatore@mail.com"));
        saveRepository(map);
        return map;
    }

    private void saveRepository() {
        saveRepository(this.mailboxes);
    }

    private void saveRepository(Map<String, Mailbox> repository) {
        File directory = new File(STORAGE_DIR);
        if (!directory.exists()) {
            directory.mkdirs();
        }
        try (ObjectOutputStream writer = new ObjectOutputStream(new FileOutputStream(STORAGE_FILE))) {
            writer.writeObject(repository);
        } catch (IOException ignored) {
        }
    }
}
