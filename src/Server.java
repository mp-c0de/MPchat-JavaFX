/**
 * Server.java
 *
 * This class implements the server-side application for a multi-user chat system.
 * It handles client connections, public and private messaging, coordinator assignment,
 * and disconnection. Active clients are stored in a synchronized LinkedHashMap to preserve
 * the order in which they joined.
 */

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.logging.*;
import java.time.Instant;

class Server {
    // Configuration and state
    static final int MAX_CONNECTIONS = 10;
    static final String ANSI_LIGHT_GREEN = "\u001B[92m";
    static final String ANSI_RED = "\u001B[91m";
    static final String ANSI_RESET = "\u001B[0m";
    
    // Active clients stored in a synchronized LinkedHashMap to maintain join order.
    private static final Map<String, ClientHandler> activeClients =
            Collections.synchronizedMap(new LinkedHashMap<>());
    private static String coordinatorUsername = null;
    private static final Logger logger = Logger.getLogger(Server.class.getName());
    private static final ScheduledExecutorService coordinatorChecker = Executors.newScheduledThreadPool(1);

    // Main method: starts the server and listens for incoming connections.
    public static void main(String[] args) {
        if (args.length < 1) {
            System.out.println("Usage: java Server <portNumber>");
            System.out.println("Error: No port argument provided. Exiting...");
            return;
        }
        int port;
        try {
            port = Integer.parseInt(args[0]);
        } catch (NumberFormatException e) {
            System.out.println("Error: Invalid port argument '" + args[0] + "'. Exiting...");
            return;
        }
        
        System.out.println("Starting server on port " + port + "...");
        ExecutorService clientThreadPool = Executors.newFixedThreadPool(MAX_CONNECTIONS);
        scheduleCoordinatorChecks();
        
        try (ServerSocket serverSocket = new ServerSocket(port)) {
            System.out.println("Server started. Listening on port " + port + "...");
            while (true) {
                Socket clientSocket = serverSocket.accept();
                synchronized(activeClients) {
                    if (activeClients.size() < MAX_CONNECTIONS) {
                        ClientHandler handler = new ClientHandler(clientSocket);
                        clientThreadPool.execute(handler);
                    } else {
                        System.out.println(ANSI_RED + "Maximum connections reached. Refusing new connection." + ANSI_RESET);
                        clientSocket.close();
                    }
                }
            }
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Error handling client I/O", e);
        } finally {
            clientThreadPool.shutdown();
        }
        System.out.println("Server shutting down...");
    }
    
    // Periodically pings clients from the coordinator.
    static void scheduleCoordinatorChecks() {
        coordinatorChecker.scheduleAtFixedRate(() -> {
            String coordName = getCoordinatorUsername();
            if (coordName != null) {
                ClientHandler coordHandler;
                synchronized(activeClients) {
                    coordHandler = activeClients.get(coordName);
                    if (coordHandler != null) {
                        for (ClientHandler ch : activeClients.values()) {
                            if (!ch.getClientName().equals(coordName)) {
                                ch.sendMessage("[Coordinator - " + coordName + "] Ping?");
                            }
                        }
                    }
                }
            }
        }, 20, 20, TimeUnit.SECONDS);
    }
    
    // Checks if a username is already taken.
    static boolean isUsernameTaken(String username) {
        return activeClients.containsKey(username);
    }
    
    // Assigns a user as the coordinator.
    static void setCoordinatorUsername(String username) {
        coordinatorUsername = username;
    }
    
    // Retrieves the current coordinator's username.
    static String getCoordinatorUsername() {
        return coordinatorUsername;
    }
    
    // Provides access to the map of active clients.
    static Map<String, ClientHandler> getActiveClients() {
        return activeClients;
    }
    
