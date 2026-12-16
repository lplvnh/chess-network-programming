package com.chess.chessclient.game;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// Kiểm tra luật cờ phía client bằng perft: cùng các thế cờ và cùng kết quả
// như chess-server/tests/chess_test.cpp. Hai phía ra cùng con số thì luật của
// client khớp với luật của server.
class ChessTest {
    private static final String START = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";

    private static long perft(String fen, int depth) {
        Chess.Position p = Chess.parseFen(fen);
        assertNotNull(p, "FEN hỏng: " + fen);
        return Chess.perft(p, depth);
    }

    @Test
    void perftStartPosition() {
        long[] expected = {1, 20, 400, 8902, 197281};
        for (int d = 1; d <= 4; d++) assertEquals(expected[d], perft(START, d), "depth " + d);
    }

    @Test
    void perftHardPositions() {   // phong cấp, bắt qua đường, nhập thành
        assertEquals(97862, perft("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1", 3));
        assertEquals(43238, perft("8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1", 4));
        assertEquals(9467, perft("r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1", 3));
        assertEquals(62379, perft("rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8", 3));
    }

    private static boolean legal(String fen, String uci) {
        return Chess.legalMoves(Chess.parseFen(fen)).stream().anyMatch(m -> m.uci().equals(uci));
    }

    @Test
    void movesFromTheDemo() {     // các nước trong slide demo
        assertTrue(legal(START, "e2e4"));
        assertFalse(legal(START, "e2e5"));                     // tốt không đi 3 ô
        assertFalse(legal(START, "d8h4"));                     // chưa đến lượt đen
        String afterG4 = "rnbqkbnr/pppp1ppp/8/4p3/6P1/5P2/PPPPP2P/RNBQKBNR b KQkq g3 0 2";
        assertTrue(legal(afterG4, "d8h4"));                    // Qh4#
        String mate = "rnb1kbnr/pppp1ppp/8/4p3/6Pq/5P2/PPPPP2P/RNBQKBNR w KQkq - 1 3";
        Chess.Position p = Chess.parseFen(mate);
        assertTrue(Chess.inCheck(p, 'w'));
        assertTrue(Chess.legalMoves(p).isEmpty());             // chiếu hết: không còn nước nào
    }

    @Test
    void promotionNeedsPiece() {
        String fen = "8/4P3/8/8/8/8/8/k6K w - - 0 1";
        assertTrue(legal(fen, "e7e8q"));
        assertTrue(legal(fen, "e7e8n"));
        assertFalse(legal(fen, "e7e8"));                       // thiếu quân phong cấp
    }

    @Test
    void badFenIsRejected() {
        assertNull(Chess.parseFen("abc"));
        assertNull(Chess.parseFen("8/8/8 w - - 0 1"));
    }
}
