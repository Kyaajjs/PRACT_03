package client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;

public class ChatClient {
    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;
    private BufferedReader console;

    // startConnection: IP y puerto
    public void startConnection(String ip, int port) throws IOException {
        socket = new Socket(ip, port);
        out = new PrintWriter(socket.getOutputStream(), true);
        in = new BufferedReader(new InputStreamReader(socket.getInputStream(), "UTF-8"));
        console = new BufferedReader(new InputStreamReader(System.in, "UTF-8"));

        // Thread para leer mensajes del servidor
        new Thread(() -> {
            String serverMsg;
            try {
                while ((serverMsg = in.readLine()) != null) {
                    System.out.println(serverMsg);
                }
            } catch (IOException e) {
                System.out.println("Desconectado del servidor.");
            }
        }).start();

        System.out.println("Conectado al servidor " + ip + ":" + port + ". Usa /name /msg /all /who /connect /quit");
        handleConsoleInput();
    }

    private void handleConsoleInput() {
        String userInput;
        try {
            while ((userInput = console.readLine()) != null) {
                if (userInput.startsWith("/connect ")) {
                    // /connect ip port
                    String[] parts = userInput.split("\\s+");
                    if (parts.length == 3) {
                        String ip = parts[1];
                        int port = Integer.parseInt(parts[2]);
                        // reconectar: cerramos la conexión actual y abrimos nueva
                        stopConnection();
                        try {
                            startConnection(ip, port);
                        } catch (IOException ex) {
                            System.err.println("No se pudo conectar a " + ip + ":" + port + " -> " + ex.getMessage());
                            // reintentar? por ahora solo terminamos el loop local para que el usuario vea el error
                            break;
                        }
                        return; // startConnection creó nuevo loop de consola
                    } else {
                        System.out.println("Uso: /connect <ip> <port>");
                    }
                } else {
                    // mandar la línea al servidor
                    if (out != null) out.println(userInput);
                    if (userInput.equalsIgnoreCase("/quit")) break;
                }
            }
        } catch (IOException ex) {
            System.err.println("Error leyendo consola: " + ex.getMessage());
        } finally {
            stopConnection();
        }
    }

    public void stopConnection() {
        try {
            if (out != null) out.close();
            if (in != null) in.close();
            if (socket != null && !socket.isClosed()) socket.close();
            // not closing console para que el proceso no termine inmediatamente en algunos IDEs
        } catch (IOException ex) {
            // ignore
        } finally {
            out = null;
            in = null;
            socket = null;
        }
    }

    // main de prueba
    public static void main(String[] args) {
        ChatClient client = new ChatClient();
        String ip = "127.0.0.1";
        int port = 8080;
        try {
            client.startConnection(ip, port);
        } catch (IOException ex) {
            System.err.println("No se pudo conectar: " + ex.getMessage());
        }
    }
}
