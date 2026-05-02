module com.example.eye_reminder_system {
    requires javafx.controls;
    requires javafx.fxml;
    requires java.desktop;
    requires java.prefs;
    requires java.net.http;
    requires java.logging;
    requires com.sun.jna;
    requires com.sun.jna.platform;

    opens com.example.eye_reminder_system to javafx.fxml, com.sun.jna;

    exports com.example.eye_reminder_system;
}