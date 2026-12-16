package com.chess.chessclient.ui;

import com.chess.chessclient.ChessApp;
import com.chess.chessclient.net.Message;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;

public class GameView implements Screen {
    private final ChessApp app;
    private final BorderPane root = new BorderPane();
    private final BoardView board = new BoardView();

    private final String myColor;                 // "WHITE" / "BLACK"
    private final Label turnLabel = Theme.label("", "turn-pill");
    private final Label status = Theme.label("", "msg-error");
    private final VBox drawOfferBar = new VBox();      // khung "Đối thủ đề nghị hòa"
    private HBox meCard, oppCard;                       // thẻ người chơi, tô đậm bên đang đi

    // Sau GAME_OVER server đã đưa mình về IDLE (sảnh), nhưng màn hình vẫn giữ thế cờ cuối
    // cho tới khi đóng hộp thoại kết quả. Bản tin đến trong lúc đó (ví dụ INVITED) thuộc về
    // sảnh nên được giữ lại rồi chuyển cho LobbyView, không bị bỏ mất.
    private boolean over = false;
    private final List<Message> pending = new ArrayList<>();

    // Trạng thái cầu hòa, theo dõi giống server (drawOfferBy, mustMoveBeforeOffer)
    // để client tự chặn lời cầu hòa chắc chắn bị từ chối, không gửi lên server.
    private boolean myOfferPending = false;       // mình đã cầu hòa, đối thủ chưa trả lời
    private boolean mustMoveBeforeOffer = false;  // đã cầu hòa, phải đi thêm một nước mới được cầu hòa lại

    // msg = GAME_START|room_id|source|color|opp|opp_rating|fen
    public GameView(ChessApp app, Message msg) {
        this.app = app;
        String roomId    = msg.arg(0);
        String source    = msg.arg(1);
        this.myColor     = msg.arg(2);
        String opp       = msg.arg(3);
        String oppRating = msg.arg(4);
        String fen       = msg.arg(5);
        boolean iAmWhite = myColor.equals("WHITE");

        board.setMyColor(myColor);
        board.setFen(fen);
        board.setOnReject(status::setText);       // nước sai luật bị chặn ở client: chỉ báo lỗi
        board.setOnMove(uci -> {
            board.setEnabled(false);              // khóa tới khi server trả lời
            status.setText("");
            showDrawOffer(false); //đi quân = từ chối hòa (server tự báo bên kia)
            app.send("MOVE|" + uci);
        });

        // ----- Thẻ người chơi: đối thủ ở trên, mình ở dưới (giống bàn cờ) -----
        oppCard = playerCard(opp, oppRating, !iAmWhite, "Opponent");
        meCard  = playerCard(app.myUser, String.valueOf(app.myRating), iAmWhite, "You");

        // Xin thua: hỏi lại trước khi gửi
        Button resignBtn = Theme.button("Resign", "danger");
        resignBtn.setOnAction(e -> {
            Alert confirm = Theme.style(new Alert(Alert.AlertType.CONFIRMATION,
                    "Are you sure you want to resign?", ButtonType.YES, ButtonType.NO));
            confirm.setHeaderText(null);
            // !over: trong lúc hộp thoại mở, ván có thể đã kết thúc (bị chiếu hết...) → không gửi
            if (confirm.showAndWait().orElse(ButtonType.NO) == ButtonType.YES && !over)
                app.send("RESIGN");
        });

        // Cầu hòa
        Button drawBtn = Theme.button("Offer draw");
        drawBtn.setOnAction(e -> {
            String reason = drawOfferProblem();
            if (reason != null) { status.setText(reason); return; }   // VALIDATE: không gửi
            app.send("OFFER_DRAW");
        });

        // Khung trả lời lời cầu hòa (ẩn sẵn)
        Button acceptBtn = Theme.button("Accept", "primary");
        Button declineBtn = Theme.button("Decline");
        acceptBtn.setOnAction(e -> { app.send("ACCEPT_DRAW"); showDrawOffer(false); });
        declineBtn.setOnAction(e -> { app.send("DECLINE_DRAW"); showDrawOffer(false); });
        drawOfferBar.getChildren().addAll(new Label("Your opponent offers a draw"), new HBox(10, acceptBtn, declineBtn));
        drawOfferBar.getStyleClass().add("draw-offer");
        showDrawOffer(false);

        // ----- Cột thông tin bên phải -----
        turnLabel.setMaxWidth(Double.MAX_VALUE);
        status.setWrapText(true);
        HBox actions = new HBox(12, drawBtn, resignBtn);
        drawBtn.setMaxWidth(Double.MAX_VALUE);
        resignBtn.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(drawBtn, javafx.scene.layout.Priority.ALWAYS);
        HBox.setHgrow(resignBtn, javafx.scene.layout.Priority.ALWAYS);

        VBox side = Theme.card(
                titleRow(roomId, source),
                oppCard, turnLabel, meCard,
                status, drawOfferBar, Theme.spacerV(), actions);
        side.setPrefWidth(400);
        side.setMinWidth(360);

        // Bàn cờ trong khung gỗ
        StackPane boardFrame = new StackPane(board);
        boardFrame.getStyleClass().add("board-frame");
        boardFrame.setMaxSize(StackPane.USE_PREF_SIZE, StackPane.USE_PREF_SIZE);

        HBox center = new HBox(24, boardFrame, side);
        center.setAlignment(Pos.CENTER);
        center.setPadding(new Insets(16));

        root.setTop(Theme.topBar(Theme.label(app.myUser + " · " + app.myRating, "user-chip")));
        root.setCenter(center);

        updateTurn(fen);
    }

