# Mail Server

Server JavaFX che gestisce le caselle postali predefinite e persiste i messaggi su file.

## Descrizione

Il server espone un’interfaccia grafica che mostra il log di questi eventi:
- apertura/chiusura connessione client
- invio messaggi
- errori di consegna

Gestisco i comandi text-based:
- `AUTH|email`
- `FETCH|email|lastId`
- `SEND|sender|destinatari|subject|body|timestamp`
- `DELETE|email|messageId`
