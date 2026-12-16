package com.chess.chessclient.ui;

import com.chess.chessclient.ChessApp;
import com.chess.chessclient.net.Message;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.control.ButtonBar;
import javafx.stage.Modality;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.util.Duration;
import java.util.HashMap;
import java.util.Map;

public class LobbyView implements Screen {
    private final ChessApp app;
    private final BorderPane root = new BorderPane();

    private final TableView<String[]> onlineTable = new TableView<>();
    private final TableView<String[]> rankTable = new TableView<>();
    private final Label myRankLabel = new Label();
    private final Label header = new Label();
    private final Label status = new Label();
    private final Map<String, Alert> inviteDialogs = new HashMap<>();   // mã phòng → hộp thoại

    private final Button findBtn = new Button("Find match");
    private boolean searching = false;
    private Timeline waitTimer;        // cập nhật "đã chờ n giây" mỗi giây khi đang tìm trận
    private long searchStart;          // thời điểm nhận 202 FIND_MATCH (mili giây)

    public LobbyView(ChessApp app) {
        this.app = app;

        // ----- Thanh trên: tên, rating, chế độ, đăng xuất -----
        header.getStyleClass().add("user-chip");
        updateHeader();
        Button logoutBtn = Theme.button("Log out");
        logoutBtn.setOnAction(e -> app.send("LOGOUT"));

        // ----- Bảng người online: dòng USER|name|rating|mode|status -----
        onlineTable.getColumns().add(column("Name", 1));
        onlineTable.getColumns().add(column("Rating", 2));
        onlineTable.getColumns().add(column("Mode", 3));
        TableColumn<String[], String> statusCol = new TableColumn<>("Status");
        statusCol.setCellValueFactory(d -> new SimpleStringProperty(statusText(d.getValue()[4])));
        onlineTable.getColumns().add(statusCol);
        onlineTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        onlineTable.setPlaceholder(Theme.label("Nobody is online", "muted"));

        Button refreshOnlineBtn = Theme.button("Refresh");
        refreshOnlineBtn.setOnAction(e -> app.send("LIST_ONLINE"));      // chỉ làm mới bảng online
        VBox left = Theme.card(
                Theme.cardHeader("Online players", refreshOnlineBtn),
                onlineTable);
        VBox.setVgrow(onlineTable, Priority.ALWAYS);

        // ----- Bảng xếp hạng: dòng RANK|rank|name|rating|W|D|L -----
        rankTable.getColumns().add(column("#", 1));
        rankTable.getColumns().add(column("Name", 2));
        rankTable.getColumns().add(column("Rating", 3));
        rankTable.getColumns().add(column("Wins", 4));
        rankTable.getColumns().add(column("Draws", 5));
        rankTable.getColumns().add(column("Losses", 6));
        rankTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        rankTable.setPlaceholder(Theme.label("No data yet", "muted"));
        myRankLabel.getStyleClass().add("status-text");
        Button refreshRankBtn = Theme.button("Refresh");
        refreshRankBtn.setOnAction(e -> app.send("LEADERBOARD|10"));    // chỉ làm mới bảng xếp hạng
        VBox right = Theme.card(
                Theme.cardHeader("Leaderboard", refreshRankBtn),
                rankTable, myRankLabel);
        VBox.setVgrow(rankTable, Priority.ALWAYS);

        HBox center = new HBox(24, left, right);
        HBox.setHgrow(left, Priority.ALWAYS);
        HBox.setHgrow(right, Priority.ALWAYS);
        left.setPrefWidth(1);                    // hai thẻ chia đều chiều ngang
        right.setPrefWidth(1);
        center.setPadding(new Insets(24));

        // ----- Thanh dưới: nút chức năng -----
        findBtn.getStyleClass().addAll("primary", "big");
        Button roomBtn = Theme.button("Create room", "big");
        findBtn.setOnAction(e -> {
            closeAllInvites();
            if (!searching) app.send("FIND_MATCH");
            else            app.send("CANCEL_MATCH");
            findBtn.setDisable(true);            // khóa tới khi server trả lời
        });
        roomBtn.setOnAction(e -> {
            closeAllInvites();
            app.send("CREATE_ROOM");
        });
        status.getStyleClass().add("status-text");
        HBox bottom = new HBox(findBtn, roomBtn, status);
        bottom.getStyleClass().add("action-bar");

        root.setTop(Theme.topBar(header, logoutBtn));
        root.setCenter(center);
        root.setBottom(bottom);

        refresh();     // vừa vào sảnh thì tải dữ liệu ngay
    }

    // Hiện hộp thoại mời (KHÔNG chặn cửa sổ, có thể hiện nhiều cái cùng lúc)
    private void showInvite(Message msg) {
        String host = msg.arg(0), rating = msg.arg(1), roomId = msg.arg(2);
        ButtonType accept  = new ButtonType("Accept", ButtonBar.ButtonData.YES);
        ButtonType decline = new ButtonType("Decline", ButtonBar.ButtonData.NO);

        Alert dlg = Theme.style(new Alert(Alert.AlertType.CONFIRMATION,
                host + " (" + rating + ") invites you to play a game.", accept, decline));
        dlg.setTitle("Invitation – room " + roomId);
        dlg.setHeaderText(null);
        dlg.initModality(Modality.NONE);          // không chặn cửa sổ chính

        dlg.setOnHidden(e -> {
            // Nếu không còn trong map → đã bị chương trình đóng (INVITE_CANCELLED…) → không gửi gì
            if (inviteDialogs.remove(roomId) == null) return;
            if (dlg.getResult() == accept) app.send("ACCEPT_INVITE|" + roomId);
            else                           app.send("DECLINE_INVITE|" + roomId);
        });

        inviteDialogs.put(roomId, dlg);
        dlg.show();                               // show(), KHÔNG phải showAndWait()
    }

