/**
 * MyMessageBox.java
 *
 * A utility class that creates and displays a modal message box (dialogue)
 * with a specified title and message for the user.
 */

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;

public class MyMessageBox {

    /**
     * Displays a modal message box to the user with the given title and message.
     *
     * @param title   The title of the message box window.
     * @param message The content or explanation to display inside the message box.
     */
    public static void show(String title, String message) {
        // Create a new stage (window) for the dialog
        Stage dialogStage = new Stage();

        // Ensure this dialog is always on top and blocks interaction with other windows
        dialogStage.initModality(Modality.APPLICATION_MODAL);

        // Set the window title
        dialogStage.setTitle(title);

        // Create a VBox layout container for the message and button
        VBox vbox = new VBox(10);             // Vertical spacing of 10 pixels
        vbox.setAlignment(Pos.CENTER);        // Centre alignment for child nodes
        vbox.setPadding(new Insets(20));      // Outer padding around the VBox
        vbox.getStyleClass().add("my-message-box");  // Apply a custom CSS style class

        // Create a label to hold and display the message text
        Label label = new Label(message);
        label.getStyleClass().add("my-message-label");  // Apply custom CSS style class
        label.setWrapText(true);                        // Enable text wrapping if needed
        label.setMaxWidth(400);                         // Set maximum label width for wrapping

        // Create an OK button to close the dialogue
        Button okButton = new Button("OK");
        okButton.getStyleClass().add("my-message-button");  // Apply custom CSS style class
        okButton.setDefaultButton(true);                    // Respond to Enter key by default
        okButton.setOnAction(e -> dialogStage.close());     // Close the dialogue on click

        // Add label and button to the VBox
        vbox.getChildren().addAll(label, okButton);

        // Create a scene containing the VBox
        Scene scene = new Scene(vbox);

        // Attach the external CSS stylesheet for styling the message box
        scene.getStylesheets().add(MyMessageBox.class.getResource("styles.css").toExternalForm());

        // Set the scene on the stage and size it accordingly
        dialogStage.setScene(scene);
        dialogStage.sizeToScene();

        // Show the window as a modal dialogue and wait for it to close before returning
        dialogStage.showAndWait();
    }
}