package com.chess.chessclient.ui;

import javafx.geometry.HPos;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Cursor;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.StackPane;

import com.chess.chessclient.game.Chess;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

// Bàn cờ 8x8: vẽ từ FEN, cho người chơi chọn nước đi, báo ra ngoài qua onMove.
// Validate phía client: chỉ cho đi các nước hợp lệ theo luật cờ (lớp Chess),
// nước sai bị chặn ngay tại đây và báo qua onReject, không gửi lên server.
// Server vẫn kiểm tra lại mọi nước đi (406 ILLEGAL) vì không tin client.
public class BoardView extends GridPane {
    // Cạnh một ô (px): theo chiều cao màn hình để bàn cờ lớn nhất có thể mà vẫn vừa cửa sổ
    // (màn hình 1080p → 92px, màn hình 720p → 56px)
    private static final int CELL = (int) Math.max(56, Math.min(92,
            (javafx.stage.Screen.getPrimary().getVisualBounds().getHeight() - 230) / 8.5));

    // Cả hai bên dùng hình quân đặc, phân biệt bằng màu tô (trắng viền đen / đen)
    // để nhìn rõ trên máy chiếu
    private static final Map<Character, String> GLYPH = Map.of(
            'k', "♚", 'q', "♛", 'r', "♜", 'b', "♝", 'n', "♞", 'p', "♟");

    // Màu ô
    private static final String LIGHT = "#E9EDF2", DARK = "#9AAABD";          // xám xanh trung tính
    private static final String LAST_LIGHT = "#CFE2FB", LAST_DARK = "#8DB1E0"; // nước vừa đi: xanh nhạt
    private static final String SELECTED = "#9CC7FF";
    private static final String CHECK = "#FF6961";

    private final StackPane[] cells = new StackPane[64];   // cells[ô] = khung của ô đó
    private final Label[] pieces = new Label[64];          // chữ quân cờ trong ô
    private final char[] board = new char[64];             // '.' hoặc ký tự quân, giống server
    private boolean flipped = false;                       // true = nhìn từ phía đen
    private boolean enabled = false;
    private char myColor = 'w';
    private int selected = -1;                             // ô đang chọn, -1 = chưa chọn
    private int lastFrom = -1, lastTo = -1;                // nước vừa đi (tô sáng)
    private Consumer<String> onMove = uci -> { };
    private Consumer<String> onReject = reason -> { };

    private Chess.Position pos;                      // thế cờ đầy đủ đọc từ FEN (null nếu FEN hỏng)
    private List<Chess.Move> legal;                  // nước hợp lệ của mình, null = không biết

    public BoardView() {
        java.util.Arrays.fill(board, '.');
        for (int sq = 0; sq < 64; sq++) {
            Label piece = new Label();
            piece.setMouseTransparent(true);
            StackPane cell = new StackPane(piece);
            cell.setMinSize(CELL, CELL);
            cell.setPrefSize(CELL, CELL);
            cell.setMaxSize(CELL, CELL);
            cell.setAlignment(Pos.CENTER);
            cell.setCursor(Cursor.HAND);
            final int square = sq;                   // lambda cần biến không đổi
            cell.setOnMouseClicked(e -> onSquareClicked(square));
            cells[sq] = cell;
            pieces[sq] = piece;
        }
        setHgap(0);
        setVgap(0);
        layoutCells();
        repaint();
    }

    // ----- API cho GameView -----
    public void setOnMove(Consumer<String> handler) { onMove = handler; }
    public void setOnReject(Consumer<String> handler) { onReject = handler; }

    public void setMyColor(String color) {           // "WHITE" / "BLACK"
        myColor = color.equals("WHITE") ? 'w' : 'b';
        flipped = myColor == 'b';
        layoutCells();
    }

