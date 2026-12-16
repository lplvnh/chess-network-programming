package com.chess.chessclient.game;

import java.util.ArrayList;
import java.util.List;

// Luật cờ phía client: dùng để kiểm tra nước đi TRƯỚC khi gửi lên server.
// Đây là bản Java của chess-server/src/game/chess.cpp, cùng cách đánh số ô
// (a8 = 0 ... h1 = 63) và cùng thuật toán, để hai phía cho cùng một kết quả.
// Server vẫn kiểm tra lại mọi nước đi: client chỉ giúp người chơi không gửi nước sai.
public final class Chess {
    private Chess() { }

    // Chỉ số trong mảng castle[]
    private static final int WK = 0, WQ = 1, BK = 2, BQ = 3;

    private static final int[][] KNIGHT = {{-2, -1}, {-2, 1}, {-1, -2}, {-1, 2}, {1, -2}, {1, 2}, {2, -1}, {2, 1}};
    private static final int[][] KING = {{-1, -1}, {-1, 0}, {-1, 1}, {0, -1}, {0, 1}, {1, -1}, {1, 0}, {1, 1}};
    private static final int[][] ROOK_DIRS = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
    private static final int[][] BISHOP_DIRS = {{-1, -1}, {-1, 1}, {1, -1}, {1, 1}};

    // Một thế cờ = đúng 6 phần của FEN (giống struct Position bên server)
    public static final class Position {
        public final char[] board = new char[64];  // 'P','n',... hoặc '.' cho ô trống
        public char side;                          // 'w' hoặc 'b': đến lượt ai
        public final boolean[] castle = new boolean[4];
        public int ep = -1;                        // ô bắt tốt qua đường, -1 nếu không có
        public int halfmove;
        public int fullmove;

        Position copy() {
            Position n = new Position();
            System.arraycopy(board, 0, n.board, 0, 64);
            System.arraycopy(castle, 0, n.castle, 0, 4);
            n.side = side;
            n.ep = ep;
            n.halfmove = halfmove;
            n.fullmove = fullmove;
            return n;
        }
    }

    // Một nước đi; promo = 'q','r','b','n' khi phong cấp, 0 nếu không
    public record Move(int from, int to, char promo) {
        public String uci() {
            return squareName(from) + squareName(to) + (promo == 0 ? "" : String.valueOf(promo));
        }
    }

    private static int rowOf(int sq) { return sq / 8; }
    private static int colOf(int sq) { return sq % 8; }
    private static int sqOf(int r, int c) { return r * 8 + c; }
    private static boolean onBoard(int r, int c) { return r >= 0 && r < 8 && c >= 0 && c < 8; }
    private static char other(char side) { return side == 'w' ? 'b' : 'w'; }

    // Quân thuộc bên nào: 'w', 'b', hoặc 0 nếu ô trống
    private static char colorOf(char piece) {
        if (piece == '.') return 0;
        return Character.isUpperCase(piece) ? 'w' : 'b';
    }

    // "e2" → 52, -1 nếu sai
    public static int squareIndex(String name) {
        if (name.length() != 2) return -1;
        int c = name.charAt(0) - 'a';
        int r = 8 - (name.charAt(1) - '0');
        return onBoard(r, c) ? sqOf(r, c) : -1;
    }

    // 52 → "e2"
    public static String squareName(int sq) {
        return "" + (char) ('a' + colOf(sq)) + (char) ('0' + 8 - rowOf(sq));
    }

    // Chuỗi FEN → Position; trả null nếu FEN hỏng
    public static Position parseFen(String fen) {
        String[] part = fen.trim().split("\\s+");
        if (part.length != 6) return null;
        Position p = new Position();

        int r = 0, c = 0;
        for (char ch : part[0].toCharArray()) {
            if (ch == '/') {
                if (c != 8) return null;
                r++;
                c = 0;
            } else if (Character.isDigit(ch)) {
                for (int i = 0; i < ch - '0'; i++) {
                    if (c >= 8 || r >= 8) return null;
                    p.board[sqOf(r, c++)] = '.';
                }
            } else {
                if ("PNBRQKpnbrqk".indexOf(ch) < 0 || c >= 8 || r >= 8) return null;
                p.board[sqOf(r, c++)] = ch;
            }
        }
        if (r != 7 || c != 8) return null;

        if (!part[1].equals("w") && !part[1].equals("b")) return null;
        p.side = part[1].charAt(0);

        p.castle[WK] = part[2].indexOf('K') >= 0;
        p.castle[WQ] = part[2].indexOf('Q') >= 0;
        p.castle[BK] = part[2].indexOf('k') >= 0;
        p.castle[BQ] = part[2].indexOf('q') >= 0;

        p.ep = part[3].equals("-") ? -1 : squareIndex(part[3]);
        try {
            p.halfmove = Integer.parseInt(part[4]);
            p.fullmove = Integer.parseInt(part[5]);
        } catch (NumberFormatException e) {
            return null;
        }
        return p;
    }