    // Thẻ một người chơi: hình quân theo màu, tên, rating
    private static HBox playerCard(String name, String rating, boolean white, String role) {
        Label piece = Theme.label("♚", "player-piece");
        piece.setStyle("-fx-font-family: 'Segoe UI Symbol';"
                + "-fx-text-fill: " + (white ? "#FFFFFF" : "#141414") + ";"
                + (white ? "-fx-effect: dropshadow(gaussian, #141414, 3, 1.0, 0, 0);" : ""));
        VBox text = new VBox(2, Theme.label(name, "player-name"),
                Theme.label(role + " · " + (white ? "White" : "Black") + " · " + rating, "player-rating"));
        HBox card = new HBox(piece, text);
        card.getStyleClass().add("player-card");
        return card;
    }

    // "Ván R1 · Ghép theo trình độ" trên một dòng
    private static HBox titleRow(String roomId, String source) {
        HBox row = new HBox(10, Theme.label("Game " + roomId, "h2"), Theme.label("· " + sourceText(source), "muted"));
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private static String sourceText(String source) {
        return switch (source) {
            case "RANDOM" -> "Random match";
            case "RANKED" -> "Ranked match";
            case "ROOM"   -> "Private room";
            default       -> source;
        };
    }

    private static String reasonText(String reason) {
        return switch (reason) {
            case "CHECKMATE"             -> "Checkmate";
            case "STALEMATE"             -> "Stalemate (no legal moves, not in check)";
            case "RESIGN"                -> "Resignation";
            case "DRAW_AGREED"           -> "Draw by agreement";
            case "INSUFFICIENT_MATERIAL" -> "Insufficient material";
            case "FIFTY_MOVE"            -> "Fifty-move rule";
            case "THREEFOLD_REPETITION"  -> "Threefold repetition";
            case "DISCONNECT"            -> "Opponent disconnected";
            default                      -> reason;
        };
    }

    // Lý do không được cầu hòa lúc này (cùng điều kiện với server), null nếu được
    private String drawOfferProblem() {
        if (over) return "The game is over";
        if (myOfferPending) return "Your draw offer is still waiting for an answer";
        if (drawOfferBar.isVisible()) return "Your opponent offered a draw: Accept or Decline it";
        if (mustMoveBeforeOffer) return "Make a move before offering a draw again";
        return null;
    }

    private void showDrawOffer(boolean show) {
        drawOfferBar.setVisible(show);
        drawOfferBar.setManaged(show);    // ẩn hẳn, không chiếm chỗ
    }

    @Override
    public Parent root() { return root; }

    @Override
    public void onMessage(Message msg) {
        if (over) { pending.add(msg); return; }       // ván đã xong: để dành cho sảnh
        switch (msg.command()) {
            case "MOVE" -> {
                if (msg.isOk()) {                         // 200|MOVE|uci|flag|fen
                    mustMoveBeforeOffer = false;          // đã đi thêm nước → được cầu hòa lại
                    board.setFen(msg.arg(2));
                    board.setLastMove(msg.arg(0));
                    updateTurn(msg.arg(2));
                    if (msg.arg(1).equals("CHECK")) status.setText("Check!");
                } else {                                  // 406 / 407 / 400
                    status.setText(switch (msg.arg(0)) {
                        case "ILLEGAL"       -> "Illegal move";
                        case "NOT_YOUR_TURN" -> "It is not your turn";
                        default              -> "Error: " + msg.arg(0);
                    });
                    board.setEnabled(msg.arg(0).equals("ILLEGAL"));   // sai nước: cho đi lại
                }
            }
            case "OPP_MOVE" -> {                          // OPP_MOVE|uci|flag|fen
                board.setFen(msg.arg(2));
                board.setLastMove(msg.arg(0));
                updateTurn(msg.arg(2));
                status.setText(msg.arg(1).equals("CHECK") ? "You are in check!" : "");
            }
            case "OFFER_DRAW" -> {
                if (msg.isOk()) { myOfferPending = true; mustMoveBeforeOffer = true; }
                status.setText(switch (msg.code()) {
                    case 200 -> "Draw offer sent";
                    default  -> switch (msg.arg(0)) {
                        case "ALREADY_PENDING" -> "A draw offer is already pending";
                        case "WAIT_YOUR_MOVE"  -> "Make a move before offering a draw again";
                        default                -> "Error: " + msg.arg(0);
                    };
                });
            }
            case "DRAW_OFFERED"  -> showDrawOffer(true);
            case "DRAW_DECLINED" -> {
                myOfferPending = false;
                status.setText("Your opponent declined the draw");
            }
            case "DECLINE_DRAW", "ACCEPT_DRAW", "RESIGN" -> { }   // 200: không cần làm gì, chờ bản tin tiếp
            case "GAME_OVER" -> showGameOver(msg);
            default -> { }
        }
    }

    // Phần 2 của FEN cho biết lượt ai: mở/khóa bàn cờ theo đó
    private void updateTurn(String fen) {
        String side = fen.split(" ")[1];                       // "w" hoặc "b"
        boolean myTurn = side.equals(myColor.equals("WHITE") ? "w" : "b");
        board.setEnabled(myTurn);
        turnLabel.setText(myTurn ? "▶ Your turn" : "Waiting for opponent…");
        turnLabel.getStyleClass().removeAll("mine", "theirs");
        turnLabel.getStyleClass().add(myTurn ? "mine" : "theirs");
        meCard.getStyleClass().remove("active");
        oppCard.getStyleClass().remove("active");
        (myTurn ? meCard : oppCard).getStyleClass().add("active");
    }

    // GAME_OVER|result|reason|new_rating|delta
    private void showGameOver(Message msg) {
        showDrawOffer(false);
        board.setEnabled(false);
        String result = switch (msg.arg(0)) {
            case "WIN"  -> "You won!";
            case "LOSS" -> "You lost.";
            default     -> "Draw.";
        };
        app.myRating = Integer.parseInt(msg.arg(2));

        Alert alert = Theme.style(new Alert(Alert.AlertType.INFORMATION));
        alert.setTitle("Game over");
        alert.setHeaderText(result);
        alert.setContentText(reasonText(msg.arg(1))
                + "\n\nNew rating: " + msg.arg(2) + " (" + msg.arg(3) + ")");
        // show() thay vì showAndWait(): không chặn trong lúc chờ người dùng đóng hộp thoại,
        // các bản tin đến sau vẫn được nhận và để dành trong 'pending'
        alert.setOnHidden(e -> {
            if (!app.isShowing(this)) return;    // đã mất kết nối → đang ở màn hình đăng nhập
            LobbyView lobby = new LobbyView(app);
            app.show(lobby);
            for (Message m : pending) lobby.onMessage(m);   // đúng thứ tự đã nhận
            pending.clear();
        });
        over = true;
        alert.show();
    }
}