    public void setEnabled(boolean on) {
        enabled = on;
        if (!on) selected = -1;
        // Tới lượt mình: tính sẵn mọi nước hợp lệ. Nếu không đọc được FEN thì để null,
        // khi đó client không chặn gì và để server quyết định.
        legal = (on && pos != null) ? Chess.legalMoves(pos) : null;
        repaint();
    }

    public void setLastMove(String uci) {            // "e2e4" → tô sáng e2 và e4
        lastFrom = squareIndex(uci.substring(0, 2));
        lastTo   = squareIndex(uci.substring(2, 4));
        repaint();
    }

    // Đọc phần 1 của FEN vào mảng board (cùng cách parseFen bên server)
    public void setFen(String fen) {
        pos = Chess.parseFen(fen);
        legal = null;                                // thế cờ mới: tính lại khi setEnabled(true)
        String placement = fen.split(" ")[0];
        int sq = 0;
        for (char ch : placement.toCharArray()) {
            if (ch == '/') continue;
            if (Character.isDigit(ch)) {
                for (int i = 0; i < ch - '0'; i++) board[sq++] = '.';
            } else {
                board[sq++] = ch;
            }
        }
        selected = -1;
        repaint();
    }

    // ----- Bố trí: 64 ô ở cột 1–8, hàng 0–7; số hàng ở cột 0; chữ cột ở hàng 8 -----
    private void layoutCells() {
        getChildren().clear();
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                int sq = flipped ? (7 - r) * 8 + (7 - c) : r * 8 + c;
                add(cells[sq], c + 1, r);            // GridPane.add(node, cột, hàng)
            }
            Label rank = coord(String.valueOf(flipped ? r + 1 : 8 - r));
            rank.setMinWidth(30);
            add(rank, 0, r);
        }
        for (int c = 0; c < 8; c++) {
            Label file = coord(String.valueOf((char) (flipped ? 'h' - c : 'a' + c)));
            file.setMinHeight(30);
            add(file, c + 1, 8);
        }
    }

    private static Label coord(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("coord");
        GridPane.setHalignment(l, HPos.CENTER);
        GridPane.setValignment(l, VPos.CENTER);
        return l;
    }

    // ----- Vẽ lại màu ô và quân -----
    private void repaint() {
        int checkedKing = checkedKingSquare();
        for (int sq = 0; sq < 64; sq++) {
            int r = sq / 8, c = sq % 8;
            boolean light = (r + c) % 2 == 0;
            String bg = light ? LIGHT : DARK;
            if (sq == lastFrom || sq == lastTo) bg = light ? LAST_LIGHT : LAST_DARK;  // nước vừa đi
            if (sq == checkedKing) bg = CHECK;                                         // vua bị chiếu
            if (sq == selected) bg = SELECTED;                                         // ô đang chọn

            boolean target = isTarget(selected, sq);
            String border = "";
            if (target && board[sq] != '.')          // ô có quân địch ăn được: viền đậm
                border = "-fx-border-color: #0071E3; -fx-border-width: 5;";
            cells[sq].setStyle("-fx-background-color: " + bg + ";" + border);

            Label piece = pieces[sq];
            char p = board[sq];
            if (p != '.') {
                boolean white = Character.isUpperCase(p);
                piece.setText(GLYPH.get(Character.toLowerCase(p)));
                piece.setStyle("-fx-font-family: 'Segoe UI Symbol';"
                        + "-fx-font-size: " + (int) (CELL * 0.72) + "px;"
                        + "-fx-text-fill: " + (white ? "#FFFFFF" : "#141414") + ";"
                        + "-fx-effect: dropshadow(gaussian, " + (white ? "#141414" : "rgba(255,255,255,0.35)")
                        + ", " + (white ? "3, 1.0" : "2, 0.6") + ", 0, 0);");
            } else if (target) {                     // ô trống đi được: chấm tròn
                piece.setText("●");
                piece.setStyle("-fx-font-size: " + (int) (CELL * 0.32) + "px; -fx-text-fill: rgba(0,113,227,0.55);");
            } else {
                piece.setText("");
                piece.setStyle("");
            }
        }
    }

    // Ô của vua đang bị chiếu (bên sắp đi), -1 nếu không có
    private int checkedKingSquare() {
        if (pos == null || !Chess.inCheck(pos, pos.side)) return -1;
        char king = pos.side == 'w' ? 'K' : 'k';
        for (int sq = 0; sq < 64; sq++) if (board[sq] == king) return sq;
        return -1;
    }

    // ----- Xử lý bấm ô -----
    private void onSquareClicked(int sq) {
        if (!enabled) return;
        char piece = board[sq];
        boolean mine = piece != '.' && (Character.isUpperCase(piece) ? 'w' : 'b') == myColor;

        if (selected == -1 || mine && sq != selected) {   // lần bấm 1 (hoặc đổi sang quân khác của mình)
            if (!mine) return;                             // chọn ô trống / quân đối thủ: bỏ qua
            if (legal != null && !hasMoveFrom(sq)) {
                onReject.accept("This piece has no legal moves");
                selected = -1;
            } else {
                selected = sq;                             // tô sáng các ô quân này đi được
            }
        } else if (sq == selected) {                  // bấm lại chính nó: bỏ chọn
            selected = -1;
        } else {                                      // lần bấm 2: ô đích → tạo nước đi
            if (legal != null && !isTarget(selected, sq)) {   // VALIDATE: nước sai luật → chặn, không gửi
                onReject.accept("Illegal move: " + squareName(selected) + squareName(sq));
                selected = -1;
                repaint();
                return;
            }
            String uci = squareName(selected) + squareName(sq);
            if (isPromotion(selected, sq)) {
                Optional<String> promo = askPromotion();
                if (promo.isEmpty()) { selected = -1; repaint(); return; }   // bấm Hủy
                uci += promo.get();
            }
            selected = -1;
            repaint();
            onMove.accept(uci);                       // báo cho GameView gửi đi
            return;
        }
        repaint();
    }

    // Quân ở ô from có ít nhất một nước hợp lệ?
    private boolean hasMoveFrom(int from) {
        for (Chess.Move m : legal) if (m.from() == from) return true;
        return false;
    }

    // from → to có phải nước hợp lệ không? (false nếu chưa chọn quân hoặc chưa biết nước hợp lệ)
    private boolean isTarget(int from, int to) {
        if (from == -1 || legal == null) return false;
        for (Chess.Move m : legal) if (m.from() == from && m.to() == to) return true;
        return false;
    }

    // Nước này có phải phong cấp không? Có danh sách nước hợp lệ thì hỏi luật cờ
    // (chỉ khi nước đó thật sự là phong cấp); không có thì đoán theo hàng cuối như trước.
    private boolean isPromotion(int from, int to) {
        if (legal != null) {
            for (Chess.Move m : legal)
                if (m.from() == from && m.to() == to && m.promo() != 0) return true;
            return false;
        }
        char p = board[from];
        int toRow = to / 8;
        return (p == 'P' && toRow == 0) || (p == 'p' && toRow == 7);
    }

    private Optional<String> askPromotion() {
        ChoiceDialog<String> dlg = Theme.style(new ChoiceDialog<>("Queen", "Queen", "Rook", "Bishop", "Knight"));
        dlg.setTitle("Promotion");
        dlg.setHeaderText("Choose a piece to promote to");
        return dlg.showAndWait().map(choice -> switch (choice) {
            case "Rook"   -> "r";
            case "Bishop" -> "b";
            case "Knight" -> "n";
            default      -> "q";
        });
    }

    // Đổi qua lại giữa số ô và tên ô (giống server)
    private static String squareName(int sq) {
        return "" + (char) ('a' + sq % 8) + (char) ('0' + 8 - sq / 8);
    }

    private static int squareIndex(String name) {
        return (8 - (name.charAt(1) - '0')) * 8 + (name.charAt(0) - 'a');
    }
}
