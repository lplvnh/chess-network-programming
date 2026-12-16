package com.chess.chessclient.ui;

import com.chess.chessclient.ChessApp;
import com.chess.chessclient.net.Message;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

public class LoginView implements Screen {
    private final ChessApp app;
    private final HBox root = new HBox();

    private final TextField hostField = new TextField("localhost");
    private final TextField userField = new TextField();
    private final PasswordField passField = new PasswordField();
    private final RadioButton randomBtn = new RadioButton("Random (RANDOM)");
    private final RadioButton rankedBtn = new RadioButton("By rating (RANKED)");
    private final Button loginBtn = Theme.button("Log in", "primary", "big");
    private final Button registerBtn = Theme.button("Register", "big");
    private final Label status = new Label();

    public LoginView(ChessApp app, String initialStatus) {
        this.app = app;

        // ----- Nửa trái: giới thiệu -----
        VBox hero = new VBox(
                Theme.label("♞", "hero-mark"),
                Theme.label("Online Chess", "hero-title"),
                Theme.label("Real-time chess over TCP", "hero-sub"),
                Theme.label("IT4062E · Network Programming", "hero-sub"));
        hero.getStyleClass().add("hero");
        hero.setPrefWidth(520);
        hero.setMinWidth(420);

        // ----- Nửa phải: biểu mẫu -----
        // Chọn chế độ ghép trận
        ToggleGroup modes = new ToggleGroup();
        randomBtn.setToggleGroup(modes);
        rankedBtn.setToggleGroup(modes);
        rankedBtn.setSelected(true);
        randomBtn.getStyleClass().add("mode-option");
        rankedBtn.getStyleClass().add("mode-option");

        hostField.setPromptText("localhost or the server's IP");
        userField.setPromptText("3–20 chars: letters, digits, _");
        passField.setPromptText("4–32 chars, no spaces");

        HBox buttons = new HBox(14, loginBtn, registerBtn);
        buttons.setAlignment(Pos.CENTER_LEFT);

        if (initialStatus.isEmpty()) status.setText("");
        else Theme.setMessage(status, initialStatus, true);
        status.setWrapText(true);
        status.setMaxWidth(340);

        VBox form = Theme.card(
                Theme.label("Sign in", "title"),
                field("Server", hostField),
                field("Username", userField),
                field("Password", passField),
                field("Matchmaking mode", new VBox(8, randomBtn, rankedBtn)),
                buttons,
                status);
        form.setMaxWidth(420);
        form.setStyle("-fx-spacing: 12;");                 // gọn hơn để vừa màn hình 768px
        form.setMaxHeight(VBox.USE_PREF_SIZE);

        StackPane right = new StackPane(form);
        HBox.setHgrow(right, Priority.ALWAYS);

        root.getChildren().addAll(hero, right);

        loginBtn.setOnAction(e -> submit("LOGIN"));
        registerBtn.setOnAction(e -> submit("REGISTER"));
        passField.setOnAction(e -> submit("LOGIN"));       // Enter trong ô mật khẩu = Đăng nhập
        javafx.application.Platform.runLater(userField::requestFocus);   // con trỏ vào sẵn ô tên
    }

    // Một ô nhập có nhãn ở trên
    private static VBox field(String label, javafx.scene.Node input) {
        return new VBox(6, Theme.label(label, "field-label"), input);
    }

    @Override
    public Parent root() { return root; }

    // Bấm Đăng nhập hoặc Đăng ký
    private void submit(String command) {
        String user = userField.getText().trim();
        String pass = passField.getText();

        // Kiểm tra trước ở client (cùng quy tắc với server)
        if (!user.matches("[A-Za-z0-9_]{3,20}")) {
            showError("Username: 3–20 characters, letters, digits and _ only");
            return;
        }
        if (!pass.matches("[!-~]{4,32}")) {                 // ký tự in được, không dấu cách
            showError("Password: 4–32 characters, no spaces");
            return;
        }
        if (pass.contains("|")) {
            showError("Password must not contain |");
            return;
        }

        if (!app.ensureConnected(hostField.getText().trim())) {
            showError("Cannot connect to the server");
            return;
        }

        setBusy(true);
        if (command.equals("REGISTER")) {
            app.send("REGISTER|" + user + "|" + pass);
        } else {
            String mode = randomBtn.isSelected() ? "RANDOM" : "RANKED";
            app.send("LOGIN|" + user + "|" + pass + "|" + mode);
        }
    }

    @Override
    public void onMessage(Message msg) {
        switch (msg.command()) {
            case "REGISTER" -> {
                setBusy(false);
                if (msg.isOk()) showInfo("Registered successfully, please log in");
                else showError(errorText(msg));
            }
            case "LOGIN" -> {
                setBusy(false);
                if (msg.isOk()) {
                    app.myUser = msg.arg(0);
                    app.myRating = Integer.parseInt(msg.arg(1));
                    app.myMode = msg.arg(2);
                    app.startHeartbeat();
                    app.show(new LobbyView(app));
                } else {
                    showError(errorText(msg));
                }
            }
            default -> { }   // bản tin khác: màn hình này không quan tâm
        }
    }

    // Đổi mã lỗi của server sang câu tiếng Việt
    private String errorText(Message msg) {
        return switch (msg.arg(0)) {
            case "BAD_FORMAT"          -> "Invalid data";
            case "USERNAME_TAKEN"      -> "Username already taken";
            case "INVALID_CREDENTIALS" -> "Wrong username or password";
            case "ALREADY_ONLINE"      -> "This account is already logged in elsewhere";
            case "WRONG_STATE"         -> "You are already logged in";
            default                    -> "Error " + msg.code() + ": " + msg.arg(0);
        };
    }

    private void setBusy(boolean busy) {
        loginBtn.setDisable(busy);
        registerBtn.setDisable(busy);
    }

    private void showError(String text) {
        Theme.setMessage(status, text, true);
    }

    private void showInfo(String text) {
        Theme.setMessage(status, text, false);
    }
}
