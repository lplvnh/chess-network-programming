package com.chess.chessclient.ui;

import com.chess.chessclient.ChessApp;
import com.chess.chessclient.net.Message;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.util.LinkedHashMap;
import java.util.Map;

public class RoomView implements Screen {
    private final ChessApp app;
    private final BorderPane root = new BorderPane();
    private final TableView<String[]> onlineTable = new TableView<>();
    private final ListView<String> invitedList = new ListView<>();
    private final Map<String, String> invited = new LinkedHashMap<>();   // tên → tình trạng
    private final Label status = new Label();

    public RoomView(ChessApp app, String roomId) {
        this.app = app;

        Button leaveBtn = Theme.button("Leave room");
        leaveBtn.setOnAction(e -> app.send("LEAVE_ROOM"));

        // Bảng online (dòng USER|name|rating|mode|status)
        onlineTable.getColumns().add(column("Name", 1));
        onlineTable.getColumns().add(column("Rating", 2));
        onlineTable.getColumns().add(column("Mode", 3));
        TableColumn<String[], String> statusCol = new TableColumn<>("Status");
        statusCol.setCellValueFactory(d -> new SimpleStringProperty(LobbyView.statusText(d.getValue()[4])));
        onlineTable.getColumns().add(statusCol);
        onlineTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        onlineTable.setPlaceholder(Theme.label("Nobody is online", "muted"));

        Button refreshBtn = Theme.button("Refresh");
        refreshBtn.setOnAction(e -> app.send("LIST_ONLINE"));
        Button inviteBtn = Theme.button("Invite selected player", "primary", "big");
        inviteBtn.setOnAction(e -> inviteSelected());

        VBox left = Theme.card(
                Theme.cardHeader("Online players", refreshBtn),
                onlineTable, inviteBtn);
        VBox.setVgrow(onlineTable, Priority.ALWAYS);
        invitedList.setPlaceholder(Theme.label("No invitations yet", "muted"));
        VBox right = Theme.card(
                Theme.label("Sent invitations", "h2"),
                Theme.label("Each invitation expires after 20 seconds", "muted"),
                invitedList);
        VBox.setVgrow(invitedList, Priority.ALWAYS);

        HBox center = new HBox(24, left, right);
        HBox.setHgrow(left, Priority.ALWAYS);
        HBox.setHgrow(right, Priority.ALWAYS);
        left.setPrefWidth(3);                    // bảng online rộng hơn danh sách lời mời
        right.setPrefWidth(2);
        center.setPadding(new Insets(24));

        status.getStyleClass().add("msg-error");
        HBox bottom = new HBox(Theme.label("Room " + roomId + " · waiting for an opponent", "status-text"),
                Theme.spacer(), status);
        bottom.getStyleClass().add("action-bar");

        root.setTop(Theme.topBar(Theme.label("Room " + roomId, "user-chip"), leaveBtn));
        root.setCenter(center);
        root.setBottom(bottom);

        app.send("LIST_ONLINE");
    }

    @Override
    public Parent root() { return root; }

    private void inviteSelected() {
        String[] row = onlineTable.getSelectionModel().getSelectedItem();
        if (row == null) { status.setText("Select a player in the table first"); return; }
        String name = row[1];
        if (name.equals(app.myUser)) { status.setText("You cannot invite yourself"); return; }
        // VALIDATE: cột trạng thái (USER|name|rating|mode|status) phải là IDLE, nếu không
        // server chắc chắn trả 409 USER_BUSY. Bảng có thể đã cũ nên server vẫn kiểm tra lại.
        if (!row[4].equals("IDLE")) {
            status.setText("This player is busy (" + LobbyView.statusText(row[4]) + "). Refresh or choose someone else");
            return;
        }
        status.setText("");
        app.send("INVITE|" + name);
    }

    @Override
    public void onMessage(Message msg) {
        switch (msg.command()) {
            case "LIST_ONLINE" -> {
                if (msg.isOk()) onlineTable.getItems().setAll(msg.data());
            }
            case "INVITE" -> {
                if (msg.isOk()) setInvited(msg.arg(0), "waiting for reply");     // 200|INVITE|bob
                else status.setText(switch (msg.arg(0)) {
                    case "SELF_INVITE"     -> "You cannot invite yourself";
                    case "USER_NOT_ONLINE" -> "This player is no longer online";
                    case "USER_BUSY"       -> "This player is busy";
                    default                -> "Error: " + msg.arg(0);
                });
            }
            case "INVITE_DECLINED" -> setInvited(msg.arg(0), "declined / expired");
            case "LEAVE_ROOM" -> {
                if (msg.isOk()) app.show(new LobbyView(app));
            }
            case "GAME_START" -> app.show(new GameView(app, msg));     // có người nhận lời
            default -> { }
        }
    }

    private void setInvited(String name, String state) {
        invited.put(name, state);
        invitedList.getItems().setAll(
                invited.entrySet().stream().map(e -> e.getKey() + " — " + e.getValue()).toList());
    }

    private static TableColumn<String[], String> column(String title, int index) {
        TableColumn<String[], String> col = new TableColumn<>(title);
        col.setCellValueFactory(d -> new SimpleStringProperty(d.getValue()[index]));
        return col;
    }
}