    // Sends the active user list to a requester through the coordinator.
    static void listUsersFor(ClientHandler coordinatorClient, String requesterName) {
        ClientHandler requestHandler;
        synchronized(activeClients) {
            requestHandler = activeClients.get(requesterName);
        }
        if (requestHandler == null) return;
        coordinatorClient.sendMessage("[Server] Sending user list to " + requesterName);
        requestHandler.sendMessage("[Server] Currently connected users:");
        String coordinator = getCoordinatorUsername();
        synchronized(activeClients) {
            for (ClientHandler ch : activeClients.values()) {
                StringBuilder userInfo = new StringBuilder(ch.getClientName());
                if (ch.getClientName().equals(coordinator)) {
                    userInfo.append(" (Coordinator)");
                }
                userInfo.append(" (")
                        .append(ch.getIpAddress())
                        .append(":")
                        .append(ch.getPort())
                        .append(")");
                requestHandler.sendMessage("  " + userInfo);
            }
        }
    }
    
    // Handles private messaging and the special "/list" command.
    static void sendDirectMessage(String sender, String recipient, String message) {
        ClientHandler recipientClient, senderClient;
        synchronized(activeClients) {
            recipientClient = activeClients.get(recipient);
            senderClient = activeClients.get(sender);
        }
        Instant timestamp = Instant.now();
        
        if (recipientClient == null) {
            if (senderClient != null) {
                senderClient.sendMessage("[Server] User " + recipient + " does not exist or is not online.");
            }
            System.out.println(ANSI_RED + "Private message failed: " + recipient + " not found." + ANSI_RESET);
            return;
        }
        
        if (recipient.equals(coordinatorUsername) && message.trim().equalsIgnoreCase("/list")) {
            recipientClient.sendMessage("[Private] " + sender + ": " + message);
            System.out.println(timestamp + " - " + ANSI_LIGHT_GREEN + sender 
                               + " requested a user list from coordinator " + recipient + ANSI_RESET);
            listUsersFor(recipientClient, sender);
        } else {
            recipientClient.sendMessage("[Private] " + sender + ": " + message);
            System.out.println(timestamp + " - " + ANSI_LIGHT_GREEN + sender 
                               + " sent a private message to " + recipient + ANSI_RESET);
        }
    }
    
    // Broadcasts a public chat message.
    static void sendChatMessage(String sender, String message) {
        Instant timestamp = Instant.now();
        System.out.println(timestamp + " - " + ANSI_LIGHT_GREEN + sender + " says: " + message + ANSI_RESET);
        synchronized(activeClients) {
            for (ClientHandler clientHandler : activeClients.values()) {
                clientHandler.sendMessage(sender + ": " + message);
            }
        }
    }
    
    // Broadcasts an updated user list to all connected clients.
    static void broadcastUserList() {
        StringBuilder userListBuilder = new StringBuilder("USERLIST");
        synchronized(activeClients) {
            if (coordinatorUsername != null) {
                userListBuilder.append(" ").append(coordinatorUsername);
            }
            for (String userName : activeClients.keySet()) {
                if (!userName.equals(coordinatorUsername)) {
                    userListBuilder.append(" ").append(userName);
                }
            }
            String userListMessage = userListBuilder.toString();
            for (ClientHandler clientHandler : activeClients.values()) {
                clientHandler.sendMessage(userListMessage);
            }
        }
    }
    
    // Disconnects a client and reassigns the coordinator if necessary.
    static void disconnectClient(String userName) {
        synchronized(activeClients) {
            activeClients.remove(userName);
            System.out.println(ANSI_RED + userName + " disconnected." + ANSI_RESET);
            System.out.println("Clients connected: (" + activeClients.size() + ")");
            if (userName.equals(coordinatorUsername)) {
                if (!activeClients.isEmpty()) {
                    // The new coordinator is the next client in join order.
                    coordinatorUsername = activeClients.keySet().iterator().next();
                    sendChatMessage("[Server]", "The new coordinator is " + coordinatorUsername);
                    ClientHandler newCoordinator = activeClients.get(coordinatorUsername);
                    if (newCoordinator != null) {
                        newCoordinator.sendMessage("[Server] You are now the coordinator.");
                    }
                } else {
                    coordinatorUsername = null;
                }
            }
        }
        sendChatMessage("[Server]", userName + " has left the chat.");
        broadcastUserList();
    }
    
    // Helper method for testing only.
    static synchronized void clearClients() {
        activeClients.clear();
        coordinatorUsername = null;
    }
}
