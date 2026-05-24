package com.janith.checkersgame.ai;

import com.janith.checkersgame.Bord;
import com.janith.checkersgame.Piece;

public class BoardEncoder {
    public String encode(Bord bord, String playerToMove) {
        StringBuilder builder = new StringBuilder();
        builder.append(playerToMove.equals(bord.player1) ? "C" : "P").append('|');

        for (int row = 0; row < bord.arrangedBord.size(); row++) {
            if (row > 0) {
                builder.append('/');
            }
            for (int col = 0; col < bord.arrangedBord.get(row).size(); col++) {
                builder.append(pieceCode(bord, bord.arrangedBord.get(row).get(col)));
            }
        }

        return builder.toString();
    }

    private char pieceCode(Bord bord, Piece piece) {
        if (piece.team.equals("none")) {
            return '.';
        }
        if (piece.team.equals(bord.player1)) {
            return piece.superPrivilege ? 'C' : 'c';
        }
        if (piece.team.equals(bord.player2)) {
            return piece.superPrivilege ? 'P' : 'p';
        }
        return '?';
    }
}
