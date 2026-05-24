package com.janith.checkersgame.ai;

import com.janith.checkersgame.Bord;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;

public class QLearningPlayer {
    public static class Decision {
        public final String state;
        public final String action;
        public final List<int[]> movement;

        Decision(String state, String action, List<int[]> movement) {
            this.state = state;
            this.action = action;
            this.movement = movement;
        }
    }

    private final QLearningModel model;
    private final LegalMoveProvider moveProvider;
    private final BoardEncoder boardEncoder = new BoardEncoder();
    private final MoveEncoder moveEncoder = new MoveEncoder();
    private final Random random = new Random();

    public QLearningPlayer(QLearningModel model, LegalMoveProvider moveProvider) {
        this.model = model;
        this.moveProvider = moveProvider;
    }

    public Decision chooseMove(Bord bord, String player, String opponent, boolean training) {
        List<List<int[]>> legalMoves = moveProvider.getLegalMoves(bord, player, opponent);
        if (legalMoves.isEmpty()) {
            return null;
        }

        String state = boardEncoder.encode(bord, player);
        List<int[]> movement;

        if (training && random.nextDouble() < model.getExplorationRate()) {
            movement = legalMoves.get(random.nextInt(legalMoves.size()));
        } else {
            movement = bestKnownMove(state, legalMoves);
        }

        return new Decision(state, moveEncoder.encode(movement), moveProvider.copyMovement(movement));
    }

    public double bestFutureValue(Bord bord, String player, String opponent) {
        List<List<int[]>> legalMoves = moveProvider.getLegalMoves(bord, player, opponent);
        String state = boardEncoder.encode(bord, player);
        List<String> actions = legalMoves.stream()
            .map(moveEncoder::encode)
            .collect(Collectors.toList());
        return model.bestValue(state, actions);
    }

    private List<int[]> bestKnownMove(String state, List<List<int[]>> legalMoves) {
        double bestValue = Double.NEGATIVE_INFINITY;
        List<List<int[]>> bestMoves = new ArrayList<>();

        for (List<int[]> movement : legalMoves) {
            double value = model.get(state, moveEncoder.encode(movement)) + tacticalMoveScore(movement) * 0.01;
            if (value > bestValue) {
                bestValue = value;
                bestMoves.clear();
                bestMoves.add(movement);
            } else if (value == bestValue) {
                bestMoves.add(movement);
            }
        }

        return bestMoves.get(random.nextInt(bestMoves.size()));
    }

    private double tacticalMoveScore(List<int[]> movement) {
        if (movement.isEmpty()) {
            return 0;
        }

        int[] start = movement.get(0);
        int[] end = movement.get(movement.size() - 1);
        double score = 0;
        score += (movement.size() - 1) * 40;
        score += centerControlValue(end[0], end[1]);
        score += edgeSafetyValue(end[0], end[1]);
        score += promotionPressure(start[0], end[0]);
        return score;
    }

    private double centerControlValue(int row, int col) {
        int rowDistance = Math.abs(row - 5);
        int colDistance = Math.abs(col - 5);
        return Math.max(0, 12 - rowDistance - colDistance);
    }

    private double edgeSafetyValue(int row, int col) {
        return (row == 0 || row == 11 || col == 0 || col == 11) ? 8 : 0;
    }

    private double promotionPressure(int startRow, int endRow) {
        return Math.max(0, endRow - startRow) * 10;
    }
}
