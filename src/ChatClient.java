import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.io.IOException;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.Arrays;
import java.util.List;
import java.util.Scanner;

/**
 * ChatClient is a JavaFX application that connects to a chat server.
 * It handles nickname submission, message exchange, and displays chat messages
 * alongside a list of active users.
 */
public class ChatClient extends Application {

    // Networking and UI resources
    private Socket socket;
    private Scanner in;
    private PrintWriter out;
    private Thread serverListenerThread;
    private final StringProperty userName = new SimpleStringProperty("You");
    private Scene nicknameScene;
    private Scene chatScene;
    private Stage primaryStage;
    private ListView<String> chatMessagesList;
    private TextField chatInputField;
    private final ObservableList<String> userList = FXCollections.observableArrayList();
    private String activeUsersListCoordinator = null;

    // Establishes connection, sets up the nickname scene, and starts listening to server messages.
    @Override
    public void start(Stage primaryStage) {
        try {
            socket = new Socket("localhost", 2000);
            in = new Scanner(socket.getInputStream());
            out = new PrintWriter(socket.getOutputStream(), true);
        } catch (IOException e) {
            MyMessageBox.show("Error", "Server is not running. Exiting application.");
            Platform.exit();
            return;
        }
        this.primaryStage = primaryStage;
        setupNicknameSceneSelection();
        primaryStage.setScene(nicknameScene);
        primaryStage.setTitle("MP Chat - v1.0");
        primaryStage.show();

        serverListenerThread = new Thread(() -> {
            while (in.hasNextLine()) {
                String line = in.nextLine();
                processServerMessage(line);
            }
            shutdownClient();
        });
        serverListenerThread.start();
    }

    // Ensures proper shutdown of client resources.
    @Override
    public void stop() {
        shutdownClient();
    }

    // Closes the socket, stops the listener thread, and closes the primary stage.
    private void shutdownClient() {
        try {
            if (socket != null) {
                socket.close();
            }
        } catch (IOException ignored) {}
        if (serverListenerThread != null && serverListenerThread.isAlive()) {
            serverListenerThread.interrupt();
        }
        Platform.runLater(() -> {
            if (primaryStage != null) {
                primaryStage.close();
            }
        });
    }

    // Processes messages received from the server and updates the UI accordingly.
    private void processServerMessage(String line) {
        if (line.startsWith("SUBMITNAME")) {
            Platform.runLater(() -> primaryStage.setScene(nicknameScene));
        } else if (line.startsWith("NAMETAKEN")) {
            Platform.runLater(() -> MyMessageBox.show("Warning", "That name is already taken. Please choose another."));
        } else if (line.startsWith("NAMEERROR")) {
            String msg = line.substring("NAMEERROR".length()).trim();
            Platform.runLater(() -> MyMessageBox.show("Error", msg));
        } else if (line.startsWith("NAMEACCEPTED")) {
            String acceptedName = line.substring("NAMEACCEPTED".length()).trim();
            userName.set(acceptedName);
            Platform.runLater(() -> {
                initializeChatScene();
                primaryStage.setTitle("MP Chat Client v1.0 (C) 2025 - User: " + userName.get());
                primaryStage.setScene(chatScene);
            });
        } else if (line.startsWith("USERLIST")) {
            String usersPart = line.substring("USERLIST".length()).trim();
            List<String> users = Arrays.asList(usersPart.split("\\s+"));
            Platform.runLater(() -> {
                if (!users.isEmpty()) {
                    activeUsersListCoordinator = users.get(0);
                    userList.setAll(users);
                    setupCoordinatorAsFirst();
                }
            });
        } else {
            Platform.runLater(() -> chatMessagesList.getItems().add(line));
        }
    }

    // Rearranges the user list to ensure the coordinator is at the top.
    private void setupCoordinatorAsFirst() {
        if (activeUsersListCoordinator == null || userList.isEmpty()) return;
        userList.remove(activeUsersListCoordinator);
        userList.add(0, activeUsersListCoordinator);
    }

