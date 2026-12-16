package com.chess.chessclient.ui;

import com.chess.chessclient.ChessApp;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.net.URL;

// Các hàm nhỏ dựng giao diện theo cùng một kiểu (màu, cỡ chữ nằm trong app.css)
public final class Theme {
    private Theme() { }

    // Đường dẫn tới app.css; null nếu thiếu file (khi đó app vẫn chạy, chỉ mất giao diện)
    public static final String CSS;
    static {
        URL url = ChessApp.class.getResource("app.css");
        CSS = (url == null) ? null : url.toExternalForm();
    }

    // Hộp thoại có cửa sổ riêng nên phải gắn stylesheet riêng
    public static <T extends Dialog<?>> T style(T dialog) {
        if (CSS != null) dialog.getDialogPane().getStylesheets().add(CSS);
        return dialog;
    }

    public static Label label(String text, String... styleClasses) {
        Label l = new Label(text);
        l.getStyleClass().addAll(styleClasses);
        return l;
    }

    public static Button button(String text, String... styleClasses) {
        Button b = new Button(text);
        b.getStyleClass().addAll(styleClasses);
        return b;
    }

    // Khoảng trống co giãn, đẩy các phần tử sau nó sang phải
    public static Region spacer() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    // Khoảng trống co giãn theo chiều dọc, đẩy các phần tử sau nó xuống đáy
    public static Region spacerV() {
        Region r = new Region();
        VBox.setVgrow(r, Priority.ALWAYS);
        return r;
    }

    // Thanh trên cùng: logo + tên ứng dụng, phần còn lại do màn hình truyền vào
    public static HBox topBar(Node... right) {
        HBox bar = new HBox(label("♞", "brand-mark"), label("Online Chess", "brand"), spacer());
        bar.getChildren().addAll(right);
        bar.getStyleClass().add("top-bar");
        bar.setAlignment(Pos.CENTER_LEFT);
        return bar;
    }

    // Dòng tiêu đề của một thẻ: tên bên trái, nút (nếu có) bên phải, căn giữa theo chiều dọc
    public static HBox cardHeader(String title, Node... right) {
        HBox row = new HBox(12, label(title, "h2"), spacer());
        row.getChildren().addAll(right);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    // Thẻ trắng bo góc chứa các phần tử xếp dọc
    public static VBox card(Node... children) {
        VBox box = new VBox(children);
        box.getStyleClass().add("card");
        return box;
    }

    // Đổi kiểu một dòng thông báo: lỗi (đỏ) hoặc thành công (xanh)
    public static void setMessage(Label label, String text, boolean error) {
        label.getStyleClass().removeAll("msg-error", "msg-ok");
        label.getStyleClass().add(error ? "msg-error" : "msg-ok");
        label.setText(text);
    }
}
