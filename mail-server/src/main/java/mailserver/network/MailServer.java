package mailserver.network;

import mailserver.model.MailboxRepository;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

public class MailServer {

    private final MailboxRepository repository;
    private final Consumer<String> logger;
    private final ExecutorService pool = Executors.newCachedThreadPool();
    private volatile boolean running;
    private ServerSocket serverSocket;

    public MailServer(MailboxRepository repository, Consumer<String> logger) {
        this.repository = repository;
        this.logger = logger;
    }

    public void startServer(int port) {
        if (running) {
            logger.accept("Il server è già in esecuzione.");
            return;
        }
        running = true;
        pool.submit(() -> {
            try (ServerSocket server = new ServerSocket(port)) {
                serverSocket = server;
                logger.accept("Server in ascolto sulla porta " + port);
                while (running) {
                    try {
                        Socket clientSocket = server.accept();
                        logger.accept("Connessione aperta da " + clientSocket.getRemoteSocketAddress());
                        pool.submit(new ServerConnectionHandler(clientSocket, repository, logger));
                    } catch (SocketException e) {
                        if (running) {
                            logger.accept("Errore socket: " + e.getMessage());
                        }
                    }
                }
            } catch (IOException e) {
                running = false;
                logger.accept("Impossibile avviare il server: " + e.getMessage());
            }
        });
    }

    public void shutdown() {
        running = false;
        try {
            if (serverSocket != null) {
                serverSocket.close();
            }
        } catch (IOException e) {
            logger.accept("Errore nell'arresto del server: " + e.getMessage());
        }
        pool.shutdownNow();
    }
}