    // Sets up the scene where users can enter their nickname.
    private void setupNicknameSceneSelection() {
        final int maxLength = 20;
        VBox userNameBox = new VBox(10);
        userNameBox.setId("userNameBox");
        userNameBox.setPadding(new Insets(10));
        Label promptLabel = new Label("Enter your nickname:");
        TextField nicknameField = new TextField();
        nicknameField.setPromptText("Nickname");
        TextFormatter<String> formatter = new TextFormatter<>(change ->
                change.getControlNewText().length() <= maxLength ? change : null
        );
        nicknameField.setTextFormatter(formatter);
        Button confirmButton = new Button("Join Chat");
        confirmButton.setOnAction(event -> submitNickname(nicknameField));
        nicknameField.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER) {
                submitNickname(nicknameField);
            }
        });
        userNameBox.getChildren().addAll(promptLabel, nicknameField, confirmButton);
        nicknameScene = new Scene(userNameBox, 200, 150);
        nicknameScene.getStylesheets().add(getClass().getResource("styles.css").toExternalForm());
    }

    // Validates and submits the entered nickname to the server.
    private void submitNickname(TextField nicknameField) {
        String enteredNickname = nicknameField.getText().trim();
        if (enteredNickname.isEmpty() || !enteredNickname.matches("[A-Za-z0-9]+")) {
            MyMessageBox.show("Invalid Input", "Nickname must contain only letters and numbers and No Spaces!");
        } else {
            out.println(enteredNickname);
        }
    }

    // Initialises the main chat scene with chat messages and active users list.
    private void initializeChatScene() {
        chatMessagesList = new ListView<>();
        chatMessagesList.setId("chatMessagesList");
        chatMessagesList.getItems().addListener((ListChangeListener<String>) change ->
                Platform.runLater(() -> chatMessagesList.scrollTo(chatMessagesList.getItems().size() - 1))
        );
        chatMessagesList.setCellFactory(lv -> {
            ListCell<String> cell = new ListCell<String>() {
                @Override
                protected void updateItem(String text, boolean empty) {
                    super.updateItem(text, empty);
                    getStyleClass().removeAll("server-message", "private-message");
                    if (empty || text == null) {
                        setText(null);
                    } else {
                        setText(text);
                        setWrapText(true);
                        if (text.startsWith("[Server]")) {
                            getStyleClass().add("server-message");
                        } else if (text.startsWith("[Private]")) {
                            getStyleClass().add("private-message");
                        }
                    }
                }
            };
            cell.prefWidthProperty().bind(lv.widthProperty().subtract(20));
            cell.setMinHeight(Region.USE_PREF_SIZE);
            cell.setMaxHeight(Region.USE_PREF_SIZE);
            return cell;
        });
        chatMessagesList.setFixedCellSize(-1);

        ListView<String> usersOn = new ListView<>();
        usersOn.setId("usersOn");
        usersOn.setItems(userList);
        usersOn.setCellFactory(listView -> new ListCell<String>() {
            @Override
            protected void updateItem(String userName, boolean empty) {
                super.updateItem(userName, empty);
                if (empty || userName == null) {
                    setText(null);
                    setGraphic(null);
                    getStyleClass().remove("coordinator");
                } else {
                    setText(userName);
                    if (userName.equals(activeUsersListCoordinator)) {
                        if (!getStyleClass().contains("coordinator")) {
                            getStyleClass().add("coordinator");
                        }
                    } else {
                        getStyleClass().remove("coordinator");
                    }
                }
            }
        });

        chatInputField = new TextField();
        chatInputField.setPromptText("Type your message...");
        Button sendButton = new Button("Send / Enter");
        sendButton.setId("sendButton");
        sendButton.setOnAction(event -> sendMessage());
        Button quitButton = new Button("Exit / Quit");
        quitButton.setId("quitButton");
        quitButton.setOnAction(event -> quitClient());
        chatInputField.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER) {
                sendMessage();
            }
        });
        HBox inputBox = new HBox(10, chatInputField, sendButton, quitButton);
        inputBox.setId("inputBox");
        HBox.setHgrow(chatInputField, Priority.ALWAYS);
        VBox chatBox = new VBox(chatMessagesList, inputBox);
        chatBox.setId("chatBox");
        VBox.setVgrow(chatMessagesList, Priority.ALWAYS);

        Label activeUsersLabel = new Label();
        userList.addListener((ListChangeListener<String>) change ->
                activeUsersLabel.setText("Active Users (" + userList.size() + ")")
        );
        activeUsersLabel.setId("activeUsersLabel");
        activeUsersLabel.setMaxWidth(Double.MAX_VALUE);

        VBox usersBox = new VBox(10, activeUsersLabel, usersOn);
        VBox.setVgrow(usersOn, Priority.ALWAYS);

        SplitPane splitPane = new SplitPane(chatBox, usersBox);
        splitPane.setDividerPositions(0.80);
        BorderPane mainLayout = new BorderPane();
        mainLayout.setCenter(splitPane);
        chatScene = new Scene(mainLayout, 800, 400);
        chatScene.getStylesheets().add(getClass().getResource("styles.css").toExternalForm());
    }

    // Sends a message from the input field to the server.
    private void sendMessage() {
        String message = chatInputField.getText().trim();
        if (!message.isEmpty()) {
            out.println(message);
            chatInputField.clear();
        }
    }

    // Terminates the client application.
    static void quitClient() {
        Platform.exit();
        System.exit(0);
    }

    // Launches the application.
    public static void main(String[] args) {
        launch();
    }
}
