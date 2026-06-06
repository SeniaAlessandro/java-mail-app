package mailclient.controller;

import mailclient.model.Email;
import mailclient.network.ServerClient;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class ClientController {

    @FXML
    private TextField emailField;

    @FXML
    private Button loginButton;

    @FXML
    private Label statusLabel;

    @FXML
    private ListView<Email> inboxList;

    @FXML
    private Label fromLabel;

    @FXML
    private Label toLabel;

    @FXML
    private Label subjectLabel;

    @FXML
    private Label dateLabel;

    @FXML
    private TextArea bodyArea;

    private final ObservableList<Email> messages = FXCollections.observableArrayList();
    private final ServerClient serverClient = new ServerClient("127.0.0.1", 8189);
    private final ScheduledExecutorService poller = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r);
        thread.setDaemon(true);
        return thread;
    });
    private final Pattern emailPattern = Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,6}$");

    private String currentAddress;
    private long lastReceivedId = 0;

    @FXML
    public void initialize() {
        inboxList.setItems(messages);
        inboxList.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(Email item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(item.getFormattedDate() + " - " + item.getSender() + " - " + item.getSubject());
                }
            }
        });
        inboxList.getSelectionModel().selectedItemProperty().addListener((obs, oldMail, newMail) -> showDetails(newMail));
        setStatus(false);
    }

    @FXML
    private void onLogin() {
        if (currentAddress != null && !currentAddress.isBlank()) {
            return;
        }
        String address = emailField.getText().trim();
        if (!isValidEmail(address)) {
            showError("Indirizzo email non valido", "Inserisci un indirizzo email corretto prima di proseguire.");
            return;
        }
        currentAddress = address;
        loginButton.setDisable(true);
        messages.clear();
        lastReceivedId = 0;
        setStatus(false);
        Thread loginThread = new Thread(() -> {
            try {
                boolean exists = serverClient.checkAddress(address);
                if (!exists) {
                    Platform.runLater(() -> {
                        showError("Account non trovato", "L'indirizzo non esiste sul server.");
                        loginButton.setDisable(false);
                    });
                    currentAddress = null;
                    return;
                }
                Platform.runLater(() -> {
                    setStatus(true);
                    showInfo("Accesso effettuato", "Sei connesso come " + address + ".");
                });
                startPolling();
            } catch (IOException ex) {
                Platform.runLater(() -> {
                    showError("Errore di connessione", "Impossibile contattare il server: " + ex.getMessage());
                    setStatus(false);
                    loginButton.setDisable(false);
                    currentAddress = null;
                });
            }
        });
        loginThread.setDaemon(true);
        loginThread.start();
    }

    @FXML
    private void onCompose() {
        showComposeDialog("", "", "");
    }

    @FXML
    private void onReply() {
        Email selected = inboxList.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showError("Seleziona un messaggio", "Scegli un messaggio dalla inbox prima di rispondere.");
            return;
        }
        String to = selected.getSender();
        String subject = prependPrefix(selected.getSubject(), "Re:");
        String body = "\n\n--- In risposta a ---\n" + selected.getBody();
        showComposeDialog(to, subject, body);
    }

    @FXML
    private void onReplyAll() {
        Email selected = inboxList.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showError("Seleziona un messaggio", "Scegli un messaggio dalla inbox prima di rispondere.");
            return;
        }
        List<String> recipients = new ArrayList<>(selected.getRecipients());
        if (!recipients.contains(selected.getSender())) {
            recipients.add(selected.getSender());
        }
        recipients.removeIf(email -> email.equalsIgnoreCase(currentAddress));
        String to = String.join(", ", recipients);
        String subject = prependPrefix(selected.getSubject(), "Re:");
        String body = "\n\n--- In risposta a ---\n" + selected.getBody();
        showComposeDialog(to, subject, body);
    }

    @FXML
    private void onForward() {
        Email selected = inboxList.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showError("Seleziona un messaggio", "Scegli un messaggio dalla inbox prima di inoltrare.");
            return;
        }
        String subject = prependPrefix(selected.getSubject(), "Fwd:");
        String body = "\n\n--- Inoltrato ---\nDa: " + selected.getSender() + "\nA: " + String.join(", ", selected.getRecipients()) + "\n\n" + selected.getBody();
        showComposeDialog("", subject, body);
    }

    @FXML
    private void onDelete() {
        Email selected = inboxList.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showError("Seleziona un messaggio", "Scegli un messaggio dalla inbox prima di cancellare.");
            return;
        }
        if (currentAddress == null || currentAddress.isBlank()) {
            showError("Non autenticato", "Accedi al tuo account prima di cancellare un messaggio.");
            return;
        }
        Thread deleteThread = new Thread(() -> {
            try {
                serverClient.deleteMessage(currentAddress, selected.getId());
                Platform.runLater(() -> {
                    messages.remove(selected);
                    clearDetails();
                });
            } catch (IOException ex) {
                Platform.runLater(() -> showError("Errore durante la cancellazione", ex.getMessage()));
            }
        });
        deleteThread.setDaemon(true);
        deleteThread.start();
    }

    private void startPolling() {
        poller.scheduleAtFixedRate(() -> {
            if (currentAddress == null || currentAddress.isBlank()) {
                return;
            }
            try {
                List<Email> newEmails = serverClient.fetchInbox(currentAddress, lastReceivedId);
                if (!newEmails.isEmpty()) {
                    Collections.reverse(newEmails);
                    Platform.runLater(() -> {
                        for (Email email : newEmails) {
                            messages.add(0, email);
                            lastReceivedId = Math.max(lastReceivedId, email.getId());
                        }
                        showInfo("Nuova posta ricevuta", "Sono arrivati " + newEmails.size() + " nuovi messaggi.");
                    });
                }
                Platform.runLater(() -> setStatus(true));
            } catch (IOException e) {
                Platform.runLater(() -> setStatus(false));
            }
        }, 0, 5, TimeUnit.SECONDS);
    }

    private void showDetails(Email email) {
        if (email == null) {
            clearDetails();
            return;
        }
        fromLabel.setText(email.getSender());
        toLabel.setText(String.join(", ", email.getRecipients()));
        subjectLabel.setText(email.getSubject());
        dateLabel.setText(email.getFormattedDate());
        bodyArea.setText(email.getBody());
    }

    private void clearDetails() {
        fromLabel.setText("");
        toLabel.setText("");
        subjectLabel.setText("");
        dateLabel.setText("");
        bodyArea.setText("");
    }

    private boolean isValidEmail(String email) {
        return email != null && emailPattern.matcher(email.trim()).matches();
    }

    private void showComposeDialog(String recipients, String subject, String body) {
        while (true) {
            Dialog<ButtonType> dialog = new Dialog<>();
            dialog.setTitle("Scrivi messaggio");
            dialog.setHeaderText("Compila i campi per inviare una mail");
            dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

            TextField recipientsField = new TextField(recipients);
            recipientsField.setPromptText("destinatario1@mail.com, destinatario2@mail.com");
            TextField subjectField = new TextField(subject);
            TextArea bodyField = new TextArea(body);
            bodyField.setWrapText(true);
            bodyField.setPrefRowCount(10);

            GridPane pane = new GridPane();
            pane.setHgap(10);
            pane.setVgap(10);
            pane.add(new Label("A:"), 0, 0);
            pane.add(recipientsField, 1, 0);
            pane.add(new Label("Oggetto:"), 0, 1);
            pane.add(subjectField, 1, 1);
            pane.add(new Label("Testo:"), 0, 2);
            pane.add(bodyField, 1, 2);
            dialog.getDialogPane().setContent(pane);

            Optional<ButtonType> result = dialog.showAndWait();
            if (result.isEmpty() || result.get() != ButtonType.OK) {
                return;
            }
            List<String> recipientsList = Stream.of(recipientsField.getText().split(","))
                    .map(String::trim)
                    .filter(s -> !s.isBlank())
                    .collect(Collectors.toList());
            if (recipientsList.isEmpty()) {
                showError("Destinatari mancanti", "Inserisci almeno un destinatario.");
                continue;
            }
            if (!recipientsList.stream().allMatch(this::isValidEmail)) {
                showError("Formato destinatari errato", "Verifica che tutti gli indirizzi email siano sintatticamente corretti.");
                continue;
            }
            if (currentAddress == null || currentAddress.isBlank()) {
                showError("Non autenticato", "Effettua il login prima di inviare un messaggio.");
                return;
            }
            Thread sendThread = new Thread(() -> {
                try {
                    serverClient.sendEmail(currentAddress, recipientsList, subjectField.getText().trim(), bodyField.getText().trim());
                    Platform.runLater(() -> showInfo("Messaggio inviato", "La mail è stata inviata correttamente."));
                } catch (IOException e) {
                    Platform.runLater(() -> showError("Invio fallito", e.getMessage()));
                }
            });
            sendThread.setDaemon(true);
            sendThread.start();
            return;
        }
    }

    public void shutdown() {
        poller.shutdownNow();
        try {
            poller.awaitTermination(1, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    private String prependPrefix(String subject, String prefix) {
        if (subject == null || subject.isBlank()) {
            return prefix;
        }
        if (subject.startsWith(prefix)) {
            return subject;
        }
        return prefix + " " + subject;
    }

    private void setStatus(boolean connected) {
        statusLabel.setText(connected ? "Stato: CONNESSO" : "Stato: NON CONNESSO");
    }

    private void showInfo(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.show();
    }

    private void showError(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.show();
    }
}
