package Handlers;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.Set;

/**
 *
 * @author sergi (modificado)
 */
public class ClientHandler implements Runnable {

    private final Socket socket;
    private final Set<ClientHandler> clients;
    private BufferedReader in;
    private PrintWriter out;

    private String username = "";

    public ClientHandler(Socket clientSocket, Set<ClientHandler> clients) {
        this.socket = clientSocket;
        this.clients = clients;
    }

    @Override
    public void run() {

        try {
            in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            // autoFlush = true para evitar flush manual constante
            out = new PrintWriter(socket.getOutputStream(), true);

            // Mensajes iniciales al cliente
            Thread.sleep(200);
            out.println("se ha establecido la conexión");
            out.println("introduce tu nombre de usuario:");

            // Leemos el nombre inicial (bloqueante hasta que el cliente lo envíe)
            String inputMessage = in.readLine();
            if (inputMessage == null) {
                disconnect();
                return;
            }
            username = inputMessage.trim();
            System.err.println(username + " se ha unido al chat");
            broadcastSystemMessage(username + " se ha unido al chat", this);

            // Bucle principal: procesar mensajes del cliente
            while ((inputMessage = in.readLine()) != null) {
                inputMessage = inputMessage.trim();
                if (inputMessage.isEmpty()) continue;

                // Salida del chat
                if ("/exit".equalsIgnoreCase(inputMessage)) {
                    out.println("Adiós " + username);
                    break;
                }

                // Protocolo simple: PREFIX:...
                // Ejemplos:
                // CHANGE_NAME:nuevoNombre
                // SEND:destinatario:mensaje...
                // GLOBAL:mensaje...
                if (inputMessage.startsWith("CHANGE_NAME:")) {
                    String[] parts = inputMessage.split(":", 2);
                    if (parts.length == 2) {
                        ChangeUserName(parts[1].trim());
                    } else {
                        out.println("Formato inválido para CHANGE_NAME. Uso: CHANGE_NAME:<nuevoNombre>");
                    }
                } else if (inputMessage.startsWith("SEND:")) {
                    String[] parts = inputMessage.split(":", 3);
                    if (parts.length == 3) {
                        String destinatario = parts[1].trim();
                        String mensaje = parts[2];
                        privateMessage(destinatario, mensaje);
                    } else {
                        out.println("Formato inválido para SEND. Uso: SEND:<usuario>:<mensaje>");
                    }
                } else if (inputMessage.startsWith("GLOBAL:")) {
                    String[] parts = inputMessage.split(":", 2);
                    if (parts.length == 2) {
                        globalMessage(parts[1]);
                    } else {
                        out.println("Formato inválido para GLOBAL. Uso: GLOBAL:<mensaje>");
                    }
                } else {
                    // Si no reconoce protocolo, tratar como mensaje global por defecto
                    globalMessage(inputMessage);
                }
            }

        } catch (IOException ex) {
            System.getLogger(ClientHandler.class.getName()).log(System.Logger.Level.ERROR, (String) null, ex);
        } catch (InterruptedException ex) {
            System.getLogger(ClientHandler.class.getName()).log(System.Logger.Level.ERROR, (String) null, ex);
            Thread.currentThread().interrupt();
        } finally {
            disconnect();
        }
    }

    /**
     * Cambia el nombre de usuario del cliente y notifica al resto.
     *
     * @param newName nombre nuevo
     */
    public void ChangeUserName(String newName) {
        if (newName == null || newName.trim().isEmpty()) {
            out.println("Nombre inválido.");
            return;
        }
        String old = this.username;
        this.username = newName.trim();
        out.println("Tu nombre ha sido cambiado a: " + this.username);
        broadcastSystemMessage(old + " cambió su nombre a " + this.username, this);
        System.err.println(old + " cambió su nombre a " + this.username);
    }

    /**
     * Envía un mensaje privado a un usuario en la red.
     *
     * @param target usuario destino
     * @param msg    contenido
     */
    public void privateMessage(String target, String msg) {
        if (target == null || target.isEmpty()) {
            out.println("Destino inválido.");
            return;
        }
        boolean found = false;
        synchronized (clients) {
            for (ClientHandler ch : clients) {
                if (ch != this && ch.username != null && ch.username.equalsIgnoreCase(target)) {
                    ch.out.println("[PRIVADO] " + this.username + ": " + msg);
                    found = true;
                    break; // enviar solo al primer match de nombre
                }
            }
        }
        if (found) {
            out.println("Mensaje privado enviado a " + target);
        } else {
            out.println("Usuario '" + target + "' no está en línea o no existe.");
        }
    }

    /**
     * Envía un mensaje global a todos los usuarios (excepto el emisor).
     * Notifica también cuántos usuarios lo recibieron.
     *
     * @param msg mensaje
     */
    public void globalMessage(String msg) {
        if (msg == null || msg.trim().isEmpty()) {
            out.println("Mensaje vacío. No se envío nada.");
            return;
        }
        int count = 0;
        synchronized (clients) {
            for (ClientHandler ch : clients) {
                if (ch != this) {
                    ch.out.println("[GLOBAL] " + this.username + ": " + msg);
                    count++;
                }
            }
        }
        out.println("Mensaje global enviado a " + count + " usuario(s).");
        System.err.println(this.username + " envió mensaje global a " + count + " usuarios.");
    }

    /**
     * Difunde un mensaje del sistema (se usa para notificaciones como join/leave/rename).
     *
     * @param msg   texto de notificación
     * @param skip  handler a excluir (por ejemplo, quien provocó la acción). Puede ser null.
     */
    private void broadcastSystemMessage(String msg, ClientHandler skip) {
        synchronized (clients) {
            for (ClientHandler ch : clients) {
                if (ch != skip) {
                    ch.out.println("[SYSTEM] " + msg);
                }
            }
        }
    }

    /**
     * Cierra el socket y remueve el cliente del set, notificando la salida.
     */
    private void disconnect() {
        try {
            // Remover de la lista de clientes y notificar
            boolean removed;
            synchronized (clients) {
                removed = clients.remove(this);
            }
            if (removed) {
                System.err.println(username + " se ha desconectado.");
                broadcastSystemMessage(username + " se ha desconectado.", this);
            }
            if (out != null) out.close();
            if (in != null) in.close();
            if (socket != null && !socket.isClosed()) socket.close();
        } catch (IOException ex) {
            System.getLogger(ClientHandler.class.getName()).log(System.Logger.Level.ERROR, (String) null, ex);
        }
    }
}
