package com.janith.checkersgame.ai;

import com.janith.checkersgame.Bord;
import com.janith.checkersgame.Piece;

import java.util.List;
import java.util.stream.Collectors;

public class TerminalBoardView {
    public void print(Bord bord) {
        System.out.println("   0 1 2 3 4 5 6 7 8 9 A B");
        for (int row = 0; row < bord.arrangedBord.size(); row++) {
            StringBuilder line = new StringBuilder();
            line.append(String.format("%2d ", row));
            for (int col = 0; col < bord.arrangedBord.get(row).size(); col++) {
                line.append(pieceCode(bord, bord.arrangedBord.get(row).get(col))).append(' ');
            }
            System.out.println(line);
        }
        System.out.println("Score " + bord.player1 + "=" + bord.getScore(bord.player1)
            + " " + bord.player2 + "=" + bord.getScore(bord.player2));
    }

    public String movementText(List<int[]> movement) {
        if (movement == null || movement.isEmpty()) {
            return "none";
        }
        return movement.stream()
            .map(position -> position[0] + "," + position[1])
            .collect(Collectors.joining(" -> "));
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
