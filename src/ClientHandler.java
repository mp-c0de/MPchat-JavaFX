import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.util.logging.Logger;
import java.util.logging.Level;

/**
 * ClientHandler.java
 *
 * Handles communication with a connected client. This class manages client registration,
 * message processing, and disconnection on its own thread.
 */
class ClientHandler implements Runnable {
    private final Socket clientSocket;
    private String clientName;
    private final BufferedWriter outputWriter;
    private final BufferedReader inputReader;
    private final String ipAddress;
    private final int port;
    private static final Logger logger = Logger.getLogger(ClientHandler.class.getName());
    
    ClientHandler(Socket socket) throws IOException {
        this.clientSocket = socket;
        this.ipAddress = socket.getInetAddress().getHostAddress();
        this.port = socket.getPort();
        this.inputReader = new BufferedReader(new InputStreamReader(clientSocket.getInputStream()));
        this.outputWriter = new BufferedWriter(new OutputStreamWriter(clientSocket.getOutputStream()));
    }
    
    // Main loop: handles client registration and message processing.
    @Override
    public void run() {
        try {
            outputWriter.write("SUBMITNAME\n");
            outputWriter.flush();
            while (true) {
                String requestedName = inputReader.readLine();
                if (requestedName == null) return;
                requestedName = requestedName.trim();
                if (requestedName.isEmpty()) {
                    outputWriter.write("NAMEERROR Name cannot be empty.\nSUBMITNAME\n");
                    outputWriter.flush();
                    continue;
                }
                if (Server.isUsernameTaken(requestedName)) {
                    outputWriter.write("NAMETAKEN\nSUBMITNAME\n");
                    outputWriter.flush();
                } else {
                    clientName = requestedName;
                    Server.getActiveClients().put(clientName, this);
                    if (Server.getCoordinatorUsername() == null) {
                        Server.setCoordinatorUsername(clientName);
                        System.out.println(Server.ANSI_LIGHT_GREEN + clientName 
                                           + " is the first connection and becomes the coordinator." 
                                           + Server.ANSI_RESET);
                    }
                    outputWriter.write("NAMEACCEPTED " + clientName + "\n");
                    outputWriter.flush();
                    System.out.println(Server.ANSI_LIGHT_GREEN + clientName + " connected from IP: " 
                                       + ipAddress + Server.ANSI_RESET);
                    System.out.println("Clients connected: (" + Server.getActiveClients().size() + ")");
                    Server.sendChatMessage("[Server]", clientName + " has joined the chat!");
                    Server.broadcastUserList();
                    break;
                }
            }
            if (clientName.equals(Server.getCoordinatorUsername())) {
                sendMessage("[Server] Welcome, " + clientName + "! You are the coordinator. Type /help for commands list.");
            } else {
                sendMessage("[Server] Welcome, " + clientName + "! The current coordinator is " 
                        + Server.getCoordinatorUsername() + ". Type /help for command list.");
            }
            String message;
            while ((message = inputReader.readLine()) != null) {
                if (message.trim().equalsIgnoreCase("/quit")) {
                    sendMessage("[Server] Disconnecting...");
                    break;
                }
                processMessage(message);
            }
        } catch (IOException e) {
            System.out.println(Server.ANSI_RED + "Connection error with " + clientName + Server.ANSI_RESET);
            logger.log(Level.SEVERE, "Error in server socket operation", e);
        } finally {
            performDisconnect();
        }
    }
    
    // Processes client messages.
    private void processMessage(String message) {
        if (message.startsWith("/msg ")) {
            String[] parts = message.split(" ", 3);
            if (parts.length == 3) {
                Server.sendDirectMessage(clientName, parts[1], parts[2]);
            } else {
                sendMessage("[Server] Invalid private message format. Use: /msg <user> <message>");
            }
        } else if (message.trim().equalsIgnoreCase("/help")) {
            showHelp();
        } else if (message.trim().equalsIgnoreCase("/list")) {
            if (clientName.equals(Server.getCoordinatorUsername())) {
                listUsers();
            } else {
                sendMessage("[Server] Only the coordinator can run '/list' directly.\n"
                          + "[Server] To request the list, type:\n         /msg " 
                          + Server.getCoordinatorUsername() + " /list");
            }
        } else if (message.trim().equalsIgnoreCase("/quit")) {
            sendMessage("[Server] Disconnecting...");
        } else {
            Server.sendChatMessage(clientName, message);
        }
    }
    
    // Sends the list of connected users.
    private void listUsers() {
        sendMessage("[Server] Currently connected users:");
        String coordinator = Server.getCoordinatorUsername();
        synchronized(Server.getActiveClients()) {
            for (ClientHandler clientHandler : Server.getActiveClients().values()) {
                StringBuilder userInfo = new StringBuilder(clientHandler.getClientName());
                if (clientHandler.getClientName().equals(coordinator)) {
                    userInfo.append(" (Coordinator)");
                }
                userInfo.append(" (").append(clientHandler.getIpAddress())
                        .append(":").append(clientHandler.getPort()).append(")");
                sendMessage("  " + userInfo);
            }
        }
    }
    
    // Displays available commands to the client.
    private void showHelp() {
        sendMessage("[Server] Available commands:");
        sendMessage("  /quit  - Disconnect");
        sendMessage("  /msg <user> <message>  - Send a private message");
        sendMessage("  /msg Coordinator /list  - List all connected users (with IP and port)");
        sendMessage("  /help  - Show this help");
    }
    
    // Closes client connections and notifies the server of disconnection.
    private void performDisconnect() {
        if (clientName != null && Server.getActiveClients().containsKey(clientName)) {
            Server.disconnectClient(clientName);
        }
        try {
            if (outputWriter != null) outputWriter.close();
            if (inputReader != null) inputReader.close();
            if (clientSocket != null) clientSocket.close();
        } catch (IOException e) {
            System.out.println(Server.ANSI_RED + "Error closing connection for " + clientName + Server.ANSI_RESET);
        }
    }
    
    // Sends a message to this client.
    void sendMessage(String message) {
        try {
            outputWriter.write(message + "\n");
            outputWriter.flush();
        } catch (IOException e) {
            System.out.println(Server.ANSI_RED + "Error sending message to " + clientName + Server.ANSI_RESET);
        }
    }
    
    // Accessor methods.
    String getClientName() { return clientName; }
    String getIpAddress() { return ipAddress; }
    int getPort() { return port; }
}
