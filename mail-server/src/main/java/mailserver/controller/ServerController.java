package mailserver.controller;

import mailserver.model.MailboxRepository;
import mailserver.network.MailServer;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;

public class ServerController {

    @FXML
    private Button startButton;

    @FXML
    private Button stopButton;

    @FXML
    private Label statusLabel;

    @FXML
    private TextArea logArea;

    private MailServer mailServer;
    private MailboxRepository repository;

    @FXML
    public void initialize() {
        repository = new MailboxRepository();
        mailServer = new MailServer(repository, this::appendLog);
        updateStatus(false);
        stopButton.setDisable(true);
    }

    @FXML
    private void onStartServer() {
        startButton.setDisable(true);
        stopButton.setDisable(false);
        mailServer.startServer(8189);
        updateStatus(true);
        appendLog("Server avviato sulla porta 8189");
    }

    @FXML
    private void onStopServer() {
        startButton.setDisable(false);
        stopButton.setDisable(true);
        mailServer.shutdown();
        updateStatus(false);
        appendLog("Server arrestato dall'interfaccia utente");
    }

    public void shutdown() {
        if (mailServer != null) {
            mailServer.shutdown();
        }
    }

    private void updateStatus(boolean running) {
        Platform.runLater(() -> {
            statusLabel.setText(running ? "Stato: CONNESSO" : "Stato: DISCONNESSO");
            statusLabel.getStyleClass().removeAll("status-online", "status-offline");
            statusLabel.getStyleClass().add(running ? "status-online" : "status-offline");
        });
    }

    private void appendLog(String message) {
        Platform.runLater(() -> {
            logArea.appendText(message + "\n");
            logArea.setScrollTop(Double.MAX_VALUE);
        });
    }
}
