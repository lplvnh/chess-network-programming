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

        Button leaveBtn = Theme.button("Rời phòng");
        leaveBtn.setOnAction(e -> app.send("LEAVE_ROOM"));

        // Bảng online (dòng USER|name|rating|mode|status)
        onlineTable.getColumns().add(column("Tên", 1));
        onlineTable.getColumns().add(column("Rating", 2));
        onlineTable.getColumns().add(column("Chế độ", 3));
        TableColumn<String[], String> statusCol = new TableColumn<>("Trạng thái");
        statusCol.setCellValueFactory(d -> new SimpleStringProperty(LobbyView.statusText(d.getValue()[4])));
        onlineTable.getColumns().add(statusCol);
        onlineTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        onlineTable.setPlaceholder(Theme.label("Chưa có ai online", "muted"));

        Button refreshBtn = Theme.button("Làm mới");
        refreshBtn.setOnAction(e -> app.send("LIST_ONLINE"));
        Button inviteBtn = Theme.button("Mời người đã chọn", "primary", "big");
        inviteBtn.setOnAction(e -> inviteSelected());

        VBox left = Theme.card(
                Theme.cardHeader("Người đang online", refreshBtn),
                onlineTable, inviteBtn);
        VBox.setVgrow(onlineTable, Priority.ALWAYS);
        invitedList.setPlaceholder(Theme.label("Chưa mời ai", "muted"));
        VBox right = Theme.card(
                Theme.label("Lời mời đã gửi", "h2"),
                Theme.label("Mỗi lời mời hết hạn sau 20 giây", "muted"),
                invitedList);
        VBox.setVgrow(invitedList, Priority.ALWAYS);

        HBox center = new HBox(24, left, right);
        HBox.setHgrow(left, Priority.ALWAYS);
        HBox.setHgrow(right, Priority.ALWAYS);
        left.setPrefWidth(3);                    // bảng online rộng hơn danh sách lời mời
        right.setPrefWidth(2);
        center.setPadding(new Insets(24));

        status.getStyleClass().add("msg-error");
        HBox bottom = new HBox(Theme.label("Phòng " + roomId + " · đang chờ đối thủ", "status-text"),
                Theme.spacer(), status);
        bottom.getStyleClass().add("action-bar");

        root.setTop(Theme.topBar(Theme.label("Phòng " + roomId, "user-chip"), leaveBtn));
        root.setCenter(center);
        root.setBottom(bottom);

        app.send("LIST_ONLINE");
    }

    @Override
    public Parent root() { return root; }

    private void inviteSelected() {
        String[] row = onlineTable.getSelectionModel().getSelectedItem();
        if (row == null) { status.setText("Hãy chọn một người trong bảng"); return; }
        String name = row[1];
        if (name.equals(app.myUser)) { status.setText("Không thể tự mời mình"); return; }
        // VALIDATE: cột trạng thái (USER|name|rating|mode|status) phải là IDLE, nếu không
        // server chắc chắn trả 409 USER_BUSY. Bảng có thể đã cũ nên server vẫn kiểm tra lại.
        if (!row[4].equals("IDLE")) {
            status.setText("Người này đang bận (" + row[4] + "), hãy bấm Làm mới hoặc chọn người khác");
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
                if (msg.isOk()) setInvited(msg.arg(0), "đang chờ trả lời");     // 200|INVITE|bob
                else status.setText(switch (msg.arg(0)) {
                    case "SELF_INVITE"     -> "Không thể tự mời mình";
                    case "USER_NOT_ONLINE" -> "Người này không còn online";
                    case "USER_BUSY"       -> "Người này đang bận";
                    default                -> "Lỗi: " + msg.arg(0);
                });
            }
            case "INVITE_DECLINED" -> setInvited(msg.arg(0), "đã từ chối / hết hạn");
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