    // Đóng mọi hộp thoại mời mà không gửi gì (server tự hủy lời mời khi mình rời IDLE)
    private void closeAllInvites() {
        for (Alert dlg : inviteDialogs.values().toArray(new Alert[0])) {
            inviteDialogs.clear();
            dlg.close();
        }
        inviteDialogs.clear();
    }

    @Override
    public Parent root() { return root; }

    private void refresh() {
        app.send("LIST_ONLINE");
        app.send("LEADERBOARD|10");
    }

    private void setSearching(boolean on) {
        searching = on;
        findBtn.setText(on ? "Cancel search" : "Find match");
        if (waitTimer != null) { waitTimer.stop(); waitTimer = null; }
        if (!on) { status.setText(""); return; }
        // Hiện thời gian đã chờ (design UC7): với RANKED, chờ càng lâu khoảng rating càng nới
        searchStart = System.currentTimeMillis();
        updateSearchStatus();
        waitTimer = new Timeline(new KeyFrame(Duration.seconds(1), e -> updateSearchStatus()));
        waitTimer.setCycleCount(Animation.INDEFINITE);
        waitTimer.play();
    }

    private void updateSearchStatus() {
        if (!app.isShowing(this)) {        // đã rời sảnh (mất kết nối...) → dừng đồng hồ
            if (waitTimer != null) waitTimer.stop();
            return;
        }
        long seconds = (System.currentTimeMillis() - searchStart) / 1000;
        String what = "RANKED".equals(app.myMode) ? "Looking for an opponent of similar rating" : "Looking for an opponent";
        status.setText(what + " · waited " + seconds + " s");
    }

    @Override
    public void onMessage(Message msg) {
        switch (msg.command()) {
            case "LIST_ONLINE" -> {
                if (msg.isOk()) onlineTable.getItems().setAll(msg.data());
            }
            case "LEADERBOARD" -> {
                if (!msg.isOk()) return;
                rankTable.getItems().setAll(msg.data());
                // 200|LEADERBOARD|k|my_rank|my_rating
                app.myRating = Integer.parseInt(msg.arg(2));
                myRankLabel.setText("Your rank: #" + msg.arg(1) + " (" + msg.arg(2) + ")");
                updateHeader();
            }
            case "LOGOUT" -> {
                if (msg.isOk()) {
                    setSearching(false);
                    app.stopHeartbeat();
                    app.myUser = null;
                    app.show(new LoginView(app, ""));
                }
            }
            case "FIND_MATCH" -> {
                findBtn.setDisable(false);
                if (msg.isOk()) setSearching(true);              // 202
                else status.setText("Cannot search for a match: " + msg.arg(0));
            }
            case "CANCEL_MATCH" -> {
                findBtn.setDisable(false);
                if (msg.isOk()) setSearching(false);             // 200
                // 405 WRONG_STATE: vừa được ghép xong, GAME_START sắp tới → bỏ qua
            }
            case "CREATE_ROOM" -> {
                if (msg.isOk()) app.show(new RoomView(app, msg.arg(0)));    // 201|CREATE_ROOM|R3
                else status.setText("Cannot create a room: " + msg.arg(0));
            }
            case "INVITED" -> showInvite(msg);                              // INVITED|host|rating|room
            case "INVITE_CANCELLED" -> {                                    // INVITE_CANCELLED|room
                Alert dlg = inviteDialogs.remove(msg.arg(0));               // XÓA khỏi map TRƯỚC...
                if (dlg != null) dlg.close();                               // ...rồi mới đóng
            }
            case "ACCEPT_INVITE" -> {
                if (!msg.isOk()) status.setText(switch (msg.arg(0)) {
                    case "NO_SUCH_INVITE" -> "This invitation is no longer valid";
                    case "ROOM_FULL"      -> "The room is already full";
                    default               -> "Error: " + msg.arg(0);
                });
                // 200: chờ GAME_START
            }
            case "GAME_START" -> {
                setSearching(false);
                closeAllInvites();
                app.show(new GameView(app, msg));
            }
            default -> { }   // PING và các bản tin khác: bỏ qua
        }
    }

    private void updateHeader() {
        header.setText(app.myUser + " · " + app.myRating + " · " + app.myMode);
    }

    // Tạo một cột hiển thị phần tử thứ 'index' của mỗi dòng String[]
    private static TableColumn<String[], String> column(String title, int index) {
        TableColumn<String[], String> col = new TableColumn<>(title);
        col.setCellValueFactory(d -> new SimpleStringProperty(d.getValue()[index]));
        return col;
    }

    static String statusText(String s) {          // RoomView dùng lại
        return switch (s) {
            case "IDLE"   -> "Available";
            case "QUEUED" -> "Searching";
            case "ROOM"   -> "In a room";
            case "INGAME" -> "Playing";
            default       -> s;
        };
    }
}