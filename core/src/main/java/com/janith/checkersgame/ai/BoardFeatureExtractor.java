package com.janith.checkersgame.ai;

import com.janith.checkersgame.Bord;
import com.janith.checkersgame.Piece;
import com.janith.checkersgame.Tools;

import java.util.List;

public class BoardFeatureExtractor {
    private static final int BOARD_SIZE = 12;

    public BoardFeatures extract(Bord bord, String player, String opponent) {
        BoardFeatures features = new BoardFeatures();
        Tools tools = new Tools();

        for (int row = 0; row < bord.arrangedBord.size(); row++) {
            for (int col = 0; col < bord.arrangedBord.get(row).size(); col++) {
                Piece piece = bord.arrangedBord.get(row).get(col);
                if (piece.team.equals("none")) {
                    continue;
                }

                int sign = piece.team.equals(player) ? 1 : -1;
                features.material += sign;
                features.kings += piece.superPrivilege ? sign : 0;
                features.center += sign * centerValue(row, col);
                features.safety += sign * edgeValue(row, col);
                features.promotion += sign * promotionValue(row, piece, bord.player1, bord.player2);
                features.attack += sign * attackValue(row, piece, bord.player1, bord.player2);
            }
        }

        features.mobility = tools.scanMoveablePieces(bord, player).size()
            - tools.scanMoveablePieces(bord, opponent).size();
        features.captures = captureCount(tools, bord, player, opponent)
            - captureCount(tools, bord, opponent, player);
        normalize(features);
        return features;
    }

    private double captureCount(Tools tools, Bord bord, String attacker, String victim) {
        return tools.collectAllCapture(
            bord,
            tools.findCapturePieces(bord, attacker, victim),
            attacker,
            victim
        ).size();
    }

    private double centerValue(int row, int col) {
        int rowDistance = Math.abs(row - 5);
        int colDistance = Math.abs(col - 5);
        return Math.max(0, 16 - rowDistance - colDistance);
    }

    private double edgeValue(int row, int col) {
        return (row == 0 || row == BOARD_SIZE - 1 || col == 0 || col == BOARD_SIZE - 1) ? 1 : 0;
    }

    private double promotionValue(int row, Piece piece, String player1, String player2) {
        if (piece.superPrivilege) {
            return 0;
        }
        if (piece.team.equals(player1)) {
            return row;
        }
        if (piece.team.equals(player2)) {
            return BOARD_SIZE - 1 - row;
        }
        return 0;
    }

    private double attackValue(int row, Piece piece, String player1, String player2) {
        if (piece.superPrivilege) {
            return 1;
        }
        if (piece.team.equals(player1)) {
            return row >= 6 ? 2 : row >= 4 ? 1 : 0;
        }
        if (piece.team.equals(player2)) {
            return row <= 5 ? 2 : row <= 7 ? 1 : 0;
        }
        return 0;
    }

    private void normalize(BoardFeatures features) {
        features.material /= 30.0;
        features.kings /= 30.0;
        features.mobility /= 40.0;
        features.captures /= 20.0;
        features.center /= 360.0;
        features.promotion /= 180.0;
        features.attack /= 60.0;
        features.safety /= 30.0;
    }
}
