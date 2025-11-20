import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

import java.io.*;
import java.net.*;

// Testing server features
public class ServerTest {

    // DummySocket acts like a Socket but doesn't make a real network connection
    static class DummySocket extends Socket {
        private final ByteArrayInputStream input;
        private final ByteArrayOutputStream output;

        public DummySocket() {
            input = new ByteArrayInputStream(new byte[0]); // No input data
            output = new ByteArrayOutputStream(); // Capture output data
        }

        @Override
        public InputStream getInputStream() {
            return input; // Return empty input
        }

        @Override
        public OutputStream getOutputStream() {
            return output; // Capture output
        }

        @Override
        public InetAddress getInetAddress() {
            try {
                return InetAddress.getByName("127.0.0.1");
            } catch (Exception e) {
                return null;
            }
        }
    }

    // DummyClientHandler behaves like a ClientHandler but stores messages internally
    static class DummyClientHandler extends ClientHandler {
        public String output = ""; // Stores messages sent to this handler

        public DummyClientHandler(String nickname) throws IOException {
            super(new DummySocket()); // Use dummy socket to avoid real connections

            // Set client's nickname directly
            try {
                java.lang.reflect.Field clientNameField = ClientHandler.class.getDeclaredField("clientName");
                clientNameField.setAccessible(true);
                clientNameField.set(this, nickname);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }

        @Override
        void sendMessage(String message) {
            output += message + "\n"; // Save message internally instead of sending
        }
    }

    // Reset server state before each test
    @Before
    public void setUp() {
        Server.clearClients();
    }

    @Test
    public void testIsUsernameTaken() throws IOException {
        DummyClientHandler clientMartynas = new DummyClientHandler("Martynas");
        Server.getActiveClients().put("Martynas", clientMartynas);

        assertTrue(Server.isUsernameTaken("Martynas")); // Username "Martynas" is taken
        assertFalse(Server.isUsernameTaken("Bob")); // Username "Bob" is available
    }

    @Test
    public void testDisconnectClient() throws IOException {
        DummyClientHandler clientMartynas = new DummyClientHandler("Martynas");
        DummyClientHandler clientBob = new DummyClientHandler("Bob");
        Server.getActiveClients().put("Martynas", clientMartynas);
        Server.getActiveClients().put("Bob", clientBob);

        Server.setCoordinatorUsername("Martynas"); // Martynas is initially coordinator
        Server.disconnectClient("Martynas"); // Disconnect Martynas

        assertEquals("Bob", Server.getCoordinatorUsername()); // Bob becomes new coordinator
        assertFalse(Server.getActiveClients().containsKey("Martynas")); // Martynas is disconnected
    }

    @Test
    public void testSendDirectMessage() throws IOException {
        DummyClientHandler clientMartynas = new DummyClientHandler("Martynas");
        DummyClientHandler clientBob = new DummyClientHandler("Bob");
        Server.getActiveClients().put("Martynas", clientMartynas);
        Server.getActiveClients().put("Bob", clientBob);

        Server.sendDirectMessage("Martynas", "Bob", "Hello Bob!");
        assertTrue(clientBob.output.contains("[Private] Martynas: Hello Bob!")); // Bob receives direct message

        Server.sendDirectMessage("Martynas", "Charlie", "Hello Charlie!");
        assertTrue(clientMartynas.output.contains("User Charlie does not exist or is not online.")); // Martynas gets error message
    }

    @Test
    public void testSendChatMessage() throws IOException {
        DummyClientHandler clientMartynas = new DummyClientHandler("Martynas");
        DummyClientHandler clientBob = new DummyClientHandler("Bob");
        Server.getActiveClients().put("Martynas", clientMartynas);
        Server.getActiveClients().put("Bob", clientBob);

        Server.sendChatMessage("Martynas", "Hello everyone!");
        // Both Martynas and Bob receive the broadcasted message
        assertTrue(clientMartynas.output.contains("Martynas: Hello everyone!"));
        assertTrue(clientBob.output.contains("Martynas: Hello everyone!"));
    }
}

