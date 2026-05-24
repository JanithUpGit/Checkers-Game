package com.janith.checkersgame.ai;

import com.janith.checkersgame.Bord;
import com.janith.checkersgame.Piece;

public class BoardFeatures {
    public static final int SIZE = 150;

    public double[] encode(Bord bord, String player, String opponent) {
        double[] features = new double[SIZE];
        int index = 0;
        int playerPieces = 0;
        int opponentPieces = 0;
        int playerKings = 0;
        int opponentKings = 0;

        for (int row = 0; row < bord.arrangedBord.size(); row++) {
            for (int col = 0; col < bord.arrangedBord.get(row).size(); col++) {
                Piece piece = bord.arrangedBord.get(row).get(col);
                if (piece.team.equals(player)) {
                    features[index] = piece.superPrivilege ? 1.0 : 0.65;
                    playerPieces++;
                    if (piece.superPrivilege) {
                        playerKings++;
                    }
                } else if (piece.team.equals(opponent)) {
                    features[index] = piece.superPrivilege ? -1.0 : -0.65;
                    opponentPieces++;
                    if (piece.superPrivilege) {
                        opponentKings++;
                    }
                }
                index++;
            }
        }

        features[144] = clamp((playerPieces - opponentPieces) / 15.0);
        features[145] = clamp((playerKings - opponentKings) / 6.0);
        features[146] = clamp(bord.getScore(player) / 30.0);
        features[147] = clamp(bord.getScore(opponent) / 30.0);
        features[148] = player.equals(bord.player1) ? 1.0 : -1.0;
        features[149] = 1.0;
        return features;
    }

    private double clamp(double value) {
        return Math.max(-1.0, Math.min(1.0, value));
    }
}