    // Ô sq có bị bên 'by' tấn công không?
    public static boolean squareAttacked(Position p, int sq, char by) {
        int r = rowOf(sq), c = colOf(sq);

        // Tốt TRẮNG tấn công LÊN (hàng nhỏ hơn), nên nó phải đứng ở hàng r+1
        int pr = (by == 'w') ? r + 1 : r - 1;
        if (is(p, pr, c - 1, by, 'p') || is(p, pr, c + 1, by, 'p')) return true;

        for (int[] d : KNIGHT) if (is(p, r + d[0], c + d[1], by, 'n')) return true;
        for (int[] d : KING) if (is(p, r + d[0], c + d[1], by, 'k')) return true;

        if (slideHits(p, r, c, ROOK_DIRS, by, 'r')) return true;
        return slideHits(p, r, c, BISHOP_DIRS, by, 'b');
    }

    // Ô (rr,cc) có quân loại 'lower' của bên 'by' không?
    private static boolean is(Position p, int rr, int cc, char by, char lower) {
        if (!onBoard(rr, cc)) return false;
        char piece = p.board[sqOf(rr, cc)];
        return colorOf(piece) == by && Character.toLowerCase(piece) == lower;
    }

    // Trượt theo các hướng; chỉ xét quân ĐẦU TIÊN gặp được (slider = 'r' hoặc 'b', hậu tính cả hai)
    private static boolean slideHits(Position p, int r, int c, int[][] dirs, char by, char slider) {
        for (int[] d : dirs) {
            int rr = r + d[0], cc = c + d[1];
            while (onBoard(rr, cc)) {
                char piece = p.board[sqOf(rr, cc)];
                if (piece != '.') {
                    char lower = Character.toLowerCase(piece);
                    if (colorOf(piece) == by && (lower == slider || lower == 'q')) return true;
                    break;
                }
                rr += d[0];
                cc += d[1];
            }
        }
        return false;
    }

    // Vua của side có đang bị chiếu không?
    public static boolean inCheck(Position p, char side) {
        char king = (side == 'w') ? 'K' : 'k';
        for (int sq = 0; sq < 64; sq++)
            if (p.board[sq] == king) return squareAttacked(p, sq, other(side));
        return false;
    }

    private static void slide(Position p, List<Move> moves, int from, int[][] dirs) {
        int r = rowOf(from), c = colOf(from);
        for (int[] d : dirs) {
            int rr = r + d[0], cc = c + d[1];
            while (onBoard(rr, cc)) {
                char target = p.board[sqOf(rr, cc)];
                if (colorOf(target) == p.side) break;          // quân mình chắn → dừng
                moves.add(new Move(from, sqOf(rr, cc), (char) 0));
                if (target != '.') break;                      // ăn quân địch → dừng
                rr += d[0];
                cc += d[1];
            }
        }
    }

    // Nước đi của tốt; nếu tới hàng cuối thì thêm 4 lựa chọn phong cấp
    private static void addPawnMove(List<Move> moves, int from, int to) {
        int r = rowOf(to);
        if (r == 0 || r == 7) {
            for (char promo : new char[]{'q', 'r', 'b', 'n'}) moves.add(new Move(from, to, promo));
        } else {
            moves.add(new Move(from, to, (char) 0));
        }
    }

