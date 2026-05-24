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
            double value = model.get(state, moveEncoder.encode(movement));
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
}
