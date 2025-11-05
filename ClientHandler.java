package Handlers;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.Set;

/**
 * ClientHandler: maneja la comunicación con un cliente.
 */
public class ClientHandler implements Runnable {
    private final Socket socket;
    private final Set<ClientHandler> clients;
    private BufferedReader in;
    private PrintWriter out;
    private String username;

    public ClientHandler(Socket clientSocket, Set<ClientHandler> clients) {
        this.socket = clientSocket;
        this.clients = clients;
        this.username = "User-" + clientSocket.getPort();
        try {
            this.in = new BufferedReader(new InputStreamReader(socket.getInputStream(), "UTF-8"));
            this.out = new PrintWriter(socket.getOutputStream(), true);
            sendMessage("Bienvenido! Tu nombre actual es: " + this.username);
            broadcastSystem("** " + this.username + " se ha unido al chat **");
        } catch (IOException ex) {
            closeEverything();
        }
    }

    @Override
    public void run() {
        String line;
        try {
            while ((line = in.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;

                if (line.startsWith("/name ")) {
                    String newName = line.substring(6).trim();
                    if (!newName.isEmpty()) {
                        changeUserName(newName);
                    } else {
                        sendMessage("Uso: /name <nuevoNombre>");
                    }
                } else if (line.startsWith("/msg ")) {
                    String rest = line.substring(5).trim();
                    int firstSpace = rest.indexOf(' ');
                    if (firstSpace > 0) {
                        String dest = rest.substring(0, firstSpace);
                        String msg = rest.substring(firstSpace + 1);
                        boolean ok = sendMsgToUser(dest, msg);
                        if (!ok) {
                            sendMessage("Usuario '" + dest + "' no encontrado.");
                        }
                    } else {
                        sendMessage("Uso: /msg <usuario> <mensaje>");
                    }
                } else if (line.startsWith("/all ")) {
                    String msg = line.substring(5);
                    int sent = broadcastFrom(username, msg);
                    sendMessage("Mensaje enviado a " + sent + " cliente(s).");
                } else if (line.equalsIgnoreCase("/who")) {
                    sendWhoList();
                } else if (line.startsWith("/connect ")) {
                    // no soportado en el servidor: lo maneja el cliente localmente
                    sendMessage("Comando /connect handled by client.");
                } else if (line.equalsIgnoreCase("/quit")) {
                    sendMessage("Adios!");
                    break;
                } else {
                    int sent = broadcastFrom(username, line);
                    sendMessage("Mensaje enviado a " + sent + " cliente(s).");
                }
            }
        } catch (IOException ex) {
            // cliente desconectado o error
        } finally {
            closeEverything();
        }
    }

    // Cambia el username y notifica al resto
    public void changeUserName(String newName) {
        // si quieres evitar duplicados, puedes comprobar aquí
        String old = this.username;
        this.username = newName;
        sendMessage("Nombre cambiado a: " + this.username);
        broadcastSystem("** " + old + " ahora es " + this.username + " **");
    }

    // Envía un mensaje privado a un usuario específico (por username exacto, case-insensitive)
    // Devuelve true si se encontró el usuario y se entregó, false si no existe
    public boolean sendMsgToUser(String destUsername, String message) {
        for (ClientHandler ch : clients) {
            if (ch.getUsername().equalsIgnoreCase(destUsername)) {
                ch.sendMessage("[privado de " + username + "]: " + message);
                if (!ch.equals(this)) {
                    this.sendMessage("[privado a " + ch.getUsername() + "]: " + message);
                }
                return true;
            }
        }
        return false;
    }

    // Broadcast desde un usuario: retorna cuántos clientes recibieron el mensaje
    public int broadcastFrom(String fromUser, String message) {
        int count = 0;
        for (ClientHandler ch : clients) {
            // enviamos a todos, incluido el emisor
            ch.sendMessage("[" + fromUser + "]: " + message);
            count++;
        }
        return count;
    }

    // Broadcast de sistema (no cuenta ni repite mensajes al emisor)
    public void broadcastSystem(String message) {
        for (ClientHandler ch : clients) {
            ch.sendMessage(message);
        }
    }

    // Envía la lista de usuarios conectados al cliente que la solicita
    public void sendWhoList() {
        StringBuilder sb = new StringBuilder();
        sb.append("Usuarios conectados (").append(clients.size()).append("): ");
        boolean first = true;
        for (ClientHandler ch : clients) {
            if (!first) sb.append(", ");
            sb.append(ch.getUsername());
            first = false;
        }
        sendMessage(sb.toString());
    }

    // Envía un mensaje a este cliente
    public synchronized void sendMessage(String message) {
        out.println(message);
    }

    public String getUsername() {
        return username;
    }

    // Cierra streams, socket y remueve de la lista de clientes
    private void closeEverything() {
        try {
            clients.remove(this);
            broadcastSystem("** " + this.username + " se ha desconectado **");
            if (in != null) in.close();
            if (out != null) out.close();
            if (socket != null && !socket.isClosed()) socket.close();
        } catch (IOException ex) {
            // ignorar
        }
    }
}