    // Mọi nước đi "theo hình dạng" của bên đang tới lượt (chưa xét vua bị chiếu)
    private static List<Move> pseudoMoves(Position p) {
        List<Move> moves = new ArrayList<>();
        char me = p.side;
        for (int from = 0; from < 64; from++) {
            char piece = p.board[from];
            if (colorOf(piece) != me) continue;
            int r = rowOf(from), c = colOf(from);

            switch (Character.toLowerCase(piece)) {
                case 'p' -> {
                    int dir = (me == 'w') ? -1 : 1;
                    int startRow = (me == 'w') ? 6 : 1;
                    if (onBoard(r + dir, c) && p.board[sqOf(r + dir, c)] == '.') {
                        addPawnMove(moves, from, sqOf(r + dir, c));
                        if (r == startRow && p.board[sqOf(r + 2 * dir, c)] == '.')
                            moves.add(new Move(from, sqOf(r + 2 * dir, c), (char) 0));
                    }
                    for (int dc : new int[]{-1, 1}) {
                        if (!onBoard(r + dir, c + dc)) continue;
                        int to = sqOf(r + dir, c + dc);
                        if (colorOf(p.board[to]) == other(me) || to == p.ep) addPawnMove(moves, from, to);
                    }
                }
                case 'n' -> {
                    for (int[] d : KNIGHT) {
                        int rr = r + d[0], cc = c + d[1];
                        if (onBoard(rr, cc) && colorOf(p.board[sqOf(rr, cc)]) != me)
                            moves.add(new Move(from, sqOf(rr, cc), (char) 0));
                    }
                }
                case 'b' -> slide(p, moves, from, BISHOP_DIRS);
                case 'r' -> slide(p, moves, from, ROOK_DIRS);
                case 'q' -> {
                    slide(p, moves, from, BISHOP_DIRS);
                    slide(p, moves, from, ROOK_DIRS);
                }
                case 'k' -> {
                    for (int[] d : KING) {
                        int rr = r + d[0], cc = c + d[1];
                        if (onBoard(rr, cc) && colorOf(p.board[sqOf(rr, cc)]) != me)
                            moves.add(new Move(from, sqOf(rr, cc), (char) 0));
                    }
                    int home = (me == 'w') ? 60 : 4;               // e1 = 60, e8 = 4
                    int kRight = (me == 'w') ? WK : BK;
                    int qRight = (me == 'w') ? WQ : BQ;
                    char opp = other(me);
                    if (from == home && !squareAttacked(p, home, opp)) {
                        if (p.castle[kRight] && p.board[home + 1] == '.' && p.board[home + 2] == '.'
                                && !squareAttacked(p, home + 1, opp) && !squareAttacked(p, home + 2, opp))
                            moves.add(new Move(from, home + 2, (char) 0));
                        if (p.castle[qRight] && p.board[home - 1] == '.' && p.board[home - 2] == '.'
                                && p.board[home - 3] == '.'
                                && !squareAttacked(p, home - 1, opp) && !squareAttacked(p, home - 2, opp))
                            moves.add(new Move(from, home - 2, (char) 0));
                    }
                }
                default -> { }
            }
        }
        return moves;
    }

    // Thế cờ SAU khi đi m (p giữ nguyên)
    public static Position makeMove(Position p, Move m) {
        Position n = p.copy();
        char piece = n.board[m.from()];
        char captured = n.board[m.to()];
        boolean isPawn = Character.toLowerCase(piece) == 'p';

        n.board[m.to()] = piece;
        n.board[m.from()] = '.';

        if (isPawn && m.to() == p.ep)                          // bắt tốt qua đường
            n.board[sqOf(rowOf(m.from()), colOf(m.to()))] = '.';

        if (m.promo() != 0)                                    // phong cấp, đúng màu
            n.board[m.to()] = (p.side == 'w') ? Character.toUpperCase(m.promo()) : m.promo();

        boolean isKing = Character.toLowerCase(piece) == 'k';
        if (isKing && colOf(m.to()) - colOf(m.from()) == 2) {  // nhập thành cánh vua: xe h → f
            n.board[m.to() - 1] = n.board[m.to() + 1];
            n.board[m.to() + 1] = '.';
        }
        if (isKing && colOf(m.from()) - colOf(m.to()) == 2) {  // cánh hậu: xe a → d
            n.board[m.to() + 1] = n.board[m.to() - 2];
            n.board[m.to() - 2] = '.';
        }

        for (int sq : new int[]{m.from(), m.to()}) {           // mất quyền nhập thành
            if (sq == 60) { n.castle[WK] = false; n.castle[WQ] = false; }
            if (sq == 4)  { n.castle[BK] = false; n.castle[BQ] = false; }
            if (sq == 63) n.castle[WK] = false;
            if (sq == 56) n.castle[WQ] = false;
            if (sq == 7)  n.castle[BK] = false;
            if (sq == 0)  n.castle[BQ] = false;
        }

        n.ep = -1;
        if (isPawn && Math.abs(rowOf(m.to()) - rowOf(m.from())) == 2) n.ep = (m.from() + m.to()) / 2;

        n.halfmove = (isPawn || captured != '.') ? 0 : p.halfmove + 1;
        if (p.side == 'b') n.fullmove++;
        n.side = other(p.side);
        return n;
    }

    // Mọi nước đi hợp lệ: loại các nước làm vua mình bị chiếu
    public static List<Move> legalMoves(Position p) {
        List<Move> legal = new ArrayList<>();
        for (Move m : pseudoMoves(p))
            if (!inCheck(makeMove(p, m), p.side)) legal.add(m);
        return legal;
    }

    // Đếm số chuỗi nước đi tới độ sâu depth (để kiểm thử, so với server)
    public static long perft(Position p, int depth) {
        if (depth == 0) return 1;
        long total = 0;
        for (Move m : legalMoves(p)) total += perft(makeMove(p, m), depth - 1);
        return total;
    }
}
